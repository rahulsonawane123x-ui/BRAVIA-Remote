package com.tvcontrol.hub;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.net.Uri;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Imports wallpapers from a TV/USB folder or phone uploads, crops them precisely to 16:9 (1920x1080)
 * with EXIF rotation support and zero stretching, and syncs them directly to the Home launcher.
 */
final class WallpaperManagerUtil {

    static final int TV_W = 1920;
    static final int TV_H = 1080;

    private WallpaperManagerUtil() {}

    static File outputDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), "wallpapers");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static List<File> savedWallpapers(Context ctx) {
        File[] files = outputDir(ctx).listFiles((dir, name) -> isImage(name));
        if (files == null || files.length == 0) return Collections.emptyList();
        List<File> list = new ArrayList<>(Arrays.asList(files));
        Collections.sort(list, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return list;
    }

    static boolean isImage(String name) {
        if (name == null) return false;
        String l = name.toLowerCase(Locale.US);
        return l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png") || l.endsWith(".webp");
    }

    /** Imports every image from the chosen TV/USB folder and crops each to exact 16:9 (1920x1080). */
    static int importFromFolder(Context ctx, File folder) {
        if (folder == null || !folder.isDirectory()) return 0;
        File[] src = folder.listFiles((d, name) -> isImage(name));
        if (src == null || src.length == 0) return 0;
        Arrays.sort(src, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        File outDir = outputDir(ctx);
        long batch=System.currentTimeMillis();
        int saved = 0;
        int idx = 1;
        for (File f : src) {
            if (saved >= 24) break;
            String outName = String.format(Locale.US, "wp_%d_%02d.jpg", batch,idx++);
            if (saveFitted16x9(f, new File(outDir, outName))) {
                saved++;
            }
        }
        return saved;
    }

    /** Saves a single uploaded image (from phone web panel) fitted cleanly to 1920x1080 JPEG. */
    static synchronized File saveUpload(Context ctx, InputStream in, String originalName) {
        try {
            File tmp = new File(ctx.getCacheDir(), "upload_tmp_" + System.currentTimeMillis() + ".img");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                long total = 0;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > 20L * 1024 * 1024) throw new IllegalStateException("File too large");
                    fos.write(buf, 0, n);
                }
            }
            String safe = "phone_" + System.currentTimeMillis() + ".jpg";
            File dst = new File(outputDir(ctx), safe);
            boolean ok = saveFitted16x9(tmp, dst);
            tmp.delete();
            if(ok){
                for(File existing:savedWallpapers(ctx)){
                    if(existing.equals(dst)||existing.length()!=dst.length())continue;
                    if(sameBytes(existing,dst)){dst.delete();return existing;}
                }
            }
            return ok ? dst : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean sameBytes(File first,File second) throws java.io.IOException {
        try(InputStream a=new java.io.BufferedInputStream(new java.io.FileInputStream(first));
            InputStream b=new java.io.BufferedInputStream(new java.io.FileInputStream(second))){
            int x,y;
            do{x=a.read();y=b.read();if(x!=y)return false;}while(x!=-1);
            return true;
        }
    }

    static boolean deleteWallpaper(Context ctx, String name) {
        if (name == null || name.contains("/") || name.contains("\\") || name.contains("..")) return false;
        File f = new File(outputDir(ctx), name);
        return f.exists() && f.delete();
    }

    static boolean saveFitted16x9(File src, File dst) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(src.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;

            int sample = 1;
            while (((bounds.outWidth / (sample * 2)) >= TV_W && (bounds.outHeight / (sample * 2)) >= TV_H)
                    || (long)(bounds.outWidth/sample)*(bounds.outHeight/sample)>8300000L) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap decoded = BitmapFactory.decodeFile(src.getAbsolutePath(), opts);
            if (decoded == null) return false;

            int rot = readExifRotation(src);
            if (rot != 0) {
                Matrix m = new Matrix();
                m.postRotate(rot);
                Bitmap rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), m, true);
                if (rotated != decoded) decoded.recycle();
                decoded = rotated;
            }

            // Center-crop to exact 16:9 ratio, never stretch!
            float targetRatio = (float) TV_W / TV_H;
            int sw = decoded.getWidth();
            int sh = decoded.getHeight();
            float srcRatio = (float) sw / sh;
            Rect srcRect;
            if (srcRatio > targetRatio) {
                int cropW = Math.round(sh * targetRatio);
                int left = (sw - cropW) / 2;
                srcRect = new Rect(left, 0, left + cropW, sh);
            } else {
                int cropH = Math.round(sw / targetRatio);
                int top = Math.max(0, (sh - cropH) / 3); // gently favor upper third (faces/horizon)
                if (top + cropH > sh) top = sh - cropH;
                srcRect = new Rect(0, top, sw, top + cropH);
            }

            Bitmap out = Bitmap.createBitmap(TV_W, TV_H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(decoded, srcRect, new Rect(0, 0, TV_W, TV_H), p);
            decoded.recycle();

            try (FileOutputStream fos = new FileOutputStream(dst)) {
                out.compress(Bitmap.CompressFormat.JPEG, 85, fos);
            }
            out.recycle();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int readExifRotation(File f) {
        try {
            ExifInterface ex = new ExifInterface(f.getAbsolutePath());
            int o = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (o == ExifInterface.ORIENTATION_ROTATE_90) return 90;
            if (o == ExifInterface.ORIENTATION_ROTATE_180) return 180;
            if (o == ExifInterface.ORIENTATION_ROTATE_270) return 270;
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static void clearOld(File dir) {
        File[] files = dir.listFiles((d, n) -> n.startsWith("wp_") && isImage(n));
        if (files != null) for (File f : files) f.delete();
    }

    /** Pushes cropped wallpapers + rotation/dim settings live to com.gathin.tvhome. */
    static int pushToLauncher(Context ctx, String pickFilename, boolean advanceNext) {
        List<File> list = savedWallpapers(ctx);
        boolean on = HubPrefs.enabled(ctx) && !list.isEmpty();

        ArrayList<String> names = new ArrayList<>();
        ArrayList<Uri> uris = new ArrayList<>();
        for (File f : list) {
            names.add(f.getName());
            uris.add(Uri.parse("content://com.tvcontrol.hub.files/" + f.getName()));
        }

        try {
            JSONObject cfg = new JSONObject();
            cfg.put("wallpaper", on);
            cfg.put("wallpaper_dim", HubPrefs.dimPercent(ctx));
            cfg.put("wallpaper_rotation_minutes", HubPrefs.rotationMinutes(ctx));
            cfg.put("wallpaper_order", HubPrefs.shuffle(ctx) ? "shuffle" : "sequential");
            cfg.put("wallpaper_true_color", true);

            Intent i = new Intent(HubPrefs.ACTION_APPLY_WALLPAPERS);
            i.setPackage("com.gathin.tvhome");
            i.putExtra("config_json", cfg.toString());
            i.putStringArrayListExtra("names", names);
            i.putParcelableArrayListExtra("uris", uris);
            if (pickFilename != null) i.putExtra("pick", pickFilename);
            i.putExtra("advance", advanceNext);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.sendBroadcast(i, HubPrefs.PERM_BRIDGE);
        } catch (Throwable ignored) {
        }
        return list.size();
    }
}
