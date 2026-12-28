package com.tvcontrol.hub;

import android.app.Activity;
import android.os.Bundle;
public final class Photos extends Activity {
    static String permission(){return android.os.Build.VERSION.SDK_INT>=33?"android.permission.READ_MEDIA_IMAGES":"android.permission.READ_EXTERNAL_STORAGE";}
    public void onCreate(Bundle b){
        super.onCreate(b);
        if(checkSelfPermission(permission())==android.content.pm.PackageManager.PERMISSION_GRANTED){finish();return;}
        if(b==null)requestPermissions(new String[]{permission()},1);
    }
    public void onRequestPermissionsResult(int id,String[] names,int[] result){super.onRequestPermissionsResult(id,names,result);finish();}
}
