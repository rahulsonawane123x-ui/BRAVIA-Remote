package com.tvcontrol.hub;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.text.TextUtils;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Shared settings store for TV Control (wallpapers, parental PIN, limits, pairing code). */
final class HubPrefs {

    static final String ACTION_APPLY_WALLPAPERS = "com.gathin.tvhome.ACTION_APPLY_WALLPAPERS";
    static final String ACTION_SLEEP_TV = "com.gathin.tvhome.ACTION_SLEEP_TV";
    static final String ACTION_ADULT_MODE = "com.tvcontrol.hub.ACTION_ADULT_MODE";
    static final String PERM_BRIDGE = "com.gathin.tvhome.permission.RECORD_WATCH";

    private static final String PREFS = "tv_control_prefs";

    private HubPrefs() {}

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // --- Parental PIN (salted SHA-256; never stored in plaintext) ---
    static boolean hasPin(Context ctx) {
        return !TextUtils.isEmpty(prefs(ctx).getString("pin_hash", ""));
    }

    static void setPin(Context ctx, String pin) {
        if (pin == null || pin.length() < 4) return;
        byte[] saltBytes = new byte[8];
        new SecureRandom().nextBytes(saltBytes);
        String salt = hex(saltBytes);
        prefs(ctx).edit()
                .putString("pin_salt", salt)
                .putString("pin_hash", sha256(salt + ":" + pin))
                .apply();
    }

    static boolean checkPin(Context ctx, String pin) {
        if (!hasPin(ctx)) return true;
        String salt = prefs(ctx).getString("pin_salt", "");
        String expected = prefs(ctx).getString("pin_hash", "");
        return !TextUtils.isEmpty(expected) && expected.equals(sha256(salt + ":" + pin));
    }

    // --- Wallpapers ---
    static String sourceFolder(Context ctx) {
        File def = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "TVWallpapers");
        if (!def.exists()) def.mkdirs();
        return prefs(ctx).getString("wp_folder", def.getAbsolutePath());
    }

    static void setSourceFolder(Context ctx, String path) {
        prefs(ctx).edit().putString("wp_folder", path).apply();
    }

    static int rotationMinutes(Context ctx) {
        return prefs(ctx).getInt("wp_rotation_mins", 30);
    }

    static void setRotationMinutes(Context ctx, int mins) {
        prefs(ctx).edit().putInt("wp_rotation_mins", Math.max(0, Math.min(1440, mins))).apply();
    }

    static int dimPercent(Context ctx) {
        return prefs(ctx).getInt("wp_dim", 25);
    }

    static void setDimPercent(Context ctx, int dim) {
        prefs(ctx).edit().putInt("wp_dim", Math.max(0, Math.min(75, dim))).apply();
    }

    static boolean shuffle(Context ctx) {
        return prefs(ctx).getBoolean("wp_shuffle", true);
    }

    static void setShuffle(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("wp_shuffle", on).apply();
    }

    static boolean enabled(Context ctx) {
        return prefs(ctx).getBoolean("wp_enabled", true);
    }

    static void setEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("wp_enabled", on).apply();
    }

    // --- Parental Controls ---
    static boolean adultGuard(Context ctx) {
        return prefs(ctx).getBoolean("adult_guard", false);
    }

    static void setAdultGuard(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("adult_guard", on).apply();
    }

    static int dailyLimitMinutes(Context ctx) {
        return prefs(ctx).getInt("daily_limit_mins", 0);
    }

    static void setDailyLimitMinutes(Context ctx, int mins) {
        prefs(ctx).edit().putInt("daily_limit_mins", Math.max(0, mins)).apply();
    }

    static long sleepDeadlineMs(Context ctx) {
        return prefs(ctx).getLong("sleep_deadline_ms", 0L);
    }

    static void setSleepDeadlineMs(Context ctx, long ms) {
        prefs(ctx).edit().putLong("sleep_deadline_ms", ms).apply();
    }

    static Set<String> lockedPackages(Context ctx) {
        Set<String> s = prefs(ctx).getStringSet("locked_pkgs", null);
        return s == null ? Collections.emptySet() : new HashSet<>(s);
    }

    static void setLockedPackage(Context ctx, String pkg, boolean locked) {
        Set<String> next = new HashSet<>(lockedPackages(ctx));
        if (locked) next.add(pkg); else next.remove(pkg);
        prefs(ctx).edit().putStringSet("locked_pkgs", next).apply();
    }

    static boolean isTempUnlocked(Context ctx, String pkg) {
        long until = prefs(ctx).getLong("unlock_" + pkg, 0L);
        return System.currentTimeMillis() < until;
    }

    static void tempUnlock(Context ctx, String pkg, long durationMs) {
        prefs(ctx).edit().putLong("unlock_" + pkg, System.currentTimeMillis() + durationMs).apply();
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return "";
        }
    }

    private static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
