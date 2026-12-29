package com.tvcontrol.remote;

import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.net.Socket;
import org.json.JSONObject;

/** A short, foreground-only trial. Only remote sockets are bound to the cellular network. */
final class MobileCheck extends ConnectivityManager.NetworkCallback {
    private final MainActivity activity;
    private final TvRemote tv;
    private final ConnectivityManager cm;
    private final SharedPreferences prefs;
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile Network cellular;
    private boolean ready,closed;
    private final Runnable timeout=()->finish(ready?"Mobile test ended. Automatic connection resumed.":
        "The TV didn’t answer over mobile data. Check the TV network and try again.",true);

    MobileCheck(MainActivity a,TvRemote remote){
        activity=a;tv=remote;
        cm=a.getSystemService(ConnectivityManager.class);
        prefs=a.getSharedPreferences("native_google_tv",0);
    }
    void start(){
        if(!HomeRoute.code(prefs).startsWith("IP6:")||prefs.getString("receiver","").isEmpty()){
            finish("Connect BRAVIA Link at home before testing.",false);return;
        }
        if(prefs.getBoolean("disconnected",false)){finish("Resume your TV connection before testing.",false);return;}
        try{
            NetworkRequest request=new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
            cm.requestNetwork(request,this,main,14000);
        }catch(RuntimeException e){finish("This phone could not request mobile data.",false);}
    }
    private boolean cellularOnly(Network network){
        NetworkCapabilities caps=cm.getNetworkCapabilities(network);
        return caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            &&!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            &&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
    @Override public void onUnavailable(){finish("Mobile data unavailable. Enable mobile data and try again.",true);}
    @Override public void onAvailable(Network network){
        if(closed||cellular!=null)return;
        if(!cellularOnly(network)){finish("Could not confirm a cellular connection.",false);return;}
        cellular=network;
        main.postDelayed(timeout,50000);
        tv.scan();
    }
    @Override public void onLost(Network network){
        if(network.equals(cellular))finish("Mobile connection lost. Automatic connection resumed.",true);
    }
    boolean active(){return cellular!=null;}
    void bind(Socket socket)throws IOException{
        Network n=cellular;
        if(n==null||!cellularOnly(n))throw new IOException("Cellular test network unavailable");
        n.bindSocket(socket);
    }
    void connected(boolean linkOnly){
        if(closed||ready)return;
        ready=true;main.removeCallbacks(timeout);main.postDelayed(timeout,120000);
        android.util.Log.i("BraviaMobile",(linkOnly?"BRAVIA Link":"Google TV")+" control ready on cellular");
        activity.emit("mobileReady","true");
    }
    void failed(String message){
        android.util.Log.i("BraviaMobile",message);
        finish(message,true);
    }
    void finish(String message,boolean resume){
        if(closed)return;
        closed=true;main.removeCallbacks(timeout);
        boolean switched=active();cellular=null;
        try{cm.unregisterNetworkCallback(this);}catch(RuntimeException ignored){}
        if(activity.mobileCheck!=this)return;
        activity.mobileCheck=null;
        if(switched&&resume)tv.scan();
        if(message!=null)activity.emit("mobileResult",JSONObject.quote(message));
    }
}
