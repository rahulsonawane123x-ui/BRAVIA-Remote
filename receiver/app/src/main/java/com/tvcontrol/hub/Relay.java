package com.tvcontrol.hub;

import java.io.*;
import java.net.*;
import javax.net.ssl.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class Relay {
    static SSLSocket connect(String code,int role)throws Exception{
        if(!code.matches("BR2:[a-zA-Z0-9.-]{1,253}:[a-f0-9]{64}"))throw new IOException();
        String[] data=code.split(":");
        SSLSocket s=(SSLSocket)SSLSocketFactory.getDefault().createSocket();
        try{
            s.connect(new InetSocketAddress(data[1],443),5000);
            s.setSoTimeout(7000);
            SSLParameters params=s.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            s.setSSLParameters(params);
            s.startHandshake();
            if(!HttpsURLConnection.getDefaultHostnameVerifier().verify(data[1],s.getSession()))throw new SSLException("Relay name mismatch");
            byte[] key=new byte[32],nonce=new byte[32];
            for(int i=0;i<32;i++)key[i]=(byte)Integer.parseInt(data[2].substring(2*i,2*i+2),16);
            new DataInputStream(s.getInputStream()).readFully(nonce);
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key,"HmacSHA256"));
            mac.update(nonce);mac.update((byte)role);
            DataOutputStream out=new DataOutputStream(s.getOutputStream());
            out.writeByte(role);out.write(mac.doFinal());out.flush();
            if(s.getInputStream().read()!=1)throw new IOException();
            return s;
        }catch(Exception e){s.close();throw e;}
    }

    private final java.util.Set<Socket> open=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile int generation;
    synchronized void start(String code){
        int id=++generation;
        for(Socket s:open)try{s.close();}catch(IOException ignored){}
        if(code.isEmpty())return;
        for(int i=0;i<5;i++)new Thread(()->listen(code,id),"Link relay").start();
    }
    private void listen(String code,int id){
        long delay=2000;
        while(generation==id){
            Socket current=null;
            try(Socket s=connect(code,4)){
                current=s;open.add(s);
                if(id!=generation)return;
                delay=2000;s.setSoTimeout(75000);
                int action=s.getInputStream().read();
                if(action!=1&&action!=2)continue;
                try(Socket target=new Socket("127.0.0.1",action==1?6466:8765)){
                    s.setSoTimeout(250000);
                    new Thread(()->copy(target,s),"Link return").start();
                    copy(s,target);
                }
            }catch(Exception e){
                android.os.SystemClock.sleep(delay);delay=Math.min(60000,delay*2);
            }finally{if(current!=null)open.remove(current);}
        }
    }
    static void copy(Socket source,Socket dest){
        try(Socket a=source;Socket b=dest){
            byte[] chunk=new byte[16384];
            int n;
            while((n=a.getInputStream().read(chunk))!=-1)b.getOutputStream().write(chunk,0,n);
        }catch(IOException ignored){}
    }
}
