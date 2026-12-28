package com.tvcontrol.hub;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public final class StartLink extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if("bravialink://start".equals(getIntent().getDataString()))
            startForegroundService(new Intent(this,HubService.class));
        finish();
    }
}
