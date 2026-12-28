package com.tvcontrol.remote;
import android.content.*;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import org.json.JSONObject;
import java.io.*;

final class Transfer {
    private final MainActivity a;
    private volatile Link.Channel current;
    private volatile boolean cancelled,running;
    Transfer(MainActivity activity){a=activity;}
    void cancel(){cancelled=true;Link.Channel c=current;if(c!=null)c.close();}
    private void status(String text,boolean busy){
        a.runOnUiThread(()->a.emit("transferStatus",JSONObject.quote(text)+","+busy));
    }
    synchronized void send(Uri uri,String pin){
        if(running){a.notifyUser("A transfer is already running");return;}
        running=true;cancelled=false;
        new Thread(()->{
            try{
                status("Opening file…",true);
                ContentResolver resolver=a.getContentResolver();
                String name="attachment";long length=-1;
                try(Cursor c=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
                    if(c!=null&&c.moveToFirst()){
                        if(!c.isNull(0))name=c.getString(0);
                        if(!c.isNull(1))length=c.getLong(1);
                    }
                }
                SharedPreferences prefs=a.getSharedPreferences("native_google_tv",0);
                try(InputStream file=resolver.openInputStream(uri);Link.Channel ch=new Link.Channel(prefs,true)){
                    current=ch;
                    if(cancelled||file==null||!pin.equals(ch.fingerprint)||prefs.getBoolean("disconnected",false))throw new IOException();
                    ch.socket.setSoTimeout(30000);
                    byte[] header=new JSONObject().put("op","file").put("name",name).put("length",length).toString().getBytes("UTF-8");
                    ch.output.writeInt(header.length);ch.output.write(header);ch.output.flush();
                    if(ch.input.readInt()!=0x42525631)throw new IOException();
                    byte[] block=new byte[65536];long count=0,last=0;
                    for(int n;(n=file.read(block))!=-1;){
                        if(cancelled)throw new IOException();
                        if(n==0)continue;
                        ch.output.writeInt(n);ch.output.write(block,0,n);count+=n;
                        long now=android.os.SystemClock.elapsedRealtime();
                        if(now-last>350){last=now;status("Sending "+name+" · "+(length>0?count*100/length+"%":count/1024+" KB"),true);}
                    }
                    if(cancelled)throw new IOException();
                    ch.output.writeInt(0);ch.output.flush();
                    if(ch.input.readLong()!=count)throw new IOException();
                    status("Saved in TV Downloads / BRAVIA · "+name,false);
                }
            }catch(Exception e){status(cancelled?"Transfer cancelled":"Transfer not confirmed. Check TV storage and connection.",false);}
            finally{current=null;running=false;}
        },"Send to TV").start();
    }
}
