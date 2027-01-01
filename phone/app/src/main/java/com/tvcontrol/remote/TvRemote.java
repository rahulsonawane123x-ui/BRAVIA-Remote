package com.tvcontrol.remote;

import android.content.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import org.json.*;

final class TvRemote {
    private static java.lang.ref.WeakReference<TvRemote> openApp=new java.lang.ref.WeakReference<>(null);
    static boolean sleepIfConnected(){
        TvRemote tv=openApp.get();
        if(tv==null || !tv.visible || !"ready".equals(tv.phase))return false;
        if(tv.awake)tv.key(223,3);
        tv.render();return true;
    }
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final Discovery discovery,linkDiscovery;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService writer=Executors.newSingleThreadExecutor();
    private final Map<String,String> nearby=new LinkedHashMap<>();
    private final BlockingQueue<String> codes=new ArrayBlockingQueue<>(1);
    private final Runnable retry=this::reconnect;
    private final Runnable cycle=this::browse;
    private volatile int generation;
    private volatile SSLSocket socket;
    private volatile String phase="search";
    private volatile int ime,field;
    private boolean visible,started;
    private final android.net.ConnectivityManager network;
    private final android.net.ConnectivityManager.NetworkCallback networkChanges=new android.net.ConnectivityManager.NetworkCallback(){
        private android.net.Network previous;
        @Override public void onAvailable(android.net.Network current){
            boolean switched=previous!=null&&!previous.equals(current);
            previous=current;
            if(switched)main.post(()->{
                if(!visible||!saved()||paused()||activity.trial()!=null||phase.equals("pair")||phase.equals("code"))return;
                main.removeCallbacks(retry);misses=0;reconnect();
            });
        }
    };
    private boolean onCellular(){
        if(activity.trial()!=null)return true;
        android.net.NetworkCapabilities caps=network.getNetworkCapabilities(network.getActiveNetwork());
        return caps!=null&&caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR);
    }
    private int misses;
    private String name="",chosen="",problem="",app="";
    private int volume=-1;
    private boolean muted,awake=true,linkOnly,googleReady,googleFailed,linkPending;
    private boolean navigation,playing;
    private Future<?> running;
    private static final int FEATURES=1|2|4|32|64|512;

    TvRemote(MainActivity activity){
        this.activity=activity;
        network=activity.getSystemService(android.net.ConnectivityManager.class);
        network.registerDefaultNetworkCallback(networkChanges);
        prefs=activity.getSharedPreferences("native_google_tv",Context.MODE_PRIVATE);
        discovery=new Discovery(activity,this::found,false);
        linkDiscovery=new Discovery(activity,(label,ip)->{if(!nearby.containsKey(ip.getHostAddress()))found(label,ip);},true);
        worker.execute(()->{try{Identity.clean(prefs.getString("alias",""));}catch(Exception ignored){}});
    }
    private boolean paused(){return prefs.getBoolean("disconnected",false);}
    void disconnect(boolean pause){
        if(!saved())return;
        activity.endTrial();
        if(pause)activity.transfer.cancel();
        prefs.edit().putBoolean("disconnected",pause).apply();
        invalidate();misses=0;started=false;
        if(pause){
            discovery.stop();linkDiscovery.stop();main.removeCallbacks(cycle);
            phase="paused";render();
        }else if(visible)resume();
    }
    private final ExecutorService helper=Executors.newSingleThreadExecutor();
    private boolean busy;
    void route(String code){
        if(!saved()||busy)return;
        activity.endTrial();
        if(code.isEmpty()&&HomeRoute.code(prefs).startsWith("BR2:")){testHelper(code,false);return;}
        if(code.isEmpty()){
            prefs.edit().putString("homeRoute","").remove("viaHome").apply();render();
            if(!paused())scan();activity.notifyUser("Remote access removed");return;
        }
        testHelper(code,false);
    }
    void wake(){
        if(!saved()||paused()||busy||!HomeRoute.enabled(prefs))return;
        if(phase.equals("ready")){key(224,3);return;}
        testHelper(HomeRoute.code(prefs),true);
    }
    private void testHelper(String code,boolean wake){
        String owner=prefs.getString("alias","");
        busy=true;activity.notifyUser(wake?"Sending wake request…":"Checking remote access…");
        helper.execute(()->{
            boolean success=false;
            try{
                if(code.startsWith("BR2:")||code.isEmpty()||code.startsWith("IP6:")){
                    if(!wake&&code.startsWith("BR2:"))try(Socket check=Relay.connect(code,0)){}
                    try(Link.Channel c=new Link.Channel(prefs,true,wake)){
                        JSONObject reply=c.json(new JSONObject().put("op",wake?"wake":"relay").put("code",wake||code.startsWith("IP6:")?"":code),null);
                        success=reply.optBoolean("accepted");
                    }
                }else try(Socket s=HomeRoute.tunnel(code,wake?3:0)){success=true;}
            }
            catch(Exception ignored){}
            boolean ok=success;
            main.post(()->{
                busy=false;
                if(helper.isShutdown()||!owner.equals(prefs.getString("alias","")))return;
                if(!ok){
                    activity.notifyUser(wake&&code.startsWith("IP6:")?"TV unreachable. It may be offline or in deep standby.":"Cannot reach the TV or relay. Check the TV network.");return;
                }
                if(!wake)prefs.edit().putString("homeRoute",code).apply();
                activity.notifyUser(wake?"Wake request sent. Waiting for the TV…":code.isEmpty()?"Remote access removed":"Remote access configured");
                activity.emit("routeSaved","true");render();
                if(wake&&!paused()&&!"ready".equals(phase))scan();
            });
        });
    }

    private boolean saved(){return prefs.contains("alias");}
    private void found(String label,InetAddress ip){
        if(!visible || nearby.size()>18)return;
        String address=ip.getHostAddress();
        nearby.put(address,label);
        if(saved() && phase.equals("retry") && label.equals(prefs.getString("name","")) && !chosen.equals(address)){
            main.removeCallbacks(retry);reconnect();
        }else render();
    }
    private void browse(){
        main.removeCallbacks(cycle);discovery.stop();linkDiscovery.stop();
        if(!visible || (saved()&&onCellular()) || paused() || phase.equals("ready") || phase.equals("code") || phase.equals("pair"))return;
        discovery.start();linkDiscovery.start();main.postDelayed(cycle,14000);
    }
    void resume(){
        visible=true;openApp=new java.lang.ref.WeakReference<>(this);
        if(paused()){phase="paused";name=prefs.getString("name","");render();return;}
        if(!started){
            started=true;misses=0;name=prefs.getString("name","");
            if(saved())reconnect();else {phase="search";browse();render();}
        }else if(phase.equals("retry"))reconnect();
        else {browse();render();}
    }
    void pause(){
        visible=false;discovery.stop();linkDiscovery.stop();main.removeCallbacks(cycle);main.removeCallbacks(retry);
        if(!phase.equals("pair")&&!phase.equals("code")){
            invalidate();started=false;
        }else main.postDelayed(()->{if(!visible){invalidate();started=false;}},90000);
    }
    void destroy(){visible=false;network.unregisterNetworkCallback(networkChanges);main.removeCallbacksAndMessages(null);discovery.stop();linkDiscovery.stop();invalidate();helper.shutdownNow();writer.shutdown();worker.shutdownNow();}
    private void invalidate(){
        activity.link.stop();
        linkOnly=googleReady=googleFailed=linkPending=false;
        ++generation;
        if(running!=null)running.cancel(true);
        SSLSocket old=socket;socket=null;
        if(old!=null && !writer.isShutdown())writer.execute(()->close(old));
        codes.clear();main.removeCallbacks(retry);
    }
    private static void close(Socket s){try{s.close();}catch(Exception ignored){}}
    private void post(int token,Runnable task){main.post(()->{if(generation==token)task.run();});}
    void render(){
        try{
            JSONObject state=new JSONObject().put("phase",phase).put("name",name).put("saved",saved())
                .put("trial",activity.trial()!=null).put("linkOnly",linkOnly).put("unreachable",misses>0)
                .put("direct",HomeRoute.code(prefs).startsWith("IP6:")).put("away",HomeRoute.enabled(prefs)).put("viaHome",prefs.getBoolean("viaHome",false)).put("timer",SleepTimer.time(activity)).put("error",problem).put("app",app).put("volume",volume).put("muted",muted).put("awake",awake);
            JSONArray list=new JSONArray();
            for(Map.Entry<String,String> item:nearby.entrySet()){
                list.put(new JSONObject().put("id",item.getKey()).put("name",item.getValue()));
            }
            activity.update(state.put("devices",list).toString());
        }catch(JSONException ignored){}
    }
    void scan(){
        if(paused()){disconnect(false);return;}
        if(saved()){misses=0;reconnect();return;}
        nearby.clear();problem="";browse();render();
    }
    void pair(String address){
        if(!visible || phase.equals("pair") || phase.equals("code"))return;
        activity.endTrial();
        String target=address.equals("retry")?chosen:address.isEmpty()?prefs.getString("host",""):address;
        try{Discovery.address(target);}catch(Exception e){activity.notifyUser("Check the TV address");return;}
        invalidate();int id=generation;
        chosen=target;
        name=nearby.getOrDefault(target,target.equals(prefs.getString("host",""))?prefs.getString("name","Google TV"):"Google TV");
        phase="pair";problem="";browse();render();
        running=worker.submit(()->pairWorker(id,target));
    }
    void submit(String code){
        if(phase.equals("code") && code.matches("[0-9a-fA-F]{6}")){
            problem="";codes.offer(code);
        }
    }
    void cancel(){
        invalidate();problem="";misses=0;started=false;if(visible)resume();
    }
    void forget(){
        activity.endTrial();
        String alias=prefs.getString("alias","");
        activity.transfer.cancel();SleepTimer.schedule(activity,0);prefs.edit().clear().apply();
        invalidate();name="";app="";volume=-1;chosen="";problem="";phase="search";
        worker.execute(()->{try{Identity.remove(alias);}catch(Exception ignored){}});
        nearby.clear();browse();render();
    }
    private static Wire exchange(SSLSocket s,int field,Wire msg,int expected)throws Exception{
        new Wire().put(1,2).put(2,200).put(field,msg).send(s.getOutputStream());
        Wire r=Wire.read(s.getInputStream());
        if(r.num(2)!=200 || !r.has(expected))throw new IOException("Pairing request declined");
        return r.child(expected);
    }
    private void pairWorker(int id,String target){
        final String alias="bravia_v2_"+UUID.randomUUID();
        boolean accepted=false;
        try{
            Identity identity=new Identity(alias,"",true);
            if(id!=generation)return;
            try(SSLSocket s=identity.open(Discovery.address(target),6467)){
                if(id!=generation)return;socket=s;
                exchange(s,10,new Wire().put(1,"atvremote").put(2,"BRAVIA Remote"),11);
                Wire encoding=new Wire().put(1,3).put(2,6);
                exchange(s,20,new Wire().put(1,encoding).put(3,1),20);
                exchange(s,30,new Wire().put(1,encoding).put(2,1),31);
                post(id,()->{phase="code";render();});
                long until=SystemClock.elapsedRealtime()+100000;
                for(int attempt=0;attempt<5;attempt++){
                    String code=codes.poll(Math.max(0,until-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS);
                    if(code==null || id!=generation)throw new SocketTimeoutException();
                    byte[] proof=identity.proof(s,code);
                    if(proof==null){
                        post(id,()->{problem="Check the six characters on your TV and try again.";render();});continue;
                    }
                    exchange(s,40,new Wire().put(1,proof),41);
                    String pin=Identity.fingerprint(s);
                    accepted=true;
                    main.post(()->{
                        if(id!=generation){deleteKey(alias);return;}
                        String old=prefs.getString("alias","");
                        SleepTimer.schedule(activity,0);
                        prefs.edit().remove("homeRoute").remove("receiver").remove("asked").remove("disconnected").remove("viaHome").putString("alias",alias).putString("pin",pin).putString("name",name).putString("host",target).apply();
                        if(!old.equals(alias))deleteKey(old);
                        misses=0;problem="";
                        if(visible)reconnect();else started=false;
                    });
                    return;
                }
                throw new IOException("Too many attempts");
            }
        }catch(Exception failure){
            android.util.Log.w("BraviaConnection","Pairing interrupted",failure);
            post(id,()->{
                phase="failed";problem="Couldn’t pair. Keep your TV on and request a fresh code.";browse();render();
            });
        }finally{if(!accepted)try{Identity.remove(alias);}catch(Exception ignored){}}
    }
    private void deleteKey(String alias){
        if(!worker.isShutdown())worker.execute(()->{try{Identity.remove(alias);}catch(Exception ignored){}});
    }
    private void reconnect(){
        if(!visible || !saved() || paused())return;
        invalidate();int id=generation;
        String host=prefs.getString("host","");
        name=prefs.getString("name","Google TV");
        if(HomeRoute.enabled(prefs)?misses%4==2:misses%2==1){
            // A manual address can change. Try discovered candidates only with the stored TV key.
            List<String> alternatives=new ArrayList<>();
            for(Map.Entry<String,String> e:nearby.entrySet()){
                if(host.equals(e.getKey()))continue;
                if(name.equals(e.getValue()))alternatives.add(0,e.getKey());else alternatives.add(e.getKey());
            }
            if(!alternatives.isEmpty())host=alternatives.get((misses/2)%alternatives.size());
        }
        boolean remote=HomeRoute.enabled(prefs) && (onCellular()||misses%2==1);
        MobileCheck trial=activity.trial();
        chosen=remote?prefs.getString("host",""):host;String target=chosen;
        phase="connecting";problem="";app="";volume=-1;ime=field=0;
        if(misses==0 || misses==1)browse();
        render();
        // The approved receiver can already control volume, playback, apps and navigation.
        // Do not make those controls wait on a separate Google TV handshake.
        if(remote&&HomeRoute.code(prefs).startsWith("IP6:")&&!prefs.getString("receiver","").isEmpty()){
            linkPending=true;
            activity.link.ready(trial,true,state->{
                if(id!=generation)return;
                linkPending=false;
                if(googleReady)return;
                if(state==null){
                    linkOnly=false;
                    if(googleFailed)retryConnection(true,trial);
                    else {phase="connecting";render();}
                    return;
                }
                boolean first=!linkOnly;
                boolean wasAwake=awake;
                linkOnly=true;awake=state.optBoolean("awake",true);volume=-1;
                muted=state.optBoolean("muted");navigation=state.optBoolean("guard");playing=state.optBoolean("playing");
                if(!first){if(wasAwake!=awake)render();return;}
                if(trial==null)prefs.edit().putBoolean("viaHome",true).apply();
                misses=0;phase="ready";main.removeCallbacks(cycle);discovery.stop();linkDiscovery.stop();render();
                android.util.Log.i("BraviaMobile","Approved BRAVIA Link control ready");
                if(trial!=null)trial.connected(true);
            });
        }
        running=worker.submit(()->{
            try{
                Identity identity=new Identity(prefs.getString("alias",""),prefs.getString("pin",""),false);
                try(SSLSocket s=HomeRoute.open(prefs,identity,target,6466,14000,remote,trial)){
                    if(id!=generation)return;socket=s;s.setSoTimeout(19000);
                    listen(id,s,target,remote,trial);
                }
            }catch(Exception e){
                if(id==generation)android.util.Log.w("BraviaConnection","Google TV channel closed: "+e.getClass().getSimpleName());
                post(id,()->{
                    socket=null;googleReady=false;googleFailed=true;
                    if(!linkOnly&&!linkPending)retryConnection(remote,trial);
                });
            }
        });
    }
    private void retryConnection(boolean remote,MobileCheck trial){
        if(trial!=null){trial.failed("Couldn’t reach the paired TV over mobile data. Automatic connection resumed.");return;}
        activity.link.stop();phase="retry";misses++;
        if(misses==1)browse();
        render();
        if(visible)main.postDelayed(retry,Math.min(6000,HomeRoute.enabled(prefs)&&!remote&&misses%2==1?350L:1300L*misses));
    }
    private static void send(SSLSocket s,Wire msg)throws IOException{
        synchronized(s){msg.send(s.getOutputStream());}
    }
    static void configure(SSLSocket s,int supported)throws IOException{
        Wire info=new Wire().put(3,1).put(4,"1").put(5,"atvremote").put(6,"3.0");
        send(s,new Wire().put(1,new Wire().put(1,supported).put(2,info)));
    }
    private void listen(int id,SSLSocket s,String target,boolean remote,MobileCheck trial)throws Exception{
        InputStream input=new BufferedInputStream(s.getInputStream());
        int features=FEATURES;
        while(id==generation){
            Wire packet=Wire.read(input);
            if(packet.has(1)){
                features=FEATURES & packet.child(1).num(1);
                configure(s,features);
            }
            if(packet.has(2))send(s,new Wire().put(2,new Wire().put(1,features)));
            if(packet.has(8))send(s,new Wire().put(9,new Wire().put(1,packet.child(8).num(1))));
            if(packet.has(20)){
                Wire msg=packet.child(20);Wire focus=msg.child(1);
                ime=focus.num(1);field=msg.child(2).num(1);
                String pkg=focus.string(12);
                if(!pkg.isEmpty())post(id,()->{app=pkg;render();});
            }
            if(packet.has(21)){
                Wire edit=packet.child(21);if(ime==0)ime=edit.num(1);if(field==0)field=edit.num(2);
            }
            if(packet.has(22))field=packet.child(22).child(2).num(1);
            if(packet.has(50)){
                Wire info=packet.child(50);int max=info.num(6),value=info.num(7);boolean mute=info.num(8)!=0;
                post(id,()->{volume=max>0?Math.min(100,Math.round(100f*value/max)):-1;muted=mute;render();});
            }
            if(packet.has(40)){
                boolean on=packet.child(40).num(1)!=0;
                post(id,()->{
                    if(trial==null)prefs.edit().putString("host",target).putBoolean("viaHome",remote).apply();
                    googleReady=true;linkOnly=false;
                    phase="ready";awake=on;if(visible)activity.link.ready(trial,remote,null);misses=0;main.removeCallbacks(cycle);discovery.stop();linkDiscovery.stop();render();
                    if(trial!=null)trial.connected(false);
                });
            }
        }
    }
    private void command(Wire msg){
        SSLSocket s=socket;int id=generation;
        if(s==null||!"ready".equals(phase)){activity.notifyUser("Waiting for your TV");return;}
        writer.execute(()->{
            if(id!=generation)return;
            try{send(s,msg);}catch(IOException e){close(s);}
        });
    }
    // One deliberate remote press. Never replay on reconnect or fall back to Accessibility.
    void previewOK(){
        if(!visible||linkOnly||!googleReady||!"ready".equals(phase)||socket==null){
            activity.notifyUser("Confirm screen sharing on the TV.");return;
        }
        SSLSocket current=socket;int id=generation;
        long when=android.os.SystemClock.elapsedRealtime();
        writer.execute(()->{
            if(id!=generation||current!=socket||android.os.SystemClock.elapsedRealtime()-when>500)return;
            try{send(current,new Wire().put(10,new Wire().put(1,23).put(2,3)));}
            catch(IOException e){close(current);}
        });
    }
    void key(int key,int direction){
        if(key<1 || key>304 || direction<1 || direction>3)return;
        if(linkOnly){
            if(direction!=2)linkKey(key);
            return;
        }
        command(new Wire().put(10,new Wire().put(1,key).put(2,direction)));
    }
    private void linkKey(int key){
        if((key==3||key==4||key>=19&&key<=23)&&!navigation){
            activity.notifyUser("Navigation needs Google TV or BRAVIA Link accessibility on the TV.");return;
        }
        String op="command",action="",arg="";
        switch(key){
            case 3:action="home";break;
            case 4:action="back";break;
            case 19:case 20:case 21:case 22:case 23:
                action="dpad";arg=new String[]{"up","down","left","right","ok"}[key-19];break;
            case 24:case 25:action="step";arg=key==24?"up":"down";break;
            case 26:op=awake?"standby":"wake";break;
            case 223:op="standby";break;
            case 224:op="wake";break;
            case 85:action="media";arg=playing?"pause":"play";break;
            case 89:case 90:action="media";arg=key==89?"rewind":"forward";break;
            case 164:action="mute";arg=muted?"0":"1";break;
            case 178:action="input";break;
            case 219:action="mic";break;
            default:activity.notifyUser("This button needs the Google TV connection.");return;
        }
        try{activity.link.request(new JSONObject().put("op",op).put("action",action).put("arg",arg).toString(),"");}
        catch(JSONException ignored){}
    }
    void openInstaller(String url){
        if(!paused()&&url.startsWith("http://")&&phase.equals("ready"))command(new Wire().put(90,new Wire().put(1,url)));
    }
    void launch(String uri){
        if(linkOnly){activity.notifyUser("This shortcut needs the Google TV connection.");return;}
        if(uri.startsWith("https://") && uri.length()<256)command(new Wire().put(90,new Wire().put(1,uri)));
    }
    void text(String value){
        if(linkOnly){activity.notifyUser("Typing needs the Google TV connection.");return;}
        if(value.isEmpty()||value.length()>500)return;
        int len=value.codePointCount(0,value.length());
        Wire item=new Wire().put(1,len).put(2,len).put(3,value);
        command(new Wire().put(21,new Wire().put(1,ime).put(2,field).put(3,new Wire().put(1,1).put(2,item))));
    }
}
