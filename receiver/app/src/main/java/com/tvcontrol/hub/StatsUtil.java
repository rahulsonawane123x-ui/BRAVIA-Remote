package com.tvcontrol.hub;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Process;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Collects real TV runtime and per-app usage statistics from Android UsageStatsManager. */
final class StatsUtil {

    static final class AppStat {
        final String pkg;
        final String label;
        final long fgMs;

        AppStat(String pkg, String label, long fgMs) {
            this.pkg = pkg;
            this.label = label;
            this.fgMs = fgMs;
        }
    }

    static final class Summary {
        final long totalMs;
        final List<AppStat> topApps;

        Summary(long totalMs, List<AppStat> topApps) {
            this.totalMs = totalMs;
            this.topApps = topApps;
        }
    }

    private StatsUtil() {}

    static boolean hasUsageAccess(Context ctx) {
        AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
        if (ops == null) return false;
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), ctx.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    static Summary today(Context ctx) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return range(ctx, cal.getTimeInMillis(), System.currentTimeMillis());
    }

    static Summary last7Days(Context ctx) {
        long now = System.currentTimeMillis();
        return range(ctx, now - 7L * 24L * 60L * 60L * 1000L, now);
    }

    private static Summary range(Context ctx, long startMs, long endMs) {
        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return new Summary(0L, Collections.emptyList());
        List<UsageStats> raw = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs);
        if (raw == null || raw.isEmpty()) return new Summary(0L, Collections.emptyList());

        Map<String, Long> totals = new HashMap<>();
        String self = ctx.getPackageName();
        for (UsageStats s : raw) {
            if (s == null || s.getTotalTimeInForeground() < 5000L) continue;
            String pkg = s.getPackageName();
            if (pkg.equals(self) || pkg.equals("com.gathin.tvhome")
                    || pkg.equals("android") || pkg.equals("com.android.systemui")) continue;
            long prev = totals.getOrDefault(pkg, 0L);
            totals.put(pkg, prev + s.getTotalTimeInForeground());
        }

        PackageManager pm = ctx.getPackageManager();
        List<AppStat> list = new ArrayList<>();
        long grand = 0L;
        for (Map.Entry<String, Long> e : totals.entrySet()) {
            long ms = e.getValue();
            grand += ms;
            list.add(new AppStat(e.getKey(), appLabel(pm, e.getKey()), ms));
        }
        Collections.sort(list, (a, b) -> Long.compare(b.fgMs, a.fgMs));
        return new Summary(grand, list);
    }

    static String formatDuration(long ms) {
        if (ms == 0) return "0 min";
        long totalMin = Math.max(0L, ms / 60_000L);
        long h = totalMin / 60L;
        long m = totalMin % 60L;
        if (h > 0) return String.format(Locale.US, "%dh %dm", h, m);
        if (m > 0) return m + " min";
        return "< 1 min";
    }

    static String appLabel(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (Throwable ignored) {
            return pkg;
        }
    }
}
