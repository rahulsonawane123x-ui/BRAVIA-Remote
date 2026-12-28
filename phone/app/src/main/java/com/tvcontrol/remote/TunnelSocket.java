package com.tvcontrol.remote;

import java.io.*;
import java.net.*;
import javax.net.ssl.SSLSocket;

/** Keep the inner TLS provider on its own descriptor. Only encrypted bytes cross loopback. */
final class TunnelSocket {
    static Socket bridge(SSLSocket outer)throws IOException{
        InetAddress local=InetAddress.getLoopbackAddress();
        Socket inner=new Socket();
        try(ServerSocket listener=new ServerSocket(0,1,local)){
            listener.setSoTimeout(2000);
            inner.connect(listener.getLocalSocketAddress(),2000);
            Socket peer=listener.accept();
            if(!peer.getRemoteSocketAddress().equals(inner.getLocalSocketAddress())){
                peer.close();throw new IOException("Mismatched loopback peer");
            }
            inner.setTcpNoDelay(true);
            peer.setTcpNoDelay(true);
            outer.setSoTimeout(45000);
            new Thread(()->pump(peer,outer),"TV tunnel transmit").start();
            new Thread(()->pump(outer,peer),"TV tunnel receive").start();
            return inner;
        }catch(IOException|RuntimeException e){inner.close();outer.close();throw e;}
    }

    private static void pump(Socket source,Socket destination){
        try(Socket a=source;Socket b=destination){
            InputStream in=a.getInputStream();
            OutputStream out=b.getOutputStream();
            byte[] chunk=new byte[16384];
            for(int n;(n=in.read(chunk))>=0;)out.write(chunk,0,n);
        }catch(IOException closed){ /* Closing either side ends the tunnel. */ }
    }
}
