package com.tvcontrol.remote;

import android.content.*;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.SSLSocket;
import org.json.*;

/** Independent of Google's control channel. A lost optional connection never interrupts key presses. */
final class Link {
    private final MainActivity a;
    private final SharedPreferences prefs;
    private final ScheduledExecutorService serial=Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService video=Executors.newSingleThreadExecutor();
    private volatile Channel channel,frames;
    private volatile boolean active,live,connected;
    private volatile int generation;
    private long statsAt;
    private boolean movePending;
    private float x,y;

    static final class Channel implements Closeable {
        final SSLSocket socket;
        final DataInputStream input;
        final DataOutputStream output;
        final String fingerprint,check;
        Channel(SharedPreferences p,boolean pinned)throws Exception{this(p,pinned,p.getBoolean("viaHome",false));}
        Channel(SharedPreferences p,boolean pinned,boolean remote)throws Exception{
            this(p,pinned,remote,null);
        }
        Channel(SharedPreferences p,boolean pinned,boolean remote,MobileCheck trial)throws Exception{
            String alias=p.getString("alias",""),pin=p.getString("receiver","");
            if(alias.isEmpty()||(pinned&&pin.isEmpty()))throw new IOException();
            Identity identity=new Identity(alias,pin,pin.isEmpty());
            socket=HomeRoute.open(p,identity,p.getString("host",""),8765,6500,remote,trial);
            fingerprint=Identity.fingerprint(socket);check=identity.phoneCheck();
            input=new DataInputStream(socket.getInputStream());
            output=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }
        byte[] call(JSONObject q,byte[] extra)throws Exception{
            if(extra!=null)q.put("size",extra.length);
            byte[] bytes=q.toString().getBytes(StandardCharsets.UTF_8);
            output.writeInt(bytes.length);output.write(bytes);
            if(extra!=null)output.write(extra);
            output.flush();
            int n=input.readInt();
            if(n<0||n>("original".equals(q.optString("op"))?12000000:2000000))throw new IOException();
            byte[] result=new byte[n];input.readFully(result);return result;
        }
        JSONObject json(JSONObject q,byte[] b)throws Exception{return new JSONObject(new String(call(q,b),StandardCharsets.UTF_8));}
        public void close(){try{socket.close();}catch(IOException ignored){}}
    }

    Link(MainActivity activity){
        a=activity;prefs=a.getSharedPreferences("native_google_tv",0);
        serial.scheduleWithFixedDelay(()->{if(active)poll(false);},2400,2400,TimeUnit.MILLISECONDS);
    }
    private volatile MobileCheck trial;
    private volatile boolean remote;
    private java.util.function.Consumer<JSONObject> controlState;
    private Channel openChannel(boolean pinned)throws Exception{
        MobileCheck current=trial;
        return new Channel(prefs,pinned||remote,remote,current);
    }
    void ready(MobileCheck current,boolean away,java.util.function.Consumer<JSONObject> state){
        if(active)return;
        trial=current;remote=away;controlState=state;
        active=true;statsAt=0;
        serial.execute(()->poll(false));
    }
    private void report(int token,JSONObject state){
        a.runOnUiThread(()->{
            if(active&&generation==token&&controlState!=null)controlState.accept(state);
        });
    }
    void stop(){
        listen(false);active=false;generation++;connected=false;live=false;controlState=null;
        Channel c=channel,f=frames;channel=null;frames=null;
        if(c!=null||f!=null)new Thread(()->{
            if(c!=null)c.close();
            if(f!=null)f.close();
        },"BRAVIA disconnect").start();
    }
    void destroy(){stop();serial.shutdownNow();video.shutdownNow();}
    private void emit(int token,String method,String data){
        a.runOnUiThread(()->{if(active&&token==generation)a.emit(method,data);});
    }
    private void poll(boolean explicit){
        try{
            boolean stats=System.currentTimeMillis()>statsAt;
            boolean ask=explicit||!prefs.contains("asked");
            transact(new JSONObject().put("op",ask?"link":"state").put("stats",stats),null,generation);
        }catch(Exception ignored){}
    }
    void original(String name,int id){
        int token=generation;
        serial.execute(()->{
            try(Channel c=openChannel(true)){
                byte[] data=c.call(new JSONObject().put("op","original").put("arg",name),null);
                if(data.length==0)throw new IOException();
                emit(token,"wallImage",id+","+JSONObject.quote(Base64.encodeToString(data,Base64.NO_WRAP)));
            }catch(Exception ex){emit(token,"toast",JSONObject.quote("Could not load the saved wallpaper."));}
        });
    }
    void request(String raw,String image){
        int token=generation;
        if(!active){a.notifyUser("Waiting for your TV");return;}
        serial.execute(()->{
            try{
                JSONObject q=new JSONObject(raw);
                String op=q.getString("op");
                if("link".equals(op)){poll(true);return;}
                if("state".equals(op))statsAt=0;
                byte[] photo=image.isEmpty()?null:Base64.decode(image,Base64.DEFAULT);
                transact(q,photo,token);
            }catch(Exception e){emit(token,"toast",JSONObject.quote("Please try again."));}
        });
    }
    private void transact(JSONObject q,byte[] data,int token){
        if(!active||token!=generation)return;
        String op=q.optString("op");
        boolean status="state".equals(op)||"link".equals(op);
        try{
            Channel c=channel;
            if(c==null){
                c=openChannel(false);
                if(!active||token!=generation){c.close();return;}
                channel=c;
            }
            if(!status&&!connected)throw new IOException();
            if(data!=null||"wallpaper".equals(op))c.socket.setSoTimeout(60000);
            JSONObject reply=c.json(q,data);
            c.socket.setSoTimeout(6500);
            if(!active||token!=generation)return;
            if(status){
                connected=reply.optBoolean("connected");
                String direct=reply.optString("direct");
                if(connected&&!direct.isEmpty()&&!HomeRoute.code(prefs).equals("IP6:"+direct)&&direct.matches("[23][a-fA-F0-9:]+")&&
                    (!prefs.contains("homeRoute")||HomeRoute.code(prefs).startsWith("IP6:"))){
                    prefs.edit().putString("homeRoute","IP6:"+direct).apply();
                    a.runOnUiThread(a::refreshRoute);
                }
                if(reply.optBoolean("approval")&&!c.check.equals(reply.optString("check")))throw new IOException();
                if((connected||reply.optBoolean("approval"))&&!prefs.contains("asked")){
                    prefs.edit().putString("receiver",c.fingerprint).putBoolean("asked",true).apply();
                }
                if(connected){
                    if(reply.has("today_apps"))statsAt=System.currentTimeMillis()+30000;
                    WatchJob.events(a,reply);
                }
                report(token,connected?reply:null);
                emit(token,"linkState",reply.toString());
                boolean watch="live".equals(reply.optString("preview"));
                if(watch&&!live){live=true;video.execute(()->stream(token));}
                if(!watch)live=false;
            }else if("unlink".equals(op)){
                a.runOnUiThread(()->{if(token==generation)a.forgetLocal();});
            }else{
                if(!"command".equals(op)||reply.has("error"))
                    emit(token,"response",reply.put("op",op).put("action",q.optString("action")).put("ref",q.optString("ref")).toString());
                if(!"command".equals(op)&&!"thumb".equals(op))poll(false);
            }
        }catch(Exception ex){
            if(token!=generation)return;
            connected=false;live=false;
            if(channel!=null)channel.close();channel=null;
            report(token,null);
            emit(token,"linkState","{\"offline\":true}");
            if(!status)emit(token,"response","{\"error\":\"Connection interrupted. Try again.\"}");
        }
    }
    volatile boolean listening;
    private volatile int soundId;
    synchronized void listen(boolean on){
        int id=++soundId,token=generation;
        listening=on&&active&&live;
        if(!listening)return;
        new Thread(()->{
            android.media.AudioTrack output=null;
            try(Channel c=openChannel(true)){
                int size=Math.max(9600,android.media.AudioTrack.getMinBufferSize(16000,4,2));
                output=new android.media.AudioTrack(3,16000,4,2,size,android.media.AudioTrack.MODE_STREAM);
                output.play();
                JSONObject q=new JSONObject().put("op","audio");
                while(live&&active&&id==soundId&&generation==token){
                    byte[] bytes=c.call(q,null);if(bytes.length==0||id!=soundId)break;
                    output.write(bytes,0,bytes.length);
                }
            }catch(Exception ignored){}finally{
                if(output!=null)output.release();
                synchronized(Link.this){if(id==soundId)listening=false;}
            }
        },"Preview audio").start();
    }
    private void stream(int token){
        try(Channel c=openChannel(true)){
            frames=c;
            JSONObject q=new JSONObject().put("op","frame");
            while(active&&live&&token==generation){
                byte[] frame=c.call(q,null);
                if(frame.length>0)emit(token,"picture","'"+Base64.encodeToString(frame,Base64.NO_WRAP)+"'");
                Thread.sleep(125);
            }
        }catch(Exception ignored){}
        finally{frames=null;if(token==generation)live=false;}
    }
    synchronized void move(float dx,float dy){
        if(!active||!connected)return;
        x+=dx;y+=dy;
        if(movePending)return;
        movePending=true;
        int token=generation;
        serial.execute(()->{
            int px,py;
            synchronized(this){px=(int)x;py=(int)y;x-=px;y-=py;movePending=false;}
            if(px==0&&py==0)return;
            try{transact(new JSONObject().put("op","command").put("action","move").put("x",px).put("y",py),null,token);}
            catch(JSONException ignored){}
        });
    }
}
