package com.tvcontrol.hub;

import android.content.*;
import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Talks only to this TV's own BRAVIA IP Control service. No user-supplied destination. */
final class SonyControl {
    private static final String SECRET="sonyLocalKey", RESTORE="previousPanelMode";
    private static final String IRCC="urn:schemas-sony-com:service:IRCC:1";
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    private static volatile String[] codes=new String[10];
    private static volatile boolean panel;
    private static volatile String status="Set up Sony IP control on the TV for channel keys and Picture Off.";
    private static volatile String host;
    private static volatile boolean off;
    private static long nextCheck;
    private static SharedPreferences prefs(Context c){return HubPrefs.prefs(c);}
    private static String secret(Context c){return prefs(c).getString(SECRET,"");}
    static boolean configured(Context c){return !secret(c).isEmpty();}
    static String status(){return status;}
    static boolean off(){return off;}
    static boolean supportsPanel(){return panel;}
    static boolean supportsKeys(){
        for(String key:codes)if(key==null)return false;
        return true;
    }
    static void setup(Context c,String value,Runnable done){
        Context app=c.getApplicationContext();
        io.execute(()->{
            if(!restore(app)){status="Restore the TV picture before changing the key.";done.run();return;}
            prefs(app).edit().putString(SECRET,value).apply();
            check(app);
            done.run();
        });
    }
    static void test(Context c,Runnable done){io.execute(()->{check(c);done.run();});}
    static void refresh(Context c){
        Context app=c.getApplicationContext();
        if(!configured(app))return;
        synchronized(SonyControl.class){
            long now=SystemClock.elapsedRealtime();
            if(now<nextCheck)return;
            nextCheck=now+60000;
        }
        io.execute(()->check(app));
    }
    private static void check(Context c){
        if(!configured(c)){
            codes=new String[10];panel=false;host=null;
            status="Sony IP control is not configured.";return;
        }
        String error="Sony IP control did not answer. Enable HTTP and a pre-shared key in TV settings.";
        LinkedHashSet<String> addresses=new LinkedHashSet<>();
        addresses.add("127.0.0.1");
        try{
            for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces())){
                if(!n.isUp() || n.isLoopback())continue;
                for(InetAddress a:Collections.list(n.getInetAddresses()))
                    if(a instanceof Inet4Address && a.isSiteLocalAddress()) addresses.add(a.getHostAddress());
            }
        }catch(IOException ignored){}
        for(String ip:addresses){
            boolean readable=false;
            String[] next=new String[10];
            try{readMode(c,ip);readable=true;}
            catch(Exception e){if(e instanceof SecurityException)error="Sony rejected the key. Check authentication in IP control.";}
            try{
                JSONArray list=rpc(c,ip,"getRemoteControllerInfo",new JSONArray()).getJSONArray(1);
                for(int i=0;i<list.length();i++){
                    JSONObject entry=list.getJSONObject(i);
                    String name=entry.optString("name").toLowerCase(Locale.ROOT);
                    String code=entry.optString("value");
                    if(name.matches("(num|number|digit)?[0-9]") && code.matches("[A-Za-z0-9+/]{4,80}={0,2}"))
                        next[name.charAt(name.length()-1)-'0']=code;
                }
            }catch(Exception e){if(e instanceof SecurityException)error="Sony rejected the key. Check authentication in IP control.";}
            if(readable || Arrays.stream(next).anyMatch(Objects::nonNull)){
                host=ip;panel=readable;codes=next;
                status="Picture mode "+(panel?"readable":"unavailable")+" • Channel keys "+(supportsKeys()?"ready":"unavailable");
                if(!Preview.capturing() && !restore(c))status="Picture restore pending. Use the physical remote.";
                return;
            }
        }
        panel=false;codes=new String[10];status=error;
    }
    private static String post(Context c,String ip,String path,String body) throws Exception{
        if(ip==null || !configured(c))throw new IOException();
        InetAddress local=InetAddress.getByName(ip);
        if(!local.isLoopbackAddress() && NetworkInterface.getByInetAddress(local)==null)throw new IOException();
        HttpURLConnection con=(HttpURLConnection)new URL("http",ip,80,"/sony/"+path).openConnection(Proxy.NO_PROXY);
        try{
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(850);con.setReadTimeout(1400);
            con.setRequestMethod("POST");con.setDoOutput(true);
            con.setRequestProperty("X-Auth-PSK",secret(c));
            boolean xml=path.equals("IRCC");
            con.setRequestProperty("Content-Type",xml?"text/xml; charset=UTF-8":"application/json");
            if(xml)con.setRequestProperty("SOAPACTION","\""+IRCC+"#X_SendIRCC\"");
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
            con.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=con.getOutputStream()){out.write(bytes);}
            int rc=con.getResponseCode();
            if(rc==401 || rc==403)throw new SecurityException();
            if(rc!=200)throw new IOException();
            try(InputStream in=con.getInputStream()){
                ByteArrayOutputStream result=new ByteArrayOutputStream();
                byte[] data=new byte[2048];int n;
                while((n=in.read(data))!=-1){
                    if(result.size()+n>256000)throw new IOException();
                    result.write(data,0,n);
                }
                return result.toString("UTF-8");
            }
        }finally{con.disconnect();}
    }
    private static JSONArray rpc(Context c,String ip,String method,JSONArray params)throws Exception{
        JSONObject json=new JSONObject().put("method",method).put("params",params).put("id",1).put("version","1.0");
        JSONObject reply=new JSONObject(post(c,ip,"system",json.toString()));
        if(reply.has("error"))throw new IOException();
        return reply.getJSONArray("result");
    }
    private static String readMode(Context c,String ip)throws Exception{
        String mode=rpc(c,ip,"getPowerSavingMode",new JSONArray()).getJSONObject(0).getString("mode");
        if(!mode.matches("off|low|high|pictureOff"))throw new IOException();
        return mode;
    }
    private static boolean change(Context c,String mode)throws Exception{
        rpc(c,host,"setPowerSavingMode",new JSONArray().put(new JSONObject().put("mode",mode)));
        for(int n=0;n<3;n++){
            SystemClock.sleep(180);
            if(mode.equals(readMode(c,host)))return true;
        }
        return false;
    }
    static void number(Context c,String digit,java.util.function.Consumer<Boolean> done){
        if(!digit.matches("[0-9]"))return;
        String code=codes[digit.charAt(0)-'0'];
        if(code==null){done.accept(false);return;}
        long sent=SystemClock.elapsedRealtime();
        io.execute(()->{
            if(Preview.blockControl() || SystemClock.elapsedRealtime()-sent>3000)return;
            String xml="<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:X_SendIRCC xmlns:u=\""+IRCC+"\"><IRCCCode>"+code+"</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>";
            try{done.accept(post(c,host,"IRCC",xml).contains("X_SendIRCCResponse"));}
            catch(Exception e){done.accept(false);}
        });
    }
    static void picture(Context c,String owner,boolean turnOff){
        Context app=c.getApplicationContext();
        io.execute(()->{
            if(!turnOff){restore(app);return;}
            if(!panel || !"live".equals(Preview.status(owner)) || off)return;
            try{
                String current=readMode(app,host);
                if("pictureOff".equals(current)){status="Picture already off outside the app.";return;}
                if(!prefs(app).edit().putString(RESTORE,current).commit())throw new IOException();
                if(!"live".equals(Preview.status(owner)) || !change(app,"pictureOff"))throw new IOException();
                off=true;status="Sony confirmed Picture Off.";
            }catch(Exception e){
                status="Picture Off not confirmed. Check Sony IP control.";
                restore(app);
            }
        });
    }
    static void restoreLater(Context c){
        Context app=c.getApplicationContext();
        io.execute(()->restore(app));
    }
    private static boolean restore(Context c){
        String saved=prefs(c).getString(RESTORE,"");
        if(saved.isEmpty())return true;
        for(int n=0;n<2;n++){
            try{
                if(!"pictureOff".equals(readMode(c,host)) || change(c,saved)){
                    if(off)status="Sony picture restored.";
                    off=false;prefs(c).edit().remove(RESTORE).commit();return true;
                }
            }catch(Exception ignored){}
        }
        status="Restore not confirmed. Use the TV remote to turn the picture on.";
        return false;
    }
}

