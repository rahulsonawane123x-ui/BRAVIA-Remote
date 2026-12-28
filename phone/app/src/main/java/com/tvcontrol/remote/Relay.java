package com.tvcontrol.remote;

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
}
