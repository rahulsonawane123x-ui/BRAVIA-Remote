package com.tvcontrol.hub;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

import java.io.*;
import javax.net.ssl.*;
import android.os.SystemClock;
import android.os.Environment;
import android.net.Uri;

public class HubService extends Service {

    private static final String CH_ID = "tv_control_hub";

    private NetworkStandby standby;
    private final android.content.BroadcastReceiver screenEvents=new android.content.BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent event){
            standby.screenChanged(Intent.ACTION_SCREEN_ON.equals(event.getAction()));
            if(Intent.ACTION_SCREEN_ON.equals(event.getAction())) Phone.event(c,"wake");
        }
    };

    private Beacon beacon;
    private final Relay relay=new Relay();
    private volatile boolean running = false;
    private volatile ServerSocket listener;
    private final java.util.concurrent.Semaphore slots=new java.util.concurrent.Semaphore(8);
    private final Handler main = new Handler(Looper.getMainLooper());

    private WindowManager wm;
    private View cursorView;
    private WindowManager.LayoutParams cursorParams;
    private CursorMotion cursor;
    private int screenW = 1920;
    private int screenH = 1080;
    private long lastSleepWarnMs = 0L;
    private long lastLimitWarnMs = 0L;

    private final Runnable timerTick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            checkSleepAndLimit();
            main.postDelayed(this, 10_000L);
        }
    };

    private final Runnable hideCursorTask = this::checkCursorIdle;

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundCompat();
        migrateStaticPhotos();
        standby=new NetworkStandby(this,main);
        android.content.IntentFilter screens=new android.content.IntentFilter(Intent.ACTION_SCREEN_ON);
        screens.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenEvents,screens);
        SonyControl.refresh(this);
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        cursor = new CursorMotion(screenW,screenH);

        running = true;
        if(!Approval.saved(this).isEmpty())relay.start(HubPrefs.prefs(this).getString("relay",""));
        try{beacon=new Beacon(this);}catch(RuntimeException ignored){}
        new Thread(this::listen, "BRAVIA Link").start();
        main.postDelayed(timerTick, 5000L);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    private void startForegroundCompat() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH_ID, "BRAVIA Link", NotificationManager.IMPORTANCE_MIN);
            nm.createNotificationChannel(ch);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH_ID)
                : new Notification.Builder(this);
        b.setContentTitle("BRAVIA Link")
                .setContentText("Ready for your remote")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .setOngoing(true);
        startForeground(77, b.build());
    }

    private void checkSleepAndLimit() {
        long now = System.currentTimeMillis();
        long deadline = HubPrefs.sleepDeadlineMs(this);
        if (deadline > 0) {
            long rem = deadline - now;
            if (rem <= 0) {
                Phone.event(this,"timer");
                HubPrefs.setSleepDeadlineMs(this, 0L);
                sleepTvNow(this);
                return;
            } else if (rem <= 60_000L && now - lastSleepWarnMs > 25_000L) {
                lastSleepWarnMs = now;
                Toast.makeText(this, "TV turning off in " + Math.max(1, rem / 1000L) + "s", Toast.LENGTH_LONG).show();
            }
        }
        int limitMins = HubPrefs.dailyLimitMinutes(this);
        if (limitMins > 0 && StatsUtil.hasUsageAccess(this)) {
            long usedMs = StatsUtil.today(this).totalMs;
            long limitMs = limitMins * 60_000L;
            if (usedMs >= limitMs) {
                Phone.limit(this);
                if (now - lastLimitWarnMs > 60_000L) {
                    lastLimitWarnMs = now;
                    Toast.makeText(this, "Daily TV limit reached — turning TV off", Toast.LENGTH_LONG).show();
                }
                sleepTvNow(this);
            } else if ((limitMs - usedMs) <= 120_000L && now - lastLimitWarnMs > 45_000L) {
                lastLimitWarnMs = now;
                Toast.makeText(this, "Daily TV limit: 2 minutes left", Toast.LENGTH_LONG).show();
            }
        }
    }

    static void sleepTvNow(Context ctx) {
        CursorGuardService s = CursorGuardService.running;
        if (s != null && s.sleepTv()) return;
        Intent i = new Intent(HubPrefs.ACTION_SLEEP_TV).setPackage("com.gathin.tvhome");
        ctx.sendBroadcast(i, HubPrefs.PERM_BRIDGE);
    }

    private void migrateStaticPhotos(){
        android.content.SharedPreferences prefs=HubPrefs.prefs(this);
        if(prefs.getBoolean("staticPhotos321",false))return;
        boolean wasRotating=prefs.getInt("wp_rotation_mins",30)>0;
        if(prefs.getBoolean("adult_guard",false)){
            // Clear the old opt-in once. New family settings no longer send this option.
            sendBroadcast(new Intent(HubPrefs.ACTION_ADULT_MODE).setPackage("com.cinejoy.tv")
                .putExtra("adult_guard",false),HubPrefs.PERM_BRIDGE);
        }
        prefs.edit().remove("adult_guard").putInt("wp_rotation_mins",0).putBoolean("wp_shuffle",false)
            .putBoolean("staticPhotos321",true).apply();
        if(wasRotating&&!WallpaperManagerUtil.savedWallpapers(this).isEmpty())
            WallpaperManagerUtil.pushToLauncher(this,null,false);
    }

    private View messageView;
    private final Runnable dismissMessage=()->{
        if(messageView!=null){
            try{wm.removeView(messageView);}catch(RuntimeException ignored){}
            messageView=null;
        }
    };
    private boolean showMessage(String text){
        dismissMessage.run();main.removeCallbacks(dismissMessage);
        android.widget.TextView label=new android.widget.TextView(this);
        label.setText(text);label.setTextColor(android.graphics.Color.WHITE);
        label.setTextSize(24);label.setGravity(Gravity.CENTER);
        label.setMaxLines(8);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        int pad=(int)(24*getResources().getDisplayMetrics().density);
        label.setPadding(pad,pad,pad,pad);
        GradientDrawable background=new GradientDrawable();
        background.setColor(0xF21B1B20);
        background.setCornerRadius(16*getResources().getDisplayMetrics().density);
        label.setBackground(background);
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(
            Math.min(screenW-pad*2,(int)(720*getResources().getDisplayMetrics().density)),
            WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
        params.y=pad;
        try{wm.addView(label,params);messageView=label;main.postDelayed(dismissMessage,15000);return true;}
        catch(RuntimeException failure){return false;}
    }

    // --- Cursor overlay ---
    private boolean framePending;
    private long burstStart,lastMotion,updates,draws;
    private final android.view.Choreographer.FrameCallback cursorFrame=this::renderCursor;
    private void scheduleCursor(){
        if(framePending)return;
        framePending=true;
        android.view.Choreographer.getInstance().postFrameCallback(cursorFrame);
    }
    private void showOrMoveCursor(float dx,float dy,boolean center){
        main.post(()->{
            if(!running)return;
            long now=SystemClock.uptimeMillis();
            if(center||now-lastMotion>600||updates==0){
                burstStart=now;updates=draws=0;
            }
            lastMotion=now;updates++;
            if(center)cursor.center();else cursor.move(dx,dy);
            scheduleCursor();
        });
    }
    private void renderCursor(long frameNanos){
        framePending=false;
        if(!running||Preview.blockControl()){removeCursor();return;}
        boolean more=cursor.frame();
        int x=Math.round(cursor.x),y=Math.round(cursor.y);
        if(cursorView==null){
            if(!Settings.canDrawOverlays(this))return;
            View dot=new View(this);
            GradientDrawable d=new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(0xE6FFFFFF);
            d.setStroke(6,0xFF38BDF8);
            dot.setBackground(d);
            cursorParams=new WindowManager.LayoutParams(CursorMotion.SIZE,CursorMotion.SIZE,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
            cursorParams.alpha=.72f;
            cursorParams.gravity=Gravity.TOP|Gravity.START;
            cursorParams.x=x;cursorParams.y=y;
            try{
                wm.addView(dot,cursorParams);cursorView=dot;draws++;
                main.postDelayed(hideCursorTask,8000);
            }catch(RuntimeException unavailable){return;}
        }else if(cursorParams.x!=x||cursorParams.y!=y){
            cursorParams.x=x;cursorParams.y=y;
            try{wm.updateViewLayout(cursorView,cursorParams);draws++;}
            catch(RuntimeException unavailable){removeCursor();return;}
        }
        if(more)scheduleCursor();
    }
    private void checkCursorIdle(){
        long remaining=8000-(SystemClock.uptimeMillis()-lastMotion);
        if(remaining>0)main.postDelayed(hideCursorTask,remaining);else removeCursor();
    }
    private void hideCursor(){main.post(this::removeCursor);}
    private void removeCursor(){
        main.removeCallbacks(hideCursorTask);
        if(framePending)android.view.Choreographer.getInstance().removeFrameCallback(cursorFrame);
        framePending=false;
        cursor.finish();
        if(cursorView!=null){
            try{wm.removeView(cursorView);}catch(RuntimeException ignored){}
            cursorView=null;
        }
    }
    private void clickCursor(boolean hold){
        main.post(()->{
            CursorGuardService service=CursorGuardService.running;
            if(!running||service==null||Preview.blockControl())return;
            // Commit all motion ordered before this click, even between two display refreshes.
            cursor.finish();
            float x=cursor.x+CursorMotion.SIZE*.5f,y=cursor.y+CursorMotion.SIZE*.5f;
            if(hold)service.longPressAt(x,y);else service.tapAt(x,y);
        });
    }
    @Override protected void dump(FileDescriptor fd,PrintWriter writer,String[] args){
        // Debug counts only. Never include positions, titles or pairing information.
        writer.println("Last pointer burst: updates="+updates+" layouts="+draws+
            " inputMs="+(lastMotion-burstStart)+" visible="+(cursorView!=null));
    }

    private void performCursorCommand(String cmd, String arg, float dx, float dy) {
        if (Preview.blockControl()) return;
        switch (cmd) {
            case "dpad": main.post(() -> { if(CursorGuardService.running!=null) CursorGuardService.running.navigate(arg); }); break;
            case "move":
                showOrMoveCursor(dx * screenW / 1920f, dy * screenH / 1080f,false);
                break;
            case "center":
                showOrMoveCursor(0f,0f,true);
                break;
            case "tap": {
                clickCursor(false);
                break;
            }
            case "hold_options": {
                clickCursor(true);
                break;
            }
            case "back": {
                CursorGuardService s = CursorGuardService.running;
                if (s != null) s.goBack();
                break;
            }
            case "home": {
                CursorGuardService s = CursorGuardService.running;
                if (s != null) s.goHome();
                break;
            }
            case "input":
                main.post(this::openInputs);
                break;
            case "mic":
                main.post(this::openAssistant);
                break;
            case "step":
                if ("up".equals(arg)||"down".equals(arg)){
                    android.media.AudioManager audio=getSystemService(android.media.AudioManager.class);
                    audio.adjustStreamVolume(3,"up".equals(arg)?1:-1,android.media.AudioManager.FLAG_SHOW_UI);
                }
                break;
            case "volume":
                setMusicVolume(parseInt(arg, -1));
                break;
            case "mute":
                setMusicMute("1".equals(arg) || "true".equalsIgnoreCase(arg));
                break;
            case "media":
                dispatchMedia(arg);
                break;
            case "launch":
                launchApp(arg);
                break;
            case "app_options":
                openAppInfo(arg);
                break;
            case "channel":
                SonyControl.number(this,arg,ok->{if(!ok)main.post(()->Toast.makeText(this,"Check Sony channel keys in BRAVIA Remote",Toast.LENGTH_SHORT).show());});
                break;
            case "digit":
                handleDigit(arg);
                break;
            case "hide":
                hideCursor();
                break;
            default:
                break;
        }
    }

    private void openInputs() {
        try {
            Intent i = new Intent("com.android.tv.action.VIEW_INPUTS")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(getPackageManager()) != null) {
                startActivity(i);
                return;
            }
            Intent fallback = new Intent(Settings.ACTION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(fallback);
        } catch (Throwable error) { android.util.Log.w("TVHub","Operation failed",error); }
    }

    private void openAssistant() {
        try {
            Intent assist = new Intent(Intent.ACTION_ASSIST)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (assist.resolveActivity(getPackageManager()) != null) {
                startActivity(assist);
                return;
            }
            Intent voice = new Intent("android.speech.action.WEB_SEARCH")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(voice);
        } catch (Throwable error) { android.util.Log.w("TVHub","Operation failed",error); }
    }

    private void setMusicVolume(int pct) {
        if (pct < 0 || pct > 100) return;
        try {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return;
            int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
            int target = Math.max(0, Math.min(max, Math.round(pct * max / 100f)));
            am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, target,
                    android.media.AudioManager.FLAG_SHOW_UI);
        } catch (Throwable error) { android.util.Log.w("TVHub","Operation failed",error); }
    }

    private void setMusicMute(boolean mute) {
        try {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return;
            int dir = mute
                    ? android.media.AudioManager.ADJUST_MUTE
                    : android.media.AudioManager.ADJUST_UNMUTE;
            am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, dir,
                    android.media.AudioManager.FLAG_SHOW_UI);
        } catch (Throwable error) { android.util.Log.w("TVHub","Operation failed",error); }
    }

    private void dispatchMedia(String action) {
        if (Playback.control(this,action)) return;
        int keyCode = 0;
        if ("play".equals(action)) keyCode = android.view.KeyEvent.KEYCODE_MEDIA_PLAY;
        else if ("pause".equals(action)) keyCode = android.view.KeyEvent.KEYCODE_MEDIA_PAUSE;
        else if ("stop".equals(action)) keyCode = android.view.KeyEvent.KEYCODE_MEDIA_STOP;
        else if ("rewind".equals(action)) keyCode = android.view.KeyEvent.KEYCODE_MEDIA_REWIND;
        else if ("forward".equals(action)) keyCode = android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
        if (keyCode == 0) return;
        try {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return;
            long now = android.os.SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_DOWN, keyCode, 0));
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_UP, keyCode, 0));
        } catch (Throwable error) { android.util.Log.w("TVHub","Operation failed",error); }
    }

    private void launchApp(String pkg) {
        if (!isValidPackage(pkg)) return;
        try {
            Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } else {
                main.post(() -> Toast.makeText(this, "App not installed: " + pkg, Toast.LENGTH_SHORT).show());
            }
        } catch (Throwable error) { android.util.Log.w("TVHub","Operation failed",error); }
    }

    private void openAppInfo(String pkg) {
        if (!isValidPackage(pkg)) return;
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + pkg))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable error) { android.util.Log.w("TVHub","Operation failed",error); }
    }

    private void handleDigit(String arg) {
        if (arg == null || arg.length() != 1 || arg.charAt(0) < '0' || arg.charAt(0) > '9') return;
        main.post(() -> {
            CursorGuardService s = CursorGuardService.running;
            if(Preview.blockControl())return;
            boolean ok = s != null && s.typeDigitIntoFocused(arg);
            if (!ok) {
                Toast.makeText(this, "Select a text field or switch the phone to Channel keys", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static boolean isValidPackage(String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.length() > 128) return false;
        for (int i = 0; i < pkg.length(); i++) {
            char c = pkg.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_')) {
                return false;
            }
        }
        return true;
    }

    private static int parseInt(String s, int fallback) {
        try { return Integer.parseInt(s); } catch (Throwable ignored) { return fallback; }
    }

    // Direct remote access is restricted to the existing paired public key.
    private static boolean publicAddress(InetAddress address){
        return address instanceof java.net.Inet6Address && (address.getAddress()[0]&224)==32;
    }
    private String directAddress(){
        android.net.ConnectivityManager cm=getSystemService(android.net.ConnectivityManager.class);
        android.net.LinkProperties props=cm.getLinkProperties(cm.getActiveNetwork());
        if(props==null)return "";
        String candidate="";
        for(android.net.LinkAddress link:props.getLinkAddresses()){
            if(!publicAddress(link.getAddress()))continue;
            String ip=link.getAddress().getHostAddress().split("%",2)[0];
            int flags=link.getFlags();
            if((flags&0x61)==0)return ip;
            if((flags&0x41)==0)candidate=ip;
        }
        // Some TV builds report expired leases even for addresses still assigned
        // by the kernel. Only return a fallback actually bound to the active LAN.
        try{
            String name=props.getInterfaceName();
            NetworkInterface nic=name==null?null:NetworkInterface.getByName(name);
            if(nic==null||!nic.isUp())return "";
            java.util.Enumeration<InetAddress> ips=nic.getInetAddresses();
            String fallback="";
            while(ips.hasMoreElements()){
                InetAddress ip=ips.nextElement();
                if(!publicAddress(ip))continue;
                String value=ip.getHostAddress().split("%",2)[0];
                if(candidate.equals(value))return value;
                fallback=value;
            }
            return fallback;
        }catch(java.net.SocketException|SecurityException ignored){return "";}
    }
    private void listen(){
        while(running){
            try(SSLServerSocket server=new ReceiverKeys().listen()){
                listener=server;
                while(running){
                    SSLSocket socket=(SSLSocket)server.accept();
                    InetAddress ip=socket.getInetAddress();
                    if(!((publicAddress(ip)&&!Approval.saved(this).isEmpty())||ip.isSiteLocalAddress()||ip.isLinkLocalAddress()||ip.isLoopbackAddress()||(ip instanceof java.net.Inet6Address && (ip.getAddress()[0]&254)==252))||!slots.tryAcquire()){
                        socket.close();continue;
                    }
                    new Thread(()->{try{serve(socket);}finally{slots.release();}},"BRAVIA session").start();
                }
            }catch(Exception e){
                if(running){android.util.Log.w("BraviaLink","Starting receiver again",e);SystemClock.sleep(4000);}
            }
        }
    }

    private void serve(SSLSocket socket){
        try(SSLSocket s=socket){
            boolean outside=publicAddress(s.getInetAddress());
            s.setSoTimeout(outside?23000:6000);s.setTcpNoDelay(true);s.startHandshake();
            if(outside)android.util.Log.i("BraviaLink","Remote TLS connected");
            String key=ReceiverKeys.peer(s);
            if(publicAddress(s.getInetAddress())&&!Approval.valid(this,key))return;
            DataInputStream in=new DataInputStream(s.getInputStream());
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            while(running){
                int n=in.readInt();
                if(n<=0||n>65536)return;
                byte[] data=new byte[n];in.readFully(data);
                JSONObject q=new JSONObject(new String(data,StandardCharsets.UTF_8));
                String op=q.getString("op");
                JSONObject reply=new JSONObject();
                if(!Approval.valid(this,key)){
                    if(publicAddress(s.getInetAddress()))return;
                    if(!"link".equals(op)&&!"state".equals(op))return;
                    if("link".equals(op))Approval.request(this,key,"BRAVIA Remote");
                    reply.put("approval",true).put("waiting",Approval.waiting()).put("check",key.substring(0,6));
                }else if("file".equals(op)){
                    s.setSoTimeout(45000);Inbox.receive(this,key,q,in,out);return;
                }else if("original".equals(op)){
                    for(File image:WallpaperManagerUtil.savedWallpapers(this)){
                        if(!image.getName().equals(q.optString("arg"))||image.length()>12000000)continue;
                        try(InputStream src=new FileInputStream(image)){
                            out.writeInt((int)image.length());byte[] block=new byte[32768];int count;
                            while((count=src.read(block))!=-1)out.write(block,0,count);
                            out.flush();return;
                        }
                    }
                    out.writeInt(0);out.flush();return;
                }else if("google".equals(op)){
                    try(Socket google=new Socket("127.0.0.1",6466)){
                        s.setSoTimeout(180000);google.setSoTimeout(180000);
                        out.writeByte(1);out.flush();
                        if(outside)android.util.Log.i("BraviaLink","Google TV channel ready");
                        new Thread(()->Relay.copy(google,s),"Remote return").start();
                        Relay.copy(s,google);return;
                    }
                }else if("audio".equals(op)){
                    PlaybackAudio sound=Preview.audio(key);
                    byte[] dataAudio=sound==null?null:sound.read();
                    out.writeInt(dataAudio==null?0:dataAudio.length);
                    if(dataAudio!=null)out.write(dataAudio);
                    out.flush();continue;
                }else if("frame".equals(op)){
                    byte[] frame=Preview.frame(key);
                    out.writeInt(frame==null?0:frame.length);
                    if(frame!=null)out.write(frame);
                    out.flush();continue;
                }else{
                    try{reply=dispatch(key,op,q,in);}
                    catch(Exception error){reply.put("error","The TV couldn’t complete this action. Check TV permissions.");}
                }
                byte[] bytes=reply.toString().getBytes(StandardCharsets.UTF_8);
                out.writeInt(bytes.length);out.write(bytes);out.flush();
                if("unlink".equals(op))return;
            }
        }catch(EOFException|java.net.SocketTimeoutException closed){}
        catch(Exception error){android.util.Log.d("BraviaLink","Session ended: "+error.getClass().getSimpleName());}
    }

    private JSONObject dispatch(String key,String op,JSONObject q,DataInputStream input)throws Exception{
        JSONObject out=new JSONObject().put("ok",true);
        String action=q.optString("action"),arg=q.optString("arg");
        switch(op){
            case "message":
                if(Preview.blockControl())return out.put("error","Finish approval on the TV first.");
                if(arg.trim().isEmpty()||arg.length()>500)return out.put("error","Enter a message of up to 500 characters.");
                if(!Settings.canDrawOverlays(this))return out.put("error","Allow display over other apps for BRAVIA Link in TV permissions.");
                if(!getSystemService(android.os.PowerManager.class).isInteractive())return out.put("error","Turn on the TV before showing a message.");
                java.util.concurrent.FutureTask<Boolean> show=new java.util.concurrent.FutureTask<>(()->showMessage(arg.trim()));
                main.post(show);
                if(!show.get(3,java.util.concurrent.TimeUnit.SECONDS))return out.put("error","The TV could not display the message.");
                break;
            case "state":case "link":return state(key,q.optBoolean("stats"));
            case "unlink":
                standby.set(key,false);
                relay.start("");HubPrefs.prefs(this).edit().remove("relay").apply();
                Preview.cancel(this);hideCursor();HubPrefs.prefs(this).edit().remove("owner3").apply();break;
            case "command":
                if(Preview.blockControl())return out.put("error","Finish approval on the TV first.");
                if(("tap".equals(action)||"hold_options".equals(action))&&CursorGuardService.running==null)
                    return out.put("error","Turn on Cursor & Lock in TV accessibility settings.");
                performCursorCommand(action,arg,(float)q.optDouble("x",0),(float)q.optDouble("y",0));break;
            case "relay":
                String route=q.optString("code");
                if(!route.isEmpty())try(java.net.Socket check=Relay.connect(route,0)){}
                HubPrefs.prefs(this).edit().putString("relay",route).apply();
                relay.start(route);
                return out.put("accepted",true);
            case "standbyAccess":
                if(!standby.set(key,q.getBoolean("on")))return out.put("error","Could not save standby access.");
                return out.put("standbyAccess",standby.enabled());
            case "deepOff":
                if(!standby.armDeepSleep(key))return out.put("error","The TV must be on to request deep standby.");
                return out.put("armed",true);
            case "wake":
                android.os.PowerManager power=getSystemService(android.os.PowerManager.class);
                if(!power.isInteractive())power.newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK|android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP,"BRAVIA:RemoteWake").acquire(5000);
                return out.put("accepted",true);
            case "standby":
                android.os.PowerManager pm=getSystemService(android.os.PowerManager.class);
                if(pm.isInteractive()){
                    sleepTvNow(this);
                    Thread.sleep(1500);
                }
                return out.put("stillOn",pm.isInteractive());
            case "preview":return new JSONObject(Preview.command(this,key,action));
            case "timer":
                int min=q.getInt("minutes");
                if(min<0||min>1440)throw new IllegalArgumentException();
                HubPrefs.setSleepDeadlineMs(this,min==0?0L:System.currentTimeMillis()+60000L*min);break;
            case "family":return family(q);
            case "sony":if(arg.length()>128)throw new IllegalArgumentException();
                SonyControl.setup(this,arg,()->{});break;
            case "settings":
                Intent i;
                switch(action){
                    case "energy":i=new Intent("com.google.android.tv.settings.energymodes").setPackage("com.android.tv.settings");break;
                    case "guard":i=new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);break;
                    case "usage":i=new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);break;
                    case "overlay":i=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()));break;
                    case "media":i=new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);break;
                    case "photos":case "audio":case "tvAlerts":case "setup":case "developer":
                        i=AccessSetup.request(this,action);break;
                    case "installUpdates":i=new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName()));break;
                    case "appDetails":i=AccessSetup.details(this);break;
                    default:i=new Intent(Settings.ACTION_SETTINGS);
                }
                try{startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
                catch(Exception ex){
                    try{startActivity(AccessSetup.details(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
                    catch(Exception unavailable){return out.put("error","Open TV Settings → Apps → BRAVIA Link to review access.");}
                }
                break;
            case "updateLink":return UpdateProvider.install(this,key,q,input);
            case "upload":
                int size=q.getInt("size");
                if(size<=0||size>10000000)throw new IOException();
                byte[] jpeg=new byte[size];input.readFully(jpeg);
                if(!Approval.valid(this,key))throw new IOException();
                File file=WallpaperManagerUtil.saveUpload(this,new ByteArrayInputStream(jpeg),"photo.jpg");
                if(file==null)return out.put("error","Choose a different image.");
                HubPrefs.setEnabled(this,true);
                WallpaperManagerUtil.pushToLauncher(this,file.getName(),false);break;
            case "wallpaper":
                String pick=null;
                if("import".equals(action)){
                    File folder=new File(arg).getCanonicalFile();
                    String path=folder.getPath();
                    if(!path.matches("/storage/(emulated/[0-9]+/.+|[A-Fa-f0-9-]+(/.+)?)")||path.contains("/Android/"))
                        return out.put("error","Select a shared TV or USB photo folder.");
                    int count=WallpaperManagerUtil.importFromFolder(this,folder);
                    if(count==0)return out.put("error","No photos found. Check the folder and photo access.");
                    HubPrefs.setSourceFolder(this,path);HubPrefs.setEnabled(this,true);
                    out.put("imported",count);
                }else if("remove".equals(action)||"pick".equals(action)){
                    boolean present=false;
                    for(File f:WallpaperManagerUtil.savedWallpapers(this))if(f.getName().equals(arg))present=true;
                    if(!present)throw new IOException();
                    if("remove".equals(action)){
                        if(!WallpaperManagerUtil.deleteWallpaper(this,arg))throw new IOException();
                    }else{pick=arg;HubPrefs.setEnabled(this,true);}
                }else if("save".equals(action)){
                    HubPrefs.setEnabled(this,q.getBoolean("on"));
                    HubPrefs.setRotationMinutes(this,0);
                    HubPrefs.setDimPercent(this,q.getInt("dim"));
                    HubPrefs.setShuffle(this,false);
                }
                WallpaperManagerUtil.pushToLauncher(this,pick,"next".equals(action));break;
            case "icons":
                JSONObject icons=new JSONObject();
                JSONArray pkgs=q.getJSONArray("packages");
                for(int n=0;n<Math.min(pkgs.length(),10);n++){
                    String pkg=pkgs.getString(n);
                    try{
                        android.graphics.drawable.Drawable d=getPackageManager().getApplicationIcon(pkg);
                        android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(72,72,android.graphics.Bitmap.Config.ARGB_8888);
                        d.setBounds(0,0,72,72);d.draw(new android.graphics.Canvas(b));
                        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                        b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,bytes);b.recycle();
                        icons.put(pkg,android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP));
                    }catch(Exception ignored){}
                }
                out.put("icons",icons);break;

            case "thumb":
                for(File f:WallpaperManagerUtil.savedWallpapers(this))if(f.getName().equals(arg)){
                    android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                    opts.inSampleSize=8;
                    android.graphics.Bitmap b=android.graphics.BitmapFactory.decodeFile(f.getPath(),opts);
                    if(b!=null){
                        ByteArrayOutputStream data=new ByteArrayOutputStream();
                        b.compress(android.graphics.Bitmap.CompressFormat.JPEG,70,data);b.recycle();
                        out.put("thumb",android.util.Base64.encodeToString(data.toByteArray(),android.util.Base64.NO_WRAP));
                    }
                    break;
                }
                break;
            default:throw new IllegalArgumentException();
        }
        return out;
    }

    private int wrong;
    private long waitUntil;
    private synchronized JSONObject family(JSONObject q)throws Exception{
        JSONObject o=new JSONObject();
        if(SystemClock.elapsedRealtime()<waitUntil)return o.put("error","Wait 30 seconds before trying again.");
        if(!HubPrefs.checkPin(this,q.optString("pin"))){
            if(++wrong>=5){waitUntil=SystemClock.elapsedRealtime()+30000;wrong=0;}
            return o.put("error","Check your family PIN.");
        }
        wrong=0;
        String fresh=q.optString("newPin");
        if((!fresh.isEmpty()||!HubPrefs.hasPin(this))&&!fresh.matches("[0-9]{4}"))
            return o.put("error","Set a four-digit family PIN.");
        int limit=q.getInt("limit");
        if(limit<0||limit>1440)return o.put("error","Choose a limit up to 24 hours.");
        JSONArray locks=q.getJSONArray("locks");
        java.util.Set<String> next=new java.util.HashSet<>();
        for(int k=0;k<locks.length();k++){
            String pkg=locks.getString(k);
            if(!isValidPackage(pkg)||pkg.equals(getPackageName())||pkg.equals("com.gathin.tvhome")||
                pkg.equals("com.android.tv.settings")||pkg.equals("com.android.settings")||pkg.equals("com.android.systemui"))continue;
            next.add(pkg);
        }
        if(!fresh.isEmpty())HubPrefs.setPin(this,fresh);
        for(String pkg:HubPrefs.lockedPackages(this))if(!next.contains(pkg))HubPrefs.setLockedPackage(this,pkg,false);
        for(String pkg:next)HubPrefs.setLockedPackage(this,pkg,true);
        HubPrefs.setDailyLimitMinutes(this,limit);
        return o.put("ok",true);
    }

    private JSONArray folders()throws Exception{
        JSONArray entries=new JSONArray();
        for(String name:new String[]{"Pictures/TVWallpapers","Pictures","DCIM","Download"}){
            File f=new File(Environment.getExternalStorageDirectory(),name);
            entries.put(new JSONObject().put("label",name).put("path",f.getPath()));
        }
        if(Build.VERSION.SDK_INT>=30){
            android.os.storage.StorageManager sm=getSystemService(android.os.storage.StorageManager.class);
            for(android.os.storage.StorageVolume volume:sm.getStorageVolumes()){
                if(volume.isRemovable() && volume.getDirectory()!=null)
                    entries.put(new JSONObject().put("label",volume.getDescription(this)).put("path",volume.getDirectory().getPath()));
            }
        }
        return entries;
    }


    private void stats(JSONObject o,String range,StatsUtil.Summary data)throws Exception{
        o.put(range+"_total",StatsUtil.formatDuration(data.totalMs));
        o.put(range+"_minutes",data.totalMs/60000);
        JSONArray entries=new JSONArray();
        for(StatsUtil.AppStat app:data.topApps){
            entries.put(new JSONObject().put("label",app.label).put("time",StatsUtil.formatDuration(app.fgMs))
                .put("pct",Math.round(100f*app.fgMs/Math.max(1,data.totalMs))));
        }
        o.put(range+"_apps",entries);
    }
    private JSONObject state(String key,boolean details)throws Exception{
        JSONObject o=Phone.state(this,key).put("connected",true).put("linkVersion",getPackageManager().getPackageInfo(getPackageName(),0).versionName).put("direct",directAddress());
        AccessSetup.status(this,o);
        o.put("linkInstalledAt",getPackageManager().getPackageInfo(getPackageName(),0).lastUpdateTime);
        o.put("standbyAccess",standby.enabled()).put("standbyRestricted",standby.restricted()).put("canDeepOff",true);
        o.put("wp_on",HubPrefs.enabled(this)).put("wp_rot",HubPrefs.rotationMinutes(this))
            .put("wp_dim",HubPrefs.dimPercent(this)).put("wp_shuf",HubPrefs.shuffle(this))
            .put("folder",HubPrefs.sourceFolder(this)).put("photos",checkSelfPermission(Photos.permission())==0);
        JSONArray names=new JSONArray();
        for(File f:WallpaperManagerUtil.savedWallpapers(this))names.put(f.getName());
        o.put("folders",folders());
        o.put("images",names).put("daily_limit",HubPrefs.dailyLimitMinutes(this));
        o.put("hasPin",HubPrefs.hasPin(this)).put("locks",new JSONArray(HubPrefs.lockedPackages(this)));
        o.put("remaining",Math.max(0,HubPrefs.sleepDeadlineMs(this)-System.currentTimeMillis()));
        o.put("usage",StatsUtil.hasUsageAccess(this));
        if(details&&o.optBoolean("usage")){
            stats(o,"today",StatsUtil.today(this));stats(o,"week",StatsUtil.last7Days(this));
        }
        return o;
    }


    @Override
    public void onDestroy() {
        running = false;
        relay.start("");
        if(beacon!=null)beacon.stop();
        unregisterReceiver(screenEvents);
        standby.close();
        Preview.cancel(this);
        main.post(dismissMessage);
        main.removeCallbacks(timerTick);
        hideCursor();
        try { if (listener != null) listener.close(); } catch (Throwable error) { android.util.Log.w("TVHub","Operation failed",error); }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
