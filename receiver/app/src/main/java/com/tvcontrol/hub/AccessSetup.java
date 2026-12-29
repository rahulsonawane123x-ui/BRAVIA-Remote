package com.tvcontrol.hub;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import java.util.ArrayList;
import org.json.JSONObject;
import org.json.JSONException;

/** Internal, user-initiated requests only. Android owns each permission decision. */
public final class AccessSetup extends Activity {
    private android.app.AlertDialog dialog;
    private static final String SOUND=android.Manifest.permission.RECORD_AUDIO;
    private static final String ALERTS=android.Manifest.permission.POST_NOTIFICATIONS;
    static Intent details(Context c){
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+c.getPackageName()));
    }
    static Intent request(Context c,String action){
        return new Intent(c,AccessSetup.class).putExtra("choice",action);
    }
    // The switch can be enabled before Android finishes rebinding an updated service.
    // Only report our own switch. Actual gestures still require a live connection.
    private static boolean cursorEnabled(Context c){
        if(CursorGuardService.running!=null)return true;
        ComponentName own=new ComponentName(c,CursorGuardService.class);
        try{
            String enabled=Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if(enabled!=null)for(String item:enabled.split(":")){
                if(own.equals(ComponentName.unflattenFromString(item)))return true;
            }
        }catch(SecurityException ignored){}
        return false;
    }
    static void status(Context c,JSONObject out)throws JSONException{
        out.put("guidedAccess",true)
           .put("guardEnabled",cursorEnabled(c))
           .put("recordAudio",c.checkSelfPermission(SOUND)==0)
           .put("tvAlerts",c.getSystemService(NotificationManager.class).areNotificationsEnabled())
           .put("tvAlertRuntime",Build.VERSION.SDK_INT>=33)
           .put("installUpdates",c.getPackageManager().canRequestPackageInstalls());
        if(Build.VERSION.SDK_INT>=34){
            String permission=android.Manifest.permission.TURN_SCREEN_ON;
            String op=AppOpsManager.permissionToOp(permission);
            boolean allowed=c.checkSelfPermission(permission)==0;
            if(op!=null){
                int mode=c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(op,android.os.Process.myUid(),c.getPackageName());
                if(mode!=AppOpsManager.MODE_DEFAULT)allowed=mode==AppOpsManager.MODE_ALLOWED;
            }
            out.put("screenWake",allowed);
        }
    }
    private void add(ArrayList<String> list,String choice,String id,String permission){
        boolean initial="initial".equals(choice)&&!getPreferences(0).getBoolean(permission,false);
        if((initial||"setup".equals(choice)||id.equals(choice))&&checkSelfPermission(permission)!=0)
            list.add(permission);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        display(state);
    }
    @Override protected void onNewIntent(Intent next){
        super.onNewIntent(next);
        if(dialog==null)return; // Never interrupt Android's runtime permission dialog.
        dialog.dismiss();dialog=null;reviewing=false;
        setIntent(next);
        display(null);
    }
    @Override protected void onDestroy(){
        if(dialog!=null)dialog.dismiss();
        super.onDestroy();
    }
    private void display(Bundle state){
        String choice=getIntent().getStringExtra("choice");
        if("developer".equals(choice)){developer();return;}
        if(state!=null){
            if(state.getBoolean("review"))review();
            return;
        }
        ArrayList<String> list=new ArrayList<>();
        add(list,choice,"photos",Photos.permission());
        add(list,choice,"audio",SOUND);
        if(Build.VERSION.SDK_INT>=33)add(list,choice,"tvAlerts",ALERTS);
        if(list.isEmpty()){review();return;}
        if(!"initial".equals(choice)&&!"setup".equals(choice)&&getPreferences(0).getBoolean(list.get(0),false)
                &&!shouldShowRequestPermissionRationale(list.get(0))){
            try{startActivity(details(this));}catch(RuntimeException ignored){}
            finish();return;
        }
        for(String permission:list)getPreferences(0).edit().putBoolean(permission,true).apply();
        requestPermissions(list.toArray(new String[0]),42);
    }
    @Override public void onRequestPermissionsResult(int id,String[] names,int[] grants){
        super.onRequestPermissionsResult(id,names,grants);
        review();
    }
    private boolean reviewing;
    @Override public void onSaveInstanceState(Bundle state){
        state.putBoolean("review",reviewing);
        super.onSaveInstanceState(state);
    }
    private void open(String action){
        try{startActivity(new Intent(action));}
        catch(RuntimeException unavailable){
            try{startActivity(new Intent(Settings.ACTION_SETTINGS));}
            catch(RuntimeException ignored){}
        }
        finish();
    }
    private void review(){
        if(!"setup".equals(getIntent().getStringExtra("choice"))||cursorEnabled(this)){
            finish();return;
        }
        reviewing=true;
        dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("Pointer and app locks")
            .setMessage("In Accessibility, choose BRAVIA Link Cursor & Lock. This lets Link read screen content and perform gestures for the pointer and parental locks. You can change this later in TV Settings.")
            .setPositiveButton("Open Accessibility",(d,w)->open(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            .setNegativeButton("Later",(d,w)->finish())
            .setNeutralButton("Developer options",(d,w)->developer())
            .setOnCancelListener(d->finish()).show();
    }
    private void developer(){
        getIntent().putExtra("choice","developer");
        dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("TV developer options")
            .setMessage("Optional for setup with a trusted computer. If hidden, open About and select Android TV OS build seven times. Only approve debugging for a computer you trust. Developer mode does not grant app permissions.")
            .setPositiveButton("Open options",(d,w)->open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            .setNeutralButton("About TV",(d,w)->open(Settings.ACTION_DEVICE_INFO_SETTINGS))
            .setNegativeButton("Cancel",(d,w)->finish())
            .setOnCancelListener(d->finish()).show();
    }
}
