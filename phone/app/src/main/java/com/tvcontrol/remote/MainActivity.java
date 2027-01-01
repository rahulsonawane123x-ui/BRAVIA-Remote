package com.tvcontrol.remote;

import android.app.Activity;
import android.os.*;
import android.view.*;
import android.webkit.*;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private WebView web;
    private TvRemote tv;
    private Tilt tilt;
    Link link;
    volatile MobileCheck mobileCheck;
    MobileCheck trial(){
        MobileCheck check=mobileCheck;
        return check!=null&&check.active()?check:null;
    }
    void endTrial(){if(mobileCheck!=null)mobileCheck.finish(null,false);}
    private ReceiverInstaller installer;
    final Transfer transfer=new Transfer(this);
    private final SceneGuide scenes=new SceneGuide(this);
    private String pickerPin="";
    private long lastInfrared;
    private final java.util.concurrent.ExecutorService irWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private android.hardware.ConsumerIrManager infrared(){
        try{
            android.hardware.ConsumerIrManager ir=getSystemService(android.hardware.ConsumerIrManager.class);
            return ir!=null&&ir.hasIrEmitter()?ir:null;
        }catch(RuntimeException unsupported){return null;}
    }
    private ValueCallback<android.net.Uri[]> photo;
    void emit(String method,String json){if(web!=null)web.evaluateJavascript("window."+method+"&&window."+method+"("+json+")",null);}
    void forgetLocal(){WatchJob.schedule(this,false);getSharedPreferences("remote",0).edit().clear().apply();tv.forget();}
    @Override protected void onActivityResult(int id,int result,android.content.Intent intent){
        super.onActivityResult(id,result,intent);
        if(id==53&&result==RESULT_OK&&intent!=null&&intent.getData()!=null&&"content".equals(intent.getData().getScheme()))transfer.send(intent.getData(),pickerPin);
        if(id==52&&photo!=null){photo.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,intent));photo=null;}
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] result){
        super.onRequestPermissionsResult(code,names,result);
        if(code==41){
            if(result.length>0)notifyUser(result[0]==0?"Notifications enabled":"You can allow alerts later in Settings.");
            emit("accessChanged","");
        }
    }
    private boolean alertsAllowed(){
        return getSystemService(android.app.NotificationManager.class).areNotificationsEnabled()
            &&(Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==0);
    }
    private void openPhoneSettings(boolean notifications){
        android.content.Intent details=new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.parse("package:"+getPackageName()));
        android.content.Intent page=notifications?new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()):details;
        try{startActivity(page);}catch(RuntimeException ex){
            try{startActivity(details);}catch(RuntimeException ignored){notifyUser("Open Android Settings and choose BRAVIA Remote.");}
        }
    }
    private void requestAlerts(boolean manage){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0
            &&(!getPreferences(0).getBoolean("askedAlerts",false)||shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS))){
            getPreferences(0).edit().putBoolean("askedAlerts",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},41);
        }else if(manage||!alertsAllowed())openPhoneSettings(true);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        android.view.Display display=getWindowManager().getDefaultDisplay();
        android.view.Display.Mode current=display.getMode(),best=current;
        for(android.view.Display.Mode candidate:display.getSupportedModes()){
            if(candidate.getPhysicalWidth()==current.getPhysicalWidth()&&candidate.getPhysicalHeight()==current.getPhysicalHeight()
                &&candidate.getRefreshRate()>best.getRefreshRate())best=candidate;
        }
        android.view.WindowManager.LayoutParams attrs=getWindow().getAttributes();
        attrs.preferredDisplayModeId=best.getModeId();
        attrs.preferredRefreshRate=best.getRefreshRate();
        getWindow().setAttributes(attrs);
        installer=new ReceiverInstaller(this);link=new Link(this);tv=new TvRemote(this);tilt=new Tilt(this,tv);
        web=new WebView(this);
        web.setBackgroundColor(0xfffafafa);web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setBlockNetworkLoads(true);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
            @Override public void onPageFinished(WebView view,String url){tv.render();}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView w,ValueCallback<android.net.Uri[]> callback,FileChooserParams params){
                if(photo!=null)photo.onReceiveValue(null);photo=callback;
                try{startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(android.content.Intent.CATEGORY_OPENABLE),52);}
                catch(Exception ex){photo=null;callback.onReceiveValue(null);notifyUser("No photo picker available.");}
                return true;
            }
        });
        web.addJavascriptInterface(new Controls(),"Remote");
        web.loadUrl("file:///android_asset/index.html");setContentView(web);
    }
    void refreshRoute(){if(web!=null)tv.render();}
    void update(String json){if(web!=null)web.evaluateJavascript("window.receive&&window.receive("+json+")",null);}
    void notifyUser(String text){if(web!=null)web.evaluateJavascript("window.toast&&window.toast("+JSONObject.quote(text)+")",null);}
    public final class Controls {
        @JavascriptInterface public boolean alertsEnabled(){return alertsAllowed();}
        @JavascriptInterface public void phoneAccess(boolean notifications){ui(()->{
            if(notifications)requestAlerts(true);else openPhoneSettings(false);
        });}
        @JavascriptInterface public boolean hasInfrared(){return infrared()!=null;}
        @JavascriptInterface public void infraredPower(boolean toggle){ui(()->{
            long now=SystemClock.elapsedRealtime();
            if(!hasWindowFocus()||now-lastInfrared<1800)return;
            android.hardware.ConsumerIrManager ir=infrared();
            if(ir==null){notifyUser("Infrared is unavailable on this phone.");return;}
            lastInfrared=now;
            irWorker.execute(()->{
                try{
                    ir.transmit(SonyInfrared.HZ,SonyInfrared.power(toggle));
                    ui(()->notifyUser("Infrared sent. Check the TV screen."));
                }catch(RuntimeException error){ui(()->notifyUser("The phone couldn’t send infrared. Use the physical remote."));}
            });
        });}
        @JavascriptInterface public void testMobile(){ui(()->{
            if(mobileCheck!=null)return;
            mobileCheck=new MobileCheck(MainActivity.this,tv);
            mobileCheck.start();
        });}
        @JavascriptInterface public void stopMobile(){ui(()->{
            if(mobileCheck!=null)mobileCheck.finish("Automatic connection resumed.",true);
        });}
        @JavascriptInterface public void receiver(String action){ui(()->{
            switch(action){
                case "host":installer.start();break;
                case "stop":installer.stop();break;
                case "update":installer.update();break;
                case "open":tv.openInstaller(installer.url());break;
            }
        });}
        @JavascriptInterface public void findScenes(String title){ui(()->scenes.open(title.trim()));}
        @JavascriptInterface public void clearKey(){ui(scenes::clear);}
        @JavascriptInterface public void original(String name,int id){link.original(name,id);}
        @JavascriptInterface public void cancelTransfer(){transfer.cancel();}
        @JavascriptInterface public void sendFile(){ui(()->{
            pickerPin=getSharedPreferences("native_google_tv",0).getString("receiver","");
            if(pickerPin.isEmpty()){notifyUser("Connect BRAVIA Link first");return;}
            try{startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*"),53);}
            catch(RuntimeException e){notifyUser("No file picker available");}
        });}
        @JavascriptInterface public void searchGuide(String title){
            String name=title.trim();
            if(name.isEmpty()||name.length()>300)return;
            android.net.Uri uri=android.net.Uri.parse("https://www.google.com/search").buildUpon()
                .appendQueryParameter("q",name+" parents guide sex and nudity scenes").build();
            ui(()->{
                try{startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,uri));}
                catch(android.content.ActivityNotFoundException e){android.widget.Toast.makeText(MainActivity.this,"No browser available for Google Search",0).show();}
            });
        }
        @JavascriptInterface public void searchWallpapers(String query){
            String text=query==null?"":query.trim();
            if(text.isEmpty()||text.length()>120)return;
            android.net.Uri uri=android.net.Uri.parse("https://www.google.com/search").buildUpon()
                .appendQueryParameter("tbm","isch").appendQueryParameter("q",text+" wallpaper").build();
            ui(()->{
                try{startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,uri));}
                catch(android.content.ActivityNotFoundException e){notifyUser("No browser available for Google Search");}
            });
        }
        private void ui(Runnable r){runOnUiThread(()->{if(web!=null)r.run();});}
        @JavascriptInterface public void request(String data){ui(()->link.request(data,""));}
        @JavascriptInterface public void upload(String base64){ui(()->link.request("{\"op\":\"upload\"}",base64));}
        @JavascriptInterface public void listen(boolean on){link.listen(on);}
        @JavascriptInterface public boolean listening(){return link.listening;}
        @JavascriptInterface public void move(float x,float y){ui(()->link.move(x,y));}
        @JavascriptInterface public void gyro(boolean on,boolean pointer,float gain){
            ui(()->{tilt.cursor=pointer;tilt.speed=gain;tilt.hold(on);});
        }
        @JavascriptInterface public void theme(boolean dark){
            ui(()->{
                getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                getWindow().setStatusBarColor(dark?0xff09090b:0xfffafafa);
                getWindow().setNavigationBarColor(dark?0xff111113:0xffffffff);
                web.setBackgroundColor(dark?0xff09090b:0xfffafafa);
            });
        }
        @JavascriptInterface public void notices(boolean wake,boolean locked,boolean timer,boolean limit){
            ui(()->{
                boolean on=wake||locked||timer||limit;
                getSharedPreferences("remote",0).edit().putBoolean("wake",wake).putBoolean("locked",locked)
                    .putBoolean("timer",timer).putBoolean("limit",limit).apply();
                try{WatchJob.schedule(MainActivity.this,on);}catch(Exception e){notifyUser("Couldn’t schedule TV alerts.");return;}
                if(on&&!alertsAllowed())requestAlerts(false);
                else notifyUser("Notifications saved");
            });
        }
        @JavascriptInterface public void test(){ui(()->WatchJob.test(MainActivity.this));}

        @JavascriptInterface public boolean canTilt(){return tilt.available();}
        @JavascriptInterface public void motion(boolean on){ui(()->tilt.hold(on));}
        @JavascriptInterface public void sleep(int minutes){
            ui(()->{
                if(minutes<0 || minutes>120)return;
                try{SleepTimer.schedule(MainActivity.this,minutes);tv.render();
                    notifyUser(minutes==0?"Timer cancelled":"Sleep timer set for "+minutes+" minutes");}
                catch(RuntimeException e){notifyUser("Couldn’t set timer");}
            });
        }
        @JavascriptInterface public void route(String code){ui(()->tv.route(code.trim()));}
        @JavascriptInterface public void disconnect(boolean pause){ui(()->tv.disconnect(pause));}
        @JavascriptInterface public void wake(){ui(tv::wake);}
        @JavascriptInterface public void scan(){ui(tv::scan);}
        @JavascriptInterface public void pair(String id){ui(()->tv.pair(id));}
        @JavascriptInterface public void cancel(){ui(tv::cancel);}
        @JavascriptInterface public void submit(String code){ui(()->tv.submit(code));}
        @JavascriptInterface public void forget(){ui(MainActivity.this::forgetLocal);}
        @JavascriptInterface public void send(int key,int dir){ui(()->tv.key(key,dir));}
        @JavascriptInterface public void previewOK(){ui(()->{if(hasWindowFocus())tv.previewOK();});}
        @JavascriptInterface public void launch(String uri){ui(()->tv.launch(uri));}
        @JavascriptInterface public void type(String text){ui(()->tv.text(text));}
        @JavascriptInterface public void tap(){ui(()->web.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP));}
    }
    @Override public void onBackPressed(){
        web.evaluateJavascript("window.goBack&&window.goBack()",handled->{if(!"true".equals(handled))moveTaskToBack(true);});
    }
    @Override protected void onResume(){super.onResume();tv.resume();emit("accessChanged","");}
    @Override protected void onPause(){
        if(mobileCheck!=null)mobileCheck.finish("Mobile test ended.",false);
        tilt.hold(false);link.stop();tv.pause();super.onPause();
    }
    @Override protected void onDestroy(){
        irWorker.shutdownNow();
        endTrial();installer.stop();transfer.cancel();link.destroy();tv.destroy();web.removeJavascriptInterface("Remote");web.destroy();web=null;super.onDestroy();
    }
}
