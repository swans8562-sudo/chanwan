package com.chanwan.shiguang;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) return;
        try { ChanwanCoupleWidgetProvider.updateAllWidgets(context); } catch (Throwable ignoredW) {}
        try {
            Intent svc = new Intent(context, ChanwanPushService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(svc);
            } else {
                context.startService(svc);
            }
        } catch (Throwable ignored) {
            // Fallback wakeup alarm on strict Android 14/15 OEM boot restrictions
            try {
                Intent restartIntent = new Intent(context.getApplicationContext(), ChanwanPushService.class);
                int flags = PendingIntent.FLAG_ONE_SHOT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
                PendingIntent pi = PendingIntent.getService(context.getApplicationContext(), 7702, restartIntent, flags);
                AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
                if (am != null && pi != null) {
                    am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 8000L, pi);
                }
            } catch (Throwable ignored2) {}
        }
    }
}
