package com.tvcontrol.remote;

import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import java.io.IOException;
import java.net.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.*;
import org.json.JSONObject;

/** Only the test socket uses cellular. Never rebind the app or change saved pairing. */
final class MobileCheck extends ConnectivityManager.NetworkCallback {
    private final MainActivity activity;
    private final ConnectivityManager cm;
    private final SharedPreferences prefs;
    private final AtomicBoolean started=new AtomicBoolean(),done=new AtomicBoolean();
    private volatile Socket socket;

    MobileCheck(MainActivity a){
        activity=a;
        cm=a.getSystemService(ConnectivityManager.class);
        prefs=a.getSharedPreferences("native_google_tv",0);
    }
    void start(){
        if(!HomeRoute.code(prefs).startsWith("IP6:")||prefs.getString("receiver","").isEmpty()){
            finish("No direct IPv6 address saved. Connect BRAVIA Link at home first.");return;
        }
        if(prefs.getBoolean("disconnected",false)){finish("Resume your TV connection before testing.");return;}
        try{
            NetworkRequest request=new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
            cm.requestNetwork(request,this,14000);
        }catch(RuntimeException e){finish("This phone could not request a mobile data connection.");}
    }
    @Override public void onUnavailable(){finish("Mobile data unavailable. Enable mobile data and try again.");}
    @Override public void onAvailable(Network network){
        if(!started.compareAndSet(false,true)||done.get())return;
        new Thread(()->check(network),"BRAVIA mobile check").start();
    }
    private void check(Network network){
        String failure="The TV did not respond over mobile data. Check the TV network and IPv6 firewall.";
        try(Socket raw=new Socket()){
            socket=raw;
            if(done.get())return;
            NetworkCapabilities caps=cm.getNetworkCapabilities(network);
            if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                ||caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
                finish("Could not confirm a cellular connection.");return;
            }
            String route=HomeRoute.code(prefs);
            if(!route.startsWith("IP6:")){finish("The saved route changed. Try again.");return;}
            String host=route.substring(4);
            InetAddress ip=InetAddress.getByName(host);
            if(!(ip instanceof Inet6Address)||(ip.getAddress()[0]&224)!=32)throw new IOException();
            network.bindSocket(raw);
            raw.connect(new InetSocketAddress(ip,8765),8000);
            failure="The address answered, but the paired TV did not complete authentication.";
            try(SSLSocket s=HomeRoute.direct(prefs,new Identity(prefs.getString("alias",""),prefs.getString("pin",""),false),
                        host,8765,9000,raw)){
                failure="BRAVIA Link answered but could not open the paired Google TV channel.";
                try(SSLSocket google=HomeRoute.google(s,new Identity(prefs.getString("alias",""),prefs.getString("pin",""),false),host,9000)){
                    failure="Google TV did not send its remote configuration.";
                    if(!Wire.read(google.getInputStream()).has(1))throw new IOException();
                    android.util.Log.i("BraviaMobile","Cellular and Google TV verified");
                    finish("Verified over mobile data. The paired TV and Google TV remote both answered.");
                }
            }
        }catch(NoRouteToHostException e){finish("No mobile IPv6 route to this TV.");}
        catch(Exception e){
            android.util.Log.i("BraviaMobile",failure+" "+e.getClass().getSimpleName()+" "+e.getStackTrace()[0].getMethodName());
            finish(failure);
        }
    }
    void finish(String result){
        if(!done.compareAndSet(false,true))return;
        try{cm.unregisterNetworkCallback(this);}catch(RuntimeException ignored){}
        try{if(socket!=null)socket.close();}catch(IOException ignored){}
        activity.runOnUiThread(()->{
            if(activity.mobileCheck!=this)return;
            activity.mobileCheck=null;
            if(result!=null)activity.emit("mobileResult",JSONObject.quote(result));
        });
    }
}
