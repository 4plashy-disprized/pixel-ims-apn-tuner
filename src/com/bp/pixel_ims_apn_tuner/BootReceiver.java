package com.bp.pixel_ims_apn_tuner;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.telephony.CarrierConfigManager;
import android.telephony.SubscriptionManager;
import android.util.Log;

/**
 * Schedules {@link BootReapplyJobService} on `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, and SIM
 * hot-swap / eSIM switch (`CARRIER_CONFIG_CHANGED`) so CarrierConfig overrides are automatically
 * replayed or cleaned up over Wi-Fi (including Wireless Debugging recovery via `adb_wifi_enabled`).
 */
public class BootReceiver extends BroadcastReceiver {

    static final String CHANNEL = "boot_status";
    static final int NOTIF_ID = 43;

    @Override
    public void onReceive(final Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        boolean isBoot = Intent.ACTION_BOOT_COMPLETED.equals(action);
        boolean isPkgReplaced = Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        boolean isCarrierCfg = CarrierConfigManager.ACTION_CARRIER_CONFIG_CHANGED.equals(action);
        if (!isBoot && !isPkgReplaced && !isCarrierCfg) return;

        if (isCarrierCfg) {
            int subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID);
            if (subId <= 0 || subId == Integer.MAX_VALUE) return;
            if (MainActivity.isActiveInForeground() || Config.isApplyInFlight(context)) return;
            if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            try {
                SubscriptionManager sm = context.getSystemService(SubscriptionManager.class);
                if (sm != null) {
                    android.telephony.SubscriptionInfo si = sm.getActiveSubscriptionInfo(subId);
                    if (si != null && Config.isNonTerrestrialSim(si)) return;
                }
            } catch (Throwable ignored) {}
            Config.migratePrefsIfNeeded(context);
            SharedPreferences p = Config.prefs(context);
            Config.Baseline bl = Config.readBaseline(context, subId);
            boolean needForeignCleanup = bl.foreignOverride;
            boolean needSimReapply = !bl.hasOverride
                    && p.getBoolean(Config.K_BOOT, false)
                    && p.getBoolean(Config.keyOn(subId), false);
            if (!needForeignCleanup && !needSimReapply) return;

            long now = SystemClock.elapsedRealtime();
            long minInterval = ApplyMode.isDetached() ? 15_000L : 4_000L;
            long prev = p.getLong(Config.keyLastAutoSwapElapsed(subId), 0L);
            if (prev > 0L && now >= prev && (now - prev) < minInterval) {
                return;
            }
            p.edit().putLong(Config.keyLastAutoSwapElapsed(subId), now).apply();
            if (!Config.isForceReapplyPending(context)) {
                boolean isSwap = needForeignCleanup
                        || Config.isBootAlreadyApplied(context)
                        || now >= 120_000L;
                Config.setReapplyTrigger(context, isSwap ? Config.TRIGGER_SWAP : Config.TRIGGER_BOOT);
            }
            Config.clearAttentionNotified(context);
            Log.i(VolteInstrumentation.TAG, "CARRIER_CONFIG_CHANGED subId=" + subId
                    + " (foreignOverride=" + needForeignCleanup + ", reapply=" + needSimReapply
                    + "): scheduling Wi-Fi SIM reconcile job");
            BootReapplyJobService.schedule(context);
            return;
        }

        Config.migratePrefsIfNeeded(context);
        if (!Config.prefs(context).getBoolean(Config.K_BOOT, false)) return;
        if (!Config.hasAnyEnabledSimPref(context)) return;

        if (isPkgReplaced) {
            Config.setForceReapply(context, true);
            Config.setReapplyTrigger(context, Config.TRIGGER_UPDATE);
            Config.clearAttentionNotified(context);
            Log.i(VolteInstrumentation.TAG, "MY_PACKAGE_REPLACED received: scheduling Wi-Fi upgrade reapply job");
        } else {
            if (Config.isBootAlreadyApplied(context)) return;
            Config.setReapplyTrigger(context, Config.TRIGGER_BOOT);
            Log.i(VolteInstrumentation.TAG, "BOOT_COMPLETED received: scheduling Wi-Fi boot reapply job");
        }
        BootReapplyJobService.schedule(context);
    }

    static void notifyBoot(Context ctx, String title, String text) {
        notifyStatus(ctx, title, text, false);
    }

    static void notifyStatus(Context ctx, String title, String text, boolean ongoing) {
        try {
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, L.s(ctx, R.string.boot_notif_channel), NotificationManager.IMPORTANCE_DEFAULT);
            nm.createNotificationChannel(ch);

            Intent open = new Intent(ctx, MainActivity.class)
                    .setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification.Builder b = new Notification.Builder(ctx, CHANNEL)
                    .setSmallIcon(ongoing
                            ? android.R.drawable.stat_notify_sync
                            : android.R.drawable.ic_dialog_info)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(pi)
                    .setOngoing(ongoing)
                    .setAutoCancel(!ongoing);
            if (ongoing) {
                b.setProgress(0, 0, true);
            }
            nm.notify(NOTIF_ID, b.build());
        } catch (Throwable t) {
            Log.w(VolteInstrumentation.TAG, "notifyStatus failed: " + t.getMessage());
        }
    }
}
