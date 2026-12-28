package com.tvcontrol.hub;

import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.*;
import java.io.*;
import java.util.Arrays;
import org.json.JSONObject;

/** Only the verified self-update can be read, via a temporary read grant to Android. */
public final class UpdateProvider extends ContentProvider {
    private static final Uri URI=Uri.parse("content://com.tvcontrol.hub.update/link.apk");
    private static final String MIME="application/vnd.android.package-archive";
    private static File file(Context c){return new File(c.getCacheDir(),"verified-link.apk");}
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri u){return URI.equals(u)?MIME:null;}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!URI.equals(u)||!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u,String[] cols,String where,String[] args,String sort){
        if(!URI.equals(u))return null;
        MatrixCursor row=new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE});
        row.addRow(new Object[]{"BRAVIA-Link.apk",file(getContext()).length()});return row;
    }
    @Override public Uri insert(Uri u,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String w,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String w,String[] args){throw new UnsupportedOperationException();}

    static synchronized JSONObject install(Context c,String owner,JSONObject q,DataInputStream in)throws Exception{
        int size=q.getInt("size");
        if(size<1||size>16*1024*1024)throw new IOException();
        File tmp=File.createTempFile("link-",".apk",c.getCacheDir());
        try{
            try(OutputStream dest=new FileOutputStream(tmp)){
                byte[] buffer=new byte[32768];
                while(size>0){int n=Math.min(size,buffer.length);in.readFully(buffer,0,n);dest.write(buffer,0,n);size-=n;}
            }
            PackageManager pm=c.getPackageManager();
            PackageInfo apk=pm.getPackageArchiveInfo(tmp.getPath(),PackageManager.GET_SIGNATURES);
            PackageInfo local=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
            if(apk==null||!local.packageName.equals(apk.packageName)||apk.signatures==null||apk.signatures.length==0||
                !Arrays.equals(local.signatures,apk.signatures)||apk.versionCode<local.versionCode||!Approval.valid(c,owner))
                return new JSONObject().put("error","Update rejected. Check the receiver version and signature.");
            if(!pm.canRequestPackageInstalls()){
                c.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return new JSONObject().put("message","Review installation access for BRAVIA Link on TV, then tap Update again.");
            }
            if(!tmp.renameTo(file(c)))throw new IOException();
            Intent install=new Intent(Intent.ACTION_VIEW).setDataAndType(URI,MIME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_GRANT_READ_URI_PERMISSION);
            for(ResolveInfo target:pm.queryIntentActivities(install,PackageManager.MATCH_SYSTEM_ONLY)){
                if(!target.activityInfo.packageName.contains("packageinstaller"))continue;
                install.setClassName(target.activityInfo.packageName,target.activityInfo.name);
                c.startActivity(install);
                return new JSONObject().put("message","Confirm the update on your TV. Wait for Link to reconnect.");
            }
            throw new IOException();
        }finally{tmp.delete();}
    }
}
