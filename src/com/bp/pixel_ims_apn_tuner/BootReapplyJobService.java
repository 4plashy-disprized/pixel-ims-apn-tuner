package com.bp.pixel_ims_apn_tuner;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.telecom.TelecomManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * Background JobService constrained to {@link NetworkCapabilities#TRANSPORT_WIFI}.
 *
 * <ul>
 *   <li>If the phone reboots outdoors without Wi-Fi, JobScheduler keeps this job pending with
 *       zero battery drain and triggers {@link #onStartJob} automatically once Wi-Fi connects.</li>
 *   <li>If Wireless Debugging (`adbd`) is stuck after reboot despite `adb_wifi_enabled == 1`,
 *       {@link Adb#check} automatically invokes {@link Adb#recoverWirelessDebugging} to restart
 *       the TLS server on trusted Wi-Fi networks.</li>
 *   <li>Applies synchronously in-place on both Android 12–13 ({@link ShellApplier} via `app_process`)
 *       and Android 14–17+ ({@link VolteInstrumentation} via `am instrument --no-restart`) without
 *       killing or restarting {@link MainActivity}.</li>
 * </ul>
 */
public class BootReapplyJobService extends JobService {

    public static final int JOB_ID = 4301;

    private volatile boolean cancelled = false;
    private Thread worker;

    public static void schedule(Context context) {
        try {
            Context app = context.getApplicationContext();
            JobScheduler js = app.getSystemService(JobScheduler.class);
            if (js == null) return;
            if (js.getPendingJob(JOB_ID) != null) return;

            ComponentName cn = new ComponentName(app, BootReapplyJobService.class);
            JobInfo.Builder b = new JobInfo.Builder(JOB_ID, cn)
                    .setBackoffCriteria(20_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL);

            try {
                NetworkRequest wifiReq = new NetworkRequest.Builder()
                        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                        .build();
                b.setRequiredNetwork(wifiReq);
                js.schedule(b.build());
            } catch (Throwable fallbackErr) {
                Log.w(VolteInstrumentation.TAG, "Custom Wi-Fi NetworkRequest rejected, falling back to UNMETERED", fallbackErr);
                JobInfo fallback = new JobInfo.Builder(JOB_ID, cn)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                        .setBackoffCriteria(20_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                        .build();
                js.schedule(fallback);
            }
        } catch (Throwable t) {
            Log.e(VolteInstrumentation.TAG, "Failed to schedule BootReapplyJobService", t);
        }
    }

    public static void cancel(Context context) {
        try {
            JobScheduler js = context.getApplicationContext().getSystemService(JobScheduler.class);
            if (js != null) js.cancel(JOB_ID);
        } catch (Throwable ignored) {}
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        final Context app = getApplicationContext();
        Config.migratePrefsIfNeeded(app);
        final SharedPreferences prefs = Config.prefs(app);
        final boolean optBoot = prefs.getBoolean(Config.K_BOOT, false);
        final boolean forceReapply = Config.isForceReapplyPending(app);
        final boolean osBuildChanged = Config.isOsBuildChanged(app);
        if (Config.isBootAlreadyApplied(app) && !forceReapply && !osBuildChanged
                && !hasPendingSwapWork(app, optBoot)) {
            return false;
        }
        if (!optBoot && !hasForeignOverrideOnActiveSim(app)) {
            return false;
        }

        cancelled = false;
        worker = new Thread(new Runnable() {
            @Override public void run() {
                boolean needsReschedule = false;
                boolean adbReady = false;
                try {
                    if (!Adb.isWifiConnected(app)) {
                        Log.d(VolteInstrumentation.TAG, "BootReapplyJobService: Wi-Fi not active yet, rescheduling");
                        needsReschedule = true;
                        return;
                    }
                    if (isCallActive(app)) {
                        Log.i(VolteInstrumentation.TAG, "BootReapplyJobService: call active, deferring reapply");
                        needsReschedule = true;
                        return;
                    }

                    // Wait up to 20s for active SIM subscriptions to finish initializing
                    List<SubscriptionInfo> activeSims = waitForActiveSims(app, 20_000L);
                    if (cancelled) {
                        needsReschedule = true;
                        return;
                    }
                    if (activeSims.isEmpty()) {
                        if (optBoot && Config.hasAnyEnabledSimPref(app)) {
                            // SIM may still be PIN-locked right after boot; retry with backoff
                            Log.d(VolteInstrumentation.TAG, "BootReapplyJobService: no active SIMs yet, rescheduling");
                            needsReschedule = true;
                        }
                        return;
                    }

                    SharedPreferences pp = Config.prefs(app);
                    boolean curOptBoot = pp.getBoolean(Config.K_BOOT, false);
                    boolean curForce = Config.isForceReapplyPending(app);
                    boolean curOsChanged = Config.isOsBuildChanged(app);
                    List<SubscriptionInfo> toApply = new ArrayList<>();
                    List<SubscriptionInfo> toClean = new ArrayList<>();
                    for (SubscriptionInfo si : activeSims) {
                        int sub = si.getSubscriptionId();
                        Config.Baseline bl = Config.readBaseline(app, sub);
                        boolean wantApply = curOptBoot && pp.getBoolean(Config.keyOn(sub), false)
                                && (curForce || curOsChanged || !bl.hasOverride);
                        if (wantApply) {
                            toApply.add(si);
                        } else if (bl.foreignOverride) {
                            toClean.add(si);
                        }
                    }

                    if (toApply.isEmpty() && toClean.isEmpty()) {
                        Config.setForceReapply(app, false);
                        Config.markOsBuildHandled(app);
                        Config.markBootApplied(app);
                        return;
                    }

                    String trigger = curForce ? Config.TRIGGER_UPDATE : Config.getReapplyTrigger(app);
                    if (!curForce && !toClean.isEmpty()) {
                        trigger = Config.TRIGGER_SWAP;
                    }

                    // Probe local ADB (Adb.exec automatically wakes/recovers Wireless Debugging via WRITE_SECURE_SETTINGS)
                    for (int i = 0; i < 3 && !cancelled; i++) {
                        if (!Adb.isWifiConnected(app)) {
                            needsReschedule = true;
                            return;
                        }
                        if (Adb.check(app)) {
                            adbReady = true;
                            break;
                        }
                        if (i < 2) {
                            Thread.sleep(4000L);
                        }
                    }

                    if (!adbReady) {
                        if ((!toApply.isEmpty() || !toClean.isEmpty())
                                && Adb.isWifiConnected(app) && !Config.isBootAttentionNotified(app)) {
                            Config.markBootAttentionNotified(app);
                            BootReceiver.notifyBoot(app,
                                    L.s(app, Config.failTitleResForTrigger(trigger)),
                                    L.s(app, R.string.boot_notif_no_adb));
                        }
                        // Keep rescheduling so connecting to a trusted Wi-Fi or enabling Wireless Debugging auto-applies
                        needsReschedule = true;
                        return;
                    }

                    Broker.grantSelfPermissions(app);

                    if (isCallActive(app)) {
                        Log.i(VolteInstrumentation.TAG, "BootReapplyJobService: call became active, deferring reapply");
                        needsReschedule = true;
                        return;
                    }

                    StringBuilder body = new StringBuilder();
                    boolean allOk = true;
                    boolean anyApplied = false;
                    for (SubscriptionInfo si : toClean) {
                        if (cancelled) {
                            needsReschedule = true;
                            return;
                        }
                        int sub = si.getSubscriptionId();
                        if (!Config.readBaseline(app, sub).foreignOverride) {
                            // Foreground MainActivity already reconciled this slot
                            continue;
                        }
                        int slot = ImsQueryTool.resolveSlot(app, sub, si.getSimSlotIndex());
                        CharSequence name = si.getDisplayName();
                        if (name == null || name.length() == 0) name = si.getCarrierName();
                        if (name == null || name.length() == 0) name = "sub " + sub;

                        Broker.Result r = Broker.cleanStaleOverride(app, sub, slot);
                        Log.i(VolteInstrumentation.TAG,
                                "Cleaned foreign slot override for sub=" + sub + " -> " + r.ok + " " + r.text);
                        if (!r.ok) allOk = false;
                        if (body.length() > 0) body.append('\n');
                        String label = slot >= 0 ? ("SIM " + (slot + 1) + " (" + name + ")") : String.valueOf(name);
                        body.append(label).append(": ").append(r.text);
                    }

                    for (SubscriptionInfo si : toApply) {
                        if (cancelled) {
                            needsReschedule = true;
                            return;
                        }
                        int sub = si.getSubscriptionId();
                        Config.Baseline freshBl = Config.readBaseline(app, sub);
                        if (!curForce && !curOsChanged && freshBl.hasOverride && !freshBl.foreignOverride) {
                            // Foreground MainActivity already applied this SIM's profile
                            continue;
                        }
                        int slot = ImsQueryTool.resolveSlot(app, sub, si.getSimSlotIndex());
                        CharSequence name = si.getDisplayName();
                        if (name == null || name.length() == 0) name = si.getCarrierName();
                        if (name == null || name.length() == 0) name = "sub " + sub;

                        // On normal boot/swap, APNs are already persistent in telephony.db (`FALSE`).
                        // When `Build.ID` changed across an OS OTA / dirty flash (`curOsChanged`),
                        // TelephonyProvider re-imports factory `apns-conf.xml` rows alongside `edited=1`
                        // rows, so pass `null` to re-provision & deduplicate APNs per `opt_apn_<subId>`.
                        Boolean bootApnOverride = curOsChanged ? null : Boolean.FALSE;
                        Broker.Result r = Broker.apply(app, sub, slot, true, bootApnOverride);
                        anyApplied = true;
                        Log.i(VolteInstrumentation.TAG,
                                "Boot/swap replay sub=" + sub + " -> " + r.ok + " " + r.text);
                        if (!r.ok) allOk = false;
                        if (body.length() > 0) body.append('\n');
                        String label = slot >= 0 ? ("SIM " + (slot + 1) + " (" + name + ")") : String.valueOf(name);
                        body.append(label).append(": ").append(r.text);
                    }

                    if (allOk) {
                        Config.setForceReapply(app, false);
                        Config.markOsBuildHandled(app);
                        Config.markBootApplied(app);
                    } else {
                        needsReschedule = true;
                    }
                    if (body.length() == 0) {
                        return;
                    }
                    int titleRes;
                    if (!allOk) {
                        titleRes = Config.failTitleResForTrigger(trigger);
                    } else if (anyApplied) {
                        titleRes = Config.okTitleResForTrigger(trigger);
                    } else {
                        titleRes = R.string.swap_notif_title_clean;
                    }
                    BootReceiver.notifyBoot(app, L.s(app, titleRes), body.toString());
                } catch (Throwable t) {
                    Log.e(VolteInstrumentation.TAG, "BootReapplyJobService failed", t);
                    needsReschedule = true;
                } finally {
                    boolean canAutoSuspend = !needsReschedule
                            || (adbReady && Adb.canWakeWirelessDebugging(app));
                    if (canAutoSuspend && !MainActivity.isActiveInForeground()
                            && Config.prefs(app).getBoolean(Config.K_AUTO_STOP_ADB, false)) {
                        Adb.setKeepAlive(false);
                        Adb.suspendWirelessDebugging(app);
                    } else {
                        Adb.closeIfNotKeepAlive();
                    }
                    jobFinished(params, needsReschedule);
                }
            }
        }, "boot-reapply-job");
        worker.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        cancelled = true;
        Thread w = worker;
        if (w != null) w.interrupt();
        Context app = getApplicationContext();
        boolean optBoot = Config.prefs(app).getBoolean(Config.K_BOOT, false);
        // Reschedule if Wi-Fi dropped before boot/update/swap work finished
        return !Config.isBootAlreadyApplied(app)
                || Config.isForceReapplyPending(app)
                || Config.isOsBuildChanged(app)
                || hasPendingSwapWork(app, optBoot);
    }

    private static boolean isCallActive(Context app) {
        try {
            AudioManager am = app.getSystemService(AudioManager.class);
            if (am != null) {
                int mode = am.getMode();
                if (mode == AudioManager.MODE_IN_CALL
                        || mode == AudioManager.MODE_IN_COMMUNICATION
                        || mode == AudioManager.MODE_RINGTONE) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        try {
            TelecomManager tm = app.getSystemService(TelecomManager.class);
            if (tm != null && tm.isInCall()) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean hasForeignOverrideOnActiveSim(Context app) {
        try {
            SubscriptionManager sm = app.getSystemService(SubscriptionManager.class);
            List<SubscriptionInfo> list = sm != null ? sm.getActiveSubscriptionInfoList() : null;
            if (list != null) {
                for (SubscriptionInfo si : list) {
                    if (Config.isNonTerrestrialSim(si)) continue;
                    if (Config.readBaseline(app, si.getSubscriptionId()).foreignOverride) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean hasPendingSwapWork(Context app, boolean optBoot) {
        try {
            SharedPreferences pp = Config.prefs(app);
            SubscriptionManager sm = app.getSystemService(SubscriptionManager.class);
            List<SubscriptionInfo> list = sm != null ? sm.getActiveSubscriptionInfoList() : null;
            if (list != null) {
                for (SubscriptionInfo si : list) {
                    if (Config.isNonTerrestrialSim(si)) continue;
                    int sub = si.getSubscriptionId();
                    Config.Baseline bl = Config.readBaseline(app, sub);
                    if (bl.foreignOverride) return true;
                    if (optBoot && pp.getBoolean(Config.keyOn(sub), false) && !bl.hasOverride) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private List<SubscriptionInfo> waitForActiveSims(Context app, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        SubscriptionManager sm = app.getSystemService(SubscriptionManager.class);
        while (System.currentTimeMillis() < deadline && !cancelled) {
            List<SubscriptionInfo> active = new ArrayList<>();
            try {
                List<SubscriptionInfo> list = sm != null ? sm.getActiveSubscriptionInfoList() : null;
                if (list != null) {
                    for (SubscriptionInfo si : list) {
                        if (!Config.isNonTerrestrialSim(si)) {
                            active.add(si);
                        }
                    }
                }
            } catch (Throwable ignored) {}
            if (!active.isEmpty()) return active;
            try {
                Thread.sleep(2000L);
            } catch (InterruptedException e) {
                break;
            }
        }
        return new ArrayList<>();
    }
}
