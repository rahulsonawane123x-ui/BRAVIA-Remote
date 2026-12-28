package com.tvcontrol.hub;

import android.content.*;

public final class ReceiverBoot extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        if("com.tvcontrol.hub.START".equals(i.getAction()) || Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())){
            try{c.startForegroundService(new Intent(c,HubService.class));}
            catch(RuntimeException e){android.util.Log.w("BraviaLink","Background start unavailable",e);}
        }
    }
}

