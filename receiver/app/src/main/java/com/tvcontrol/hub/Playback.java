package com.tvcontrol.hub;

import android.content.*;
import android.media.*;
import android.media.session.*;
import android.service.notification.NotificationListenerService;
import org.json.JSONObject;

public class Playback extends NotificationListenerService {
    private static MediaController active(Context c) {
        MediaController first=null;
        for(MediaController m:c.getSystemService(MediaSessionManager.class).getActiveSessions(new ComponentName(c,Playback.class))){
            PlaybackState state=m.getPlaybackState();
            if(state!=null && state.getState()==PlaybackState.STATE_PLAYING) return m;
            if(first==null) first=m;
        }
        return first;
    }
    static void describe(Context c,JSONObject o) throws Exception {
        try {
            MediaController m=active(c);
            o.put("access",true);
            if(m==null) return;
            MediaMetadata data=m.getMetadata();
            CharSequence title=data==null?null:data.getDescription().getTitle();
            PlaybackState state=m.getPlaybackState();
            o.put("title",title==null?"Title unknown":title.toString());
            o.put("playing",state!=null && state.getState()==PlaybackState.STATE_PLAYING);
            String pkg=m.getPackageName();
            o.put("source",pkg);
            try { o.put("source",c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg,0)).toString()); }
            catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        } catch(RuntimeException denied){o.put("access",false);}
    }
    static boolean control(Context c,String action){
        try {
            MediaController m=active(c);
            if(m==null) return false;
            MediaController.TransportControls t=m.getTransportControls();
            PlaybackState state=m.getPlaybackState();
            long flags=state==null?0:state.getActions();
            switch(action){
                case "play": if((flags&PlaybackState.ACTION_PLAY)==0)return false; t.play();break;
                case "pause": if((flags&PlaybackState.ACTION_PAUSE)==0)return false; t.pause();break;
                case "stop": if((flags&PlaybackState.ACTION_STOP)==0)return false; t.stop();break;
                case "rewind": if((flags&PlaybackState.ACTION_REWIND)==0)return false; t.rewind();break;
                case "forward": if((flags&PlaybackState.ACTION_FAST_FORWARD)==0)return false; t.fastForward();break;
                default:return false;
            }
            return true;
        } catch(RuntimeException e){return false;}
    }
}
