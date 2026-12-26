package com.bp.pixel_ims_apn_tuner;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.PersistableBundle;
import android.os.Process;
import android.os.SystemClock;
import android.telephony.CarrierConfigManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Privileged worker launched via:
 *   am instrument -w --no-restart -e action on -e sub 3 -e slot 0 -e apn true com.bp.pixel_ims_apn_tuner/.VolteInstrumentation
 *
 * Runs inside this app's own UID (!= shell 2000) to bypass CVE-2025-48617 isShell() checks,
 * while temporarily adopting shell permissions (MODIFY_PHONE_STATE, WRITE_APN_SETTINGS) via UiAutomation.
 *
 * Performs:
 *  1. Self-grants READ_PHONE_STATE (from vvb2060/Ims v3.1).
 *  2. Provisions persistent Internet + IMS APNs from CARRIER_DB (if matched & enabled).
 *  3. Writes Persistent VoLTE (KEY_VOIMS_OPT_IN_STATUS = 1 + setAdvancedCallingSettingEnabled).
 *  4. Overrides CarrierConfig (tries persistent=true first, falls back to persistent=false).
 *  5. Resets IMS stack on target slot and waits for IMS registration.
 */
public class VolteInstrumentation extends Instrumentation {

    static final String TAG = "PixelImsTuner";
    public static final String ACTION_RESULT = "com.bp.pixel_ims_apn_tuner.RESULT";

    // Samsung SLSI OemRilHook Binder service on Tensor Pixels (Pixel 6–10; absent on non-Samsung modems)
    private static final String OEM_RIL_SERVICE = "telephony.oem.oemrilhook";
    private static final String OEM_RIL_DESCRIPTOR = "com.samsung.slsi.telephony.oem.oemrilhook.IOemRilHook";
    private static final int OEM_RIL_TX_GET_RADIO_NODE = IBinder.FIRST_CALL_TRANSACTION;         // vendorRilGetRadioNodeValue(int node, int slot) -> String
    private static final int OEM_RIL_TX_SET_RADIO_NODE_INT = IBinder.FIRST_CALL_TRANSACTION + 1; // vendorRilSetRadioNodeIntValue(int node, int val, int slot) -> boolean
    private static final int SHANNON_NODE_LTE_CA_ENABLEMENT = 12300;                             // RadioNodeConstants.LTE_CA_ENABLEMENT

    // TelephonyManager NR Dual Connectivity constants (@SystemApi)
    private static final String CAP_NR_DUAL_CONNECTIVITY =
            "CAPABILITY_NR_DUAL_CONNECTIVITY_CONFIGURATION_AVAILABLE";
    private static final int NR_DUAL_CONNECTIVITY_ENABLE = 1;
    private static final int NR_DUAL_CONNECTIVITY_DISABLE = 2;

    // Allow CarrierConfigLoader's async handler (~50-300ms) to finish delivering CARRIER_CONFIG_CHANGED
    // before opening NR bitmasks or resetting IMS, and enforce >= 2.2s between consecutive resetIms()
    // calls on the same slot (back-to-back resets < 1s apart leave Pixel 11 ImsStack with mSmsTL == null).
    private static final long CARRIER_CONFIG_SETTLE_MS = 300L;
    private static final long MIN_IMS_RESET_INTERVAL_MS = 2_200L;
    // Serializes concurrent --no-restart instrumentation runs in the same process so one run's
    // dropShellPermissionIdentity() can never strip UiAutomation permissions from another run.
    private static final Object INSTRUMENTATION_LOCK = new Object();
    private static final Object IMS_RESET_LOCK = new Object();
    private static final Map<Integer, Long> LAST_IMS_RESET_ELAPSED = new HashMap<>();
    private static final Map<Integer, Integer> IMS_RESET_SEQ = new HashMap<>();

    @Override
    public void onCreate(final Bundle args) {
        super.onCreate(args);
        final String action = arg(args, "action", "on");
        final int subId = Integer.parseInt(arg(args, "sub", "-1"));
        final int slot = Integer.parseInt(arg(args, "slot", "-1"));
        final boolean volte = "true".equals(arg(args, "volte", "true"));
        final boolean vonr = "true".equals(arg(args, "vonr", "false"));
        final boolean sa = "true".equals(arg(args, "sa", "false"));
        final boolean vowifi = "true".equals(arg(args, "vowifi", "false"));
        final String apnArg = arg(args, "apn", "");
        final boolean wfcRoaming = "true".equals(arg(args, "wfc_roaming", "true"));
        final boolean vt = "true".equals(arg(args, "vt", "false"));
        final String utArg = arg(args, "ut", "");
        final boolean crossSim = "true".equals(arg(args, "cross_sim", "false"));
        final boolean allowApn = "true".equals(arg(args, "allow_apn", "true"));
        final boolean ltePlus = "true".equals(arg(args, "lte_plus", "true"));
        final String nrPlusArg = arg(args, "nr_plus", "");
        final String show4gArg = arg(args, "show_4g", "");
        final String wfcModePrefArg = arg(args, "wfc_mode_pref", "");
        final String vanityB64Arg = arg(args, "vanity_b64", "");
        final String s26UaArg = arg(args, "s26_ua", "");
        final String evsArg = arg(args, "evs", "");
        final String ussdImsArg = arg(args, "ussd_ims", "");
        final boolean baseVolte = "true".equals(arg(args, "base_volte", "false"));
        final boolean baseVowifi = "true".equals(arg(args, "base_vowifi", "false"));
        final boolean baseUssdIms = "true".equals(arg(args, "base_ussd_ims", "false"));
        final boolean baseCrossSim = "true".equals(arg(args, "base_cross_sim", "false"));
        final boolean bootReapply = "true".equals(arg(args, "boot_reapply", "false"));
        final boolean waitIms = "true".equals(arg(args, "wait", "true"));
        final boolean notify = "true".equals(arg(args, "notify", "false"));
        final String plmnArg = arg(args, "plmn", "");
        final String shannonArg = arg(args, "shannon_ims", "");

        new Thread(new Runnable() {
            @Override public void run() {
                Bundle out = new Bundle();
                String msg;
                boolean ok = false;
                synchronized (INSTRUMENTATION_LOCK) {
                    Context appCtx = getContext();
                    Config.markApplyInFlight(appCtx, 35_000L);
                    Config.prefs(appCtx).edit().remove("last_detached_err").commit();
                    try {
                        Config.migratePrefsIfNeeded(appCtx);
                        if ("boot_all".equals(action) || "apply_all".equals(action)) {
                            msg = workBatch("boot_all".equals(action), waitIms, notify);
                            ok = true;
                            out.putString("result", "ok:" + msg);
                        } else if ("clean_stale".equals(action)) {
                            WorkResult wr = cleanStale(subId, slot, plmnArg, shannonArg);
                            msg = wr.msg;
                            ok = true;
                            out.putString("result", "ok:" + msg);
                        } else {
                            WorkResult wr = work(action, subId, slot, volte, vonr, sa, vowifi, apnArg,
                                    wfcRoaming, vt, utArg, crossSim, allowApn, ltePlus, nrPlusArg,
                                    show4gArg, wfcModePrefArg, vanityB64Arg,
                                    s26UaArg, evsArg, ussdImsArg,
                                    baseVolte, baseVowifi, baseUssdIms, baseCrossSim,
                                    waitIms, plmnArg, shannonArg, bootReapply);
                            msg = wr.msg;
                            ok = true;
                            out.putString("result", "ok:" + msg);
                            if (wr.ims != null) out.putString("ims", String.valueOf(wr.ims));
                            if (!wr.imsTech.isEmpty()) out.putString("ims_tech", wr.imsTech);
                            if (notify) {
                                boolean isOff = "off".equals(action);
                                int titleRes = isOff ? R.string.detached_done_reset : R.string.detached_done_apply;
                                BootReceiver.notifyStatus(appCtx, L.s(appCtx, titleRes), msg, false);
                            }
                        }
                    } catch (Throwable t) {
                        Log.e(TAG, "failed", t);
                        msg = t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage());
                        Config.prefs(appCtx).edit().putString("last_detached_err", msg).commit();
                        out.putString("result", "err:" + msg);
                        if (notify) {
                            BootReceiver.notifyStatus(appCtx,
                                    L.s(appCtx, R.string.boot_notif_title_fail), msg, false);
                        }
                    } finally {
                        // Keep a 2s trailing guard so async CARRIER_CONFIG_CHANGED broadcasts queued
                        // by CarrierConfigLoader right before exit do not trigger a redundant replay.
                        Config.markApplyInFlight(appCtx, 2_000L);
                    }
                }
                if (!ok) Log.w(TAG, "Instrumentation finished with error: " + msg);
                broadcast(msg);
                finish(Activity.RESULT_OK, out);
            }
        }).start();
    }

    private String workBatch(boolean bootOnly, boolean waitBatchIms, boolean notify) throws Exception {
        Config.ensureHiddenApiExemptions();

        Context ctx = getContext();
        Config.markApplyInFlight(ctx, 30_000L);
        try {
            UiAutomation ua = adoptShellIdentityWithRetry(
                    Manifest.permission.MODIFY_PHONE_STATE,
                    Manifest.permission.WRITE_APN_SETTINGS,
                    "android.permission.READ_PRIVILEGED_PHONE_STATE",
                    "android.permission.GRANT_RUNTIME_PERMISSIONS");
            List<SubscriptionInfo> targets = new ArrayList<>();
            List<SubscriptionInfo> staleTargets = new ArrayList<>();
            try {
                grantPhonePermission(ctx);
                SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
                List<SubscriptionInfo> all = sm != null ? sm.getActiveSubscriptionInfoList() : null;
                if (all != null) {
                    SharedPreferences p = Config.prefs(ctx);
                    boolean optBoot = p.getBoolean(Config.K_BOOT, false);
                    for (SubscriptionInfo si : all) {
                        if (Config.isNonTerrestrialSim(si)) continue;
                        int sub = si.getSubscriptionId();
                        Config.Baseline bl = Config.readBaseline(ctx, sub);
                        if (!bootOnly) {
                            String plmn = CarrierDb.resolvePlmn(ctx, si);
                            CarrierDb.Entry dbEntry = CarrierDb.lookup(ctx, sub, plmn);
                            Config.SimDefaults sd = Config.resolveSimDefaults(ctx, p, sub, dbEntry, bl);
                            boolean hasDelta = !sd.inGoogle || Config.hasGoogleDelta(
                                    sd.valVolte, sd.valVonr, sd.valSa, sd.valVowifi, sd.effWfcRoaming,
                                    sd.valVt, sd.valUt, sd.valUssdIms, sd.effCrossSim,
                                    sd.valAllowApn, sd.valLtePlus, sd.effNrPlus, sd.effExtra, bl);
                            if (hasDelta || bl.hasOverride || p.getBoolean(Config.keyOn(sub), false)) {
                                targets.add(si);
                            } else if (bl.foreignOverride) {
                                staleTargets.add(si);
                            }
                        } else if (optBoot && p.getBoolean(Config.keyOn(sub), false)) {
                            targets.add(si);
                        } else if (bl.foreignOverride) {
                            staleTargets.add(si);
                        }
                    }
                }
            } finally {
                try { ua.dropShellPermissionIdentity(); } catch (Throwable ignored) {}
            }

            StringBuilder summary = new StringBuilder();
            boolean allOk = true;
            for (SubscriptionInfo si : staleTargets) {
                int sub = si.getSubscriptionId();
                int resolvedSlot = ImsQueryTool.resolveSlot(ctx, sub, si.getSimSlotIndex());
                CharSequence name = si.getDisplayName();
                if (name == null || name.length() == 0) name = si.getCarrierName();
                if (name == null || name.length() == 0) name = "sub " + sub;
                String label = resolvedSlot >= 0 ? ("SIM " + (resolvedSlot + 1) + " (" + name + ")") : String.valueOf(name);
                try {
                    WorkResult wr = cleanStale(sub, resolvedSlot, "", "");
                    if (summary.length() > 0) summary.append('\n');
                    summary.append(label).append(": ").append(wr.msg);
                } catch (Throwable t) {
                    allOk = false;
                    Log.w(TAG, "cleanStale failed for sub=" + sub, t);
                    if (summary.length() > 0) summary.append('\n');
                    summary.append(label).append(": ").append(t.getClass().getSimpleName());
                }
            }

            if (targets.isEmpty()) {
                if (bootOnly && allOk) {
                    Config.setForceReapply(ctx, false);
                }
                if (staleTargets.isEmpty()) {
                    return "no target SIMs";
                }
                if (notify && bootOnly) {
                    int titleRes = allOk
                            ? R.string.swap_notif_title_clean
                            : Config.failTitleResForTrigger(Config.TRIGGER_SWAP);
                    BootReceiver.notifyStatus(ctx, L.s(ctx, titleRes), summary.toString(), false);
                }
                return summary.toString();
            }

            SharedPreferences p = Config.prefs(ctx);
            for (SubscriptionInfo si : targets) {
                int sub = si.getSubscriptionId();
                int rawSlot = si.getSimSlotIndex();
                int resolvedSlot = ImsQueryTool.resolveSlot(ctx, sub, rawSlot);
                CharSequence name = si.getDisplayName();
                if (name == null || name.length() == 0) name = si.getCarrierName();
                if (name == null || name.length() == 0) name = "sub " + sub;
                String label = resolvedSlot >= 0 ? ("SIM " + (resolvedSlot + 1) + " (" + name + ")") : String.valueOf(name);

                String plmn = CarrierDb.resolvePlmn(ctx, si);
                CarrierDb.Entry dbEntry = CarrierDb.lookup(ctx, sub, plmn);
                Config.Baseline base = Config.readBaseline(ctx, sub);
                Config.SimDefaults sd = Config.resolveSimDefaults(ctx, p, sub, dbEntry, base);

                String apnArg = bootOnly ? "false" : String.valueOf(sd.valApn);
                boolean volte = sd.valVolte;
                boolean vonr = sd.valVonr;
                boolean sa = sd.valSa;
                boolean vowifi = sd.valVowifi;
                boolean wfcRoaming = sd.effWfcRoaming;
                boolean vt = sd.valVt;
                String utArg = String.valueOf(sd.valUt);
                boolean crossSim = sd.effCrossSim;
                boolean allowApn = sd.valAllowApn;
                boolean ltePlus = sd.valLtePlus;
                String nrPlusArg = String.valueOf(sd.effNrPlus);
                String s26UaArg = String.valueOf(sd.valS26Ua);
                String evsArg = String.valueOf(sd.valEvs);
                String ussdImsArg = String.valueOf(sd.valUssdIms);
                boolean baseVolte = base.volte;
                boolean baseVowifi = base.vowifi;
                boolean baseUssdIms = base.ussdIms;
                boolean baseCrossSim = base.crossSim;

                try {
                    WorkResult wr = work("on", sub, resolvedSlot, volte, vonr, sa, vowifi, apnArg,
                            wfcRoaming, vt, utArg, crossSim, allowApn, ltePlus, nrPlusArg,
                            "", "", "",
                            s26UaArg, evsArg, ussdImsArg,
                            baseVolte, baseVowifi, baseUssdIms, baseCrossSim,
                            bootOnly || waitBatchIms, "", "", bootOnly);
                    if (summary.length() > 0) summary.append('\n');
                    summary.append(label).append(": ").append(wr.msg);
                } catch (Throwable t) {
                    allOk = false;
                    if (summary.length() > 0) summary.append('\n');
                    summary.append(label).append(": ").append(t.getClass().getSimpleName());
                }
            }

            if (bootOnly && allOk) {
                Config.setForceReapply(ctx, false);
            }
            if (notify) {
                String trigger = Config.getReapplyTrigger(ctx);
                if (!staleTargets.isEmpty() && !Config.TRIGGER_UPDATE.equals(trigger)) {
                    trigger = Config.TRIGGER_SWAP;
                }
                int titleRes = bootOnly
                        ? (allOk ? Config.okTitleResForTrigger(trigger) : Config.failTitleResForTrigger(trigger))
                        : (allOk ? R.string.detached_done_apply : R.string.boot_notif_title_fail);
                BootReceiver.notifyStatus(ctx, L.s(ctx, titleRes), summary.toString(), false);
            }
            return summary.toString();
        } finally {
            Config.clearApplyInFlight(ctx);
        }
    }

    private static final class WorkResult {
        final String msg;
        final Boolean ims;
        final String imsTech;
        WorkResult(String msg, Boolean ims, String imsTech) {
            this.msg = msg;
            this.ims = ims;
            this.imsTech = imsTech != null ? imsTech : "";
        }
    }

    private static Config.Baseline waitForLoadedBaseline(Context ctx, SharedPreferences prefs,
                                                         int subId, int maxAttempts, long delayMs) {
        Config.Baseline bl = null;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            try { Thread.sleep(delayMs); } catch (InterruptedException ignored) {}
            bl = Config.readBaseline(ctx, subId);
            if (Config.isBaselineReady(ctx, bl)
                    || Config.hasValidBaseSnapshot(prefs, subId)) {
                break;
            }
        }
        return bl;
    }

    private WorkResult cleanStale(int subId, int slot, String plmnArg, String shannonArg) throws Exception {
        Config.ensureHiddenApiExemptions();

        Context ctx = getContext();
        Config.markApplyInFlight(ctx, 20_000L);
        UiAutomation ua = adoptShellIdentityWithRetry(
                Manifest.permission.MODIFY_PHONE_STATE,
                "android.permission.READ_PRIVILEGED_PHONE_STATE",
                "android.permission.GRANT_RUNTIME_PERMISSIONS");
        try {
            int resolvedSlot = ImsQueryTool.resolveSlot(ctx, subId, slot);
            grantPhonePermission(ctx);
            if (subId <= 0) {
                return new WorkResult("invalid subId", null, "");
            }

            CarrierConfigManager ccm = ctx.getSystemService(CarrierConfigManager.class);
            SharedPreferences prefs = Config.prefs(ctx);
            Config.Baseline pre = Config.readBaseline(ctx, subId);
            Log.i(TAG, "cleanStale for subId=" + subId + " slot=" + resolvedSlot
                    + " foreignOverride=" + pre.foreignOverride + " fromSub=" + pre.overrideSubId);

            // 1. Clear slot-level mOverrideConfigs[phoneId] and wait for non-no_sim stock .pb
            applyCarrierConfig(ccm, subId, null);
            Config.Baseline bl = waitForLoadedBaseline(ctx, prefs, subId, 25, 200L);

            // 2. Snapshot clean unpolluted stock Google baseline for the new SIM
            String plmn = plmnArg.isEmpty() ? resolvePlmn(ctx, subId) : plmnArg;
            CarrierDb.Entry entry = CarrierDb.lookup(ctx, subId, plmn);
            boolean shannonIms = shannonArg.isEmpty()
                    ? Config.hasShannonIms(ctx) : "true".equals(shannonArg);

            // 3. On ShannonIms (Pixel 6–10), scrub any foreign domain/XCAP/BSF/ConfURI/codec state
            // that the previous SIM's override wrote into Shannon's SQLite DB before clearing.
            if (shannonIms) {
                boolean inGoogle = Config.isGoogleCertifiedSim(ctx, entry, bl);
                PersistableBundle scrub = inGoogle
                        ? Config.buildForeignSlotScrub(plmn)
                        : Config.buildEvsCleanup(plmn, false, entry);
                try {
                    invokeOverrideConfig(ccm, subId, scrub);
                    Thread.sleep(550L);
                } catch (Throwable ignored) {}
                applyCarrierConfig(ccm, subId, null);
            }

            try { Thread.sleep(CARRIER_CONFIG_SETTLE_MS); } catch (InterruptedException ignored) {}
            if (resolvedSlot >= 0) {
                resetImsCoalesced(ctx, Config.prefs(ctx), subId, resolvedSlot);
            }
            return new WorkResult(L.s(ctx, R.string.detached_done_reset), null, "");
        } finally {
            try { ua.dropShellPermissionIdentity(); } catch (Throwable ignored) {}
            Config.clearApplyInFlight(ctx);
        }
    }

    private WorkResult work(String action, int subId, int slot,
                            boolean volte, boolean vonr, boolean sa, boolean vowifi, String apnArg,
                            boolean wfcRoaming, boolean vt, String utArg, boolean crossSim,
                            boolean allowApn, boolean ltePlus, String nrPlusArg,
                            String show4gArg, String wfcModePrefArg, String vanityB64Arg,
                            String s26UaArg, String evsArg, String ussdImsArg,
                            boolean baseVolte, boolean baseVowifi, boolean baseUssdIms,
                            boolean baseCrossSim,
                            boolean waitIms, String plmnArg, String shannonArg,
                            boolean bootReapply) throws Exception {
        Config.ensureHiddenApiExemptions();

        Context ctx = getContext();
        Config.markApplyInFlight(ctx, 35_000L);
        UiAutomation ua = adoptShellIdentityWithRetry(
                Manifest.permission.MODIFY_PHONE_STATE,
                Manifest.permission.WRITE_APN_SETTINGS,
                "android.permission.READ_PRIVILEGED_PHONE_STATE",
                "android.permission.GRANT_RUNTIME_PERMISSIONS");
        try {
            boolean want = !"off".equals(action);
            if (subId <= 0 && plmnArg.isEmpty()) {
                return new WorkResult("invalid subId", null, "");
            }
            int resolvedSlot = ImsQueryTool.resolveSlot(ctx, subId, slot);
            CarrierConfigManager ccm = ctx.getSystemService(CarrierConfigManager.class);
            SharedPreferences prefs = Config.prefs(ctx);
            boolean hadForeignOverride = false;
            Config.Baseline bl = null;

            // 1. Auto-grant READ_PHONE_STATE and ensure non-no_sim stock baseline is loaded & cached
            grantPhonePermission(ctx);
            if (plmnArg.isEmpty() && subId > 0) {
                bl = Config.readBaseline(ctx, subId);
                boolean hasValidBase = Config.hasValidBaseSnapshot(prefs, subId);
                if (bl.foreignOverride || (bl.hasOverride && !hasValidBase)) {
                    if (bl.foreignOverride) hadForeignOverride = true;
                    Log.i(TAG, "Refreshing stock CarrierConfig baseline for subId=" + subId
                            + " (foreignOverride=" + bl.foreignOverride
                            + ", missingBase=" + !hasValidBase + ")");
                    applyCarrierConfig(ccm, subId, null);
                    bl = waitForLoadedBaseline(ctx, prefs, subId, 25, 200L);
                    baseVolte = bl.volte;
                    baseVowifi = bl.vowifi;
                    baseUssdIms = bl.ussdIms;
                    baseCrossSim = bl.vowifi && bl.crossSim;
                } else if (!hasValidBase && !Config.isBaselineReady(ctx, bl)) {
                    Log.i(TAG, "Waiting for carrier profile to finish loading for subId=" + subId
                            + " (ver=" + bl.version + ")");
                    bl = waitForLoadedBaseline(ctx, prefs, subId, 25, 200L);
                    baseVolte = bl.volte;
                    baseVowifi = bl.vowifi;
                    baseUssdIms = bl.ussdIms;
                    baseCrossSim = bl.vowifi && bl.crossSim;
                } else {
                    baseVolte = baseVolte || bl.volte;
                    baseVowifi = baseVowifi || bl.vowifi;
                    baseUssdIms = baseUssdIms || bl.ussdIms;
                    baseCrossSim = baseCrossSim || (bl.vowifi && bl.crossSim);
                }
            }
            if (bl == null) {
                bl = new Config.Baseline(baseVolte, baseVowifi, false,
                        false, false, false, false, baseUssdIms, baseVowifi && baseCrossSim,
                        baseVolte || baseVowifi, false, true, "", false, false, 0, true);
            }

            final boolean nr5g = shannonArg.isEmpty() ? Config.supports5gNr(ctx) : true;
            final Config.ImsStack stack = shannonArg.isEmpty()
                    ? Config.detectImsStack(ctx)
                    : ("true".equals(shannonArg) ? Config.ImsStack.SHANNON : Config.ImsStack.PIXEL_AOSP);
            final boolean aospIwlan = shannonArg.isEmpty() ? Config.hasAospIwlan(ctx) : true;
            final boolean googleCs = shannonArg.isEmpty() ? Config.hasGoogleCarrierSettings(ctx) : true;
            if (!nr5g) {
                vonr = false;
                sa = false;
            }

            // 2. Provision all operator APNs from CARRIER_DB (when applying), or restore defaults on reset
            String apnSummary = "";
            String plmn = plmnArg.isEmpty() ? resolvePlmn(ctx, subId) : plmnArg;
            CarrierDb.Entry entry = CarrierDb.lookup(ctx, subId, plmn, googleCs);
            boolean inGoogle = googleCs && (entry == null) && bl.hasAnyStockIms();
            boolean apn = !inGoogle && (apnArg.isEmpty() ? (entry != null) : "true".equals(apnArg));
            boolean defaultUt = inGoogle ? bl.ut : ((entry != null && entry.utEnabled) || bl.ut);
            boolean ut = utArg.isEmpty() ? defaultUt : "true".equals(utArg);
            boolean rawNrPlus = nr5g && (nrPlusArg.isEmpty()
                    ? (inGoogle ? bl.nrPlus : ((sa || vonr) || bl.nrPlus))
                    : "true".equals(nrPlusArg));
            if (inGoogle) {
                if (plmnArg.isEmpty() && subId > 0) {
                    if (!prefs.contains(Config.keyVolte(subId)))      volte      = bl.volte;
                    if (!prefs.contains(Config.keyVowifi(subId)))     vowifi     = bl.vowifi;
                    if (!prefs.contains(Config.keyVonr(subId)))       vonr       = bl.vonr;
                    if (!prefs.contains(Config.keySa(subId)))         sa         = bl.sa;
                    if (!prefs.contains(Config.keyVt(subId)))         vt         = bl.vt;
                    if (!prefs.contains(Config.keyWfcRoaming(subId))) wfcRoaming = bl.vowifi && bl.wfcRoaming;
                    if (!prefs.contains(Config.keyUt(subId)))         ut         = bl.ut;
                    if (!prefs.contains(Config.keyLtePlus(subId)))    ltePlus    = bl.ltePlus;
                    if (!prefs.contains(Config.keyNrPlus(subId)))     rawNrPlus  = nr5g && bl.nrPlus;
                    if (!prefs.contains(Config.keyAllowApn(subId)))   allowApn   = bl.allowApn;
                }
                // Enforce all stock Google-certified features; Cross-SIM and missing options stay user-controlled
                apn        = false;
                volte      = bl.volte      || volte;
                vowifi     = bl.vowifi     || vowifi;
                vonr       = bl.vonr       || vonr;
                sa         = bl.sa         || sa;
                vt         = bl.vt         || vt;
                wfcRoaming = (bl.vowifi && bl.wfcRoaming) || wfcRoaming;
                ut         = bl.ut         || ut;
                ltePlus    = bl.ltePlus    || ltePlus;
                rawNrPlus  = nr5g && (bl.nrPlus || rawNrPlus);
                allowApn   = bl.allowApn   || allowApn;
            }
            wfcRoaming = vowifi && wfcRoaming;
            crossSim   = vowifi && crossSim;
            boolean nrPlus = nr5g && (sa || vonr) && rawNrPlus;
            boolean canShellApn = Config.canShellWriteApnSettings(ctx);
            if (canShellApn || (!want && Config.hasSelfCarrierPrivileges(ctx, subId))) {
                try {
                    if (entry != null) {
                        if (want && apn) {
                            ApnProvisioner.Result r = ApnProvisioner.provision(ctx, subId, entry);
                            if (r.provisioned) {
                                apnSummary = " · APN " + entry.mnoName + " (" + r.totalCount + " APNs, " + entry.ratMode + ")";
                            }
                        } else if (!want) {
                            ApnProvisioner.restoreDefaultApns(ctx, subId);
                        }
                    } else if (!inGoogle) {
                        if (want && apn) {
                            ApnProvisioner.Result r = ApnProvisioner.provisionGsmaImsApn(ctx, prefs, subId, plmn, vowifi);
                            if (r.provisioned) {
                                apnSummary = " · APN " + r.summary;
                            }
                        } else if (!want) {
                            ApnProvisioner.removeGsmaImsApn(ctx, prefs, subId, plmn);
                        }
                    }
                } catch (SecurityException se) {
                    Log.w(TAG, "APN provisioning skipped (shell lacks WRITE_APN_SETTINGS): " + se.getMessage());
                } catch (Throwable apnErr) {
                    Log.w(TAG, "APN provisioning failed (non-fatal), continuing with CarrierConfig", apnErr);
                }
            }

            // 3. CarrierConfig override (try persistent=true first, fall back to persistent=false)
            final boolean aospCodec = stack.supportsAospCodecAndSipConfig();
            boolean defaultS26Ua = aospCodec && (entry != null) && entry.hasCustomUa;
            boolean useS26Ua = aospCodec && !inGoogle
                    && (s26UaArg.isEmpty() ? defaultS26Ua : "true".equals(s26UaArg));
            boolean defaultEvs = aospCodec && ((entry != null) ? entry.evsEnabled : bl.evs);
            boolean useEvs = aospCodec
                    && (inGoogle ? bl.evs : (evsArg.isEmpty() ? defaultEvs : "true".equals(evsArg)));
            boolean defaultUssdIms = (entry != null) ? entry.ussi : baseUssdIms;
            boolean useUssdIms = (inGoogle && bl.ussdIms)
                    || (ussdImsArg.isEmpty() ? defaultUssdIms : "true".equals(ussdImsArg));
            String imsUserAgent = (want && useS26Ua)
                    ? (entry != null ? entry.imsUserAgent : CarrierDb.SAMSUNG_S26_IMS_UA)
                    : null;
            boolean shannonIms = (stack == Config.ImsStack.SHANNON);
            if (shannonIms && !inGoogle && (!want || !useEvs)) {
                // Revert persisted AIMS_PREF_AUDIO_CODEC_VAL in ShannonImsService SQLite DB back to AMR-WB/NB
                try {
                    invokeOverrideConfig(ccm, subId, Config.buildEvsCleanup(plmn, vowifi, entry));
                    Thread.sleep(550L);
                } catch (Throwable ignored) {}
            } else if (shannonIms && inGoogle && hadForeignOverride) {
                // Scrub any previous SIM's foreign URIs/timers from ShannonImsService SQLite DB
                try {
                    invokeOverrideConfig(ccm, subId, Config.buildForeignSlotScrub(plmn));
                    Thread.sleep(550L);
                } catch (Throwable ignored) {}
            }
            long preUserMask = readAllowedNetworkTypes(ctx, subId, TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER);
            long preCarrierMask = readAllowedNetworkTypes(ctx, subId, TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER);

            // Snapshot pre-apply ImsMmTelManager user toggles BEFORE overriding CarrierConfig
            // (only used on Samsung One UI `secims`, where stock VoLTE/VoWiFi is enabled outside
            // AOSP CarrierConfig while `baseVolte == false`).
            if (want && subId > 0 && plmnArg.isEmpty() && stack == Config.ImsStack.SAMSUNG_ONEUI) {
                snapshotPreApplyMmTelToggles(prefs, subId);
            }

            Config.ExtraOpts savedExtra = (plmnArg.isEmpty() && subId > 0)
                    ? Config.readExtraOpts(prefs, subId, bl, inGoogle)
                    : Config.ExtraOpts.NONE;
            int effWfcMode = savedExtra.wfcMode;
            if (!wfcModePrefArg.isEmpty()) {
                try { effWfcMode = Integer.parseInt(wfcModePrefArg); } catch (NumberFormatException ignored) {}
            }
            String effVanity = savedExtra.vanityName;
            if (!vanityB64Arg.isEmpty()) {
                if ("none".equals(vanityB64Arg)) {
                    effVanity = "";
                } else {
                    try {
                        effVanity = Config.sanitizeVanityName(new String(
                                android.util.Base64.decode(vanityB64Arg, android.util.Base64.DEFAULT),
                                java.nio.charset.StandardCharsets.UTF_8));
                    } catch (Throwable ignored) {}
                }
            }
            boolean effShow4g = show4gArg.isEmpty() ? savedExtra.show4g : "true".equals(show4gArg);
            if (inGoogle && bl.show4g) effShow4g = true;
            Config.ExtraOpts extra = new Config.ExtraOpts(
                    vowifi ? effWfcMode : Config.WFC_MODE_DEFAULT,
                    effVanity,
                    effShow4g);

            // Snapshot original SIM displayName before applying a custom carrier_name_string override
            if (want && !extra.vanityName.isEmpty() && plmnArg.isEmpty() && subId > 0
                    && !prefs.contains(Config.keyOrigDisplayName(subId))) {
                String origDisp = readCurrentSimDisplayName(ctx, subId);
                if (origDisp.isEmpty() || origDisp.equals(extra.vanityName)) {
                    origDisp = Config.resolveStockCarrierLabel(ctx, subId);
                }
                if (!origDisp.isEmpty()) {
                    prefs.edit().putString(Config.keyOrigDisplayName(subId), origDisp).apply();
                }
            }

            PersistableBundle values;
            if (!want) {
                values = null;
            } else if (inGoogle) {
                values = Config.buildGoogleCertified(volte, vonr, sa, vowifi, wfcRoaming, vt,
                        ut, useUssdIms, crossSim, allowApn, ltePlus, nrPlus, extra,
                        bl, plmnArg.isEmpty() ? subId : 0, stack, plmn);
            } else {
                values = Config.build(volte, vonr, sa, vowifi, wfcRoaming, vt, ut, useUssdIms, crossSim,
                        allowApn, ltePlus, nrPlus, extra, imsUserAgent, useEvs,
                        stack, aospIwlan, nr5g, googleCs, entry, plmn,
                        baseVolte, baseVowifi, plmnArg.isEmpty() ? subId : 0);
                if (values != null && !canShellApn && plmnArg.isEmpty()) {
                    Config.injectSelfCarrierCertRuleIfNeeded(ctx, subId, values);
                }
            }
            boolean activeOverride = (values != null);
            boolean persistent = applyCarrierConfig(ccm, subId, values);
            long configAppliedAt = SystemClock.elapsedRealtime();

            // Verify applied config version when enabling, and persist SIM applied state & options in prefs
            if (want) {
                if (subId > 0 && plmnArg.isEmpty()) {
                    SharedPreferences.Editor ed = prefs.edit()
                            .putBoolean(Config.keyOn(subId), activeOverride)
                            .putBoolean(Config.keyVolte(subId), volte)
                            .putBoolean(Config.keyVowifi(subId), vowifi)
                            .putBoolean(Config.keyVonr(subId), vonr)
                            .putBoolean(Config.keySa(subId), sa)
                            .putBoolean(Config.keyS26Ua(subId), useS26Ua)
                            .putBoolean(Config.keyEvs(subId), useEvs)
                            .putBoolean(Config.keyVt(subId), vt)
                            .putBoolean(Config.keyUt(subId), ut)
                            .putBoolean(Config.keyUssdIms(subId), useUssdIms)
                            .putBoolean(Config.keyLtePlus(subId), ltePlus)
                            .putBoolean(Config.keyShow4g(subId), extra.show4g)
                            .putBoolean(Config.keyAllowApn(subId), allowApn);
                    if (vowifi) {
                        ed.putBoolean(Config.keyWfcRoaming(subId), wfcRoaming)
                          .putBoolean(Config.keyCrossSim(subId), crossSim);
                    } else {
                        ed.remove(Config.keyWfcRoaming(subId))
                          .remove(Config.keyCrossSim(subId));
                    }
                    if (sa || vonr) {
                        ed.putBoolean(Config.keyNrPlus(subId), nrPlus);
                    } else {
                        ed.remove(Config.keyNrPlus(subId));
                    }
                    if (extra.wfcMode == Config.WFC_MODE_DEFAULT) {
                        ed.remove(Config.keyWfcMode(subId));
                    } else {
                        ed.putInt(Config.keyWfcMode(subId), extra.wfcMode);
                    }
                    if (extra.vanityName.isEmpty()) {
                        ed.remove(Config.keyVanityName(subId));
                    } else {
                        ed.putString(Config.keyVanityName(subId), extra.vanityName);
                    }
                    if (inGoogle) {
                        ed.remove(Config.keyApn(subId));
                    } else if (!bootReapply) {
                        ed.putBoolean(Config.keyApn(subId), apn);
                        Config.markOsBuildHandled(ctx);
                    }
                    ed.apply();
                }
                if (activeOverride) {
                    try {
                        PersistableBundle verify = Build.VERSION.SDK_INT >= 34
                                ? ccm.getConfigForSubId(subId, Config.CONFIG_VERSION_KEY)
                                : ccm.getConfigForSubId(subId);
                        if (verify != null && verify.getInt(Config.CONFIG_VERSION_KEY, 0) == Config.CONFIG_VERSION) {
                            Log.i(TAG, "overrideConfig verified for subId=" + subId + ", persistent=" + persistent);
                        }
                    } catch (Throwable ignored) {}
                }
            }

            // Wait for CarrierConfigLoader's async CARRIER_CONFIG_CHANGED broadcast to settle
            long settleWait = CARRIER_CONFIG_SETTLE_MS - (SystemClock.elapsedRealtime() - configAppliedAt);
            if (settleWait > 0L) {
                try { Thread.sleep(settleWait); } catch (InterruptedException ignored) {}
            }

            // When Reset is invoked or custom Carrier display name is cleared back to Default,
            // explicitly restore siminfo.display_name (AOSP leaves NAME_SOURCE_CARRIER=3 sticky).
            if (plmnArg.isEmpty() && subId > 0 && (!want || extra.vanityName.isEmpty())) {
                restoreSimDisplayNameIfNeeded(ctx, prefs, subId);
            }

            // On Android 12 / restricted OEM ROMs where `com.android.shell` lacks `WRITE_APN_SETTINGS`,
            // provision APNs now that `carrier_certificate_string_array` has granted CarrierPrivileges.
            if (want && apn && !canShellApn && !inGoogle && activeOverride && plmnArg.isEmpty()) {
                if (Config.awaitSelfCarrierPrivileges(ctx, subId, 3_500L)) {
                    try {
                        if (entry != null) {
                            ApnProvisioner.Result r = ApnProvisioner.provision(ctx, subId, entry);
                            if (r.provisioned) {
                                apnSummary = " · APN " + entry.mnoName + " (" + r.totalCount + " APNs, " + entry.ratMode + ")";
                            }
                        } else {
                            ApnProvisioner.Result r = ApnProvisioner.provisionGsmaImsApn(ctx, prefs, subId, plmn, vowifi);
                            if (r.provisioned) {
                                apnSummary = " · APN " + r.summary;
                            }
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "APN provisioning via CarrierPrivileges failed", t);
                    }
                }
            }

            // 4. Persistent VoLTE / VoWiFi / Cross-SIM settings in siminfo & ProvisioningManager.
            // Executed AFTER CarrierConfig settles so ImsManager already sees cleared provisioning
            // locks (mmtel_requires_provisioning_bundle={}) and editable_enhanced_4g_lte_bool=true.
            // On Google-certified SIMs, never overwrite siminfo toggles for capabilities in stock .pb.
            boolean samsungOneUi = (stack == Config.ImsStack.SAMSUNG_ONEUI);
            boolean keepStockVolte  = baseVolte  || (samsungOneUi && subId > 0 && prefs.getInt(Config.keyOrigMmtelVolte(subId), -1) == 1);
            boolean keepStockVowifi = baseVowifi || (samsungOneUi && subId > 0 && prefs.getInt(Config.keyOrigMmtelVowifi(subId), -1) == 1);

            boolean wantIms = volte || vowifi || vonr;
            boolean optInOk = false;
            final boolean isQti = (stack == Config.ImsStack.QTI);
            final boolean qtiVt = want ? (wantIms && vt) : bl.vt;
            final boolean qtiLegacyIwlan = isQti && !aospIwlan;
            // Qualcomm QTI (`org.codeaurora.ims`) treats `volte_vt_enabled` as the master cellular
            // VoLTE radio switch regardless of `carrier_volte_available_bool`, whereas Shannon /
            // Pixel AOSP gate cellular VoLTE via `carrier_volte_available_bool` while needing
            // `advCalling=true` for VoWiFi.
            final boolean keepAdvForIms = isQti ? vonr : wantIms;
            if (inGoogle) {
                if (want) {
                    if (!bl.volte) {
                        if (volte) {
                            optInOk = setPersistentVolte(subId, true, true, false, false);
                        } else if (keepAdvForIms) {
                            setPersistentVolte(subId, false, true, false, false);
                        } else {
                            setPersistentVolte(subId, false, false, false, false);
                        }
                    }
                    if (!bl.vowifi && vowifi) {
                        setPersistentVowifi(prefs, subId, true, wfcRoaming, false, false);
                    }
                } else {
                    if (!bl.volte) setPersistentVolte(subId, false, false, false, false);
                    if (!bl.vowifi) setPersistentVowifi(prefs, subId, false, false, false, false);
                }
            } else if (want) {
                if (volte) {
                    optInOk = setPersistentVolte(subId, true, true, isQti, qtiVt);
                } else if (keepAdvForIms) {
                    setPersistentVolte(subId, false, true, isQti, qtiVt);
                } else if (wantIms || !keepStockVolte) {
                    setPersistentVolte(subId, false, false, isQti, qtiVt);
                }
                if (vowifi) {
                    setPersistentVowifi(prefs, subId, true, wfcRoaming,
                            qtiLegacyIwlan && volte, qtiLegacyIwlan && !volte);
                } else if (!keepStockVowifi) {
                    setPersistentVowifi(prefs, subId, false, false, false, false);
                }
            } else {
                if (!keepStockVolte) {
                    setPersistentVolte(subId, false, false, isQti, qtiVt);
                } else if (isQti && !bl.vt) {
                    setQtiVtProvisioning(subId, false);
                }
                if (!keepStockVowifi) {
                    setPersistentVowifi(prefs, subId, false, false, false, false);
                }
            }

            if (plmnArg.isEmpty() && subId > 0) {
                syncUserWfcMode(prefs, subId, want, vowifi, wfcRoaming, extra.wfcMode);
            }
            setPersistentCrossSim(ctx, prefs, subId, want && vowifi && crossSim, want);

            // 5. 5G NR radio gates, Tensor Shannon RIL LTE+ CA node (12300), and coalesced IMS stack reset
            boolean wantNr = nr5g && activeOverride
                    && ((sa && (!inGoogle || !bl.sa)) || (vonr && (!inGoogle || !bl.vonr)));
            applyNrRadioGates(ctx, prefs, subId, wantNr, preUserMask, preCarrierMask);

            ImsQueryTool.RegState regState = null;
            boolean preferWifi = vowifi && (!qtiLegacyIwlan || !volte) && Adb.isWifiConnected(ctx);
            boolean skipQtiHardReset = false;
            // Qualcomm QImsService applies CARRIER_CONFIG_CHANGED + ProvisioningManager live in ~200ms,
            // whereas AOSP's fallback `disableIms`/`enableIms` inside `resetIms()` detaches LTE on
            // non-DDS Dual-SIM slots for 35-80s. When APNs were not rewritten, let QImsService
            // register first and only fall back to `resetIms()` if IMS is still unregistered.
            if (stack == Config.ImsStack.QTI && activeOverride && wantIms
                    && apnSummary.isEmpty() && resolvedSlot >= 0) {
                try { Thread.sleep(600L); } catch (InterruptedException ignored) {}
                for (int probe = 0; probe < 4; probe++) {
                    ImsQueryTool.RegState cur = ImsQueryTool.queryImsRegistration(subId, resolvedSlot);
                    if (cur.registered && (!preferWifi || !"VoLTE".equals(cur.tech) || probe == 3)) {
                        skipQtiHardReset = true;
                        regState = cur;
                        break;
                    }
                    if (probe < 3) {
                        try { Thread.sleep(1_000L); } catch (InterruptedException ignored) { break; }
                    }
                }
            }

            if (resolvedSlot >= 0 && !skipQtiHardReset) {
                if (shannonIms) {
                    boolean wantCa = activeOverride && ltePlus && (!inGoogle || !bl.ltePlus);
                    applyTensorRilLteCa(prefs, subId, resolvedSlot, wantCa);
                }
                resetImsCoalesced(ctx, prefs, subId, resolvedSlot);
            }

            if (!want && subId > 0) {
                Config.clearSimPrefs(ctx, subId);
            }

            // Narrow permissions to read-only before optional status wait
            try {
                ua.adoptShellPermissionIdentity(
                        "android.permission.READ_PRIVILEGED_PHONE_STATE",
                        "android.permission.READ_PRECISE_PHONE_STATE");
            } catch (Throwable ignored) {}

            if (activeOverride) {
                if (waitIms && regState == null) {
                    boolean expectIms = volte || vowifi || vonr;
                    long waitTimeoutMs = (stack == Config.ImsStack.QTI) ? 28_000L : 15_000L;
                    regState = awaitIms(subId, resolvedSlot, expectIms, preferWifi, waitTimeoutMs);
                }
            } else if (!keepStockVolte && !keepStockVowifi) {
                // On Reset for non-IMS stock profiles, wait briefly for deregistration
                if (waitIms) {
                    regState = awaitIms(subId, resolvedSlot, false, false, 5_000L);
                }
            } else {
                // On Reset / stock-IMS profile, do not block 25s
                if (waitIms) {
                    try { Thread.sleep(1000L); } catch (InterruptedException ignored) {}
                    regState = ImsQueryTool.queryImsRegistration(subId, resolvedSlot);
                }
            }

            Boolean ims = regState != null ? Boolean.valueOf(regState.registered) : null;
            String imsTech = regState != null ? regState.tech : "";
            String stateLabel = L.s(ctx, activeOverride
                    ? R.string.st_on
                    : (want && inGoogle ? R.string.detached_done_reset : R.string.st_off));
            String base;
            if (ims != null) {
                String imsLabel = L.s(ctx, ims ? R.string.ims_reg : R.string.ims_unreg);
                if (ims && !imsTech.isEmpty()) {
                    imsLabel = imsLabel + " (" + imsTech + ")";
                }
                base = L.s(ctx, R.string.result_fmt, stateLabel, imsLabel);
            } else {
                base = stateLabel;
            }
            StringBuilder details = new StringBuilder(base);
            if (activeOverride) {
                details.append(persistent ? " [persistent]" : (optInOk ? " [VoLTE opt-in]" : ""));
                details.append(apnSummary);
            }
            return new WorkResult(details.toString(), ims, imsTech);
        } finally {
            try { ua.dropShellPermissionIdentity(); } catch (Throwable ignored) {}
            Config.clearApplyInFlight(ctx);
        }
    }

    private void grantPhonePermission(Context ctx) {
        try {
            Object pm = ctx.getSystemService("permission");
            if (pm != null) {
                Method m = pm.getClass().getMethod(
                        "grantRuntimePermission", String.class, String.class, android.os.UserHandle.class);
                android.os.UserHandle user = Process.myUserHandle();
                m.invoke(pm, ctx.getPackageName(), Manifest.permission.READ_PHONE_STATE, user);
                // Lock in Android 17+ (SDK 37+) ACCESS_LOCAL_NETWORK so unused-app hibernation cannot revoke mDNS/ADB loopback
                if (android.os.Build.VERSION.SDK_INT >= 36) {
                    try {
                        m.invoke(pm, ctx.getPackageName(), "android.permission.ACCESS_LOCAL_NETWORK", user);
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "grantPhonePermission skipped: " + t.getMessage());
        }
    }

    private String resolvePlmn(Context ctx, int subId) {
        try {
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            if (sm != null) {
                SubscriptionInfo si = sm.getActiveSubscriptionInfo(subId);
                if (si != null) {
                    return CarrierDb.resolvePlmn(ctx, si);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "resolvePlmn failed for subId=" + subId, t);
        }
        return CarrierDb.resolvePlmn(ctx, subId, "", "");
    }

    /**
     * Writes KEY_VOIMS_OPT_IN_STATUS (68) via ProvisioningManager and updates
     * ImsMmTelManager.setAdvancedCallingSettingEnabled() in telephony.db (siminfo).
     * Decoupled so VoWiFi-only mode can keep Advanced Calling enabled for Shannon IMS
     * without forcing VoLTE opt-in (VOICE_OVER_LTE=1) on cellular.
     */
    private void snapshotPreApplyMmTelToggles(SharedPreferences prefs, int subId) {
        if (prefs == null || subId <= 0) return;
        String kVolte = Config.keyOrigMmtelVolte(subId);
        String kVowifi = Config.keyOrigMmtelVowifi(subId);
        if (prefs.contains(kVolte) && prefs.contains(kVowifi)) return;
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (mmTel == null) return;
            SharedPreferences.Editor ed = prefs.edit();
            if (!prefs.contains(kVolte)) {
                Object v = mmTelClass.getMethod("isAdvancedCallingSettingEnabled").invoke(mmTel);
                if (v instanceof Boolean) ed.putInt(kVolte, ((Boolean) v).booleanValue() ? 1 : 0);
            }
            if (!prefs.contains(kVowifi)) {
                Object w = mmTelClass.getMethod("isVoWiFiSettingEnabled").invoke(mmTel);
                if (w instanceof Boolean) ed.putInt(kVowifi, ((Boolean) w).booleanValue() ? 1 : 0);
            }
            ed.apply();
        } catch (Throwable ignored) {}
    }

    private static int resolveProvisioningKey(Class<?> pmClass, String fieldName, int fallback) {
        try {
            return pmClass.getField(fieldName).getInt(null);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private boolean setProvisioningInt(Object pm, Method setVal, int key, int value, String label) {
        try {
            Object rc = setVal.invoke(pm, key, value);
            Log.i(TAG, "setProvisioningIntValue(" + label + "[" + key + "]=" + value + ") rc=" + rc);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "setProvisioningIntValue(" + label + "[" + key + "]=" + value
                    + ") non-fatal failure: " + t.getMessage());
            return false;
        }
    }

    private boolean setPersistentVolte(int subId, boolean optIn, boolean advCalling,
                                       boolean qtiProv, boolean qtiVt) {
        // When disabling both flags (Reset / VoLTE off), clear `volte_vt_enabled` FIRST while
        // `isVoImsOptInEnabled()` is still true; otherwise `ImsManager.setEnhanced4gLteModeSetting(false)`
        // sees `!editable_enhanced_4g_lte_bool && !isVoImsOptInEnabled()` and overwrites `false` with
        // `enhanced_4g_lte_on_by_default_bool` (`true`). When enabling, set provisioning keys FIRST
        // so `setEnhanced4gLteModeSetting(true)` succeeds even before CarrierConfig settles.
        if (!optIn && !advCalling) {
            setAdvancedCallingToggle(subId, false);
        }
        boolean wroteOptIn = false;
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (pm != null) {
                Method setVal = pmClass.getMethod("setProvisioningIntValue", int.class, int.class);
                int targetVal = optIn ? 1 : 0;
                int keyOptIn = resolveProvisioningKey(pmClass, "KEY_VOIMS_OPT_IN_STATUS", 68);
                if (setProvisioningInt(pm, setVal, keyOptIn, targetVal, "KEY_VOIMS_OPT_IN_STATUS")) {
                    wroteOptIn = optIn;
                }
                if (qtiProv) {
                    // Qualcomm `org.codeaurora.ims` (`ImsConfigImpl` / `ImsCallUtils`) ignores AOSP
                    // key 68 and gates cellular VoLTE/ViLTE in modem NV via QMI keys 10, 11, and 30
                    // (`VLT_SETTING_ENABLED`, `LVC_SETTING_ENABLED`, `VOLTE_USER_OPT_IN_STATUS`),
                    // mirroring `VWF_SETTING_ENABLED` (key 28) so QNS qualifies `apnType=64 (IMS)`
                    // on both `EUTRAN` and `IWLAN`.
                    int keyVolteProv = resolveProvisioningKey(pmClass, "KEY_VOLTE_PROVISIONING_STATUS", 10);
                    int keyVtProv = resolveProvisioningKey(pmClass, "KEY_VT_PROVISIONING_STATUS", 11);
                    int keyVolteUserOptIn = resolveProvisioningKey(pmClass, "KEY_VOLTE_USER_OPT_IN_STATUS", 30);
                    if (setProvisioningInt(pm, setVal, keyVolteProv, targetVal, "KEY_VOLTE_PROVISIONING_STATUS")) {
                        wroteOptIn = wroteOptIn || optIn;
                    }
                    setProvisioningInt(pm, setVal, keyVtProv, qtiVt ? 1 : 0, "KEY_VT_PROVISIONING_STATUS");
                    setProvisioningInt(pm, setVal, keyVolteUserOptIn, targetVal, "KEY_VOLTE_USER_OPT_IN_STATUS");
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "setPersistentVolte provisioning non-fatal failure: " + t.getMessage());
        }
        if (optIn || advCalling) {
            setAdvancedCallingToggle(subId, advCalling);
        }
        return wroteOptIn;
    }

    private void setQtiVtProvisioning(int subId, boolean enabled) {
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (pm != null) {
                Method setVal = pmClass.getMethod("setProvisioningIntValue", int.class, int.class);
                int keyVtProv = resolveProvisioningKey(pmClass, "KEY_VT_PROVISIONING_STATUS", 11);
                setProvisioningInt(pm, setVal, keyVtProv, enabled ? 1 : 0, "KEY_VT_PROVISIONING_STATUS");
            }
        } catch (Throwable t) {
            Log.w(TAG, "setQtiVtProvisioning non-fatal failure: " + t.getMessage());
        }
    }

    private void setAdvancedCallingToggle(int subId, boolean enabled) {
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmTelClass.getMethod("setAdvancedCallingSettingEnabled", boolean.class).invoke(mmTel, enabled);
        } catch (Throwable t) {
            Log.w(TAG, "setAdvancedCallingSettingEnabled(" + enabled + ") non-fatal failure: " + t.getMessage());
        }
    }

    /**
     * Enables VoWiFi and VoWiFi Roaming in siminfo via ImsMmTelManager and ProvisioningManager
     * (keys 28 = KEY_VOICE_OVER_WIFI_ENABLED_OVERRIDE, 26 = KEY_VOICE_OVER_WIFI_ROAMING_ENABLED_OVERRIDE).
     * Never writes key 27 (KEY_VOICE_OVER_WIFI_MODE_OVERRIDE) or wfc_ims_mode / wfc_ims_roaming_mode
     * in siminfo so CarrierConfig's carrier_default_wfc_ims_mode_int = 2 (WIFI_PREFERRED) applies by
     * default while preserving any mode manually selected by the user in SIM settings.
     */
    private void setPersistentVowifi(SharedPreferences prefs, int subId, boolean enable,
                                     boolean enableRoaming, boolean initQtiCellularPref,
                                     boolean forceWifiPref) {
        boolean roam = enable && enableRoaming;
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            int keyWfcEnabled = 28; // KEY_VOICE_OVER_WIFI_ENABLED_OVERRIDE (@hide)
            try {
                keyWfcEnabled = pmClass.getField("KEY_VOICE_OVER_WIFI_ENABLED_OVERRIDE").getInt(null);
            } catch (Throwable ignored) {}
            int keyWfcRoam = 26;    // KEY_VOICE_OVER_WIFI_ROAMING_ENABLED_OVERRIDE
            try {
                keyWfcRoam = pmClass.getField("KEY_VOICE_OVER_WIFI_ROAMING_ENABLED_OVERRIDE").getInt(null);
            } catch (Throwable ignored) {}
            Method setVal = pmClass.getMethod("setProvisioningIntValue", int.class, int.class);
            setVal.invoke(pm, keyWfcEnabled, enable ? 1 : 0);
            setVal.invoke(pm, keyWfcRoam, roam ? 1 : 0);
        } catch (Throwable t) {
            Log.w(TAG, "setPersistentVowifi provisioning non-fatal failure: " + t.getMessage());
        }
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmTelClass.getMethod("setVoWiFiSettingEnabled", boolean.class).invoke(mmTel, enable);
            mmTelClass.getMethod("setVoWiFiRoamingSettingEnabled", boolean.class).invoke(mmTel, roam);
            // One-time migration on legacy Qualcomm modem IWLAN (`vendor.qti.iwlan`): if siminfo
            // previously held `WIFI_PREFERRED` (2), switch once to `CELLULAR_PREFERRED` (1) so
            // missing carrier `.mbn` ePDG configs never drop active 4G VoLTE on Wi-Fi, while
            // respecting any manual mode change the user makes afterwards in SIM settings.
            if (enable && forceWifiPref) {
                try {
                    Object curMode = mmTelClass.getMethod("getVoWiFiModeSetting").invoke(mmTel);
                    if (curMode instanceof Integer && ((Integer) curMode).intValue() == 1) {
                        mmTelClass.getMethod("setVoWiFiModeSetting", int.class).invoke(mmTel, 2);
                    }
                } catch (Throwable ignored) {}
            } else if (enable && initQtiCellularPref && prefs != null && subId > 0
                    && !prefs.getBoolean(Config.keyQtiWfcCellPref(subId), false)) {
                try {
                    Object curMode = mmTelClass.getMethod("getVoWiFiModeSetting").invoke(mmTel);
                    if (curMode instanceof Integer && ((Integer) curMode).intValue() == 2) {
                        mmTelClass.getMethod("setVoWiFiModeSetting", int.class).invoke(mmTel, 1);
                        Log.i(TAG, "Set initial QTI legacy IWLAN WFC mode to CELLULAR_PREFERRED (1) for subId=" + subId);
                    }
                    prefs.edit().putBoolean(Config.keyQtiWfcCellPref(subId), true).apply();
                } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            Log.w(TAG, "setVoWiFiSettingEnabled non-fatal failure: " + t.getMessage());
        }
    }

    /**
     * Applies an explicit user-selected Wi-Fi Calling mode ({@code 0}=Wi-Fi only, {@code 1}=Mobile
     * preferred, {@code 2}=Wi-Fi preferred) via {@code ImsMmTelManager}, snapshotting the previous
     * mode on first override so Reset or returning to Default ({@code -1}) restores it cleanly.
     */
    private void syncUserWfcMode(SharedPreferences prefs, int subId,
                                 boolean want, boolean vowifi, boolean wfcRoaming, int requestedMode) {
        if (prefs == null || subId <= 0) return;
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (mmTel == null) return;
            Method getMode = mmTelClass.getMethod("getVoWiFiModeSetting");
            Method setMode = mmTelClass.getMethod("setVoWiFiModeSetting", int.class);
            if (want && vowifi && requestedMode >= 0 && requestedMode <= 2) {
                if (!prefs.contains(Config.keyOrigWfcMode(subId))) {
                    Object cur = getMode.invoke(mmTel);
                    if (cur instanceof Integer) {
                        int cv = ((Integer) cur).intValue();
                        if (cv >= 0 && cv <= 2) {
                            prefs.edit().putInt(Config.keyOrigWfcMode(subId), cv).apply();
                        }
                    }
                }
                setMode.invoke(mmTel, requestedMode);
                if (wfcRoaming) {
                    try {
                        mmTelClass.getMethod("setVoWiFiRoamingModeSetting", int.class)
                                .invoke(mmTel, requestedMode);
                    } catch (Throwable ignored) {}
                }
            } else if (prefs.contains(Config.keyOrigWfcMode(subId))) {
                int orig = prefs.getInt(Config.keyOrigWfcMode(subId), -1);
                if (orig >= 0 && orig <= 2) {
                    setMode.invoke(mmTel, orig);
                }
                prefs.edit().remove(Config.keyOrigWfcMode(subId)).apply();
            }
        } catch (Throwable t) {
            Log.w(TAG, "syncUserWfcMode non-fatal failure: " + t.getMessage());
        }
    }

    private String readCurrentSimDisplayName(Context ctx, int subId) {
        try {
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            SubscriptionInfo si = sm != null ? sm.getActiveSubscriptionInfo(subId) : null;
            if (si != null && si.getDisplayName() != null) {
                return Config.sanitizeVanityName(si.getDisplayName().toString());
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private void restoreSimDisplayNameIfNeeded(Context ctx, SharedPreferences prefs, int subId) {
        try {
            String savedOrig = prefs.getString(Config.keyOrigDisplayName(subId), "");
            String stock = Config.resolveStockCarrierLabel(ctx, subId);
            String curDisp = readCurrentSimDisplayName(ctx, subId);
            String target = !savedOrig.isEmpty() ? savedOrig : stock;
            if (!target.isEmpty() && (!savedOrig.isEmpty() || (!curDisp.isEmpty() && !curDisp.equals(target)))) {
                Config.restoreCarrierDisplayName(target, subId);
            }
            if (prefs.contains(Config.keyOrigDisplayName(subId))) {
                prefs.edit().remove(Config.keyOrigDisplayName(subId)).apply();
            }
        } catch (Throwable t) {
            Log.w(TAG, "restoreSimDisplayNameIfNeeded non-fatal failure: " + t.getMessage());
        }
    }

    /**
     * Synchronizes siminfo.cross_sim_calling_enabled via ImsMmTelManager.setCrossSimCallingEnabled()
     * AND MOBILE_DATA_POLICY_AUTO_DATA_SWITCH (3) on Android 13+. On Pixel Android 14–17+,
     * SettingsGoogle's CrossSimCallingViewModel (config_auto_data_switch_enables_cross_sim_calling)
     * derives Backup Calling from MOBILE_DATA_POLICY_AUTO_DATA_SWITCH on non-DDS SIMs and silently
     * resets cross_sim_calling_enabled=0 whenever SIM Settings is opened while policy 3 is false.
     */
    private void setPersistentCrossSim(Context ctx, SharedPreferences prefs,
                                       int subId, boolean enable, boolean want) {
        if (subId <= 0) return;
        if (Build.VERSION.SDK_INT >= 33 && ctx != null && prefs != null) {
            try {
                TelephonyManager tm = ctx.getSystemService(TelephonyManager.class);
                if (tm != null) {
                    TelephonyManager subTm = tm.createForSubscriptionId(subId);
                    final int policyAutoSwitch = 3; // TelephonyManager.MOBILE_DATA_POLICY_AUTO_DATA_SWITCH
                    Method isEnabled = TelephonyManager.class.getMethod(
                            "isMobileDataPolicyEnabled", int.class);
                    Method setEnabled = TelephonyManager.class.getMethod(
                            "setMobileDataPolicyEnabled", int.class, boolean.class);
                    String origKey = Config.keyOrigAutoDataSw(subId);
                    if (enable) {
                        boolean cur = Boolean.TRUE.equals(isEnabled.invoke(subTm, policyAutoSwitch));
                        if (!prefs.contains(origKey)) {
                            prefs.edit().putInt(origKey, cur ? 1 : 0).apply();
                        }
                        if (!cur) {
                            setEnabled.invoke(subTm, policyAutoSwitch, true);
                        }
                    } else {
                        int orig = prefs.getInt(origKey, -1);
                        if (orig == 0 || (want && orig == 1)) {
                            setEnabled.invoke(subTm, policyAutoSwitch, false);
                        }
                        if (!want && orig != -1) {
                            prefs.edit().remove(origKey).apply();
                        } else if (want && orig == 0) {
                            prefs.edit().remove(origKey).apply();
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "setMobileDataPolicyEnabled(AUTO_DATA_SWITCH) non-fatal failure: " + t.getMessage());
            }
        }
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmTelClass.getMethod("setCrossSimCallingEnabled", boolean.class).invoke(mmTel, enable);
        } catch (Throwable t) {
            Log.w(TAG, "setCrossSimCallingEnabled non-fatal failure: " + t.getMessage());
        }
    }

    /**
     * Clears any previous override first when applying non-null values (because AOSP
     * CarrierConfigLoader.overrideConfig merges non-null bundles via putAll instead of replacing),
     * then attempts persistent=true first (Android 12-15 / pre-QPR2 16) with fallback to
     * persistent=false on Android 16 QPR2+ / 17.
     */
    private boolean applyCarrierConfig(CarrierConfigManager ccm, int subId, PersistableBundle values) throws Exception {
        if (values != null) {
            try {
                invokeOverrideConfig(ccm, subId, null);
            } catch (Throwable ignored) {}
        }
        return invokeOverrideConfig(ccm, subId, values);
    }

    private boolean invokeOverrideConfig(CarrierConfigManager ccm, int subId, PersistableBundle values) throws Exception {
        try {
            Method override3 = CarrierConfigManager.class.getMethod(
                    "overrideConfig", int.class, PersistableBundle.class, boolean.class);
            try {
                override3.invoke(ccm, subId, values, true);
                return true;
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof SecurityException) {
                    Log.i(TAG, "persistent=true rejected by system; falling back to persistent=false");
                    override3.invoke(ccm, subId, values, false);
                    return false;
                }
                throw e;
            }
        } catch (NoSuchMethodException e) {
            Method override2 = CarrierConfigManager.class.getMethod(
                    "overrideConfig", int.class, PersistableBundle.class);
            override2.invoke(ccm, subId, values);
            return false;
        }
    }

    private TelephonyManager subTelephonyManager(Context ctx, int subId) {
        TelephonyManager tm = ctx.getSystemService(TelephonyManager.class);
        if (tm == null) return null;
        if (subId > 0) {
            TelephonyManager subTm = tm.createForSubscriptionId(subId);
            if (subTm != null) return subTm;
        }
        return tm;
    }

    private long readAllowedNetworkTypes(Context ctx, int subId, int reason) {
        if (subId <= 0) return -1L;
        try {
            TelephonyManager tm = subTelephonyManager(ctx, subId);
            return tm != null ? tm.getAllowedNetworkTypesForReason(reason) : -1L;
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    /**
     * Opens (or restores) Android-side 5G NR radio gates for {@code subId}:
     *   1. Enables 5G NSA EN-DC ({@code setNrDualConnectivityState(NR_DUAL_CONNECTIVITY_ENABLE)}) when supported.
     *   2. Ensures {@code ALLOWED_NETWORK_TYPES_REASON_CARRIER} and {@code ALLOWED_NETWORK_TYPES_REASON_USER}
     *      include {@code NETWORK_TYPE_BITMASK_LTE | NETWORK_TYPE_BITMASK_NR} after CarrierConfig settles.
     * Pre-override values are snapshotted once in SharedPreferences and restored when 5G is unchecked or Reset.
     */
    private void applyNrRadioGates(Context ctx, SharedPreferences p, int subId, boolean enableNr,
                                   long preUserMask, long preCarrierMask) {
        if (subId <= 0) return;
        TelephonyManager tm = subTelephonyManager(ctx, subId);
        if (tm == null) return;

        final long reqMask = TelephonyManager.NETWORK_TYPE_BITMASK_LTE
                | TelephonyManager.NETWORK_TYPE_BITMASK_NR;
        final int reasonUser = TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER;
        final int reasonCarrier = TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER;

        if (enableNr) {
            // 1. Enable NR Dual Connectivity (5G NSA EN-DC) if exposed by modem HAL
            try {
                Method isCap = TelephonyManager.class.getMethod(
                        "isRadioInterfaceCapabilitySupported", String.class);
                if (Boolean.TRUE.equals(isCap.invoke(tm, CAP_NR_DUAL_CONNECTIVITY))) {
                    Method isEndc = TelephonyManager.class.getMethod("isNrDualConnectivityEnabled");
                    if (!Boolean.TRUE.equals(isEndc.invoke(tm))) {
                        if (!p.contains(Config.keyOrigEndcOff(subId))) {
                            p.edit().putBoolean(Config.keyOrigEndcOff(subId), true).apply();
                        }
                        Method setEndc = TelephonyManager.class.getMethod(
                                "setNrDualConnectivityState", int.class);
                        Object rc = setEndc.invoke(tm, NR_DUAL_CONNECTIVITY_ENABLE);
                        Log.i(TAG, "Enabled NR dual connectivity (EN-DC) for subId=" + subId + " rc=" + rc);
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "NR dual connectivity enable skipped: " + t.getMessage());
            }

            // 2. Ensure CARRIER and USER allowed network type bitmasks include LTE + NR
            try {
                long curCarrier = tm.getAllowedNetworkTypesForReason(reasonCarrier);
                if (preCarrierMask > 0 && (preCarrierMask & reqMask) != reqMask
                        && !p.contains(Config.keyOrigNetCarrier(subId))) {
                    p.edit().putLong(Config.keyOrigNetCarrier(subId), preCarrierMask).apply();
                }
                if (curCarrier > 0 && (curCarrier & reqMask) != reqMask) {
                    if (!p.contains(Config.keyOrigNetCarrier(subId))) {
                        p.edit().putLong(Config.keyOrigNetCarrier(subId), curCarrier).apply();
                    }
                    long nextCarrier = curCarrier | reqMask;
                    tm.setAllowedNetworkTypesForReason(reasonCarrier, nextCarrier);
                    Log.i(TAG, "Opened CARRIER NR bitmask for subId=" + subId
                            + ": " + curCarrier + " -> " + nextCarrier);
                }
            } catch (Throwable t) {
                Log.w(TAG, "setAllowedNetworkTypesForReason(CARRIER) skipped: " + t.getMessage());
            }

            try {
                long curUser = tm.getAllowedNetworkTypesForReason(reasonUser);
                if (curUser > 0 && (curUser & reqMask) != reqMask) {
                    long baseUser = preUserMask > 0 ? preUserMask : curUser;
                    if (!p.contains(Config.keyOrigNetUser(subId))) {
                        p.edit().putLong(Config.keyOrigNetUser(subId), baseUser).apply();
                    }
                    long nextUser = curUser | reqMask;
                    tm.setAllowedNetworkTypesForReason(reasonUser, nextUser);
                    Log.i(TAG, "Opened USER NR bitmask for subId=" + subId
                            + ": " + curUser + " -> " + nextUser);
                }
            } catch (Throwable t) {
                Log.w(TAG, "setAllowedNetworkTypesForReason(USER) skipped: " + t.getMessage());
            }
        } else {
            boolean hasSavedNr = p.contains(Config.keyOrigNetUser(subId))
                    || p.contains(Config.keyOrigNetCarrier(subId))
                    || p.getBoolean(Config.keyOrigEndcOff(subId), false);
            if (!hasSavedNr) return;

            if (p.contains(Config.keyOrigNetCarrier(subId))) {
                long origCarrier = p.getLong(Config.keyOrigNetCarrier(subId), -1L);
                if (origCarrier > 0) {
                    try {
                        tm.setAllowedNetworkTypesForReason(reasonCarrier, origCarrier);
                        Log.i(TAG, "Restored CARRIER network bitmask for subId=" + subId + ": " + origCarrier);
                    } catch (Throwable t) {
                        Log.w(TAG, "Restore CARRIER network bitmask skipped: " + t.getMessage());
                    }
                }
                p.edit().remove(Config.keyOrigNetCarrier(subId)).apply();
            }

            if (p.contains(Config.keyOrigNetUser(subId))) {
                long origUser = p.getLong(Config.keyOrigNetUser(subId), -1L);
                if (origUser > 0) {
                    try {
                        tm.setAllowedNetworkTypesForReason(reasonUser, origUser);
                        Log.i(TAG, "Restored USER network bitmask for subId=" + subId + ": " + origUser);
                    } catch (Throwable t) {
                        Log.w(TAG, "Restore USER network bitmask skipped: " + t.getMessage());
                    }
                }
                p.edit().remove(Config.keyOrigNetUser(subId)).apply();
            }

            if (p.getBoolean(Config.keyOrigEndcOff(subId), false)) {
                try {
                    Method setEndc = TelephonyManager.class.getMethod(
                            "setNrDualConnectivityState", int.class);
                    Object rc = setEndc.invoke(tm, NR_DUAL_CONNECTIVITY_DISABLE);
                    Log.i(TAG, "Restored NR dual connectivity DISABLE for subId=" + subId + " rc=" + rc);
                } catch (Throwable t) {
                    Log.w(TAG, "Restore NR dual connectivity skipped: " + t.getMessage());
                }
                p.edit().remove(Config.keyOrigEndcOff(subId)).apply();
            }
        }
    }

    /**
     * Checks and enables Samsung Shannon RIL {@code LTE_CA_ENABLEMENT} (node 12300) via
     * {@code telephony.oem.oemrilhook} on Tensor Pixels (Pixel 6–10) when LTE+ is enabled.
     * No-ops cleanly on non-Samsung modems (e.g. Pixel 11) or when LTE CA is already enabled ("1").
     */
    private void applyTensorRilLteCa(SharedPreferences p, int subId, int slot, boolean enableCa) {
        IBinder binder = getOemRilBinder();
        if (binder == null) return;
        try {
            if (enableCa) {
                String cur = readShannonRadioNode(binder, SHANNON_NODE_LTE_CA_ENABLEMENT, slot);
                if ("0".equals(cur)) {
                    if (subId > 0 && !p.contains(Config.keyOrigRilCaOff(subId))) {
                        p.edit().putBoolean(Config.keyOrigRilCaOff(subId), true).apply();
                    }
                    boolean ok = writeShannonRadioNodeInt(binder, SHANNON_NODE_LTE_CA_ENABLEMENT, 1, slot);
                    String verify = readShannonRadioNode(binder, SHANNON_NODE_LTE_CA_ENABLEMENT, slot);
                    Log.i(TAG, "Shannon RIL LTE_CA (12300) slot=" + slot
                            + " enabled: ok=" + ok + ", verify=" + verify);
                } else if ("1".equals(cur)) {
                    Log.i(TAG, "Shannon RIL LTE_CA (12300) slot=" + slot + " verified active (1)");
                }
            } else if (subId > 0 && p.getBoolean(Config.keyOrigRilCaOff(subId), false)) {
                boolean ok = writeShannonRadioNodeInt(binder, SHANNON_NODE_LTE_CA_ENABLEMENT, 0, slot);
                Log.i(TAG, "Shannon RIL LTE_CA (12300) slot=" + slot + " restored to 0: ok=" + ok);
                p.edit().remove(Config.keyOrigRilCaOff(subId)).apply();
            }
        } catch (Throwable t) {
            Log.w(TAG, "Shannon RIL LTE_CA (12300) check skipped: " + t.getMessage());
        }
    }

    private IBinder getOemRilBinder() {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Object b = sm.getMethod("getService", String.class).invoke(null, OEM_RIL_SERVICE);
            return (b instanceof IBinder) ? (IBinder) b : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private String readShannonRadioNode(IBinder binder, int node, int slot) throws Exception {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(OEM_RIL_DESCRIPTOR);
            data.writeInt(node);
            data.writeInt(slot);
            if (!binder.transact(OEM_RIL_TX_GET_RADIO_NODE, data, reply, 0)) return null;
            reply.readException();
            String val = reply.readString();
            return val != null ? val.trim() : null;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private boolean writeShannonRadioNodeInt(IBinder binder, int node, int value, int slot) throws Exception {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(OEM_RIL_DESCRIPTOR);
            data.writeInt(node);
            data.writeInt(value);
            data.writeInt(slot);
            if (!binder.transact(OEM_RIL_TX_SET_RADIO_NODE_INT, data, reply, 0)) return false;
            reply.readException();
            return reply.readBoolean();
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    /**
     * Coalesces and rate-limits IMS stack resets per slot (>= 2.2s apart across both in-process
     * and separate Instrumentation runs) so rapid Apply/Reset calls never trigger two back-to-back
     * resets that leave Pixel 11 AOSP ImsStack with mSmsTL == null until reboot.
     */
    private void resetImsCoalesced(Context ctx, SharedPreferences prefs, int subId, int slot) {
        final int mySeq;
        long waitMs = 0L;
        synchronized (IMS_RESET_LOCK) {
            Integer prevSeq = IMS_RESET_SEQ.get(slot);
            mySeq = (prevSeq == null ? 0 : prevSeq) + 1;
            IMS_RESET_SEQ.put(slot, mySeq);

            long now = SystemClock.elapsedRealtime();
            Long memLast = LAST_IMS_RESET_ELAPSED.get(slot);
            long prefLast = prefs != null ? prefs.getLong(Config.keyLastImsResetElapsed(slot), -1L) : -1L;
            if (prefLast > now) prefLast = -1L; // Ignore stale value from an earlier OS boot
            long last = Math.max(memLast != null ? memLast : -1L, prefLast);
            if (last >= 0L) {
                long elapsed = now - last;
                if (elapsed >= 0L && elapsed < MIN_IMS_RESET_INTERVAL_MS) {
                    waitMs = MIN_IMS_RESET_INTERVAL_MS - elapsed;
                }
            }
        }
        if (waitMs > 0L) {
            Log.i(TAG, "Coalescing resetIms on slot=" + slot + ": waiting " + waitMs + "ms after previous reset");
            try {
                Thread.sleep(waitMs);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        synchronized (IMS_RESET_LOCK) {
            Integer latestSeq = IMS_RESET_SEQ.get(slot);
            if (latestSeq != null && latestSeq != mySeq) {
                Log.i(TAG, "Skipping superseded resetIms on slot=" + slot);
                return;
            }
            long now = SystemClock.elapsedRealtime();
            LAST_IMS_RESET_ELAPSED.put(slot, now);
            if (prefs != null) {
                prefs.edit().putLong(Config.keyLastImsResetElapsed(slot), now).commit();
            }
        }
        resetIms(ctx, subId, slot);
        Log.i(TAG, "resetIms dispatched for subId=" + subId + ", slot=" + slot);
    }

    /** Trigger immediate IMS re-registration via TelephonyManager, with disableIms/enableIms fallback. */
    private void resetIms(Context ctx, int subId, int slot) {
        try {
            TelephonyManager tm = ctx.getSystemService(TelephonyManager.class);
            if (tm != null) {
                TelephonyManager subTm = subId > 0 ? tm.createForSubscriptionId(subId) : tm;
                if (subTm == null) subTm = tm;
                Method m = null;
                for (Method cand : subTm.getClass().getDeclaredMethods()) {
                    if ("resetIms".equals(cand.getName())) {
                        m = cand;
                        if (cand.getParameterTypes().length == 1 && cand.getParameterTypes()[0] == int.class) {
                            break;
                        }
                    }
                }
                if (m == null) {
                    m = TelephonyManager.class.getMethod("resetIms", int.class);
                }
                m.setAccessible(true);
                if (m.getParameterTypes().length == 1) {
                    m.invoke(subTm, slot);
                } else {
                    m.invoke(subTm);
                }
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "TelephonyManager.resetIms failed, trying disableIms/enableIms fallback", t);
        }
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "phone");
            if (b == null) return;
            Object phone = Class.forName("com.android.internal.telephony.ITelephony$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> itel = Class.forName("com.android.internal.telephony.ITelephony");
            itel.getMethod("disableIms", int.class).invoke(phone, slot);
            itel.getMethod("enableIms", int.class).invoke(phone, slot);
        } catch (Throwable t) {
            Log.w(TAG, "disableIms/enableIms fallback failed (non-fatal)", t);
        }
    }

    /**
     * Wait up to timeoutMs for IMS registration state to match target.
     * When expecting registration after resetIms(), avoids returning early on a stale
     * pre-reset `true` by waiting until either a drop-and-reregister is seen or >= 5s elapse.
     * When VoWiFi is enabled over active Wi-Fi (`preferWifi`), allows up to 3s after an initial
     * cellular VoLTE registration for the IWLAN ePDG tunnel to finish handing over to VoWiFi.
     */
    private ImsQueryTool.RegState awaitIms(int subId, int slot, boolean want,
                                           boolean preferWifi, long timeoutMs) {
        long start = System.currentTimeMillis();
        long deadline = start + timeoutMs;
        boolean sawUnregistered = false;
        long firstRegAt = 0L;
        ImsQueryTool.RegState cur = new ImsQueryTool.RegState(false, "");
        while (System.currentTimeMillis() < deadline) {
            cur = ImsQueryTool.queryImsRegistration(subId, slot);
            if (!cur.registered) {
                sawUnregistered = true;
                firstRegAt = 0L;
            }
            long now = System.currentTimeMillis();
            long elapsed = now - start;
            if (want) {
                if (cur.registered && (sawUnregistered || elapsed >= 5_000L)) {
                    if (!preferWifi || !"VoLTE".equals(cur.tech)) break;
                    if (firstRegAt == 0L) firstRegAt = now;
                    if (now - firstRegAt >= 3_000L) break;
                }
            } else {
                if (!cur.registered) break;
            }
            try { Thread.sleep(1000L); } catch (InterruptedException e) { break; }
        }
        return cur;
    }

    private UiAutomation adoptShellIdentityWithRetry(String... permissions) {
        // Keep user's Accessibility Services (password managers, gestures, etc.) running and skip
        // creating an accessibility event bridge on Android 13+ — we only need shell permissions.
        int flags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES;
        if (Build.VERSION.SDK_INT >= 33) {
            flags |= UiAutomation.FLAG_DONT_USE_ACCESSIBILITY;
        }
        IllegalStateException last = null;
        for (int i = 0; i < 10; i++) {
            try {
                UiAutomation ua = getUiAutomation(flags);
                if (ua == null && flags != UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES) {
                    ua = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
                }
                if (ua != null) {
                    ua.adoptShellPermissionIdentity(permissions);
                    return ua;
                }
            } catch (IllegalStateException e) {
                last = e;
            } catch (Throwable ignored) {}
            try { Thread.sleep(500L); } catch (InterruptedException e) { break; }
        }
        if (last != null) throw last;
        throw new IllegalStateException("UiAutomation unavailable (must be started via am instrument)");
    }

    private void broadcast(String msg) {
        try {
            Intent i = new Intent(ACTION_RESULT).setPackage("com.bp.pixel_ims_apn_tuner").putExtra("msg", msg);
            getContext().sendBroadcast(i);
        } catch (Throwable ignored) {}
    }

    private static String arg(Bundle b, String k, String def) {
        if (b == null) return def;
        String v = b.getString(k);
        return (v == null || v.isEmpty()) ? def : v;
    }

    @Override
    public void finish(int resultCode, Bundle results) {
        try { super.finish(resultCode, results); } catch (Throwable ignored) {}
    }
}
