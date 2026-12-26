package com.bp.pixel_ims_apn_tuner;

import android.content.AttributionSource;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.PersistableBundle;
import android.os.Process;
import android.os.SystemClock;
import android.telephony.TelephonyManager;
import android.util.Base64;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Standalone privileged helper executed via `CLASSPATH=<apk> app_process /system/bin ...ShellApplier`
 * on Android 12–13 (API 31–33), where `am instrument` lacks `--no-restart` and would otherwise
 * force-stop {@link MainActivity}. Running in a separate `app_process` JVM as `uid 2000`
 * (`com.android.shell`) applies CarrierConfig, siminfo/ProvisioningManager, APN, radio gates, and
 * IMS reset synchronously while {@link MainActivity} stays open on screen without closing.
 */
public final class ShellApplier {

    private static final long CARRIER_CONFIG_SETTLE_MS = 650L;
    private static final long MIN_IMS_RESET_INTERVAL_MS = 2_200L;

    private static final String CAP_NR_DUAL_CONNECTIVITY =
            "CAPABILITY_NR_DUAL_CONNECTIVITY_CONFIGURATION_AVAILABLE";
    private static final int NR_DUAL_CONNECTIVITY_ENABLE  = 1;
    private static final int NR_DUAL_CONNECTIVITY_DISABLE = 2;

    // Samsung SLSI OemRilHook Binder service on Tensor Pixels (Pixel 6–10; absent on non-Samsung modems)
    private static final String OEM_RIL_SERVICE    = "telephony.oem.oemrilhook";
    private static final String OEM_RIL_DESCRIPTOR = "com.samsung.slsi.telephony.oem.oemrilhook.IOemRilHook";
    private static final int OEM_RIL_TX_GET_RADIO_NODE     = IBinder.FIRST_CALL_TRANSACTION;
    private static final int OEM_RIL_TX_SET_RADIO_NODE_INT = IBinder.FIRST_CALL_TRANSACTION + 1;
    private static final int SHANNON_NODE_LTE_CA_ENABLEMENT = 12300;

    private static Object cachedActivityThread;
    private static Context cachedShellCtx;
    private static Context cachedAppResCtx;

    public static void main(String[] args) {
        Config.ensureHiddenApiExemptions();

        ImsQueryTool.ensureTelephonyServiceManager();

        Map<String, String> kv = new HashMap<>();
        if (args != null) {
            for (String a : args) {
                if (a == null) continue;
                int eq = a.indexOf('=');
                if (eq > 0) {
                    kv.put(a.substring(0, eq), a.substring(eq + 1));
                }
            }
        }

        try {
            String mode = getStr(kv, "mode", "apply");
            int subId = Integer.parseInt(getStr(kv, "sub", "-1"));
            int slot = Integer.parseInt(getStr(kv, "slot", "-1"));
            long lastReset = Long.parseLong(getStr(kv, "last_reset", "-1"));

            if ("reset_ims".equals(mode)) {
                if (slot >= 0) {
                    long rstAt = resetImsCoalesced(subId, slot, lastReset);
                    System.out.println("RESET_AT:" + rstAt);
                }
                String waitMode = getStr(kv, "wait_mode", "none");
                if ("on".equals(waitMode)) {
                    boolean exp = "true".equals(getStr(kv, "expect_ims", "true"));
                    boolean prefWifi = "true".equals(getStr(kv, "prefer_wifi", "false"));
                    ImsQueryTool.RegState rs = awaitIms(subId, slot, exp, prefWifi, 15_000L);
                    if (rs != null) {
                        System.out.println("IMS:" + rs.registered);
                        if (!rs.tech.isEmpty()) {
                            System.out.println("TECH:" + rs.tech);
                        }
                    }
                }
                System.out.println("DONE:ok");
                return;
            }

            if ("clean_stale".equals(mode)) {
                applyCarrierConfigBinder(subId, null);
                String scrubB64 = getStr(kv, "scrub", "none");
                if (!"none".equals(scrubB64)) {
                    PersistableBundle scrub = decodeBundle(scrubB64);
                    if (scrub != null) {
                        try {
                            invokeOverrideBinder(subId, scrub);
                            Thread.sleep(550L);
                        } catch (Throwable ignored) {}
                        applyCarrierConfigBinder(subId, null);
                    }
                }
                Thread.sleep(CARRIER_CONFIG_SETTLE_MS);
                if (slot >= 0) {
                    long rstAt = resetImsCoalesced(subId, slot, lastReset);
                    System.out.println("RESET_AT:" + rstAt);
                }
                System.out.println("DONE:ok");
                return;
            }

            boolean want = "true".equals(getStr(kv, "want", "true"));
            if (want && subId > 0) {
                emitPreApplyMmTel(subId);
            }

            // 1. Optional APN provisioning (Android 13 / API 33 where Shell holds WRITE_APN_SETTINGS)
            String apnOp = getStr(kv, "apn_op", "none");
            if (!"none".equals(apnOp)) {
                runApnOp(apnOp, subId, getStr(kv, "plmn", ""),
                        "true".equals(getStr(kv, "vowifi", "false")),
                        getStr(kv, "gsma_snap", "none"));
            }

            // 2. Capture pre-override NR network bitmasks when needed
            String nrMode = getStr(kv, "nr_mode", "skip");
            long preUserMask = -1L;
            long preCarrierMask = -1L;
            if (!"skip".equals(nrMode) && subId > 0) {
                preUserMask = readAllowedNetworkTypes(subId, TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER);
                preCarrierMask = readAllowedNetworkTypes(subId, TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER);
            }

            // 3. Optional Shannon EVS/foreign scrub + CarrierConfig override via ICarrierConfigLoader
            String scrubB64 = getStr(kv, "scrub", "none");
            if (!"none".equals(scrubB64)) {
                PersistableBundle scrub = decodeBundle(scrubB64);
                if (scrub != null) {
                    try {
                        invokeOverrideBinder(subId, scrub);
                        Thread.sleep(550L);
                    } catch (Throwable ignored) {}
                }
            }

            String bundleB64 = getStr(kv, "bundle", "null");
            PersistableBundle values = "null".equals(bundleB64) ? null : decodeBundle(bundleB64);
            boolean persistent = applyCarrierConfigBinder(subId, values);
            System.out.println("PERSISTENT:" + persistent);

            Thread.sleep(CARRIER_CONFIG_SETTLE_MS);

            String restoreDispB64 = getStr(kv, "restore_disp_b64", "none");
            if (!"none".equals(restoreDispB64) && subId > 0) {
                try {
                    String targetDisp = new String(Base64.decode(restoreDispB64, Base64.DEFAULT),
                            java.nio.charset.StandardCharsets.UTF_8);
                    if (Config.restoreCarrierDisplayName(targetDisp, subId)) {
                        System.out.println("DISP_RESTORED:true");
                    }
                } catch (Throwable ignored) {}
            }

            // 4. Persistent VoLTE / VoWiFi / Cross-SIM in siminfo & ProvisioningManager
            boolean qtiProv = "true".equals(getStr(kv, "qti_prov", "false"));
            boolean qtiVt = "true".equals(getStr(kv, "qti_vt", "false"));
            String volteMode = getStr(kv, "volte_mode", "skip");
            boolean optInOk = false;
            if ("optin".equals(volteMode)) {
                optInOk = setPersistentVolte(subId, true, true, qtiProv, qtiVt);
            } else if ("adv_only".equals(volteMode)) {
                setPersistentVolte(subId, false, true, qtiProv, qtiVt);
            } else if ("off".equals(volteMode)) {
                setPersistentVolte(subId, false, false, qtiProv, qtiVt);
            } else if (qtiProv && !want && !qtiVt) {
                setQtiVtProvisioning(subId, false);
            }
            System.out.println("OPTIN_OK:" + optInOk);

            String wfcMode = getStr(kv, "wfc_mode", "skip");
            if ("on".equals(wfcMode)) {
                boolean roam = "true".equals(getStr(kv, "wfc_roam", "true"));
                boolean initQtiCell = "true".equals(getStr(kv, "qti_cell_pref", "false"));
                boolean forceWifiPref = "true".equals(getStr(kv, "force_wifi_pref", "false"));
                setPersistentVowifi(subId, true, roam, initQtiCell, forceWifiPref);
            } else if ("off".equals(wfcMode)) {
                setPersistentVowifi(subId, false, false, false, false);
            }
            if (subId > 0) {
                int reqWfcPref = Integer.parseInt(getStr(kv, "wfc_mode_pref", "-1"));
                int origWfcPref = Integer.parseInt(getStr(kv, "orig_wfc_mode", "-1"));
                syncUserWfcMode(subId, want, "true".equals(getStr(kv, "vowifi", "false")),
                        "true".equals(getStr(kv, "wfc_roam", "true")), reqWfcPref, origWfcPref);
            }

            String crossSim = getStr(kv, "cross_sim", "skip");
            if (!"skip".equals(crossSim) && subId > 0) {
                int origAutoSw = Integer.parseInt(getStr(kv, "orig_auto_sw", "-1"));
                setPersistentCrossSim(subId, "on".equals(crossSim), want, origAutoSw);
            }

            // 5. Optional 5G NR radio gates, Tensor Shannon LTE+ CA node, and IMS stack reset
            if ("on".equals(nrMode)) {
                applyNrEnable(subId, preUserMask, preCarrierMask);
            } else if ("off".equals(nrMode)) {
                long origCarrier = Long.parseLong(getStr(kv, "orig_net_carrier", "-1"));
                long origUser = Long.parseLong(getStr(kv, "orig_net_user", "-1"));
                boolean origEndcOff = "true".equals(getStr(kv, "orig_endc_off", "false"));
                applyNrRestore(subId, origCarrier, origUser, origEndcOff);
            }

            String shannonCa = getStr(kv, "shannon_ca", "skip");
            if ("on".equals(shannonCa) && slot >= 0) {
                applyTensorRilLteCa(slot, true, false);
            } else if ("off".equals(shannonCa) && slot >= 0) {
                applyTensorRilLteCa(slot, false, "true".equals(getStr(kv, "orig_ril_ca_off", "false")));
            }

            if (slot >= 0 && !"true".equals(getStr(kv, "skip_reset", "false"))) {
                long rstAt = resetImsCoalesced(subId, slot, lastReset);
                System.out.println("RESET_AT:" + rstAt);
            }

            // 6. Optional IMS registration check / wait
            String waitMode = getStr(kv, "wait_mode", "none");
            ImsQueryTool.RegState rs = null;
            if ("on".equals(waitMode)) {
                boolean exp = "true".equals(getStr(kv, "expect_ims", "true"));
                boolean prefWifi = "true".equals(getStr(kv, "prefer_wifi", "false"));
                rs = awaitIms(subId, slot, exp, prefWifi, 15_000L);
            } else if ("off_dereg".equals(waitMode)) {
                rs = awaitIms(subId, slot, false, false, 5_000L);
            } else if ("off_quick".equals(waitMode)) {
                Thread.sleep(1_000L);
                rs = ImsQueryTool.queryImsRegistration(subId, slot);
            }
            if (rs != null) {
                System.out.println("IMS:" + rs.registered);
                if (!rs.tech.isEmpty()) {
                    System.out.println("TECH:" + rs.tech);
                }
            }
            System.out.println("DONE:ok");
        } catch (Throwable t) {
            String m = t.getMessage();
            System.out.println("ERR:" + t.getClass().getSimpleName() + ": " + String.valueOf(m));
        }
    }

    private static String getStr(Map<String, String> kv, String key, String def) {
        String v = kv.get(key);
        return (v == null || v.isEmpty()) ? def : v;
    }

    static String encodeBundle(PersistableBundle b) {
        if (b == null) return "null";
        Parcel p = Parcel.obtain();
        try {
            b.writeToParcel(p, 0);
            return Base64.encodeToString(p.marshall(), Base64.NO_WRAP);
        } finally {
            p.recycle();
        }
    }

    private static PersistableBundle decodeBundle(String b64) {
        if (b64 == null || b64.isEmpty() || "null".equals(b64)) return null;
        byte[] raw = Base64.decode(b64, Base64.DEFAULT);
        Parcel p = Parcel.obtain();
        try {
            p.unmarshall(raw, 0, raw.length);
            p.setDataPosition(0);
            return PersistableBundle.CREATOR.createFromParcel(p);
        } finally {
            p.recycle();
        }
    }

    static Context getShellContext() {
        if (cachedShellCtx != null) return cachedShellCtx;
        try {
            if (Looper.getMainLooper() == null) {
                Looper.prepareMainLooper();
            }
            Class<?> atClass = Class.forName("android.app.ActivityThread");
            cachedActivityThread = atClass.getMethod("systemMain").invoke(null);
            Context sys = (Context) atClass.getMethod("getSystemContext").invoke(cachedActivityThread);
            Context shell = sys.createPackageContext("com.android.shell", 0);
            AttributionSource as = new AttributionSource.Builder(Process.myUid())
                    .setPackageName("com.android.shell")
                    .build();
            for (Field f : shell.getClass().getDeclaredFields()) {
                f.setAccessible(true);
                String fn = f.getName();
                if ("mOpPackageName".equals(fn) || "mBasePackageName".equals(fn)) {
                    f.set(shell, "com.android.shell");
                } else if ("mAttributionSource".equals(fn)) {
                    f.set(shell, as);
                }
            }
            cachedShellCtx = shell;
            cachedAppResCtx = sys.createPackageContext(
                    "com.bp.pixel_ims_apn_tuner", Context.CONTEXT_IGNORE_SECURITY);
        } catch (Throwable ignored) {}
        return cachedShellCtx;
    }

    static IBinder installExternalProvider(Context shellCtx, String authority) {
        if (shellCtx == null || cachedActivityThread == null) return null;
        IBinder token = new Binder();
        try {
            Object iam = Class.forName("android.app.ActivityManager")
                    .getMethod("getService").invoke(null);
            Object holder = iam.getClass().getMethod(
                    "getContentProviderExternal", String.class, int.class, IBinder.class, String.class)
                    .invoke(iam, authority, 0, token, "*cmd*");
            if (holder == null) return null;
            ProviderInfo pInfo = (ProviderInfo) holder.getClass().getField("info").get(holder);
            for (Method m : cachedActivityThread.getClass().getDeclaredMethods()) {
                if ("installProvider".equals(m.getName()) && m.getParameterTypes().length == 6) {
                    m.setAccessible(true);
                    m.invoke(cachedActivityThread, shellCtx, holder, pInfo, false, true, true);
                    return token;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    static void releaseExternalProvider(String authority, IBinder token) {
        if (token == null) return;
        try {
            Object iam = Class.forName("android.app.ActivityManager")
                    .getMethod("getService").invoke(null);
            iam.getClass().getMethod(
                    "removeContentProviderExternalAsUser", String.class, IBinder.class, int.class)
                    .invoke(iam, authority, token, 0);
        } catch (Throwable ignored) {}
    }

    private static void emitPreApplyMmTel(int subId) {
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (mmTel == null) return;
            int v = -1;
            int w = -1;
            try {
                Object rv = mmTelClass.getMethod("isAdvancedCallingSettingEnabled").invoke(mmTel);
                if (rv instanceof Boolean) v = ((Boolean) rv).booleanValue() ? 1 : 0;
            } catch (Throwable ignored) {}
            try {
                Object rw = mmTelClass.getMethod("isVoWiFiSettingEnabled").invoke(mmTel);
                if (rw instanceof Boolean) w = ((Boolean) rw).booleanValue() ? 1 : 0;
            } catch (Throwable ignored) {}
            System.out.println("MMTEL_PRE:" + v + ":" + w);
        } catch (Throwable ignored) {}
    }

    private static void runApnOp(String apnOp, int subId, String plmn, boolean vowifi, String gsmaSnapB64) {
        IBinder token = null;
        try {
            Context shellCtx = getShellContext();
            if (shellCtx == null) return;
            token = installExternalProvider(shellCtx, "telephony");
            if ("prov_db".equals(apnOp) && cachedAppResCtx != null) {
                CarrierDb.Entry entry = CarrierDb.lookup(cachedAppResCtx, subId, plmn);
                if (entry != null) {
                    ApnProvisioner.Result r = ApnProvisioner.provision(shellCtx, subId, entry);
                    if (r.provisioned) {
                        System.out.println("APN_SUMMARY: · APN " + entry.mnoName
                                + " (" + r.totalCount + " APNs, " + entry.ratMode + ")");
                    }
                }
            } else if ("restore_db".equals(apnOp)) {
                ApnProvisioner.restoreDefaultApns(shellCtx, subId);
            } else if ("prov_gsma".equals(apnOp)) {
                InMemoryPrefs memPrefs = new InMemoryPrefs();
                ApnProvisioner.Result r = ApnProvisioner.provisionGsmaImsApn(shellCtx, memPrefs, subId, plmn, vowifi);
                String savedSnap = memPrefs.getString(Config.keyOrigGsmaImsApn(subId), null);
                if (savedSnap != null && !savedSnap.isEmpty()) {
                    System.out.println("GSMA_SNAP:" + Base64.encodeToString(
                            savedSnap.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP));
                }
                if (r.provisioned) {
                    System.out.println("APN_SUMMARY: · APN " + r.summary);
                }
            } else if ("rm_gsma".equals(apnOp)) {
                InMemoryPrefs memPrefs = new InMemoryPrefs();
                if (gsmaSnapB64 != null && !gsmaSnapB64.isEmpty() && !"none".equals(gsmaSnapB64)) {
                    String decoded = new String(Base64.decode(gsmaSnapB64, Base64.DEFAULT),
                            java.nio.charset.StandardCharsets.UTF_8);
                    memPrefs.putInitial(Config.keyOrigGsmaImsApn(subId), decoded);
                }
                ApnProvisioner.removeGsmaImsApn(shellCtx, memPrefs, subId, plmn);
                if (!memPrefs.contains(Config.keyOrigGsmaImsApn(subId))) {
                    System.out.println("GSMA_SNAP_CLEARED:true");
                }
            }
        } catch (Throwable ignored) {
        } finally {
            releaseExternalProvider("telephony", token);
        }
    }

    private static boolean applyCarrierConfigBinder(int subId, PersistableBundle values) throws Exception {
        if (values != null) {
            try {
                invokeOverrideBinder(subId, null);
            } catch (Throwable ignored) {}
        }
        return invokeOverrideBinder(subId, values);
    }

    private static boolean invokeOverrideBinder(int subId, PersistableBundle values) throws Exception {
        Class<?> sm = Class.forName("android.os.ServiceManager");
        IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "carrier_config");
        if (b == null) throw new IllegalStateException("carrier_config service unavailable");
        Object loader = Class.forName("com.android.internal.telephony.ICarrierConfigLoader$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, b);
        Class<?> cls = Class.forName("com.android.internal.telephony.ICarrierConfigLoader");
        try {
            Method override3 = cls.getMethod("overrideConfig", int.class, PersistableBundle.class, boolean.class);
            try {
                override3.invoke(loader, subId, values, true);
                return true;
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof SecurityException) {
                    override3.invoke(loader, subId, values, false);
                    return false;
                }
                throw e;
            }
        } catch (NoSuchMethodException e) {
            Method override2 = cls.getMethod("overrideConfig", int.class, PersistableBundle.class);
            override2.invoke(loader, subId, values);
            return false;
        }
    }

    private static int resolveProvisioningKey(Class<?> pmClass, String fieldName, int fallback) {
        try {
            return pmClass.getField(fieldName).getInt(null);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static boolean setProvisioningInt(Object pm, Method setVal, int key, int value) {
        try {
            setVal.invoke(pm, key, value);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean setPersistentVolte(int subId, boolean optIn, boolean advCalling,
                                              boolean qtiProv, boolean qtiVt) {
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
                if (setProvisioningInt(pm, setVal, keyOptIn, targetVal)) {
                    wroteOptIn = optIn;
                }
                if (qtiProv) {
                    int keyVolteProv = resolveProvisioningKey(pmClass, "KEY_VOLTE_PROVISIONING_STATUS", 10);
                    int keyVtProv = resolveProvisioningKey(pmClass, "KEY_VT_PROVISIONING_STATUS", 11);
                    int keyVolteUserOptIn = resolveProvisioningKey(pmClass, "KEY_VOLTE_USER_OPT_IN_STATUS", 30);
                    if (setProvisioningInt(pm, setVal, keyVolteProv, targetVal)) {
                        wroteOptIn = wroteOptIn || optIn;
                    }
                    setProvisioningInt(pm, setVal, keyVtProv, qtiVt ? 1 : 0);
                    setProvisioningInt(pm, setVal, keyVolteUserOptIn, targetVal);
                }
            }
        } catch (Throwable ignored) {}
        if (optIn || advCalling) {
            setAdvancedCallingToggle(subId, advCalling);
        }
        return wroteOptIn;
    }

    private static void setQtiVtProvisioning(int subId, boolean enabled) {
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (pm != null) {
                Method setVal = pmClass.getMethod("setProvisioningIntValue", int.class, int.class);
                int keyVtProv = resolveProvisioningKey(pmClass, "KEY_VT_PROVISIONING_STATUS", 11);
                setProvisioningInt(pm, setVal, keyVtProv, enabled ? 1 : 0);
            }
        } catch (Throwable ignored) {}
    }

    private static void setAdvancedCallingToggle(int subId, boolean enabled) {
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmTelClass.getMethod("setAdvancedCallingSettingEnabled", boolean.class).invoke(mmTel, enabled);
        } catch (Throwable ignored) {}
    }

    private static void setPersistentVowifi(int subId, boolean enable, boolean enableRoaming,
                                            boolean initQtiCellularPref, boolean forceWifiPref) {
        boolean roam = enable && enableRoaming;
        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            int keyWfcEnabled = 28;
            try {
                keyWfcEnabled = pmClass.getField("KEY_VOICE_OVER_WIFI_ENABLED_OVERRIDE").getInt(null);
            } catch (Throwable ignored) {}
            int keyWfcRoam = 26;
            try {
                keyWfcRoam = pmClass.getField("KEY_VOICE_OVER_WIFI_ROAMING_ENABLED_OVERRIDE").getInt(null);
            } catch (Throwable ignored) {}
            Method setVal = pmClass.getMethod("setProvisioningIntValue", int.class, int.class);
            setVal.invoke(pm, keyWfcEnabled, enable ? 1 : 0);
            setVal.invoke(pm, keyWfcRoam, roam ? 1 : 0);
        } catch (Throwable ignored) {}
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmTelClass.getMethod("setVoWiFiSettingEnabled", boolean.class).invoke(mmTel, enable);
            mmTelClass.getMethod("setVoWiFiRoamingSettingEnabled", boolean.class).invoke(mmTel, roam);
            if (enable && forceWifiPref) {
                try {
                    Object curMode = mmTelClass.getMethod("getVoWiFiModeSetting").invoke(mmTel);
                    if (curMode instanceof Integer && ((Integer) curMode).intValue() == 1) {
                        mmTelClass.getMethod("setVoWiFiModeSetting", int.class).invoke(mmTel, 2);
                    }
                } catch (Throwable ignored) {}
            } else if (enable && initQtiCellularPref) {
                try {
                    Object curMode = mmTelClass.getMethod("getVoWiFiModeSetting").invoke(mmTel);
                    if (curMode instanceof Integer && ((Integer) curMode).intValue() == 2) {
                        mmTelClass.getMethod("setVoWiFiModeSetting", int.class).invoke(mmTel, 1);
                    }
                    System.out.println("QTI_CELL_PREF_SET:true");
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private static void syncUserWfcMode(int subId, boolean want, boolean vowifi, boolean wfcRoaming,
                                        int requestedMode, int origMode) {
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (mmTel == null) return;
            Method getMode = mmTelClass.getMethod("getVoWiFiModeSetting");
            Method setMode = mmTelClass.getMethod("setVoWiFiModeSetting", int.class);
            if (want && vowifi && requestedMode >= 0 && requestedMode <= 2) {
                if (origMode < 0) {
                    Object cur = getMode.invoke(mmTel);
                    if (cur instanceof Integer) {
                        int cv = ((Integer) cur).intValue();
                        if (cv >= 0 && cv <= 2) {
                            System.out.println("WFC_MODE_ORIG:" + cv);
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
            } else if (origMode >= 0 && origMode <= 2) {
                setMode.invoke(mmTel, origMode);
                System.out.println("WFC_MODE_RESTORED:true");
            }
        } catch (Throwable ignored) {}
    }

    private static void setPersistentCrossSim(int subId, boolean enable, boolean want, int origAutoSw) {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                TelephonyManager subTm = getSubTelephonyManager(subId);
                if (subTm != null) {
                    final int policyAutoSwitch = 3;
                    Method isEnabled = TelephonyManager.class.getMethod("isMobileDataPolicyEnabled", int.class);
                    Method setEnabled = TelephonyManager.class.getMethod("setMobileDataPolicyEnabled", int.class, boolean.class);
                    if (enable) {
                        boolean cur = Boolean.TRUE.equals(isEnabled.invoke(subTm, policyAutoSwitch));
                        System.out.println("AUTO_SW_ORIG:" + (cur ? 1 : 0));
                        if (!cur) {
                            setEnabled.invoke(subTm, policyAutoSwitch, true);
                        }
                    } else if (origAutoSw == 0 || (want && origAutoSw == 1)) {
                        setEnabled.invoke(subTm, policyAutoSwitch, false);
                    }
                }
            } catch (Throwable ignored) {}
        }
        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            mmTelClass.getMethod("setCrossSimCallingEnabled", boolean.class).invoke(mmTel, enable);
        } catch (Throwable ignored) {}
    }

    private static TelephonyManager getSubTelephonyManager(int subId) {
        Context ctx = getShellContext();
        if (ctx == null) return null;
        TelephonyManager tm = ctx.getSystemService(TelephonyManager.class);
        if (tm == null) return null;
        if (subId > 0) {
            TelephonyManager subTm = tm.createForSubscriptionId(subId);
            if (subTm != null) return subTm;
        }
        return tm;
    }

    private static long readAllowedNetworkTypes(int subId, int reason) {
        try {
            TelephonyManager tm = getSubTelephonyManager(subId);
            return tm != null ? tm.getAllowedNetworkTypesForReason(reason) : -1L;
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private static void applyNrEnable(int subId, long preUserMask, long preCarrierMask) {
        TelephonyManager tm = getSubTelephonyManager(subId);
        if (tm == null) return;
        final long reqMask = TelephonyManager.NETWORK_TYPE_BITMASK_LTE
                | TelephonyManager.NETWORK_TYPE_BITMASK_NR;
        boolean savedEndcOff = false;
        long savedCarrier = -1L;
        long savedUser = -1L;

        try {
            Method isCap = TelephonyManager.class.getMethod("isRadioInterfaceCapabilitySupported", String.class);
            if (Boolean.TRUE.equals(isCap.invoke(tm, CAP_NR_DUAL_CONNECTIVITY))) {
                Method isEndc = TelephonyManager.class.getMethod("isNrDualConnectivityEnabled");
                if (!Boolean.TRUE.equals(isEndc.invoke(tm))) {
                    savedEndcOff = true;
                    Method setEndc = TelephonyManager.class.getMethod("setNrDualConnectivityState", int.class);
                    setEndc.invoke(tm, NR_DUAL_CONNECTIVITY_ENABLE);
                }
            }
        } catch (Throwable ignored) {}

        try {
            long curCarrier = tm.getAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER);
            if (preCarrierMask > 0 && (preCarrierMask & reqMask) != reqMask) {
                savedCarrier = preCarrierMask;
            }
            if (curCarrier > 0 && (curCarrier & reqMask) != reqMask) {
                if (savedCarrier < 0) savedCarrier = curCarrier;
                tm.setAllowedNetworkTypesForReason(
                        TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER, curCarrier | reqMask);
            }
        } catch (Throwable ignored) {}

        try {
            long curUser = tm.getAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER);
            if (curUser > 0 && (curUser & reqMask) != reqMask) {
                savedUser = preUserMask > 0 ? preUserMask : curUser;
                tm.setAllowedNetworkTypesForReason(
                        TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER, curUser | reqMask);
            }
        } catch (Throwable ignored) {}

        System.out.println("NR_ORIG:" + savedEndcOff + ":" + savedCarrier + ":" + savedUser);
    }

    private static void applyNrRestore(int subId, long origCarrier, long origUser, boolean origEndcOff) {
        TelephonyManager tm = getSubTelephonyManager(subId);
        if (tm == null) return;
        if (origCarrier > 0) {
            try {
                tm.setAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER, origCarrier);
            } catch (Throwable ignored) {}
        }
        if (origUser > 0) {
            try {
                tm.setAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER, origUser);
            } catch (Throwable ignored) {}
        }
        if (origEndcOff) {
            try {
                Method setEndc = TelephonyManager.class.getMethod("setNrDualConnectivityState", int.class);
                setEndc.invoke(tm, NR_DUAL_CONNECTIVITY_DISABLE);
            } catch (Throwable ignored) {}
        }
    }

    private static void applyTensorRilLteCa(int slot, boolean enableCa, boolean origRilCaOff) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Object b = sm.getMethod("getService", String.class).invoke(null, OEM_RIL_SERVICE);
            if (!(b instanceof IBinder)) return;
            IBinder binder = (IBinder) b;
            if (enableCa) {
                String cur = readShannonRadioNode(binder, SHANNON_NODE_LTE_CA_ENABLEMENT, slot);
                if ("0".equals(cur)) {
                    System.out.println("RIL_CA_ORIG:true");
                    writeShannonRadioNodeInt(binder, SHANNON_NODE_LTE_CA_ENABLEMENT, 1, slot);
                }
            } else if (origRilCaOff) {
                writeShannonRadioNodeInt(binder, SHANNON_NODE_LTE_CA_ENABLEMENT, 0, slot);
            }
        } catch (Throwable ignored) {}
    }

    private static String readShannonRadioNode(IBinder binder, int node, int slot) throws Exception {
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

    private static boolean writeShannonRadioNodeInt(IBinder binder, int node, int value, int slot) throws Exception {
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

    private static long resetImsCoalesced(int subId, int slot, long lastResetElapsed) {
        long now = SystemClock.elapsedRealtime();
        if (lastResetElapsed >= 0L && lastResetElapsed <= now) {
            long elapsed = now - lastResetElapsed;
            if (elapsed < MIN_IMS_RESET_INTERVAL_MS) {
                try {
                    Thread.sleep(MIN_IMS_RESET_INTERVAL_MS - elapsed);
                } catch (InterruptedException ignored) {}
            }
        }
        resetImsBinder(subId, slot);
        return SystemClock.elapsedRealtime();
    }

    private static void resetImsBinder(int subId, int slot) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "phone");
            if (b != null) {
                Object phone = Class.forName("com.android.internal.telephony.ITelephony$Stub")
                        .getMethod("asInterface", IBinder.class).invoke(null, b);
                Class<?> itel = Class.forName("com.android.internal.telephony.ITelephony");
                try {
                    itel.getMethod("resetIms", int.class).invoke(phone, slot);
                    return;
                } catch (NoSuchMethodException ignored) {}
                try {
                    itel.getMethod("disableIms", int.class).invoke(phone, slot);
                    itel.getMethod("enableIms", int.class).invoke(phone, slot);
                    return;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        try {
            TelephonyManager tm = getSubTelephonyManager(subId);
            if (tm != null) {
                Method m = TelephonyManager.class.getMethod("resetIms", int.class);
                m.invoke(tm, slot);
            }
        } catch (Throwable ignored) {}
    }

    private static ImsQueryTool.RegState awaitIms(int subId, int slot, boolean want,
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
            try { Thread.sleep(1_000L); } catch (InterruptedException e) { break; }
        }
        return cur;
    }

    private static final class InMemoryPrefs implements android.content.SharedPreferences {
        private final Map<String, Object> data = new HashMap<>();

        void putInitial(String key, String value) {
            if (key != null && value != null) data.put(key, value);
        }

        @Override public Map<String, ?> getAll() { return new HashMap<>(data); }
        @Override public String getString(String k, String def) {
            Object v = data.get(k);
            return v instanceof String ? (String) v : def;
        }
        @SuppressWarnings("unchecked")
        @Override public java.util.Set<String> getStringSet(String k, java.util.Set<String> def) {
            Object v = data.get(k);
            return v instanceof java.util.Set ? (java.util.Set<String>) v : def;
        }
        @Override public int getInt(String k, int def) {
            Object v = data.get(k);
            return v instanceof Integer ? ((Integer) v).intValue() : def;
        }
        @Override public long getLong(String k, long def) {
            Object v = data.get(k);
            return v instanceof Long ? ((Long) v).longValue() : def;
        }
        @Override public float getFloat(String k, float def) {
            Object v = data.get(k);
            return v instanceof Float ? ((Float) v).floatValue() : def;
        }
        @Override public boolean getBoolean(String k, boolean def) {
            Object v = data.get(k);
            return v instanceof Boolean ? ((Boolean) v).booleanValue() : def;
        }
        @Override public boolean contains(String k) { return data.containsKey(k); }
        @Override public Editor edit() {
            return new Editor() {
                private final Map<String, Object> staged = new HashMap<>();
                private boolean clearAll = false;
                @Override public Editor putString(String k, String v) { staged.put(k, v); return this; }
                @Override public Editor putStringSet(String k, java.util.Set<String> v) { staged.put(k, v); return this; }
                @Override public Editor putInt(String k, int v) { staged.put(k, Integer.valueOf(v)); return this; }
                @Override public Editor putLong(String k, long v) { staged.put(k, Long.valueOf(v)); return this; }
                @Override public Editor putFloat(String k, float v) { staged.put(k, Float.valueOf(v)); return this; }
                @Override public Editor putBoolean(String k, boolean v) { staged.put(k, Boolean.valueOf(v)); return this; }
                @Override public Editor remove(String k) { staged.put(k, null); return this; }
                @Override public Editor clear() { clearAll = true; return this; }
                @Override public boolean commit() { apply(); return true; }
                @Override public void apply() {
                    if (clearAll) data.clear();
                    for (Map.Entry<String, Object> e : staged.entrySet()) {
                        if (e.getValue() == null) data.remove(e.getKey());
                        else data.put(e.getKey(), e.getValue());
                    }
                }
            };
        }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
    }

    private ShellApplier() {}
}
