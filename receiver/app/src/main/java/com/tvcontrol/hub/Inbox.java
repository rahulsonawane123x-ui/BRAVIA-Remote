package com.tvcontrol.hub;
import android.content.*;
import android.provider.MediaStore;
import android.net.Uri;
import java.io.*;
import org.json.JSONObject;

final class Inbox {
    static synchronized void receive(Context c,String key,JSONObject q,DataInputStream in,DataOutputStream out)throws Exception{
        if(android.os.Build.VERSION.SDK_INT<29)throw new IOException();
        String name=q.getString("name").replaceAll("[\\p{Cntrl}\\p{Cf}/\\\\:*?\"<>|]","_").replaceFirst("^[. ]+","").trim();
        if(name.isEmpty()||name.getBytes("UTF-8").length>220)throw new IOException();
        long expected=q.optLong("length",-1);
        long limit=c.getFilesDir().getUsableSpace()-128L*1024*1024;
        if(limit<0||expected>limit)throw new IOException();
        ContentResolver resolver=c.getContentResolver();
        ContentValues v=new ContentValues();
        v.put("_display_name",name);
        v.put("relative_path",android.os.Environment.DIRECTORY_DOWNLOADS+"/BRAVIA/");
        String type=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(name.lastIndexOf('.')+1).toLowerCase(java.util.Locale.ROOT));
        v.put("mime_type",type==null?"application/octet-stream":type);
        v.put("is_pending",1);
        Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
        if(uri==null)throw new IOException();
        boolean published=false;
        try{
            long count=0;
            try(OutputStream file=resolver.openOutputStream(uri)){
                if(file==null)throw new IOException();
                out.writeInt(0x42525631);out.flush();
                byte[] block=new byte[65536];
                for(int n;(n=in.readInt())!=0;){
                    if(n<0||n>block.length||(count+=n)>limit||!Approval.valid(c,key))throw new IOException();
                    in.readFully(block,0,n);file.write(block,0,n);
                }
                if((expected>=0&&expected!=count)||!Approval.valid(c,key))throw new IOException();
            }
            v.clear();v.put("is_pending",0);
            if(resolver.update(uri,v,null,null)!=1)throw new IOException();
            published=true;out.writeLong(count);out.flush();
        }finally{if(!published)resolver.delete(uri,null,null);}
    }
}
