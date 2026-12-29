package com.tvcontrol.remote;

import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLSocket;

/** The helper forwards the original authenticated TLS sessions. It never receives either private key. */
final class HomeRoute {
    static String code(SharedPreferences p){return p.getString("homeRoute","");}
    static boolean enabled(SharedPreferences p){return !code(p).isEmpty();}
    private static String[] parse(String value)throws IOException{
        String[] parts=value.split(":",-1);
        if(parts.length!=3||!parts[0].equals("BR1")||!parts[1].matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")||
            !parts[2].matches("[a-f0-9]{64}"))throw new IOException();
        InetAddress address=InetAddress.getByName(parts[1]);
        byte[] b=address.getAddress();
        if(!address.getHostAddress().equals(parts[1])||!(address.isSiteLocalAddress()||
            (b[0]==100 && (b[1]&192)==64)))throw new IOException();
        return parts;
    }
    static Socket tunnel(String code,int action)throws Exception{
        if(code.startsWith("BR2:"))return Relay.connect(code,action);
        String[] parts=parse(code);
        byte[] secret=new byte[32];
        for(int i=0;i<32;i++)secret[i]=(byte)Integer.parseInt(parts[2].substring(2*i,2*i+2),16);
        Socket s=new Socket();
        try{
            s.connect(new InetSocketAddress(parts[1],18765),3800);
            s.setSoTimeout(7500);s.setTcpNoDelay(true);
            byte[] challenge=new byte[32];
            new DataInputStream(s.getInputStream()).readFully(challenge);
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret,"HmacSHA256"));
            mac.update(challenge);mac.update((byte)action);
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            out.writeByte(action);out.write(mac.doFinal());out.flush();
            if(s.getInputStream().read()!=1)throw new IOException();
            return s;
        }catch(Exception e){s.close();throw e;}
    }
    static SSLSocket open(SharedPreferences p,Identity id,String host,int port,int timeout,boolean remote)throws Exception{
        return open(p,id,host,port,timeout,remote,null);
    }
    static SSLSocket open(SharedPreferences p,Identity id,String host,int port,int timeout,boolean remote,MobileCheck trial)throws Exception{
        if(trial!=null&&(!remote||!code(p).startsWith("IP6:")))throw new IOException("Cellular route changed");
        if(!remote)return id.open(Discovery.address(host),port,timeout);
        if(port!=6466&&port!=8765)throw new IOException();
        if(port==8765&&p.getString("receiver","").isEmpty())throw new IOException("Approve Link at home first");
        if(code(p).startsWith("IP6:")){
            return direct(p,id,host,port,timeout,trial);
        }
        Socket raw=tunnel(code(p),port==6466?1:2);
        try{return id.layer(raw,host,port,timeout);}
        catch(Exception e){raw.close();throw e;}
    }
    private static SSLSocket direct(SharedPreferences p,Identity id,String host,int port,int timeout,MobileCheck trial)throws Exception{
        String address=code(p).substring(4);
        if(!address.matches("[23][a-fA-F0-9:]+"))throw new IOException("Invalid TV address");
        InetAddress ip=InetAddress.getByName(address);
        if(!(ip instanceof Inet6Address)||(ip.getAddress()[0]&224)!=32)throw new IOException("Invalid TV address");
        if(port==6466){
            // Some TV builds close connections originating on the TV itself.
            // Use the already paired Google TV endpoint if reachable. Never change router settings.
            Socket nativeSocket=new Socket();
            try{
                if(trial!=null)trial.bind(nativeSocket);
                nativeSocket.connect(new InetSocketAddress(ip,6466),4500);
                nativeSocket.setTcpNoDelay(true);
                SSLSocket google=id.layer(nativeSocket,host,6466,timeout);
                android.util.Log.i("BraviaMobile","Google TV direct session authenticated");
                return google;
            }catch(IOException e){
                nativeSocket.close();
                android.util.Log.i("BraviaMobile","Google TV direct unavailable: "+e.getClass().getSimpleName());
            }catch(RuntimeException e){nativeSocket.close();throw e;}
        }
        Identity link=port==8765?id:new Identity(p.getString("alias",""),p.getString("receiver",""),false);
        Socket raw=new Socket();
        SSLSocket s;
        try{
            if(trial!=null)trial.bind(raw);
            raw.connect(new InetSocketAddress(ip,8765),11000);
            raw.setTcpNoDelay(true);s=link.layer(raw,host,8765,Math.max(20000,timeout));
        }
        catch(Exception e){raw.close();throw e;}
        if(port==8765)return s;
        return google(s,id,host,timeout);
    }
    static SSLSocket google(SSLSocket s,Identity id,String host,int timeout)throws Exception{
        try{
            DataOutputStream out=new DataOutputStream(s.getOutputStream());
            byte[] request="{\"op\":\"google\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);out.writeInt(request.length);out.write(request);
            out.flush();
            if(s.getInputStream().read()!=1)throw new IOException("Link did not confirm Google TV");
            Socket tunnel=TunnelSocket.bridge(s);
            try{return id.layer(tunnel,host,6466,timeout);}
            catch(Exception failure){tunnel.close();throw failure;}
        }catch(Exception e){s.close();throw e;}
    }
}
