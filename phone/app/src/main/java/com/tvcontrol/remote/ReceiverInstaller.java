package com.tvcontrol.remote;

import android.content.*;
import android.net.*;
import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import org.json.JSONObject;

final class ReceiverInstaller {
    private final MainActivity a;
    private final SharedPreferences prefs;
    private volatile ServerSocket server;
    private volatile int generation;
    private String address="";
    ReceiverInstaller(MainActivity activity){
        a=activity;prefs=a.getSharedPreferences("native_google_tv",0);
    }
    synchronized void stop(){
        generation++;address="";
        if(server!=null)try{server.close();}catch(IOException ignored){}
        server=null;
    }
    synchronized String url(){return address;}
    private void report(int id,String url,String message){
        a.runOnUiThread(()->{if(generation==id)a.emit("installerStatus",JSONObject.quote(url)+","+JSONObject.quote(message));});
    }
    private byte[] apk()throws IOException{
        try(InputStream in=a.getAssets().open("bravia-link.apk")){
            byte[] buffer=new byte[32768];ByteArrayOutputStream b=new ByteArrayOutputStream();
            for(int n;(n=in.read(buffer))!=-1;)b.write(buffer,0,n);
            return b.toByteArray();
        }
    }
    synchronized void update(){
        stop();int id=generation;
        new Thread(()->{
            try(Link.Channel channel=new Link.Channel(prefs,true)){
                byte[] payload=apk();
                if(id!=generation||prefs.getBoolean("disconnected",false)||!channel.fingerprint.equals(prefs.getString("receiver","")))return;
                channel.socket.setSoTimeout(25000);
                JSONObject response=channel.json(new JSONObject().put("op","updateLink"),payload);
                report(id,"",response.optString("message",response.optString("error","Use the browser link for this receiver.")));
            }catch(Exception e){report(id,"","Update not confirmed. Check your TV or try the browser link.");}
        },"Link update").start();
    }
    synchronized void start(){
        stop();int id=generation;
        new Thread(()->serve(id),"Link installer").start();
    }
    private void serve(int id){
        try(ServerSocket listener=new ServerSocket()){
            ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
            InetAddress local=null;
            for(Network network:cm.getAllNetworks()){
                NetworkCapabilities caps=cm.getNetworkCapabilities(network);
                LinkProperties props=cm.getLinkProperties(network);
                if(caps==null||props==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))continue;
                for(LinkAddress ip:props.getLinkAddresses())
                    if(ip.getAddress() instanceof Inet4Address&&ip.getAddress().isSiteLocalAddress())local=ip.getAddress();
            }
            if(local==null)throw new IOException();
            byte[] payload=apk();
            listener.bind(new InetSocketAddress(local,0),4);listener.setSoTimeout(1000);
            String path="/"+(10000000+new SecureRandom().nextInt(90000000));
            String origin="http://"+local.getHostAddress()+":"+listener.getLocalPort();
            String url=origin+path;
            synchronized(this){if(id!=generation)return;server=listener;address=url;}
            report(id,url,"Open this address in your TV browser. Keep the phone app open for up to five minutes.");
            long end=SystemClock.elapsedRealtime()+300000;
            int invalid=0;
            while(id==generation&&SystemClock.elapsedRealtime()<end&&invalid<50){
                try(Socket client=listener.accept()){
                    if(!client.getInetAddress().isSiteLocalAddress())continue;
                    client.setSoTimeout(3000);
                    InputStream in=new BufferedInputStream(client.getInputStream());
                    StringBuilder head=new StringBuilder();
                    for(int b;head.length()<8192&&(b=in.read())>=0;){
                        head.append((char)b);
                        if(b==10&&head.length()>=4&&head.substring(head.length()-4).equals("\r\n\r\n"))break;
                    }
                    String[] first=head.toString().split("\r\n",2)[0].split(" ");
                    if(first.length!=3||(!first[0].equals("GET")&&!first[0].equals("HEAD")))continue;
                    boolean download=first[1].equals(path+"/link.apk");
                    boolean landing=first[1].equals(path)||first[1].equals(path+"/");
                    if(!download&&!landing)invalid++;
                    byte[] body=download?payload:landing?("<!doctype html><meta name=viewport content='width=device-width'><style>body{background:#101827;color:white;font:26px sans-serif;padding:7%}a{display:inline-block;background:white;color:#172440;padding:20px;border-radius:14px}</style><h1>BRAVIA Link</h1><p>Receiver from your phone. Keep the existing app installed to preserve pairing.</p><p>Installation allows network access, volume control and background startup. Android asks separately for photos, playback audio and special permissions. Change these from the phone in Settings &rarr; Permissions.</p><a href='"+path+"/link.apk'>Download receiver</a><p>Open the downloaded APK and choose Install or Update.</p><a href='bravialink://start'>Start installed receiver</a>").getBytes(StandardCharsets.UTF_8):new byte[0];
                    String type=download?"application/vnd.android.package-archive\r\nContent-Disposition: attachment; filename=\"BRAVIA-Link.apk\"":"text/html; charset=utf-8";
                    OutputStream out=client.getOutputStream();
                    out.write(("HTTP/1.1 "+(landing||download?"200 OK":"404 Not Found")+"\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Type: "+type+"\r\nContent-Length: "+body.length+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    if(first[0].equals("GET")){
                        out.write(body);out.flush();
                        if(download)report(id,url,"Download sent. Open the APK on the TV and confirm. Return to the browser to start Link if needed.");
                    }
                }catch(SocketTimeoutException ignored){}catch(IOException e){if(listener.isClosed())break;}
            }
            report(id,"","Link expired. Create a new link to retry.");
        }catch(Exception e){report(id,"","Connect the phone to your home Wi-Fi and try again.");}
        finally{synchronized(this){if(id==generation){server=null;address="";}}}
    }
}
