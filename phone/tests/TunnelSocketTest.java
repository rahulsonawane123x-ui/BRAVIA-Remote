package com.tvcontrol.remote;

import java.io.DataInputStream;
import java.net.*;
import java.util.Arrays;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Run with a temporary localhost key store and matching trust store. */
public final class TunnelSocketTest {
    public static void main(String[] args)throws Exception {
        byte[] data=new byte[70000];
        for(int i=0;i<data.length;i++)data[i]=(byte)i;
        InetAddress loop=InetAddress.getLoopbackAddress();
        SSLSocketFactory client=(SSLSocketFactory)SSLSocketFactory.getDefault();
        SSLServerSocketFactory server=(SSLServerSocketFactory)SSLServerSocketFactory.getDefault();
        try(ServerSocket link=server.createServerSocket(0,1,loop);
            ServerSocket google=server.createServerSocket(0,1,loop)){
            CompletableFuture<Void> task=CompletableFuture.runAsync(()->{
                try(SSLSocket remote=(SSLSocket)google.accept()){
                    remote.setSoTimeout(8000);
                    byte[] copy=new byte[data.length];
                    new DataInputStream(remote.getInputStream()).readFully(copy);
                    remote.getOutputStream().write(copy);
                }catch(Exception ex){throw new CompletionException(ex);}
            });
            try(SSLSocket outer=(SSLSocket)client.createSocket(loop,link.getLocalPort());
                SSLSocket receiver=(SSLSocket)link.accept();
                Socket raw=new Socket(loop,google.getLocalPort());
                Socket paired=TunnelSocket.bridge(outer)){
                CompletableFuture.runAsync(()->forward(receiver,raw));
                CompletableFuture.runAsync(()->forward(raw,receiver));
                try(SSLSocket inner=(SSLSocket)client.createSocket(paired,"localhost",google.getLocalPort(),true)){
                    inner.setSoTimeout(10000);
                    inner.startHandshake();
                    inner.getOutputStream().write(data);
                    byte[] reply=new byte[data.length];
                    new DataInputStream(inner.getInputStream()).readFully(reply);
                    if(!Arrays.equals(data,reply))throw new AssertionError("Changed payload");
                }
                task.get(12,TimeUnit.SECONDS);
            }
        }
        System.out.println("PASS two TLS sessions and bidirectional 70000-byte payload");
    }
    private static void forward(Socket from,Socket to){
        try{from.getInputStream().transferTo(to.getOutputStream());}
        catch(java.io.IOException ignored){}
    }
}
