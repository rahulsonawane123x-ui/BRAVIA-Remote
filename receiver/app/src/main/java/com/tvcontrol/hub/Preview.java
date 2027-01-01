package com.tvcontrol.hub;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.*;
import java.net.*;
import java.io.*;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

public class Preview extends Service {
    private static String owner="", request="";
    private static long deadline;
    private static Preview active;
    static volatile boolean consentVisible;
    static boolean blockControl(){ return Approval.waiting() || consentVisible || pending(); }
    static synchronized boolean capturing(){return active!=null;}
    static synchronized boolean blank(String key){return active!=null && owner.equals(key) && active.darkSince!=0 && SystemClock.elapsedRealtime()-active.darkSince>2500;}
    private volatile long darkSince;
    private static final Handler ui=new Handler(Looper.getMainLooper());
    static synchronized boolean pending(){
        return !request.isEmpty() && active==null && SystemClock.elapsedRealtime()<deadline;
    }
    static synchronized boolean matches(Intent i){
        return pending() && request.equals(i.getStringExtra("id"));
    }
    static synchronized String status(String key){
        if(!pending() && active==null) return "off";
        if(!owner.equals(key)) return "busy";
        return active==null?"waiting":"live";
    }
    static synchronized void cancel(Context c){
        owner=request="";
        if(active!=null) c.stopService(new Intent(c,Preview.class));
    }
    static synchronized String command(Context c,String key,String action){
        if(("start".equals(action)||"startAudio".equals(action)) && active==null && !blockControl()){
            owner=key; request=UUID.randomUUID().toString();
            deadline=SystemClock.elapsedRealtime()+45000;
            try{
                c.startActivity(new Intent(c,ConsentActivity.class).putExtra("audio","startAudio".equals(action)&&Build.VERSION.SDK_INT>=29).putExtra("id",request)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }catch(RuntimeException e){cancel(c);}
        }
        if(owner.equals(key)){
            if("stop".equals(action)) cancel(c);
            else if(active!=null && ("off".equals(action)||"restore".equals(action))){
                SonyControl.picture(c,key,"off".equals(action));
            }
            if(active!=null && ("dim".equals(action)||"restore".equals(action))){
                Preview service=active;
                ui.post(()->{ if(active==service) service.dim("dim".equals(action)); });
            }
        }
        return describe(new org.json.JSONObject(),key).toString();
    }
    static synchronized org.json.JSONObject describe(org.json.JSONObject out,String key){
        try{
            boolean waiting=pending()&&owner.equals(key);
            out.put("preview",status(key)).put("previewRequest",waiting?request:"")
               .put("previewPrompt",waiting&&consentVisible&&!Approval.waiting()&&deadline-SystemClock.elapsedRealtime()>2500);
        }catch(org.json.JSONException impossible){throw new IllegalStateException(impossible);}
        return out;
    }

    private volatile boolean running;
    private volatile Socket client;
    private volatile byte[] jpeg;
    private volatile long lastRead;
    private ImageReader reader;
    private MediaProjection projection;
    private final PlaybackAudio sound=new PlaybackAudio();
    static synchronized boolean audioReady(String key){return "live".equals(status(key))&&active.sound.ready();}
    static synchronized PlaybackAudio audio(String key){return audioReady(key)?active.sound:null;}
    private VirtualDisplay display;
    private HandlerThread capture;
    private View shade;
    private Bitmap rgba,frame;
    private long encoded;
    private final Runnable watchdog=new Runnable(){
        public void run(){
            if(!running) return;
            if(SystemClock.elapsedRealtime()-lastRead>18000) stopSelf();
            else ui.postDelayed(this,2000);
        }
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(running){ if(intent!=null && "end".equals(intent.getAction())) stopSelf(); return START_NOT_STICKY; }
        if(intent==null || !matches(intent)){stopSelf();return START_NOT_STICKY;}
        try{
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("live","Live preview",NotificationManager.IMPORTANCE_LOW));
            Intent stop=new Intent(this,Preview.class).setAction("end");
            PendingIntent button=PendingIntent.getService(this,1,stop,PendingIntent.FLAG_IMMUTABLE);
            Notification note=new Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("Sharing TV screen").setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"Stop",button).build()).build();
            startForeground(8767,note);
            Intent grant=intent.getParcelableExtra("grant");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,grant);
            projection.registerCallback(new MediaProjection.Callback(){
                @Override public void onStop(){stopSelf();}
            },ui);
            capture=new HandlerThread("tv-frames");capture.start();
            reader=ImageReader.newInstance(640,360,PixelFormat.RGBA_8888,3);
            reader.setOnImageAvailableListener(this::encode,new Handler(capture.getLooper()));
            display=projection.createVirtualDisplay("BRAVIA",640,360,getResources().getDisplayMetrics().densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,ui);
            synchronized(Preview.class){
                if(!matches(intent) || display==null){stopSelf();return START_NOT_STICKY;}
                if(Build.VERSION.SDK_INT>=29&&intent.getBooleanExtra("audio",false)&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0)sound.start(projection);
                active=this;
            }
            running=true; lastRead=SystemClock.elapsedRealtime();
            ui.post(watchdog);
        }catch(Exception e){android.util.Log.e("Preview","Capture unavailable",e);stopSelf();}
        return START_NOT_STICKY;
    }
    private void encode(ImageReader source){
        try(Image image=source.acquireLatestImage()){
            long now=SystemClock.elapsedRealtime();
            if(image==null || now-encoded<125) return;
            encoded=now;
            Image.Plane plane=image.getPlanes()[0];
            int width=plane.getRowStride()/plane.getPixelStride();
            if(rgba==null || rgba.getWidth()!=width) rgba=Bitmap.createBitmap(width,360,Bitmap.Config.ARGB_8888);
            rgba.copyPixelsFromBuffer(plane.getBuffer());
            Bitmap output=rgba;
            if(width!=640){
                if(frame==null) frame=Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888);
                new Canvas(frame).drawBitmap(rgba,0,0,null);output=frame;
            }
            boolean dark=true;
            for(int y=12;y<355 && dark;y+=24)for(int x=12;x<630;x+=24){
                int color=output.getPixel(x,y);
                if(Color.red(color)>16 || Color.green(color)>16 || Color.blue(color)>16){dark=false;break;}
            }
            darkSince=dark?(darkSince==0?now:darkSince):0;
            ByteArrayOutputStream data=new ByteArrayOutputStream(48000);
            output.compress(Bitmap.CompressFormat.JPEG,67,data);
            jpeg=data.toByteArray();
        }catch(Exception e){if(running)stopSelf();}
    }
    static synchronized byte[] frame(String key){
        if(!"live".equals(status(key)))return null;
        active.lastRead=SystemClock.elapsedRealtime();return active.jpeg;
    }

    // Request minimum panel brightness without locking the TV or obscuring capture.
    private void dim(boolean on){
        WindowManager wm=getSystemService(WindowManager.class);
        try{
            if(shade!=null){wm.removeViewImmediate(shade);shade=null;}
            if(on){
                WindowManager.LayoutParams lp=new WindowManager.LayoutParams(1,1,2038,WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
                lp.screenBrightness=0;
                View v=new View(this);wm.addView(v,lp);shade=v;
            }
        }catch(Exception e){android.util.Log.w("Preview","Brightness unavailable",e);}
    }
    @Override public void onDestroy(){
        running=false;ui.removeCallbacks(watchdog);dim(false);SonyControl.restoreLater(this);
        synchronized(Preview.class){active=null;owner=request="";}
        try{if(client!=null)client.close();}catch(IOException ignored){}
        sound.stop();
        if(display!=null) display.release();
        if(reader!=null) reader.close();
        if(capture!=null) capture.quitSafely();
        if(projection!=null) projection.stop();
        super.onDestroy();
    }
}
