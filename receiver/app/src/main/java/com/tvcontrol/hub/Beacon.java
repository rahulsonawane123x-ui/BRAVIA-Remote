package com.tvcontrol.hub;

import android.content.Context;
import android.net.nsd.*;
import android.provider.Settings;

/** A second discovery path if Google TV's remote service does not advertise its own name. */
final class Beacon implements NsdManager.RegistrationListener {
    private final NsdManager nsd;
    Beacon(Context context){
        nsd=context.getSystemService(NsdManager.class);
        NsdServiceInfo info=new NsdServiceInfo();
        String name=Settings.Global.getString(context.getContentResolver(),"device_name");
        info.setServiceName(name==null||name.trim().isEmpty()?"BRAVIA":name);
        info.setServiceType("_bravialink._tcp.");
        info.setPort(8765);
        try{nsd.registerService(info,NsdManager.PROTOCOL_DNS_SD,this);}catch(RuntimeException ignored){}
    }
    void stop(){try{nsd.unregisterService(this);}catch(RuntimeException ignored){}}
    public void onServiceRegistered(NsdServiceInfo info){}
    public void onServiceUnregistered(NsdServiceInfo info){}
    public void onRegistrationFailed(NsdServiceInfo info,int error){}
    public void onUnregistrationFailed(NsdServiceInfo info,int error){}
}

