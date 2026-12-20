package com.disha.bike;

import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.ApplicationExitInfo;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Brings the bike link back when the phone stops the app while it is connected.
 *
 * While connected, a system alarm is kept REVIVE_MS ahead and pushed back every minute. It only goes
 * off once the app no longer runs (or is paused), and then starts the link again. MapsListener does
 * the same when Android restarts the notification reader, whichever comes first.
 */
public class LinkGuard extends BroadcastReceiver {
    private static final String ACTION = "com.disha.LINK_GUARD";
    private static final long REVIVE_MS = 120_000, PUSH_MS = 60_000;
    private static long armedAt;

    /** Called often while connected; moves the alarm about once a minute. */
    static void connected(Context c) {
        long now = SystemClock.elapsedRealtime();
        if (armedAt != 0 && now - armedAt < PUSH_MS) return;
        armedAt = now;
        try {
            c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    now + REVIVE_MS, PendingIntent.getBroadcast(c, 9,
                            new Intent(c, LinkGuard.class).setAction(ACTION),
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } catch (Exception e) {
            BikeService.log("Link guard alarm failed: " + e);
        }
    }

    /**
     * Starts the link again if it should be up and is not. Does nothing after Disconnect, with Ride
     * mode (Settings: keep connecting) off, or while the service is already connected or waiting.
     */
    public static void revive(Context c, String why) {
        if (BikeService.prefs(c).getBoolean("rideMode", true)) BikeService.autoStart(c, why);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (!ACTION.equals(i.getAction())) return;
        BikeService.initLog(c);
        armedAt = 0;
        if (BikeService.linked()) connected(c);   // only paused, still connected: keep guarding
        else revive(c, "app was stopped");
    }

    static void logLastExit(Context c) {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            List<ApplicationExitInfo> l = c.getSystemService(ActivityManager.class)
                    .getHistoricalProcessExitReasons(c.getPackageName(), 0, 1);
            if (l.isEmpty()) return;
            ApplicationExitInfo x = l.get(0);
            BikeService.log("Last run ended " + new SimpleDateFormat("d MMM HH:mm:ss", Locale.ENGLISH)
                    .format(new Date(x.getTimestamp())) + ": " + reason(x.getReason())
                    + ", importance " + x.getImportance()
                    + (x.getDescription() == null ? "" : " (" + x.getDescription() + ")"));
        } catch (Exception e) {
            BikeService.log("Last run: reason not available: " + e);
        }
    }

    private static String reason(int r) {
        switch (r) {
            case ApplicationExitInfo.REASON_EXIT_SELF: return "closed itself";
            case ApplicationExitInfo.REASON_SIGNALED: return "killed by a signal";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "low memory";
            case ApplicationExitInfo.REASON_CRASH: return "crash";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "native crash";
            case ApplicationExitInfo.REASON_ANR: return "not responding";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "used too much battery or memory";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "stopped by the user or the phone's app manager";
            default: return "reason " + r;
        }
    }
}
