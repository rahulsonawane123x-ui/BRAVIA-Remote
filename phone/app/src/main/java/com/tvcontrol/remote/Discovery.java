package com.tvcontrol.remote;

import android.content.Context;
import android.net.nsd.*;
import android.net.wifi.WifiManager;
import android.os.*;
import java.net.*;
import java.util.*;

/** Browse Android TV's native remote service on the local network while the app is open. */
final class Discovery {
    interface Callback {void found(String name,InetAddress ip);}
    private final NsdManager nsd;
    private final String type;
    private final int port;
    private final Callback listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final WifiManager.MulticastLock multicast;
    private final ArrayDeque<NsdServiceInfo> queue=new ArrayDeque<>();
    private NsdManager.DiscoveryListener current;
    private boolean resolving;
    Discovery(Context c,Callback callback,boolean link){
        type=link?"_bravialink._tcp.":"_androidtvremote2._tcp.";port=link?8765:6466;
        nsd=c.getSystemService(NsdManager.class);listener=callback;
        WifiManager wifi=c.getApplicationContext().getSystemService(WifiManager.class);
        multicast=wifi==null?null:wifi.createMulticastLock("BRAVIA discovery");
    }
    static boolean local(InetAddress ip){
        return ip!=null && !ip.isLoopbackAddress() && !ip.isMulticastAddress()
            && (ip.isSiteLocalAddress()||ip.isLinkLocalAddress()|| (ip instanceof Inet6Address && (ip.getAddress()[0]&254)==252));
    }
    static InetAddress address(String text)throws Exception{
        if(!text.matches("[0-9a-fA-F.:]+(%[a-zA-Z0-9_]+)?") || (!text.contains(":")&&!text.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")))throw new UnknownHostException();
        InetAddress ip=InetAddress.getByName(text);
        if(!local(ip))throw new UnknownHostException();return ip;
    }
    void start(){
        if(current!=null)return;
        current=new NsdManager.DiscoveryListener(){
            public void onDiscoveryStarted(String type){}
            public void onDiscoveryStopped(String type){}
            public void onStopDiscoveryFailed(String type,int error){}
            public void onStartDiscoveryFailed(String type,int error){main.post(()->{if(current==this)stop();});}
            public void onServiceLost(NsdServiceInfo service){}
            public void onServiceFound(NsdServiceInfo info){
                main.post(()->{if(current==this && queue.size()<20){queue.add(info);resolveNext();}});
            }
        };
        try{
            if(multicast!=null && !multicast.isHeld())multicast.acquire();
            nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,current);
        }catch(Exception unavailable){stop();}
    }
    private void resolveNext(){
        if(resolving || queue.isEmpty() || current==null)return;
        resolving=true;NsdManager.DiscoveryListener token=current;
        try{
            nsd.resolveService(queue.remove(),new NsdManager.ResolveListener(){
                public void onResolveFailed(NsdServiceInfo info,int error){complete(null);}
                public void onServiceResolved(NsdServiceInfo info){complete(info);}
                private void complete(NsdServiceInfo info){
                    main.post(()->{
                        if(current!=token)return;
                        if(info!=null && info.getPort()==port){
                            InetAddress ip=info.getHost();
                            if(Build.VERSION.SDK_INT>=34)for(InetAddress candidate:info.getHostAddresses())
                                if(candidate instanceof Inet4Address && local(candidate)){ip=candidate;break;}
                            if(local(ip))listener.found(info.getServiceName(),ip);
                        }
                        resolving=false;resolveNext();
                    });
                }
            });
        }catch(RuntimeException e){resolving=false;resolveNext();}
    }
    void stop(){
        NsdManager.DiscoveryListener old=current;current=null;queue.clear();resolving=false;
        if(old!=null)try{nsd.stopServiceDiscovery(old);}catch(Exception ignored){}
        if(multicast!=null && multicast.isHeld())multicast.release();
    }
}
