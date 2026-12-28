package com.tvcontrol.hub;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

public class ConsentActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!Preview.matches(getIntent())) { finish(); return; }
        Preview.consentVisible=true;
        if(state==null) try {
            startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),1);
        } catch(RuntimeException e){ Preview.cancel(this); finish(); }
    }
    @Override protected void onDestroy(){
        if(!isChangingConfigurations()) Preview.consentVisible=false;
        super.onDestroy();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(Preview.matches(getIntent())){
            if(result==RESULT_OK && data!=null){
                try { startForegroundService(new Intent(this,Preview.class)
                    .putExtra("id",getIntent().getStringExtra("id")).putExtra("grant",data)); }
                catch(RuntimeException e){ Preview.cancel(this); }
            } else Preview.cancel(this);
        }
        finish();
    }
}
