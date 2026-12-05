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
        final boolean apn = "true".equals(arg(args, "apn", "false"));
        final boolean wfcRoaming = "true".equals(arg(args, "wfc_roaming", "true"));
        final boolean vt = "true".equals(arg(args, "vt", "false"));
        final boolean ut = "true".equals(arg(args, "ut", "true"));
        final boolean crossSim = "true".equals(arg(args, "cross_sim", "false"));
        final boolean allowApn = "true".equals(arg(args, "allow_apn", "true"));
        final boolean ltePlus = "true".equals(arg(args, "lte_plus", "true"));
        final String s26UaArg = arg(args, "s26_ua", "");
        final String evsArg = arg(args, "evs", "");
        final String ussdImsArg = arg(args, "ussd_ims", "");
        final boolean baseVolte = "true".equals(arg(args, "base_volte", "false"));
        final boolean baseVowifi = "true".equals(arg(args, "base_vowifi", "false"));
        final boolean baseUssdIms = "true".equals(arg(args, "base_ussd_ims", "false"));
        final boolean waitIms = "true".equals(arg(args, "wait", "true"));
        final boolean notify = "true".equals(arg(args, "notify", "false"));
        final String plmnArg = arg(args, "plmn", "");
        final String shannonArg = arg(args, "shannon_ims", "");

        new Thread(new Runnable() {
            @Override public void run() {
                Bundle out = new Bundle();
                String msg;
                boolean ok = false;
                try {
                    Config.migratePrefsIfNeeded(getContext());
                    if ("boot_all".equals(action) || "apply_all".equals(action)) {
                        msg = workBatch("boot_all".equals(action), notify);
                        ok = true;
                        out.putString("result", "ok:" + msg);
                    } else {
                        WorkResult wr = work(action, subId, slot, volte, vonr, sa, vowifi, apn,
                                wfcRoaming, vt, ut, crossSim, allowApn, ltePlus,
                                s26UaArg, evsArg, ussdImsArg,
                                baseVolte, baseVowifi, baseUssdIms, waitIms, plmnArg, shannonArg);
                        msg = wr.msg;
                        ok = true;
                        out.putString("result", "ok:" + msg);
                        if (wr.ims != null) out.putString("ims", String.valueOf(wr.ims));
                        if (!wr.imsTech.isEmpty()) out.putString("ims_tech", wr.imsTech);
                        if (notify) {
                            Context ctx = getContext();
                            boolean isOff = "off".equals(action);
                            int titleRes = isOff ? R.string.detached_done_reset : R.string.detached_done_apply;
                            BootReceiver.notifyStatus(ctx, L.s(ctx, titleRes), msg, false);
                        }
                    }
                } catch (Throwable t) {
                    Log.e(TAG, "failed", t);
                    msg = t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage());
                    out.putString("result", "err:" + msg);
                    if (notify) {
                        Context ctx = getContext();
                        BootReceiver.notifyStatus(ctx,
                                L.s(ctx, R.string.boot_notif_title_fail), msg, false);
                    }
                }
                if (!ok) Log.w(TAG, "Instrumentation finished with error: " + msg);
                broadcast(msg);
                finish(Activity.RESULT_OK, out);
            }
        }).start();
    }

    private String workBatch(boolean bootOnly, boolean notify) throws Exception {
        try {
            HiddenApiBypass.addHiddenApiExemptions("L");
        } catch (Throwable t) {
            Log.w(TAG, "HiddenApiBypass failed, continuing", t);
        }

        Context ctx = getContext();
        UiAutomation ua = adoptShellIdentityWithRetry(
                Manifest.permission.MODIFY_PHONE_STATE,
                Manifest.permission.WRITE_APN_SETTINGS,
                "android.permission.READ_PRIVILEGED_PHONE_STATE",
                "android.permission.GRANT_RUNTIME_PERMISSIONS");
        List<SubscriptionInfo> targets = new ArrayList<>();
        try {
            grantPhonePermission(ctx);
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            List<SubscriptionInfo> all = sm != null ? sm.getActiveSubscriptionInfoList() : null;
            if (all != null) {
                SharedPreferences p = Config.prefs(ctx);
                for (SubscriptionInfo si : all) {
                    if (Config.isNonTerrestrialSim(si)) continue;
                    if (!bootOnly || p.getBoolean(Config.keyOn(si.getSubscriptionId()), false)) {
                        targets.add(si);
                    }
                }
            }
        } finally {
            try { ua.dropShellPermissionIdentity(); } catch (Throwable ignored) {}
        }

        if (targets.isEmpty()) {
            return "no target SIMs";
        }

        SharedPreferences p = Config.prefs(ctx);
        StringBuilder summary = new StringBuilder();
        boolean allOk = true;
        for (SubscriptionInfo si : targets) {
            int sub = si.getSubscriptionId();
            int rawSlot = si.getSimSlotIndex();
            int resolvedSlot = ImsQueryTool.resolveSlot(ctx, sub, rawSlot);
            CharSequence name = si.getDisplayName();
            if (name == null || name.length() == 0) name = si.getCarrierName();
            if (name == null || name.length() == 0) name = "sub " + sub;
            String label = resolvedSlot >= 0 ? ("SIM " + (resolvedSlot + 1) + " (" + name + ")") : String.valueOf(name);

            boolean apn = !bootOnly && p.getBoolean(Config.keyApn(sub), false);
            boolean volte = p.getBoolean(Config.keyVolte(sub), true);
            boolean vonr = p.getBoolean(Config.keyVonr(sub), false);
            boolean sa = p.getBoolean(Config.keySa(sub), false);
            boolean vowifi = p.getBoolean(Config.keyVowifi(sub), false);
            boolean wfcRoaming = p.getBoolean(Config.keyWfcRoaming(sub), true);
            boolean baseVt = p.getBoolean(Config.keyBaseVt(sub), false);
            boolean vt = p.getBoolean(Config.keyVt(sub), baseVt);
            boolean ut = p.getBoolean(Config.keyUt(sub), true);
            boolean crossSim = p.getBoolean(Config.keyCrossSim(sub), false);
            boolean allowApn = p.getBoolean(Config.keyAllowApn(sub), true);
            boolean ltePlus = p.getBoolean(Config.keyLtePlus(sub), true);
            String s26UaArg = p.contains(Config.keyS26Ua(sub))
                    ? String.valueOf(p.getBoolean(Config.keyS26Ua(sub), false)) : "";
            String evsArg = p.contains(Config.keyEvs(sub))
                    ? String.valueOf(p.getBoolean(Config.keyEvs(sub), false)) : "";
            String ussdImsArg = p.contains(Config.keyUssdIms(sub))
                    ? String.valueOf(p.getBoolean(Config.keyUssdIms(sub), false)) : "";
            boolean baseVolte = p.getBoolean(Config.keyBaseVolte(sub), false);
            boolean baseVowifi = p.getBoolean(Config.keyBaseVowifi(sub), false);
            boolean baseUssdIms = p.getBoolean(Config.keyBaseUssdIms(sub), false);

            try {
                WorkResult wr = work("on", sub, resolvedSlot, volte, vonr, sa, vowifi, apn,
                        wfcRoaming, vt, ut, crossSim, allowApn, ltePlus,
                        s26UaArg, evsArg, ussdImsArg,
                        baseVolte, baseVowifi, baseUssdIms, true, "", "");
                if (summary.length() > 0) summary.append('\n');
                summary.append(label).append(": ").append(wr.msg);
            } catch (Throwable t) {
                allOk = false;
                if (summary.length() > 0) summary.append('\n');
                summary.append(label).append(": ").append(t.getClass().getSimpleName());
            }
        }

        if (notify) {
            int titleRes = bootOnly
                    ? (allOk ? R.string.boot_notif_title_ok : R.string.boot_notif_title_fail)
                    : (allOk ? R.string.detached_done_apply : R.string.boot_notif_title_fail);
            BootReceiver.notifyStatus(ctx, L.s(ctx, titleRes), summary.toString(), false);
        }
        return summary.toString();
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

    private WorkResult work(String action, int subId, int slot,
                            boolean volte, boolean vonr, boolean sa, boolean vowifi, boolean apn,
                            boolean wfcRoaming, boolean vt, boolean ut, boolean crossSim,
                            boolean allowApn, boolean ltePlus,
                            String s26UaArg, String evsArg, String ussdImsArg,
                            boolean baseVolte, boolean baseVowifi, boolean baseUssdIms,
                            boolean waitIms, String plmnArg, String shannonArg) throws Exception {
        try {
            HiddenApiBypass.addHiddenApiExemptions("L");
        } catch (Throwable t) {
            Log.w(TAG, "HiddenApiBypass failed, continuing", t);
        }

        UiAutomation ua = adoptShellIdentityWithRetry(
                Manifest.permission.MODIFY_PHONE_STATE,
                Manifest.permission.WRITE_APN_SETTINGS,
                "android.permission.READ_PRIVILEGED_PHONE_STATE",
                "android.permission.GRANT_RUNTIME_PERMISSIONS");
        try {
            Context ctx = getContext();
            boolean want = !"off".equals(action);
            int resolvedSlot = ImsQueryTool.resolveSlot(ctx, subId, slot);

            // 1. Auto-grant READ_PHONE_STATE so UI can read SIMs & CarrierConfig without extra prompts
            grantPhonePermission(ctx);
            if (plmnArg.isEmpty() && subId > 0) {
                Config.Baseline bl = Config.readBaseline(ctx, subId);
                baseVolte = baseVolte || bl.volte;
                baseVowifi = baseVowifi || bl.vowifi;
                baseUssdIms = baseUssdIms || bl.ussdIms;
            }

            // 2. Provision all operator APNs from CARRIER_DB (when applying), or restore defaults on reset
            String apnSummary = "";
            String plmn = plmnArg.isEmpty() ? resolvePlmn(ctx, subId) : plmnArg;
            CarrierDb.Entry entry = CarrierDb.lookup(ctx, subId, plmn);
            if (want && apn && entry != null) {
                ApnProvisioner.Result r = ApnProvisioner.provision(ctx, subId, entry);
                if (r.provisioned) {
                    apnSummary = " · APN " + entry.mnoName + " (" + r.totalCount + " APNs, " + entry.ratMode + ")";
                }
            } else if (!want && entry != null) {
                ApnProvisioner.restoreDefaultApns(ctx, subId);
            }

            // 3. Persistent VoLTE / IMS opt-in & VoWiFi settings in siminfo / ProvisioningManager
            // KEY_VOIMS_OPT_IN_STATUS forces VoLTE on at the platform level, so tie it strictly to `volte`.
            // setAdvancedCallingSettingEnabled(true) is required by Shannon IMS as the master IMS gate
            // even for VoWiFi-only (otherwise ImsConnectivityMgr.turnOnIms ignores with "VoLTE toggle is OFF").
            boolean wantIms = volte || vowifi || vonr;
            boolean optInOk = false;
            if (want) {
                if (volte) {
                    optInOk = setPersistentVolte(subId, true, true);
                } else if (wantIms) {
                    setPersistentVolte(subId, false, true);
                } else if (!baseVolte) {
                    setPersistentVolte(subId, false, false);
                }
                if (vowifi) {
                    setPersistentVowifi(subId, true, wfcRoaming);
                } else if (!baseVowifi) {
                    setPersistentVowifi(subId, false, false);
                }
            } else {
                if (!baseVolte) {
                    setPersistentVolte(subId, false, false);
                }
                if (!baseVowifi) {
                    setPersistentVowifi(subId, false, false);
                }
            }

            // 4. CarrierConfig override (try persistent=true first, fall back to persistent=false)
            boolean inGoogle = (entry == null) && (baseVolte || baseVowifi);
            boolean defaultS26Ua = (entry != null) && entry.hasCustomUa;
            boolean useS26Ua = s26UaArg.isEmpty() ? defaultS26Ua : "true".equals(s26UaArg);
            boolean defaultEvs = (entry != null) && entry.evsEnabled;
            boolean useEvs = evsArg.isEmpty() ? defaultEvs : "true".equals(evsArg);
            boolean defaultUssdIms = (entry != null) ? entry.ussi : baseUssdIms;
            boolean useUssdIms = ussdImsArg.isEmpty() ? defaultUssdIms : "true".equals(ussdImsArg);
            String imsUserAgent = (want && useS26Ua)
                    ? (entry != null ? entry.imsUserAgent : CarrierDb.SAMSUNG_S26_IMS_UA)
                    : null;
            boolean shannonIms = shannonArg.isEmpty()
                    ? Config.hasShannonIms(ctx) : "true".equals(shannonArg);
            CarrierConfigManager ccm = ctx.getSystemService(CarrierConfigManager.class);
            if (shannonIms && !inGoogle && (!want || !useEvs)) {
                // Revert persisted AIMS_PREF_AUDIO_CODEC_VAL in ShannonImsService SQLite DB back to AMR-WB/NB
                try {
                    invokeOverrideConfig(ccm, subId, Config.buildEvsCleanup(plmn, vowifi, entry));
                    Thread.sleep(550L);
                } catch (Throwable ignored) {}
            }
            SharedPreferences prefs = Config.prefs(ctx);
            boolean wantNr = want && (sa || vonr);
            long preUserMask = readAllowedNetworkTypes(ctx, subId, TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER);
            long preCarrierMask = readAllowedNetworkTypes(ctx, subId, TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER);

            PersistableBundle values = want
                    ? Config.build(volte, vonr, sa, vowifi, wfcRoaming, vt, ut, useUssdIms, crossSim,
                            allowApn, ltePlus, imsUserAgent, useEvs, shannonIms, entry, plmn,
                            baseVolte, baseVowifi)
                    : null;
            boolean persistent = applyCarrierConfig(ccm, subId, values);
            long configAppliedAt = SystemClock.elapsedRealtime();

            // Verify applied config version when enabling, and persist SIM applied state & options in prefs
            if (want) {
                if (subId > 0 && plmnArg.isEmpty()) {
                    SharedPreferences.Editor ed = prefs.edit()
                            .putBoolean(Config.keyOn(subId), true)
                            .putBoolean(Config.keyVolte(subId), volte)
                            .putBoolean(Config.keyVowifi(subId), vowifi)
                            .putBoolean(Config.keyVonr(subId), vonr)
                            .putBoolean(Config.keySa(subId), sa)
                            .putBoolean(Config.keyS26Ua(subId), useS26Ua)
                            .putBoolean(Config.keyEvs(subId), useEvs)
                            .putBoolean(Config.keyVt(subId), vt)
                            .putBoolean(Config.keyWfcRoaming(subId), wfcRoaming)
                            .putBoolean(Config.keyUt(subId), ut)
                            .putBoolean(Config.keyUssdIms(subId), useUssdIms)
                            .putBoolean(Config.keyCrossSim(subId), crossSim)
                            .putBoolean(Config.keyLtePlus(subId), ltePlus)
                            .putBoolean(Config.keyAllowApn(subId), allowApn);
                    if (apn || !prefs.contains(Config.keyApn(subId))) {
                        ed.putBoolean(Config.keyApn(subId), apn);
                    }
                    ed.apply();
                }
                try {
                    PersistableBundle verify = ccm.getConfigForSubId(subId, Config.CONFIG_VERSION_KEY);
                    if (verify != null && verify.getInt(Config.CONFIG_VERSION_KEY, 0) == Config.CONFIG_VERSION) {
                        Log.i(TAG, "overrideConfig verified for subId=" + subId + ", persistent=" + persistent);
                    }
                } catch (Throwable ignored) {}
            }

            // Wait for CarrierConfigLoader's async CARRIER_CONFIG_CHANGED broadcast to settle
            long settleWait = CARRIER_CONFIG_SETTLE_MS - (SystemClock.elapsedRealtime() - configAppliedAt);
            if (settleWait > 0L) {
                try { Thread.sleep(settleWait); } catch (InterruptedException ignored) {}
            }

            // 5. 5G NR radio gates, Tensor Shannon RIL LTE+ CA node (12300), and coalesced IMS stack reset
            applyNrRadioGates(ctx, prefs, subId, wantNr, preUserMask, preCarrierMask);
            if (resolvedSlot >= 0) {
                if (shannonIms) {
                    applyTensorRilLteCa(prefs, subId, resolvedSlot, want && ltePlus);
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

            ImsQueryTool.RegState regState = null;
            if (want) {
                if (waitIms) {
                    boolean expectIms = volte || vowifi || vonr;
                    boolean preferWifi = vowifi && Adb.isWifiConnected(ctx);
                    regState = awaitIms(subId, resolvedSlot, expectIms, preferWifi, 15_000L);
                }
            } else if (!baseVolte && !baseVowifi) {
                // On Reset for non-IMS stock profiles, wait briefly for deregistration
                regState = awaitIms(subId, resolvedSlot, false, false, 5_000L);
            } else {
                // On Reset for stock-IMS profiles (e.g. roaming / no-service eSIM), do not block 25s
                try { Thread.sleep(1000L); } catch (InterruptedException ignored) {}
                regState = ImsQueryTool.queryImsRegistration(subId, resolvedSlot);
            }

            Boolean ims = regState != null ? Boolean.valueOf(regState.registered) : null;
            String imsTech = regState != null ? regState.tech : "";
            String base;
            if (ims != null) {
                String imsLabel = L.s(ctx, ims ? R.string.ims_reg : R.string.ims_unreg);
                if (ims && !imsTech.isEmpty()) {
                    imsLabel = imsLabel + " (" + imsTech + ")";
                }
                base = L.s(ctx, R.string.result_fmt,
                        L.s(ctx, want ? R.string.st_on : R.string.st_off),
                        imsLabel);
            } else {
                base = L.s(ctx, want ? R.string.st_on : R.string.st_off);
            }
            StringBuilder details = new StringBuilder(base);
            if (want) {
                details.append(persistent ? " [persistent]" : (optInOk ? " [VoLTE opt-in]" : ""));
                details.append(apnSummary);
            }
            return new WorkResult(details.toString(), ims, imsTech);
        } finally {
            try { ua.dropShellPermissionIdentity(); } catch (Throwable ignored) {}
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
    private boolean setPersistentVolte(int subId, boolean optIn, boolean advCalling) {
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            int keyOptIn = pmClass.getField("KEY_VOIMS_OPT_IN_STATUS").getInt(null);
            int targetVal = optIn ? 1 : 0;

            Method getVal = pmClass.getMethod("getProvisioningIntValue", int.class);
            Method setVal = pmClass.getMethod("setProvisioningIntValue", int.class, int.class);
            int curVal = (Integer) getVal.invoke(pm, keyOptIn);
            if (curVal != targetVal) {
                int rc = (Integer) setVal.invoke(pm, keyOptIn, targetVal);
                Log.i(TAG, "setProvisioningIntValue(KEY_VOIMS_OPT_IN_STATUS=" + targetVal + ") rc=" + rc);
            }

            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmTelClass.getMethod("setAdvancedCallingSettingEnabled", boolean.class).invoke(mmTel, advCalling);
            return optIn;
        } catch (Throwable t) {
            Log.w(TAG, "setPersistentVolte non-fatal failure: " + t.getMessage());
            return false;
        }
    }

    /**
     * Enables VoWiFi and VoWiFi Roaming in siminfo via ImsMmTelManager and ProvisioningManager
     * (keys 27 = KEY_VOICE_OVER_WIFI_ENABLED_OVERRIDE, 26 = KEY_VOICE_OVER_WIFI_ROAMING_ENABLED_OVERRIDE).
     * Leaves wfc_ims_mode / wfc_ims_roaming_mode in siminfo untouched so CarrierConfig's
     * carrier_default_wfc_ims_mode_int = 2 (WIFI_PREFERRED) applies by default while preserving
     * any mode manually selected by the user in SIM settings.
     */
    private void setPersistentVowifi(int subId, boolean enable, boolean enableRoaming) {
        boolean roam = enable && enableRoaming;
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmTelClass.getMethod("setVoWiFiSettingEnabled", boolean.class).invoke(mmTel, enable);
            mmTelClass.getMethod("setVoWiFiRoamingSettingEnabled", boolean.class).invoke(mmTel, roam);
        } catch (Throwable t) {
            Log.w(TAG, "setVoWiFiSettingEnabled non-fatal failure: " + t.getMessage());
        }
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            Method setVal = pmClass.getMethod("setProvisioningIntValue", int.class, int.class);
            setVal.invoke(pm, 27, enable ? 1 : 0); // KEY_VOICE_OVER_WIFI_ENABLED_OVERRIDE
            setVal.invoke(pm, 26, roam ? 1 : 0);   // KEY_VOICE_OVER_WIFI_ROAMING_ENABLED_OVERRIDE
        } catch (Throwable t) {
            Log.w(TAG, "setPersistentVowifi provisioning non-fatal failure: " + t.getMessage());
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
