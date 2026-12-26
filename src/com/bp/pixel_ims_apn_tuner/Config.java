package com.bp.pixel_ims_apn_tuner;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.PersistableBundle;
import android.telecom.TelecomManager;
import android.telephony.CarrierConfigManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** CarrierConfig bundle builder, per-SIM preferences, and stock profile baseline snapshot. */
public final class Config {

    private static final AtomicBoolean HIDDEN_API_EXEMPTED = new AtomicBoolean(false);

    /**
     * Requests hidden-API access at most once per JVM process. Android 17+ logs warnings on
     * repeated {@code VMRuntime.setHiddenApiExemptions()} calls and future Android 18 builds may
     * reject repeat invocations inside the same process.
     */
    public static void ensureHiddenApiExemptions() {
        if (!HIDDEN_API_EXEMPTED.compareAndSet(false, true)) return;
        try {
            HiddenApiBypass.addHiddenApiExemptions("L");
        } catch (Throwable ignored) {}
    }

    /**
     * Returns true when any voice/emergency/VoIP call is ringing, dialing, or off-hook across the
     * device or any active SIM subscription, so background auto-reapply never interrupts a call.
     */
    public static boolean isAnyCallActive(Context c) {
        if (c == null) return false;
        try {
            AudioManager am = c.getSystemService(AudioManager.class);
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
            TelecomManager tm = c.getSystemService(TelecomManager.class);
            if (tm != null && tm.isInCall()) {
                return true;
            }
        } catch (Throwable ignored) {}
        try {
            if (c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    == PackageManager.PERMISSION_GRANTED) {
                TelephonyManager baseTm = c.getSystemService(TelephonyManager.class);
                SubscriptionManager sm = c.getSystemService(SubscriptionManager.class);
                List<SubscriptionInfo> subs = sm != null ? sm.getActiveSubscriptionInfoList() : null;
                if (baseTm != null && subs != null) {
                    for (SubscriptionInfo si : subs) {
                        if (si == null) continue;
                        TelephonyManager subTm = baseTm.createForSubscriptionId(si.getSubscriptionId());
                        if (subTm != null && subTm.getCallState() != TelephonyManager.CALL_STATE_IDLE) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static final int WFC_MODE_DEFAULT   = -1;
    public static final int WFC_MODE_WIFI_ONLY = 0; // ImsMmTelManager.WIFI_MODE_WIFI_ONLY
    public static final int WFC_MODE_CELL_PREF = 1; // ImsMmTelManager.WIFI_MODE_CELLULAR_PREFERRED
    public static final int WFC_MODE_WIFI_PREF = 2; // ImsMmTelManager.WIFI_MODE_WIFI_PREFERRED
    public static final int VANITY_NAME_MAX_LEN = 32;

    public static String sanitizeVanityName(String raw) {
        if (raw == null) return "";
        String s = raw.replace('\r', ' ').replace('\n', ' ').trim();
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 0x20 && ch != 0x7F) sb.append(ch);
        }
        String clean = sb.toString().trim();
        if (clean.length() > VANITY_NAME_MAX_LEN) {
            clean = clean.substring(0, VANITY_NAME_MAX_LEN).trim();
        }
        return clean;
    }

    /** Optional per-SIM presentation & Wi-Fi Calling mode preferences. */
    public static final class ExtraOpts {
        public static final ExtraOpts NONE = new ExtraOpts(WFC_MODE_DEFAULT, "", false);
        public final int wfcMode;
        public final String vanityName;
        public final boolean show4g;

        public ExtraOpts(int wfcMode, String vanityName, boolean show4g) {
            this.wfcMode = (wfcMode >= 0 && wfcMode <= 2) ? wfcMode : WFC_MODE_DEFAULT;
            this.vanityName = sanitizeVanityName(vanityName);
            this.show4g = show4g;
        }
    }

    /**
     * Resolves the stock operator name for {@code subId} via {@code ITelephony.getSubscriptionCarrierName}
     * or {@code TelephonyManager.getSimCarrierIdName}/{@code getSimOperatorName}, independent of
     * {@code siminfo.display_name}.
     */
    public static String resolveStockCarrierLabel(Context c, int subId) {
        if (subId <= 0) return "";
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            android.os.IBinder b = (android.os.IBinder) sm.getMethod("getService", String.class).invoke(null, "phone");
            if (b != null) {
                Object phone = Class.forName("com.android.internal.telephony.ITelephony$Stub")
                        .getMethod("asInterface", android.os.IBinder.class).invoke(null, b);
                Object v = phone.getClass().getMethod("getSubscriptionCarrierName", int.class).invoke(phone, subId);
                if (v instanceof CharSequence) {
                    String s = sanitizeVanityName(v.toString());
                    if (!s.isEmpty()) return s;
                }
            }
        } catch (Throwable ignored) {}
        if (c != null) {
            try {
                TelephonyManager tm = c.getSystemService(TelephonyManager.class);
                if (tm != null) {
                    TelephonyManager subTm = tm.createForSubscriptionId(subId);
                    if (subTm != null) {
                        CharSequence cidName = subTm.getSimCarrierIdName();
                        if (cidName != null) {
                            String s = sanitizeVanityName(cidName.toString());
                            if (!s.isEmpty()) return s;
                        }
                        String opName = sanitizeVanityName(subTm.getSimOperatorName());
                        if (!opName.isEmpty()) return opName;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return "";
    }

    /**
     * Restores {@code siminfo.display_name} via {@code ISub.setDisplayNameUsingSrc(..., NAME_SOURCE_CARRIER=3)}
     * when a previous {@code carrier_name_string} override left a stale {@code NAME_SOURCE_CARRIER}
     * entry in {@code SubscriptionManagerService} (which AOSP does not overwrite with lower-priority
     * {@code NAME_SOURCE_SIM_SPN=1} or {@code NAME_SOURCE_CARRIER_ID=0} once cleared). Never touches
     * user-set SIM nicknames ({@code NAME_SOURCE_USER_INPUT=2}, which have higher priority in AOSP).
     */
    public static boolean restoreCarrierDisplayName(String targetName, int subId) {
        String clean = sanitizeVanityName(targetName);
        if (subId <= 0 || clean.isEmpty()) return false;
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            android.os.IBinder b = (android.os.IBinder) sm.getMethod("getService", String.class).invoke(null, "isub");
            if (b == null) return false;
            Object isub = Class.forName("com.android.internal.telephony.ISub$Stub")
                    .getMethod("asInterface", android.os.IBinder.class).invoke(null, b);
            int nameSourceCarrier = 3; // SubscriptionManager.NAME_SOURCE_CARRIER
            try {
                nameSourceCarrier = SubscriptionManager.class.getDeclaredField("NAME_SOURCE_CARRIER").getInt(null);
            } catch (Throwable ignored) {}
            Object rc = isub.getClass()
                    .getMethod("setDisplayNameUsingSrc", String.class, int.class, int.class)
                    .invoke(isub, clean, subId, nameSourceCarrier);
            return (rc instanceof Integer) && ((Integer) rc).intValue() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static ExtraOpts readExtraOpts(SharedPreferences p, int subId, Baseline base, boolean inGoogle) {
        if (p == null) return ExtraOpts.NONE;
        boolean baseShow4g = base != null && base.show4g;
        int wfcMode = p.getInt(keyWfcMode(subId), WFC_MODE_DEFAULT);
        String vanity = sanitizeVanityName(p.getString(keyVanityName(subId), ""));
        boolean show4g = (inGoogle && baseShow4g) || p.getBoolean(keyShow4g(subId), baseShow4g);
        return new ExtraOpts(wfcMode, vanity, show4g);
    }

    /**
     * Single source of truth for per-SIM data-driven defaults, system-profile locks, and parent-gated
     * effective values shared across {@link MainActivity}, {@link Broker}, {@link VolteInstrumentation},
     * and {@link DiagnosticsCollector}:
     * <ul>
     *   <li><b>Google-certified ({@code inGoogle}):</b> locks stock-enabled features, disables S26 UA &amp; APN.</li>
     *   <li><b>{@code CARRIER_DB} ({@code inDb}):</b> derives VoLTE/VoWiFi from {@code ratMode}, S26 UA from
     *       {@code hasCustomUa}, EVS from {@code evsEnabled}, UT from {@code utEnabled}, USSI from
     *       {@code ussi}, APN=true.</li>
     *   <li><b>Unknown carrier ({@code !inDb && !inGoogle}):</b> GSMA TS.32 fallback ({@code VoLTE=true},
     *       {@code VoWiFi=base.vowifi}, {@code UT=base.ut}, {@code APN=false} opt-in).</li>
     *   <li><b>Parent gates:</b> {@code WFC Roaming}, {@code WFC Mode}, and {@code Cross-SIM} require
     *       {@code VoWiFi}; {@code 5G+ (NR Advanced)} requires {@code 5G (NSA/SA)} or {@code VoNR}.</li>
     * </ul>
     */
    public static final class SimDefaults {
        public final boolean nr5g;
        public final ImsStack stack;
        public final boolean aospCodec;
        public final boolean aospIwlan;
        public final boolean googleCs;
        public final boolean inDb;
        public final boolean inGoogle;

        public final boolean disableApn;
        public final boolean disableS26Ua;
        public final boolean lockVolte;
        public final boolean lockVowifi;
        public final boolean lockVonr;
        public final boolean lockSa;
        public final boolean lockEvs;
        public final boolean lockVt;
        public final boolean lockWfcRoaming;
        public final boolean lockUt;
        public final boolean lockUssdIms;
        public final boolean lockCrossSim;
        public final boolean lockLtePlus;
        public final boolean lockShow4g;
        public final boolean lockNrPlus;
        public final boolean lockAllowApn;

        public final boolean defVolte;
        public final boolean defVowifi;
        public final boolean defVonr;
        public final boolean defSa;
        public final boolean defApn;
        public final boolean defS26Ua;
        public final boolean defEvs;
        public final boolean defVt;
        public final boolean defWfcRoaming;
        public final boolean defUt;
        public final boolean defUssdIms;
        public final boolean defCrossSim;
        public final boolean defLtePlus;
        public final boolean defShow4g;
        public final boolean defNrPlus;
        public final boolean defAllowApn;

        public final boolean valVolte;
        public final boolean valVowifi;
        public final boolean valVonr;
        public final boolean valSa;
        public final boolean valApn;
        public final boolean valS26Ua;
        public final boolean valEvs;
        public final boolean valVt;
        public final boolean valWfcRoaming;
        public final boolean valUt;
        public final boolean valUssdIms;
        public final boolean valCrossSim;
        public final boolean valLtePlus;
        public final boolean valShow4g;
        public final boolean valNrPlus;
        public final boolean valAllowApn;
        public final int rawWfcMode;
        public final String vanityName;

        // Effective parent-gated values
        public final boolean effWfcRoaming;
        public final boolean effCrossSim;
        public final boolean effNrPlus;
        public final ExtraOpts effExtra;

        SimDefaults(Context ctx, SharedPreferences p, int subId,
                    CarrierDb.Entry dbEntry, Baseline rawBase) {
            Baseline b = rawBase != null ? rawBase
                    : new Baseline(false, false, false, false, false, false,
                            false, false, false, false, false, false, false, true,
                            "", false, false, 0, false);
            this.nr5g = supports5gNr(ctx);
            this.stack = detectImsStack(ctx);
            this.aospCodec = stack.supportsAospCodecAndSipConfig();
            this.aospIwlan = hasAospIwlan(ctx);
            this.googleCs = hasGoogleCarrierSettings(ctx);
            this.inDb = dbEntry != null;
            this.inGoogle = isGoogleCertifiedSim(ctx, dbEntry, b);

            this.disableApn     = inGoogle;
            this.disableS26Ua   = inGoogle || !aospCodec;
            this.lockVolte      = inGoogle && b.volte;
            this.lockVowifi     = inGoogle && b.vowifi;
            this.lockVonr       = nr5g && inGoogle && b.vonr;
            this.lockSa         = nr5g && inGoogle && b.sa;
            this.lockEvs        = aospCodec && inGoogle && b.evs;
            this.lockVt         = inGoogle && b.vt;
            this.lockWfcRoaming = inGoogle && b.vowifi && b.wfcRoaming;
            this.lockUt         = inGoogle && b.ut;
            this.lockUssdIms    = inGoogle && b.ussdIms;
            this.lockCrossSim   = false;
            this.lockLtePlus    = inGoogle && b.ltePlus;
            this.lockShow4g     = inGoogle && b.show4g;
            this.lockNrPlus     = nr5g && inGoogle && (b.sa || b.vonr) && b.nrPlus;
            this.lockAllowApn   = inGoogle && b.allowApn;

            this.defApn        = inDb;
            this.defVolte      = inDb ? !"WIFI_ONLY".equals(dbEntry.ratMode) : (inGoogle ? b.volte : true);
            this.defVowifi     = inDb
                    ? ("LTE_WIFI".equals(dbEntry.ratMode) || "WIFI_ONLY".equals(dbEntry.ratMode))
                    : b.vowifi;
            this.defVonr       = nr5g && b.vonr;
            this.defSa         = nr5g && b.sa;
            this.defS26Ua      = aospCodec && !inGoogle && inDb && dbEntry.hasCustomUa;
            this.defEvs        = aospCodec && (inDb ? dbEntry.evsEnabled : b.evs);
            this.defVt         = b.vt;
            this.defWfcRoaming = defVowifi && (!inGoogle || b.wfcRoaming);
            this.defUt         = inGoogle ? b.ut : (inDb ? (dbEntry.utEnabled || b.ut) : b.ut);
            this.defUssdIms    = inDb ? dbEntry.ussi : b.ussdIms;
            this.defCrossSim   = false;
            this.defLtePlus    = inGoogle ? b.ltePlus : true;
            this.defShow4g     = b.show4g;
            this.defNrPlus     = nr5g && (defSa || defVonr) && (!inGoogle || b.nrPlus);
            this.defAllowApn   = inGoogle ? b.allowApn : true;

            this.valVolte      = lockVolte  ? true  : (p != null ? p.getBoolean(keyVolte(subId), defVolte) : defVolte);
            this.valVowifi     = lockVowifi ? true  : (p != null ? p.getBoolean(keyVowifi(subId), defVowifi) : defVowifi);
            this.valVonr       = nr5g && (lockVonr ? true : (p != null ? p.getBoolean(keyVonr(subId), defVonr) : defVonr));
            this.valSa         = nr5g && (lockSa   ? true : (p != null ? p.getBoolean(keySa(subId), defSa) : defSa));
            this.valApn        = disableApn ? false : (p != null ? p.getBoolean(keyApn(subId), defApn) : defApn);
            this.valS26Ua      = disableS26Ua ? false : (p != null ? p.getBoolean(keyS26Ua(subId), defS26Ua) : defS26Ua);
            this.valEvs        = !aospCodec ? false : (lockEvs ? true : (p != null ? p.getBoolean(keyEvs(subId), defEvs) : defEvs));
            this.valVt         = lockVt ? true : (p != null ? p.getBoolean(keyVt(subId), defVt) : defVt);
            boolean activeWfcDefault = valVowifi && (!inGoogle || b.wfcRoaming);
            this.valWfcRoaming = lockWfcRoaming ? true
                    : (p != null ? p.getBoolean(keyWfcRoaming(subId), activeWfcDefault) : activeWfcDefault);
            this.valUt         = lockUt ? true : (p != null ? p.getBoolean(keyUt(subId), defUt) : defUt);
            this.valUssdIms    = lockUssdIms ? true : (p != null ? p.getBoolean(keyUssdIms(subId), defUssdIms) : defUssdIms);
            this.valCrossSim   = lockCrossSim ? true : (p != null ? p.getBoolean(keyCrossSim(subId), defCrossSim) : defCrossSim);
            this.valLtePlus    = lockLtePlus ? true : (p != null ? p.getBoolean(keyLtePlus(subId), defLtePlus) : defLtePlus);
            this.valShow4g     = lockShow4g ? true : (p != null ? p.getBoolean(keyShow4g(subId), defShow4g) : defShow4g);
            boolean any5g      = valSa || valVonr;
            boolean activeNrPlusDefault = nr5g && any5g && (!inGoogle || b.nrPlus);
            this.valNrPlus     = nr5g && (lockNrPlus ? true
                    : (p != null ? p.getBoolean(keyNrPlus(subId), activeNrPlusDefault) : activeNrPlusDefault));
            this.valAllowApn   = lockAllowApn ? true : (p != null ? p.getBoolean(keyAllowApn(subId), defAllowApn) : defAllowApn);
            this.rawWfcMode    = p != null ? p.getInt(keyWfcMode(subId), WFC_MODE_DEFAULT) : WFC_MODE_DEFAULT;
            this.vanityName    = p != null ? sanitizeVanityName(p.getString(keyVanityName(subId), "")) : "";

            this.effWfcRoaming = valVowifi && valWfcRoaming;
            this.effCrossSim   = valVowifi && valCrossSim;
            this.effNrPlus     = nr5g && any5g && valNrPlus;
            this.effExtra      = new ExtraOpts(
                    valVowifi ? rawWfcMode : WFC_MODE_DEFAULT,
                    vanityName,
                    valShow4g);
        }
    }

    public static SimDefaults resolveSimDefaults(Context ctx, SharedPreferences p, int subId,
                                                 CarrierDb.Entry dbEntry, Baseline base) {
        return new SimDefaults(ctx, p, subId, dbEntry, base);
    }

    public static final String PREFS = "volte";
    public static final String SHANNON_IMS_PKG             = "com.shannon.imsservice";
    public static final String PIXEL_IMS_STACK_PKG         = "com.android.imsstack";
    public static final String GOOGLE_CARRIER_SETTINGS_PKG = "com.google.android.carrier";
    public static final String AOSP_IWLAN_PKG              = "com.google.android.iwlan";
    public static final String QTI_IMS_PKG                 = "org.codeaurora.ims";
    public static final String QTI_IMS_ALT_PKG             = "com.qualcomm.qti.ims";
    public static final String MTK_IMS_PKG                 = "com.mediatek.ims";
    public static final String SEC_IMS_PKG                 = "com.sec.imsservice";

    /** Runtime telephony/IMS vendor stack classification across Pixel 6–11 and non-Pixel Android 12–17+ devices. */
    public enum ImsStack {
        SHANNON,       // Google Pixel 6–10 (`com.shannon.imsservice`)
        PIXEL_AOSP,    // Google Pixel 11+ (`com.android.imsstack`)
        QTI,           // Qualcomm Snapdragon (`org.codeaurora.ims` / `com.qualcomm.qti.ims`)
        MEDIATEK,      // MediaTek Dimensity / Helio (`com.mediatek.ims`)
        SAMSUNG_ONEUI, // Samsung One UI (`com.sec.imsservice`)
        GENERIC_AOSP;  // Unisoc (`com.spreadtrum.ims` / `com.unisoc.ims`) & generic AOSP/GSI

        /** True only when the device's ImsService consumes AOSP `imsvoice.*` / `ims.*` codec, timer & UA keys. */
        public boolean supportsAospCodecAndSipConfig() {
            return this == SHANNON || this == PIXEL_AOSP;
        }

        /** True when the stack consumes AOSP sub-bundles (`imsvoice.*`, `imsss.*`, `imssms.*`, `bsf.*`). */
        public boolean supportsAospSubBundles() {
            return this == SHANNON || this == PIXEL_AOSP || this == GENERIC_AOSP;
        }
    }

    public static final String CONFIG_VERSION_KEY   = "pixel_ims_tuner_version";
    public static final String CONFIG_SUB_ID_KEY    = "pixel_ims_tuner_sub_id";
    public static final String CONFIG_IN_GOOGLE_KEY = "pixel_ims_tuner_in_google";
    public static final int CONFIG_VERSION = 1;

    public static final int DEFAULT_MO_CALL_REQUEST_TIMEOUT_MS = 5_000;
    public static final int IWLAN_DPD_DEFAULT_SEC              = 120;
    public static final int IWLAN_DPD_FAST_VOWIFI_ONLY_SEC     = 20;
    private static final int[] IWLAN_RETRANSMIT_FAST_VOWIFI_ONLY_MS =
            new int[] { 500, 1_000, 2_000, 3_000 };

    // ShannonImsService (Pixel 6–10) native invalid/empty P-CSCF recovery keys & defaults
    public static final String KEY_SHANNON_BLOCK_PDN_INVALID_PCSCF =
            "vendor.ims.carrier_block_pdn_by_invalid_pcscf_bool";
    public static final String KEY_SHANNON_RETRY_COUNT_INVALID_PCSCF =
            "vendor.ims.carrier_retry_count_for_invalid_pcscf_int";
    public static final String KEY_SHANNON_BLOCK_TIMER_INVALID_PCSCF_MS =
            "vendor.ims.carrier_timer_timeout_for_blocking_pdn_by_invalid_pcscf_msec_int";
    public static final int DEFAULT_REG_RETRY_BASE_SEC           = 30;
    public static final int SHANNON_STOCK_INVALID_PCSCF_RETRY    = 0;
    public static final int SHANNON_STOCK_INVALID_PCSCF_BLOCK_MS = 1_800_000;
    public static final int SHANNON_S26_INVALID_PCSCF_RETRY      = 1;

    // Pixel 11+ (`com.android.imsstack` + `libpixelimsmedia`) internal ViLTE CVO & keyframe keys:
    // Android 17 `libpixelimsmedia` feeds landscape Camera2 frames directly into a MediaCodec
    // input surface without CPU rotation and relies on 3GPP TS 26.114 CVO (`urn:3gpp:video-orientation`),
    // while `ImsStack`'s base `carrier_config.xml` defaults these keys to `0`.
    public static final String KEY_APIMS_CARRIER_CONFIG_BUNDLE = "apims.carrier_config_bundle";
    public static final String KEY_PIXEL_IMSVT_CVO_VALUE       = "imsvt.video_cvo_value_int";
    public static final String KEY_PIXEL_IMSVT_IFRAME_SEC      = "imsvt.video_iframe_interval_sec_int";
    public static final String KEY_PIXEL_IMSVT_PERIODIC_SPSPPS = "imsvt.video_send_periodic_sps_pps_int";
    public static final int PIXEL_IMSVT_CVO_EXTMAP_ID          = 4;
    public static final int PIXEL_IMSVT_IFRAME_INTERVAL_SEC    = 1;
    public static final int PIXEL_IMSVT_SEND_SPS_PPS_EVERY_SEC = 1;

    // 5G+ (NR Advanced) Sub-6 & NR-CA configuration for AOSP NetworkTypeController:
    // 40 MHz pure NR bandwidth threshold separates wideband TDD (n41/n77/n78/n79) & NR-CA (>= 40 MHz)
    // from single-carrier FDD 5G (5-30 MHz), matching Google CarrierSettings (tmobile_us / dish_us).
    public static final int NR_ADVANCED_SUB6_THRESHOLD_KHZ = 40_000;
    public static final String NR_ICON_CFG_5G_PLUS =
            "connected_mmwave:5G_Plus,connected:5G,connected_rrc_idle:5G,"
                    + "not_restricted_rrc_idle:5G,not_restricted_rrc_con:5G";
    private static final int[] NR_ADVANCED_GLOBAL_BANDS = new int[] {
            1, 2, 3, 5, 7, 8, 12, 14, 18, 20, 25, 26, 28, 29, 30,
            34, 38, 39, 40, 41, 46, 48, 50, 51, 53, 65, 66, 70, 71,
            74, 75, 76, 77, 78, 79, 257, 258, 260, 261
    };
    // Android 12/12L (API 31–32) lacked `nr_advanced_threshold_bandwidth_khz_int`, so restrict
    // band-only matching there to wideband Sub-6 TDD / C-band + FR2 mmWave to avoid false 5G+ on n28/n8.
    private static final int[] NR_ADVANCED_WIDEBAND_TDD_BANDS = new int[] {
            38, 40, 41, 48, 77, 78, 79, 257, 258, 260, 261
    };

    // Global option, schema-migration & boot-idempotency keys
    public static final String K_BOOT            = "opt_boot";          // Re-apply CarrierConfig after reboot
    public static final String K_AUTO_STOP_ADB   = "opt_auto_stop_adb"; // Auto-disable Wireless Debugging after work / idle
    public static final String K_LAST_BOOT_ID    = "last_boot_id";      // Kernel boot_id already re-applied
    public static final String K_LAST_BOOT_NOTIF = "last_boot_notif";   // Kernel boot_id already alerted for no-ADB
    public static final String K_LAST_OS_BUILD   = "last_os_build";     // Last OS Build.ID|INCREMENTAL handled for APN dedup
    public static final String K_FORCE_REAPPLY   = "force_reapply";     // Pending package-upgrade full replay
    public static final String K_REAPPLY_TRIGGER = "reapply_trigger";   // "boot" | "swap" | "update"
    public static final String K_APPLY_IN_FLIGHT = "apply_in_flight";   // Monotonic deadline while apply/reset runs
    public static final String K_PREFS_SCHEMA    = "prefs_schema_ver";  // SharedPreferences migration level
    public static final String K_LAST_DB_COUNT   = "last_db_count";     // Last seen CARRIER_DB profile count
    public static final int PREFS_SCHEMA_VERSION = 11;

    public static final String TRIGGER_BOOT   = "boot";
    public static final String TRIGGER_SWAP   = "swap";
    public static final String TRIGGER_UPDATE = "update";

    // Per-SIM state & option keys
    public static String keyOn(int subId)         { return "volte_on_" + subId; }
    public static String keyEdited(int subId)     { return "sim_edited_" + subId; }
    public static String keyApn(int subId)        { return "opt_apn_" + subId; }
    public static String keyVolte(int subId)      { return "opt_volte_" + subId; }
    public static String keyVowifi(int subId)     { return "opt_vowifi_" + subId; }
    public static String keyVonr(int subId)       { return "opt_vonr_" + subId; }
    public static String keySa(int subId)         { return "opt_sa_" + subId; }
    // Advanced per-SIM options
    public static String keyVt(int subId)         { return "opt_vt_" + subId; }
    public static String keyWfcRoaming(int subId) { return "opt_wfc_roaming_" + subId; }
    public static String keyUt(int subId)         { return "opt_ut_" + subId; }
    public static String keyCrossSim(int subId)   { return "opt_cross_sim_" + subId; }
    public static String keyAllowApn(int subId)   { return "opt_allow_apn_" + subId; }
    public static String keyLtePlus(int subId)    { return "opt_lte_plus_" + subId; }
    public static String keyNrPlus(int subId)     { return "opt_nr_plus_" + subId; }
    public static String keyS26Ua(int subId)      { return "opt_s26_ua_" + subId; }
    public static String keyEvs(int subId)        { return "opt_evs_" + subId; }
    public static String keyUssdIms(int subId)    { return "opt_ussd_ims_" + subId; }
    public static String keyWfcMode(int subId)    { return "opt_wfc_mode_" + subId; }
    public static String keyVanityName(int subId) { return "opt_vanity_name_" + subId; }
    public static String keyShow4g(int subId)     { return "opt_show_4g_" + subId; }

    // Per-SIM cached stock Google CarrierConfig snapshot (captured when our override is absent)
    public static String keyBaseSaved(int subId)      { return "base_saved_" + subId; }
    public static String keyBaseVersion(int subId)    { return "base_ver_" + subId; }
    public static String keyBaseVolte(int subId)      { return "base_volte_" + subId; }
    public static String keyBaseVowifi(int subId)     { return "base_vowifi_" + subId; }
    public static String keyBaseWfcRoaming(int subId) { return "base_wfc_roam_" + subId; }
    public static String keyBaseVonr(int subId)       { return "base_vonr_" + subId; }
    public static String keyBaseSa(int subId)         { return "base_sa_" + subId; }
    public static String keyBaseVt(int subId)         { return "base_vt_" + subId; }
    public static String keyBaseUt(int subId)         { return "base_ut_" + subId; }
    public static String keyBaseUssdIms(int subId)    { return "base_ussd_ims_" + subId; }
    public static String keyBaseCrossSim(int subId)   { return "base_cross_sim_" + subId; }
    public static String keyBaseEvs(int subId)        { return "base_evs_" + subId; }
    public static String keyBaseLtePlus(int subId)    { return "base_lte_plus_" + subId; }
    public static String keyBaseNrPlus(int subId)     { return "base_nr_plus_" + subId; }
    public static String keyBaseShow4g(int subId)     { return "base_show_4g_" + subId; }
    public static String keyBaseAllowApn(int subId)   { return "base_allow_apn_" + subId; }
    public static String keyBaseCertRules(int subId)  { return "base_cert_rules_" + subId; }

    // Per-SIM pre-override radio gate state (restored when 5G / LTE+ / Cross-SIM is unchecked or on Reset)
    public static String keyOrigNetUser(int subId)    { return "orig_net_user_" + subId; }
    public static String keyOrigNetCarrier(int subId) { return "orig_net_carrier_" + subId; }
    public static String keyOrigEndcOff(int subId)    { return "orig_endc_off_" + subId; }
    public static String keyOrigRilCaOff(int subId)   { return "orig_ril_ca_off_" + subId; }
    public static String keyOrigAutoDataSw(int subId) { return "orig_auto_data_sw_" + subId; }
    public static String keyOrigGsmaImsApn(int subId) { return "orig_gsma_ims_apn_" + subId; }
    public static String keyOrigMmtelVolte(int subId)  { return "orig_mmtel_volte_" + subId; }
    public static String keyOrigMmtelVowifi(int subId) { return "orig_mmtel_vowifi_" + subId; }
    public static String keyOrigWfcMode(int subId)     { return "orig_wfc_mode_" + subId; }
    public static String keyOrigDisplayName(int subId) { return "orig_display_name_" + subId; }
    public static String keyQtiWfcCellPref(int subId) { return "qti_wfc_cell_pref_" + subId; }

    // Per-slot monotonic elapsedRealtime timestamp of the last resetIms() call
    public static String keyLastImsResetElapsed(int slot) { return "last_ims_reset_elapsed_" + slot; }
    // Per-SIM monotonic elapsedRealtime timestamp of the last detached auto-swap handling
    public static String keyLastAutoSwapElapsed(int subId) { return "last_auto_swap_elapsed_" + subId; }

    public static final String PERM_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK";

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /**
     * Returns true on Android 17+ (or any OS defining ACCESS_LOCAL_NETWORK as a dangerous
     * runtime permission) when this app does not yet hold ACCESS_LOCAL_NETWORK, which is
     * required by NsdManager to discover Wireless Debugging mDNS ports.
     */
    public static boolean needsLocalNetworkPermission(Context c) {
        if (c == null || android.os.Build.VERSION.SDK_INT < 36) return false;
        try {
            android.content.pm.PermissionInfo pi =
                    c.getPackageManager().getPermissionInfo(PERM_LOCAL_NETWORK, 0);
            if ((pi.getProtection() & android.content.pm.PermissionInfo.PROTECTION_DANGEROUS) == 0) {
                return false;
            }
        } catch (Throwable t) {
            return false;
        }
        return c.checkSelfPermission(PERM_LOCAL_NETWORK)
                != android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private static volatile Boolean cachedGoogleCarrierSettings;
    private static volatile ImsStack cachedImsStack;
    private static volatile Boolean cachedAospIwlan;
    private static volatile Boolean cachedSupports5gNr;
    private static volatile String[] cachedSelfCertRules;

    public static String getSystemProp(String key, String def) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object val = sp.getMethod("get", String.class, String.class).invoke(null, key, def);
            return val != null ? String.valueOf(val).trim() : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    public static boolean isSystemPkgInstalled(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        final int sysMask = android.content.pm.ApplicationInfo.FLAG_SYSTEM
                | android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
        if (c != null) {
            try {
                android.content.pm.ApplicationInfo ai =
                        c.getPackageManager().getApplicationInfo(pkg, 0);
                return ai != null && (ai.flags & sysMask) != 0;
            } catch (Throwable ignored) {
                return false;
            }
        }
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            android.os.IBinder pmBinder = (android.os.IBinder)
                    sm.getMethod("getService", String.class).invoke(null, "package");
            if (pmBinder != null) {
                Object ipm = Class.forName("android.content.pm.IPackageManager$Stub")
                        .getMethod("asInterface", android.os.IBinder.class).invoke(null, pmBinder);
                for (java.lang.reflect.Method m : ipm.getClass().getMethods()) {
                    if (!"getApplicationInfo".equals(m.getName())) continue;
                    Class<?>[] pt = m.getParameterTypes();
                    if (pt.length == 3 && pt[0] == String.class && pt[2] == int.class) {
                        Object arg1 = pt[1] == long.class ? Long.valueOf(0L) : Integer.valueOf(0);
                        Object res = m.invoke(ipm, pkg, arg1, 0);
                        if (res instanceof android.content.pm.ApplicationInfo) {
                            return (((android.content.pm.ApplicationInfo) res).flags & sysMask) != 0;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /**
     * Returns true iff Google Pixel's proprietary `com.google.android.carrier` (`CarrierSettings`
     * `.pb` provider) is installed as a system package. Non-Pixel ROMs (including PixelOS,
     * LineageOS, Xiaomi, OnePlus, Sony, Motorola, Nothing, Samsung) use `com.android.carrierconfig`
     * XMLs instead and return false.
     */
    public static boolean hasGoogleCarrierSettings(Context c) {
        Boolean cached = cachedGoogleCarrierSettings;
        if (cached != null) return cached.booleanValue();
        boolean present = isSystemPkgInstalled(c, GOOGLE_CARRIER_SETTINGS_PKG)
                || new java.io.File("/product/priv-app/CarrierSettings/CarrierSettings.apk").exists()
                || new java.io.File("/system_ext/priv-app/CarrierSettings/CarrierSettings.apk").exists();
        if (c != null || present) {
            cachedGoogleCarrierSettings = Boolean.valueOf(present);
        }
        return present;
    }

    /**
     * Returns true on Samsung Shannon IMS devices (Pixel 6–10: `com.shannon.imsservice`),
     * or false on other IMS stacks.
     */
    public static boolean hasShannonIms(Context c) {
        if (isSystemPkgInstalled(c, SHANNON_IMS_PKG)) return true;
        return hasShannonImsFiles();
    }

    public static boolean hasShannonImsFiles() {
        return new java.io.File("/system_ext/priv-app/ShannonIms/ShannonIms.apk").exists()
                || new java.io.File("/system/priv-app/ShannonIms/ShannonIms.apk").exists()
                || new java.io.File("/product/priv-app/ShannonIms/ShannonIms.apk").exists();
    }

    /** Detects the active vendor IMS stack on Pixel 6–11 and non-Pixel Android 12–17+ devices. */
    public static ImsStack detectImsStack(Context c) {
        ImsStack cached = cachedImsStack;
        if (cached != null) return cached;
        ImsStack resolved;
        if (hasShannonIms(c)) {
            resolved = ImsStack.SHANNON;
        } else if (isSystemPkgInstalled(c, PIXEL_IMS_STACK_PKG)
                || new java.io.File("/system_ext/priv-app/ImsStack/ImsStack.apk").exists()
                || new java.io.File("/product/priv-app/ImsStack/ImsStack.apk").exists()
                || new java.io.File("/system/priv-app/ImsStack/ImsStack.apk").exists()
                || new java.io.File("/system_ext/app/ImsStack/ImsStack.apk").exists()
                || new java.io.File("/product/app/ImsStack/ImsStack.apk").exists()
                || new java.io.File("/system/app/ImsStack/ImsStack.apk").exists()
                || ("Google".equalsIgnoreCase(getSystemProp("ro.soc.manufacturer", ""))
                        && hasGoogleCarrierSettings(c))) {
            resolved = ImsStack.PIXEL_AOSP;
        } else if (isSystemPkgInstalled(c, SEC_IMS_PKG)
                || new java.io.File("/system/priv-app/imsservice/imsservice.apk").exists()) {
            resolved = ImsStack.SAMSUNG_ONEUI;
        } else if (isSystemPkgInstalled(c, QTI_IMS_PKG)
                || isSystemPkgInstalled(c, QTI_IMS_ALT_PKG)
                || new java.io.File("/system_ext/priv-app/ims/ims.apk").exists()
                || new java.io.File("/system_ext/framework/qti-telephony-common.jar").exists()
                || "QTI".equalsIgnoreCase(getSystemProp("ro.soc.manufacturer", ""))) {
            resolved = ImsStack.QTI;
        } else if (isSystemPkgInstalled(c, MTK_IMS_PKG)
                || new java.io.File("/system_ext/priv-app/MtkIms/MtkIms.apk").exists()
                || new java.io.File("/vendor/app/MtkIms/MtkIms.apk").exists()
                || "Mediatek".equalsIgnoreCase(getSystemProp("ro.soc.manufacturer", ""))
                || !getSystemProp("ro.vendor.mtk_telephony_add_on_policy", "").isEmpty()) {
            resolved = ImsStack.MEDIATEK;
        } else {
            resolved = ImsStack.GENERIC_AOSP;
        }
        if (c != null || resolved != ImsStack.GENERIC_AOSP) {
            cachedImsStack = resolved;
        }
        return resolved;
    }

    /**
     * Returns true when AOSP `com.google.android.iwlan` (`EpdgTunnelManager`, which consumes
     * `iwlan.*` CarrierConfig keys) is installed as a system package (Pixel 6–11 and Android 13+
     * AP-assisted IWLAN devices), or false when legacy vendor modem IWLAN (`vendor.qti.iwlan`,
     * `com.mediatek.wfo.impl`, etc.) handles ePDG inside modem firmware.
     */
    public static boolean hasAospIwlan(Context c) {
        Boolean cached = cachedAospIwlan;
        if (cached != null) return cached.booleanValue();
        boolean present = isSystemPkgInstalled(c, AOSP_IWLAN_PKG)
                || new java.io.File("/system/priv-app/Iwlan/Iwlan.apk").exists()
                || new java.io.File("/system_ext/priv-app/Iwlan/Iwlan.apk").exists()
                || new java.io.File("/product/priv-app/Iwlan/Iwlan.apk").exists();
        if (c != null || present) {
            cachedAospIwlan = Boolean.valueOf(present);
        }
        return present;
    }

    /**
     * Returns true when `com.android.shell` holds `WRITE_APN_SETTINGS` on this ROM so
     * `UiAutomation.adoptShellPermissionIdentity()` can read/write `content://telephony/carriers`.
     * False on Android 12 (API 31–32, before AOSP granted `WRITE_APN_SETTINGS` to Shell in
     * Android 13) and on any OEM ROM that strips `WRITE_APN_SETTINGS` from `com.android.shell`.
     */
    public static boolean canShellWriteApnSettings(Context c) {
        if (c == null) return android.os.Build.VERSION.SDK_INT >= 33;
        try {
            return c.getPackageManager().checkPermission(
                    android.Manifest.permission.WRITE_APN_SETTINGS, "com.android.shell")
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return android.os.Build.VERSION.SDK_INT >= 33;
        }
    }

    /**
     * Computes `<SHA256_HEX>:<pkg>` and `<SHA1_HEX>:<pkg>` UiccAccessRule entries for this APK's
     * signing certificate so `carrier_certificate_string_array` can grant this app CarrierPrivileges
     * to read/write `content://telephony/carriers` on Android 12 (API 31–32) and OEM ROMs where
     * `com.android.shell` lacks `WRITE_APN_SETTINGS`.
     */
    public static String[] getSelfCarrierCertRules(Context c) {
        String[] cached = cachedSelfCertRules;
        if (cached != null) return cached;
        if (c == null) return new String[0];
        try {
            String pkg = c.getPackageName();
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(
                    pkg, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
            if (pi == null || pi.signingInfo == null) return new String[0];
            android.content.pm.Signature[] sigs = pi.signingInfo.hasMultipleSigners()
                    ? pi.signingInfo.getApkContentsSigners()
                    : pi.signingInfo.getSigningCertificateHistory();
            if (sigs == null || sigs.length == 0 || sigs[0] == null) return new String[0];
            byte[] raw = sigs[0].toByteArray();
            String sha256 = hexDigest("SHA-256", raw) + ":" + pkg;
            String sha1 = hexDigest("SHA-1", raw) + ":" + pkg;
            String[] rules = new String[] { sha256, sha1 };
            cachedSelfCertRules = rules;
            return rules;
        } catch (Throwable ignored) {
            return new String[0];
        }
    }

    private static String hexDigest(String algo, byte[] data) throws Exception {
        byte[] dig = java.security.MessageDigest.getInstance(algo).digest(data);
        StringBuilder sb = new StringBuilder(dig.length * 2);
        for (byte b : dig) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString().toUpperCase(java.util.Locale.ROOT);
    }

    /**
     * When `com.android.shell` lacks `WRITE_APN_SETTINGS` (Android 12 / restricted OEM ROMs),
     * appends this APK's signing certificate rules to `carrier_certificate_string_array` while
     * preserving any stock carrier certificate rules cached for `subId`. No-op on Android 13–17
     * where `com.android.shell` already holds `WRITE_APN_SETTINGS`.
     */
    public static void injectSelfCarrierCertRuleIfNeeded(Context c, int subId, PersistableBundle out) {
        if (c == null || out == null || canShellWriteApnSettings(c)) return;
        String[] selfRules = getSelfCarrierCertRules(c);
        if (selfRules.length == 0) return;
        java.util.LinkedHashSet<String> merged = new java.util.LinkedHashSet<>();
        if (subId > 0) {
            String saved = prefs(c).getString(keyBaseCertRules(subId), "");
            if (saved != null && !saved.isEmpty()) {
                for (String line : saved.split("\n")) {
                    String s = line.trim();
                    if (!s.isEmpty()) merged.add(s);
                }
            }
        }
        for (String r : selfRules) {
            merged.add(r);
        }
        out.putStringArray("carrier_certificate_string_array", merged.toArray(new String[0]));
    }

    public static boolean hasSelfCarrierPrivileges(Context c, int subId) {
        if (c == null || subId <= 0) return false;
        try {
            android.telephony.TelephonyManager tm =
                    c.getSystemService(android.telephony.TelephonyManager.class);
            if (tm == null) return false;
            android.telephony.TelephonyManager subTm = tm.createForSubscriptionId(subId);
            return (subTm != null ? subTm : tm).hasCarrierPrivileges();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean awaitSelfCarrierPrivileges(Context c, int subId, long timeoutMs) {
        long deadline = System.currentTimeMillis() + Math.max(200L, timeoutMs);
        while (System.currentTimeMillis() < deadline) {
            if (hasSelfCarrierPrivileges(c, subId)) return true;
            try { Thread.sleep(100L); } catch (InterruptedException e) { break; }
        }
        return hasSelfCarrierPrivileges(c, subId);
    }

    /**
     * Returns true if the device's modem hardware supports 5G NR, or false on 4G LTE-only
     * devices (e.g. Snapdragon 730G / 732G, Helio G99, `ro.telephony.default_network <= 22`)
     * so 5G SA / VoNR toggles and `NETWORK_TYPE_BITMASK_NR` radio gates are suppressed cleanly.
     */
    public static boolean supports5gNr(Context c) {
        Boolean cached = cachedSupports5gNr;
        if (cached != null) return cached.booleanValue();
        ImsStack stack = detectImsStack(c);
        if (stack == ImsStack.SHANNON || stack == ImsStack.PIXEL_AOSP) {
            cachedSupports5gNr = Boolean.TRUE;
            return true;
        }
        if (c != null) {
            try {
                if (c.getPackageManager().hasSystemFeature("android.hardware.telephony.nr")) {
                    cachedSupports5gNr = Boolean.TRUE;
                    return true;
                }
            } catch (Throwable ignored) {}
            try {
                android.telephony.TelephonyManager tm =
                        c.getSystemService(android.telephony.TelephonyManager.class);
                if (tm != null) {
                    long raf = ((Long) android.telephony.TelephonyManager.class
                            .getMethod("getSupportedRadioAccessFamily").invoke(tm)).longValue();
                    if (raf > 0L) {
                        boolean nr = (raf & android.telephony.TelephonyManager.NETWORK_TYPE_BITMASK_NR) != 0L;
                        cachedSupports5gNr = Boolean.valueOf(nr);
                        return nr;
                    }
                }
            } catch (Throwable ignored) {}
        }
        String defNet = getSystemProp("ro.telephony.default_network", "");
        if (!defNet.isEmpty()) {
            boolean parsedAny = false;
            for (String part : defNet.split(",")) {
                String tok = part.trim();
                if (tok.isEmpty()) continue;
                try {
                    int mode = Integer.parseInt(tok);
                    parsedAny = true;
                    // RILConstants NETWORK_MODE_NR_ONLY (23) .. NETWORK_MODE_NR_LTE_* (33)
                    if (mode >= 23) {
                        cachedSupports5gNr = Boolean.TRUE;
                        return true;
                    }
                } catch (NumberFormatException ignored) {}
            }
            if (parsedAny) {
                cachedSupports5gNr = Boolean.FALSE;
                return false;
            }
        }
        cachedSupports5gNr = Boolean.TRUE;
        return true;
    }

    /** True on stock Xiaomi / Redmi / POCO MIUI or HyperOS (false on custom AOSP ROMs like PixelOS). */
    public static boolean isMiuiOrHyperOs() {
        return !getSystemProp("ro.miui.ui.version.name", "").isEmpty()
                || !getSystemProp("ro.mi.os.version.name", "").isEmpty();
    }

    /** True on OPPO / OnePlus / Realme ColorOS, OxygenOS, or Realme UI. */
    public static boolean isOplusRom() {
        return !getSystemProp("ro.build.version.oplusrom", "").isEmpty()
                || !getSystemProp("ro.oppo.version", "").isEmpty();
    }

    /**
     * Returns true iff this device uses Google Pixel's `CarrierSettings` AND `entry` is absent
     * from the uncertified `CARRIER_DB` subset while stock Google profile already enables IMS.
     */
    public static boolean isGoogleCertifiedSim(Context c, CarrierDb.Entry entry, Baseline base) {
        return entry == null && base != null && hasGoogleCarrierSettings(c) && base.hasAnyStockIms();
    }

    /** Returns true when stock CarrierConfig has finished loading for `subId` on Pixel or AOSP. */
    public static boolean isBaselineReady(Context c, Baseline bl) {
        if (bl == null) return false;
        if (hasGoogleCarrierSettings(c)) {
            return isCarrierVersionLoaded(bl.version);
        }
        return bl.configApplied || isCarrierVersionLoaded(bl.version);
    }

    /**
     * Returns true if {@code si} is a satellite-only NTN subscription (e.g. embedded Skylo 90198
     * profile on Pixel 9–11, Android 15+ API 35+) that must never be modified or shown as a SIM.
     */
    public static boolean isNonTerrestrialSim(android.telephony.SubscriptionInfo si) {
        if (si == null) return true;
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            try {
                Object res = android.telephony.SubscriptionInfo.class
                        .getMethod("isOnlyNonTerrestrialNetwork")
                        .invoke(si);
                if (Boolean.TRUE.equals(res)) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    /** Returns true if at least one SIM subscription has saved overrides enabled (`volte_on_<subId>`). */
    public static boolean hasAnyEnabledSimPref(Context c) {
        try {
            for (java.util.Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
                String k = e.getKey();
                if (k != null && k.startsWith("volte_on_") && Boolean.TRUE.equals(e.getValue())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /** Returns a unique identifier for the current OS boot session (`/proc/sys/kernel/random/boot_id`). */
    public static String currentBootId(Context c) {
        try (java.io.BufferedReader br = new java.io.BufferedReader(
                new java.io.FileReader("/proc/sys/kernel/random/boot_id"))) {
            String line = br.readLine();
            if (line != null && !line.trim().isEmpty()) {
                return line.trim();
            }
        } catch (Throwable ignored) {}
        try {
            int bc = android.provider.Settings.Global.getInt(
                    c.getContentResolver(), android.provider.Settings.Global.BOOT_COUNT, -1);
            if (bc >= 0) return "bc:" + bc;
        } catch (Throwable ignored) {}
        long approxBootSec = (System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()) / 10_000L;
        return "ts:" + approxBootSec;
    }

    public static boolean isBootAlreadyApplied(Context c) {
        String id = currentBootId(c);
        return id.equals(prefs(c).getString(K_LAST_BOOT_ID, ""));
    }

    public static void markBootApplied(Context c) {
        prefs(c).edit().putString(K_LAST_BOOT_ID, currentBootId(c)).apply();
    }

    public static void clearBootApplied(Context c) {
        prefs(c).edit().remove(K_LAST_BOOT_ID).remove(K_LAST_BOOT_NOTIF).apply();
    }

    public static void clearAttentionNotified(Context c) {
        prefs(c).edit().remove(K_LAST_BOOT_NOTIF).apply();
    }

    public static String getReapplyTrigger(Context c) {
        String t = prefs(c).getString(K_REAPPLY_TRIGGER, TRIGGER_BOOT);
        return (t == null || t.isEmpty()) ? TRIGGER_BOOT : t;
    }

    public static void setReapplyTrigger(Context c, String trigger) {
        prefs(c).edit().putString(K_REAPPLY_TRIGGER, trigger).apply();
    }

    public static int okTitleResForTrigger(String trigger) {
        if (TRIGGER_SWAP.equals(trigger)) return R.string.swap_notif_title_ok;
        if (TRIGGER_UPDATE.equals(trigger)) return R.string.update_notif_title_ok;
        return R.string.boot_notif_title_ok;
    }

    public static int failTitleResForTrigger(String trigger) {
        if (TRIGGER_SWAP.equals(trigger)) return R.string.swap_notif_title_fail;
        if (TRIGGER_UPDATE.equals(trigger)) return R.string.update_notif_title_fail;
        return R.string.boot_notif_title_fail;
    }

    public static boolean isForceReapplyPending(Context c) {
        return prefs(c).getBoolean(K_FORCE_REAPPLY, false);
    }

    public static void setForceReapply(Context c, boolean pending) {
        SharedPreferences.Editor ed = prefs(c).edit();
        if (pending) ed.putBoolean(K_FORCE_REAPPLY, true);
        else ed.remove(K_FORCE_REAPPLY);
        ed.apply();
    }

    /** Marks an active apply/reset/cleanup window so CARRIER_CONFIG_CHANGED broadcasts from our own writes are ignored. */
    public static void markApplyInFlight(Context c, long durationMs) {
        if (c == null) return;
        long until = android.os.SystemClock.elapsedRealtime() + Math.max(1_000L, durationMs);
        prefs(c).edit().putLong(K_APPLY_IN_FLIGHT, until).apply();
    }

    public static void clearApplyInFlight(Context c) {
        if (c == null) return;
        prefs(c).edit().remove(K_APPLY_IN_FLIGHT).apply();
    }

    public static boolean isApplyInFlight(Context c) {
        if (c == null) return false;
        long until = prefs(c).getLong(K_APPLY_IN_FLIGHT, 0L);
        if (until <= 0L) return false;
        long now = android.os.SystemClock.elapsedRealtime();
        return until > now && (until - now) <= 60_000L;
    }

    /**
     * Migrates SharedPreferences safely across in-place APK upgrades from v1.0.1–v1.0.10+:
     * <ul>
     *   <li>v1.0.1–v1.0.9 saved `opt_s26_ua=true` and `opt_vt=true` on Apply even when the user
     *       never manually edited checkboxes (`!sim_edited_<subId>`). Clearing those two auto-saved
     *       flags for unedited SIMs lets v1.0.10+ evaluate safe per-carrier `hasCustomUa` / `base.vt`
     *       defaults while preserving every manual user choice (`sim_edited_<subId> == true`).</li>
     *   <li>When `CARRIER_DB` grows across an app update (e.g. `737 -> 848` profiles), clears stale
     *       `opt_apn_<subId>=false` / `opt_evs_<subId>=false` / `opt_ussd_ims_<subId>=false` on
     *       unedited SIMs that were previously absent from `CARRIER_DB`, so newly added carriers
     *       immediately pick up their verified APN/EVS/USSI defaults.</li>
     * </ul>
     */
    public static synchronized void migratePrefsIfNeeded(Context c) {
        if (c == null) return;
        try {
            SharedPreferences p = prefs(c);
            java.util.Map<String, ?> all = p.getAll();
            int curSchema = 0;
            Object rawSchema = all.get(K_PREFS_SCHEMA);
            if (rawSchema instanceof Integer) {
                curSchema = ((Integer) rawSchema).intValue();
            }
            int prevDbCount = 0;
            Object rawDbCnt = all.get(K_LAST_DB_COUNT);
            if (rawDbCnt instanceof Integer) {
                prevDbCount = ((Integer) rawDbCnt).intValue();
            }
            int curDbCount = CarrierDb.count(c);
            if (curSchema >= PREFS_SCHEMA_VERSION && prevDbCount == curDbCount) {
                return;
            }

            boolean hasV1010Markers = false;
            java.util.Set<Integer> knownSubs = new java.util.HashSet<>();
            for (String k : all.keySet()) {
                if (k == null) continue;
                if (k.startsWith("base_vt_") || k.startsWith("last_ims_reset_elapsed_")) {
                    hasV1010Markers = true;
                }
                for (String prefix : new String[] {
                        "volte_on_", "base_saved_", "opt_s26_ua_", "opt_vt_", "opt_apn_", "opt_nr_plus_" }) {
                    if (k.startsWith(prefix)) {
                        try {
                            knownSubs.add(Integer.valueOf(Integer.parseInt(k.substring(prefix.length()))));
                        } catch (NumberFormatException ignored) {}
                    }
                }
            }

            SharedPreferences.Editor ed = p.edit();
            // 1. Pre-v1.0.10 upgrade: drop auto-saved S26 UA / ViLTE defaults on unedited SIMs
            if (curSchema == 0 && !hasV1010Markers && !knownSubs.isEmpty()) {
                for (Integer subObj : knownSubs) {
                    int subId = subObj.intValue();
                    boolean userEdited = Boolean.TRUE.equals(all.get(keyEdited(subId)));
                    if (!userEdited) {
                        ed.remove(keyS26Ua(subId));
                        ed.remove(keyVt(subId));
                    }
                }
            }

            // 2. CARRIER_DB expansion across update: unlock auto-saved false APN/EVS/UT/USSI on unedited SIMs
            if (prevDbCount != curDbCount && !knownSubs.isEmpty()) {
                for (Integer subObj : knownSubs) {
                    int subId = subObj.intValue();
                    boolean userEdited = Boolean.TRUE.equals(all.get(keyEdited(subId)));
                    if (!userEdited && Boolean.FALSE.equals(all.get(keyApn(subId)))) {
                        ed.remove(keyApn(subId));
                        ed.remove(keyEvs(subId));
                        ed.remove(keyUt(subId));
                        ed.remove(keyUssdIms(subId));
                    }
                }
            }

            // 3. Schema v3 (full 12-flag Google baseline): invalidate partial pre-v3 baseline snapshots
            if (curSchema < 3 && !knownSubs.isEmpty()) {
                for (Integer subObj : knownSubs) {
                    ed.remove(keyBaseSaved(subObj.intValue()));
                }
            }

            // 4. Schema v4 (opt-in Cross-SIM on Google-certified SIMs): drop auto-locked Cross-SIM on unedited SIMs
            if (curSchema < 4 && !knownSubs.isEmpty()) {
                for (Integer subObj : knownSubs) {
                    int subId = subObj.intValue();
                    boolean userEdited = Boolean.TRUE.equals(all.get(keyEdited(subId)));
                    if (!userEdited) {
                        ed.remove(keyCrossSim(subId));
                    }
                }
            }

            // 5. Schema v5 (multi-vendor non-Pixel support): scrub 5G flags on 4G-only modems,
            // scrub S26 UA / EVS flags on non-AOSP-codec stacks (QTI/MTK), and refresh non-Pixel
            // baseline snapshots that v1.1.x previously misclassified as Google-certified via `sa`.
            if (curSchema < 5 && !knownSubs.isEmpty()) {
                boolean nr5g = supports5gNr(c);
                boolean aospCodec = detectImsStack(c).supportsAospCodecAndSipConfig();
                boolean googleCs = hasGoogleCarrierSettings(c);
                for (Integer subObj : knownSubs) {
                    int subId = subObj.intValue();
                    if (!nr5g) {
                        ed.remove(keyVonr(subId))
                          .remove(keySa(subId))
                          .remove(keyBaseVonr(subId))
                          .remove(keyBaseSa(subId));
                    }
                    if (!aospCodec) {
                        ed.remove(keyS26Ua(subId))
                          .remove(keyEvs(subId))
                          .remove(keyBaseEvs(subId));
                    }
                    if (!googleCs) {
                        ed.remove(keyBaseSaved(subId));
                    }
                }
            }

            // 6. Schema v6/v7: clear `opt_apn_<subId>=false` that pre-v7 background BootReapplyJobService
            // overwrote on reboot/upgrade so CARRIER_DB SIMs recover their true `inDb` default (`true`).
            if (curSchema < 7 && !knownSubs.isEmpty()) {
                boolean bootEnabled = Boolean.TRUE.equals(all.get(K_BOOT));
                for (Integer subObj : knownSubs) {
                    int subId = subObj.intValue();
                    if (!Boolean.FALSE.equals(all.get(keyApn(subId)))) continue;
                    boolean unedited = !Boolean.TRUE.equals(all.get(keyEdited(subId)));
                    boolean bootOverwrittenDbSim = bootEnabled
                            && Boolean.TRUE.equals(all.get(keyOn(subId)))
                            && CarrierDb.lookup(c, subId, CarrierDb.resolvePlmn(c, subId, "", "")) != null;
                    if (unedited || bootOverwrittenDbSim) {
                        ed.remove(keyApn(subId));
                    }
                }
            }

            // 7. Schema v8 (5G+ Sub-6 NR Advanced option): scrub 5G+ flags on 4G-only modems.
            if (curSchema < 8 && !knownSubs.isEmpty()) {
                if (!supports5gNr(c)) {
                    for (Integer subObj : knownSubs) {
                        int subId = subObj.intValue();
                        ed.remove(keyNrPlus(subId))
                          .remove(keyBaseNrPlus(subId));
                    }
                }
            }

            // 8. Schema v10–v11 (strict data-driven parent gates & per-carrier UT): clear auto-saved
            // `opt_nr_plus` when 5G/VoNR is off, clear auto-saved `opt_wfc_roaming`/`opt_cross_sim`
            // when VoWiFi is off, clear auto-saved `opt_ut` on unedited SIMs whose CARRIER_DB entry
            // lacks UT/XCAP (or unknown SIMs), and scrub retired signal keys.
            if (curSchema < 11 && !knownSubs.isEmpty()) {
                for (Integer subObj : knownSubs) {
                    int subId = subObj.intValue();
                    ed.remove("opt_uninflate_sig_" + subId)
                      .remove("base_inflate_sig_" + subId);
                    boolean saOn = Boolean.TRUE.equals(all.get(keySa(subId)));
                    boolean vonrOn = Boolean.TRUE.equals(all.get(keyVonr(subId)));
                    if (!saOn && !vonrOn) {
                        ed.remove(keyNrPlus(subId));
                    }
                    if (!Boolean.TRUE.equals(all.get(keyVowifi(subId)))) {
                        ed.remove(keyWfcRoaming(subId))
                          .remove(keyCrossSim(subId));
                    }
                    if (!Boolean.TRUE.equals(all.get(keyEdited(subId)))) {
                        CarrierDb.Entry mEntry = CarrierDb.lookup(
                                c, subId, CarrierDb.resolvePlmn(c, subId, "", ""));
                        if (mEntry == null || !mEntry.utEnabled) {
                            ed.remove(keyUt(subId));
                        }
                    }
                }
            }

            ed.putInt(K_PREFS_SCHEMA, PREFS_SCHEMA_VERSION)
              .putInt(K_LAST_DB_COUNT, curDbCount)
              .apply();
        } catch (Throwable t) {
            android.util.Log.w(VolteInstrumentation.TAG, "migratePrefsIfNeeded failed", t);
        }
    }

    public static String currentOsBuildStamp() {
        return android.os.Build.ID + "|" + android.os.Build.VERSION.INCREMENTAL;
    }

    public static boolean isOsBuildChanged(Context c) {
        String saved = prefs(c).getString(K_LAST_OS_BUILD, "");
        return !currentOsBuildStamp().equals(saved);
    }

    public static void markOsBuildHandled(Context c) {
        prefs(c).edit().putString(K_LAST_OS_BUILD, currentOsBuildStamp()).apply();
    }

    public static boolean isBootAttentionNotified(Context c) {
        String id = currentBootId(c);
        return id.equals(prefs(c).getString(K_LAST_BOOT_NOTIF, ""));
    }

    public static void markBootAttentionNotified(Context c) {
        prefs(c).edit().putString(K_LAST_BOOT_NOTIF, currentBootId(c)).apply();
    }

    /** Clears saved per-SIM edits, applied state, and baseline snapshot so it is freshly re-read. */
    public static void clearSimPrefs(Context c, int subId) {
        prefs(c).edit()
                .remove(keyOn(subId))
                .remove(keyEdited(subId))
                .remove(keyApn(subId))
                .remove(keyVolte(subId))
                .remove(keyVowifi(subId))
                .remove(keyVonr(subId))
                .remove(keySa(subId))
                .remove(keyVt(subId))
                .remove(keyWfcRoaming(subId))
                .remove(keyUt(subId))
                .remove(keyCrossSim(subId))
                .remove(keyAllowApn(subId))
                .remove(keyLtePlus(subId))
                .remove(keyNrPlus(subId))
                .remove(keyS26Ua(subId))
                .remove(keyEvs(subId))
                .remove(keyUssdIms(subId))
                .remove(keyWfcMode(subId))
                .remove(keyVanityName(subId))
                .remove(keyShow4g(subId))
                .remove(keyBaseSaved(subId))
                .remove(keyBaseVersion(subId))
                .remove(keyBaseVolte(subId))
                .remove(keyBaseVowifi(subId))
                .remove(keyBaseWfcRoaming(subId))
                .remove(keyBaseVonr(subId))
                .remove(keyBaseSa(subId))
                .remove(keyBaseVt(subId))
                .remove(keyBaseUt(subId))
                .remove(keyBaseUssdIms(subId))
                .remove(keyBaseCrossSim(subId))
                .remove(keyBaseEvs(subId))
                .remove(keyBaseLtePlus(subId))
                .remove(keyBaseNrPlus(subId))
                .remove(keyBaseShow4g(subId))
                .remove(keyBaseAllowApn(subId))
                .remove(keyBaseCertRules(subId))
                .remove(keyOrigNetUser(subId))
                .remove(keyOrigNetCarrier(subId))
                .remove(keyOrigEndcOff(subId))
                .remove(keyOrigRilCaOff(subId))
                .remove(keyOrigAutoDataSw(subId))
                .remove(keyOrigGsmaImsApn(subId))
                .remove(keyOrigMmtelVolte(subId))
                .remove(keyOrigMmtelVowifi(subId))
                .remove(keyOrigWfcMode(subId))
                .remove(keyOrigDisplayName(subId))
                .remove(keyQtiWfcCellPref(subId))
                .apply();
    }

    /** Stock Google CarrierConfig snapshot for a SIM. */
    public static final class Baseline {
        public final boolean volte;
        public final boolean vowifi;
        public final boolean wfcRoaming;
        public final boolean vonr;
        public final boolean sa;
        public final boolean vt;
        public final boolean ut;
        public final boolean ussdIms;
        public final boolean crossSim;
        public final boolean evs;
        public final boolean ltePlus;
        public final boolean nrPlus;
        public final boolean show4g;
        public final boolean allowApn;
        public final String version;
        public final boolean hasOverride;
        public final boolean foreignOverride;
        public final int overrideSubId;
        public final boolean configApplied;

        public Baseline(boolean volte, boolean vowifi, boolean vonr, boolean sa,
                        boolean vt, boolean ussdIms, String version, boolean hasOverride) {
            this(volte, vowifi, vonr, sa, vt, ussdIms, version, hasOverride, false, 0);
        }

        public Baseline(boolean volte, boolean vowifi, boolean vonr, boolean sa,
                        boolean vt, boolean ussdIms, String version, boolean hasOverride,
                        boolean foreignOverride, int overrideSubId) {
            this(volte, vowifi, false, vonr, sa, vt, false, ussdIms, false,
                    volte || vowifi || vonr, false, false, true,
                    version, hasOverride, foreignOverride, overrideSubId, false);
        }

        public Baseline(boolean volte, boolean vowifi, boolean wfcRoaming,
                        boolean vonr, boolean sa, boolean vt,
                        boolean ut, boolean ussdIms, boolean crossSim,
                        boolean evs, boolean ltePlus, boolean allowApn,
                        String version, boolean hasOverride,
                        boolean foreignOverride, int overrideSubId) {
            this(volte, vowifi, wfcRoaming, vonr, sa, vt, ut, ussdIms, crossSim,
                    evs, ltePlus, false, allowApn, version, hasOverride, foreignOverride, overrideSubId, false);
        }

        public Baseline(boolean volte, boolean vowifi, boolean wfcRoaming,
                        boolean vonr, boolean sa, boolean vt,
                        boolean ut, boolean ussdIms, boolean crossSim,
                        boolean evs, boolean ltePlus, boolean allowApn,
                        String version, boolean hasOverride,
                        boolean foreignOverride, int overrideSubId, boolean configApplied) {
            this(volte, vowifi, wfcRoaming, vonr, sa, vt, ut, ussdIms, crossSim,
                    evs, ltePlus, false, allowApn, version, hasOverride, foreignOverride, overrideSubId, configApplied);
        }

        public Baseline(boolean volte, boolean vowifi, boolean wfcRoaming,
                        boolean vonr, boolean sa, boolean vt,
                        boolean ut, boolean ussdIms, boolean crossSim,
                        boolean evs, boolean ltePlus, boolean nrPlus, boolean allowApn,
                        String version, boolean hasOverride,
                        boolean foreignOverride, int overrideSubId, boolean configApplied) {
            this(volte, vowifi, wfcRoaming, vonr, sa, vt, ut, ussdIms, crossSim,
                    evs, ltePlus, nrPlus, false, allowApn,
                    version, hasOverride, foreignOverride, overrideSubId, configApplied);
        }

        public Baseline(boolean volte, boolean vowifi, boolean wfcRoaming,
                        boolean vonr, boolean sa, boolean vt,
                        boolean ut, boolean ussdIms, boolean crossSim,
                        boolean evs, boolean ltePlus, boolean nrPlus,
                        boolean show4g, boolean allowApn,
                        String version, boolean hasOverride,
                        boolean foreignOverride, int overrideSubId, boolean configApplied) {
            this.volte = volte;
            this.vowifi = vowifi;
            this.wfcRoaming = wfcRoaming;
            this.vonr = vonr;
            this.sa = sa;
            this.vt = vt;
            this.ut = ut;
            this.ussdIms = ussdIms;
            this.crossSim = crossSim;
            this.evs = evs;
            this.ltePlus = ltePlus;
            this.nrPlus = nrPlus;
            this.show4g = show4g;
            this.allowApn = allowApn;
            this.version = version == null ? "" : version;
            this.hasOverride = hasOverride;
            this.foreignOverride = foreignOverride;
            this.overrideSubId = overrideSubId;
            this.configApplied = configApplied;
        }

        public boolean hasAnyStockIms() {
            // Note: `sa` is intentionally excluded because AOSP `CarrierConfigManager.sDefaults`
            // sets `carrier_nr_availabilities_int_array = [1, 2]` globally for all SIMs.
            return volte || vowifi || vonr;
        }
    }

    public static boolean hasEvsPayload(PersistableBundle b) {
        if (b == null) return false;
        PersistableBundle pt = b.getPersistableBundle("imsvoice.audio_codec_capability_payload_types_bundle");
        if (pt == null) return false;
        int[] evsArr = pt.getIntArray("imsvoice.evs_payload_type_int_array");
        return evsArr != null && evsArr.length > 0;
    }

    /** Returns true when `ver` is a real loaded carrier profile version rather than empty or `no_sim-...`. */
    public static boolean isCarrierVersionLoaded(String ver) {
        return ver != null && !ver.isEmpty() && !ver.startsWith("no_sim");
    }

    /** Returns true when a non-`no_sim` stock baseline snapshot is already cached for `subId`. */
    public static boolean hasValidBaseSnapshot(SharedPreferences p, int subId) {
        if (p == null || !p.getBoolean(keyBaseSaved(subId), false)) return false;
        String savedVer = p.getString(keyBaseVersion(subId), "");
        return savedVer == null || !savedVer.startsWith("no_sim");
    }

    /**
     * Reads CarrierConfig for subId. When our override marker (CONFIG_VERSION_KEY) is absent,
     * snapshots the stock Google CarrierConfig flags and version into SharedPreferences.
     * When our override belongs to this subId, returns the cached stock snapshot so overrides are
     * not mistaken for stock Google profile capabilities. When a previous SIM's override is still
     * lingering in CarrierConfigLoader's slot-indexed `mOverrideConfigs[phoneId]` after a SIM
     * hot-swap (`CONFIG_SUB_ID_KEY != subId`), flags `foreignOverride = true` without polluting
     * the new SIM's baseline cache.
     */
    public static Baseline readBaseline(Context c, int subId) {
        SharedPreferences p = prefs(c);
        try {
            CarrierConfigManager ccm = c.getSystemService(CarrierConfigManager.class);
            PersistableBundle b = android.os.Build.VERSION.SDK_INT >= 34
                    ? ccm.getConfigForSubId(subId,
                            CONFIG_VERSION_KEY,
                            CONFIG_SUB_ID_KEY,
                            "carrier_config_applied_bool",
                            "carrier_config_version_string",
                            "carrier_volte_available_bool",
                            "carrier_wfc_ims_available_bool",
                            "carrier_wfc_ims_roaming_available_bool",
                            "carrier_default_wfc_ims_roaming_enabled_bool",
                            "editable_wfc_roaming_mode_bool",
                            "vonr_enabled_bool",
                            "carrier_nr_availabilities_int_array",
                            "carrier_vt_available_bool",
                            "carrier_supports_ss_over_ut_bool",
                            "carrier_ussd_method_int",
                            "carrier_cross_sim_ims_available_bool",
                            "hide_lte_plus_data_icon_bool",
                            "5g_icon_configuration_string",
                            "additional_nr_advanced_bands_int_array",
                            "nr_advanced_sa_icon_supported_bool",
                            "show_4g_for_lte_data_icon_bool",
                            "allow_adding_apns_bool",
                            "carrier_certificate_string_array",
                            "imsvoice.audio_codec_capability_payload_types_bundle")
                    : ccm.getConfigForSubId(subId);
            if (b != null && !b.isEmpty()) {
                int tunerVer = b.getInt(CONFIG_VERSION_KEY, 0);
                int tunerSub = b.getInt(CONFIG_SUB_ID_KEY, 0);
                boolean anyOverride = tunerVer > 0;
                boolean foreignOverride = anyOverride && (tunerSub > 0
                        ? (tunerSub != subId)
                        : (!p.getBoolean(keyOn(subId), false) && !hasValidBaseSnapshot(p, subId)));
                boolean hasOwnOverride = anyOverride && !foreignOverride;
                String ver = b.getString("carrier_config_version_string", "");
                boolean configApplied = b.getBoolean("carrier_config_applied_bool", false);
                if (!anyOverride) {
                    boolean loaded = (ver == null || !ver.startsWith("no_sim"))
                            && (configApplied || (ver != null && !ver.isEmpty()));
                    if (!loaded) {
                        if (hasValidBaseSnapshot(p, subId)) {
                            return loadCachedBaseline(c, p, subId, ver == null ? "" : ver, false, false, 0, configApplied);
                        }
                        return new Baseline(false, false, false, false, false, false,
                                false, false, false, false, false, true,
                                ver == null ? "" : ver, false, false, 0, configApplied);
                    }
                    boolean nr5g = supports5gNr(c);
                    boolean aospCodec = detectImsStack(c).supportsAospCodecAndSipConfig();
                    boolean googleCs = hasGoogleCarrierSettings(c);
                    boolean volte = b.getBoolean("carrier_volte_available_bool", false);
                    boolean vowifi = b.getBoolean("carrier_wfc_ims_available_bool", false);
                    boolean wfcRoaming = vowifi && (
                            b.getBoolean("carrier_wfc_ims_roaming_available_bool", false)
                            || b.getBoolean("carrier_default_wfc_ims_roaming_enabled_bool", false)
                            || b.getBoolean("editable_wfc_roaming_mode_bool", false));
                    boolean vonr = nr5g && b.getBoolean("vonr_enabled_bool", false);
                    // On non-Pixel AOSP (`!googleCs`), `sDefaults` has `[1, 2]` globally; only treat
                    // `sa` as stock-enabled when Google CarrierSettings is present or VoNR is enabled.
                    boolean sa = nr5g && (googleCs || vonr)
                            && hasNrSa(b.getIntArray("carrier_nr_availabilities_int_array"));
                    boolean vt = b.getBoolean("carrier_vt_available_bool", false);
                    boolean ut = b.getBoolean("carrier_supports_ss_over_ut_bool", false);
                    int ussdMethod = b.getInt("carrier_ussd_method_int", 0);
                    boolean ussdIms = (ussdMethod == 1 || ussdMethod == 3);
                    boolean crossSim = vowifi && b.getBoolean("carrier_cross_sim_ims_available_bool", false);
                    boolean evs = aospCodec && (volte || vowifi || vonr) && hasEvsPayload(b);
                    boolean ltePlus = !b.getBoolean("hide_lte_plus_data_icon_bool", true);
                    boolean nrPlus = nr5g && googleCs && hasSub6NrAdvanced(b);
                    boolean show4g = b.getBoolean("show_4g_for_lte_data_icon_bool", false);
                    boolean allowApn = b.getBoolean("allow_adding_apns_bool", true);
                    String[] stockCerts = b.getStringArray("carrier_certificate_string_array");
                    StringBuilder certSb = new StringBuilder();
                    if (stockCerts != null) {
                        for (String cr : stockCerts) {
                            if (cr != null && !cr.trim().isEmpty()) {
                                if (certSb.length() > 0) certSb.append('\n');
                                certSb.append(cr.trim());
                            }
                        }
                    }
                    p.edit()
                            .putBoolean(keyBaseSaved(subId), true)
                            .putString(keyBaseVersion(subId), ver == null ? "" : ver)
                            .putBoolean(keyBaseVolte(subId), volte)
                            .putBoolean(keyBaseVowifi(subId), vowifi)
                            .putBoolean(keyBaseWfcRoaming(subId), wfcRoaming)
                            .putBoolean(keyBaseVonr(subId), vonr)
                            .putBoolean(keyBaseSa(subId), sa)
                            .putBoolean(keyBaseVt(subId), vt)
                            .putBoolean(keyBaseUt(subId), ut)
                            .putBoolean(keyBaseUssdIms(subId), ussdIms)
                            .putBoolean(keyBaseCrossSim(subId), crossSim)
                            .putBoolean(keyBaseEvs(subId), evs)
                            .putBoolean(keyBaseLtePlus(subId), ltePlus)
                            .putBoolean(keyBaseNrPlus(subId), nrPlus)
                            .putBoolean(keyBaseShow4g(subId), show4g)
                            .putBoolean(keyBaseAllowApn(subId), allowApn)
                            .putString(keyBaseCertRules(subId), certSb.toString())
                            .apply();
                    return new Baseline(volte, vowifi, wfcRoaming, vonr, sa, vt,
                            ut, ussdIms, crossSim, evs, ltePlus, nrPlus, show4g, allowApn,
                            ver, false, false, 0, configApplied);
                }
                if (hasValidBaseSnapshot(p, subId)) {
                    return loadCachedBaseline(c, p, subId, ver, hasOwnOverride, foreignOverride,
                            foreignOverride ? tunerSub : subId, true);
                }
                return new Baseline(false, false, false, false, false, false,
                        false, false, false, false, false, true,
                        ver, hasOwnOverride, foreignOverride, foreignOverride ? tunerSub : subId, configApplied);
            }
        } catch (Throwable ignored) {}

        if (hasValidBaseSnapshot(p, subId)) {
            return loadCachedBaseline(c, p, subId, "", p.getBoolean(keyOn(subId), false), false, 0, true);
        }
        return new Baseline(false, false, false, false, false, false,
                false, false, false, false, false, true,
                "", p.getBoolean(keyOn(subId), false), false, 0, false);
    }

    private static Baseline loadCachedBaseline(Context c, SharedPreferences p, int subId, String fallbackVer,
                                               boolean hasOverride, boolean foreignOverride,
                                               int overrideSubId, boolean configApplied) {
        boolean nr5g = supports5gNr(c);
        boolean aospCodec = detectImsStack(c).supportsAospCodecAndSipConfig();
        boolean volte = p.getBoolean(keyBaseVolte(subId), false);
        boolean vowifi = p.getBoolean(keyBaseVowifi(subId), false);
        boolean vonr = nr5g && p.getBoolean(keyBaseVonr(subId), false);
        return new Baseline(
                volte,
                vowifi,
                p.getBoolean(keyBaseWfcRoaming(subId), false),
                vonr,
                nr5g && p.getBoolean(keyBaseSa(subId), false),
                p.getBoolean(keyBaseVt(subId), false),
                p.getBoolean(keyBaseUt(subId), false),
                p.getBoolean(keyBaseUssdIms(subId), false),
                vowifi && p.getBoolean(keyBaseCrossSim(subId), false),
                aospCodec && p.getBoolean(keyBaseEvs(subId), volte || vowifi || vonr),
                p.getBoolean(keyBaseLtePlus(subId), false),
                nr5g && p.getBoolean(keyBaseNrPlus(subId), false),
                p.getBoolean(keyBaseShow4g(subId), false),
                p.getBoolean(keyBaseAllowApn(subId), true),
                p.getString(keyBaseVersion(subId), fallbackVer),
                hasOverride,
                foreignOverride,
                overrideSubId,
                configApplied);
    }

    /**
     * Returns true when `5g_icon_configuration_string` maps `connected_mmwave` (AOSP's internal
     * state name for `OVERRIDE_NETWORK_TYPE_NR_ADVANCED`) to `5G_Plus`, AND Sub-6 NR Advanced is
     * enabled via either `additional_nr_advanced_bands_int_array` or `nr_advanced_sa_icon_supported_bool`.
     */
    public static boolean hasSub6NrAdvanced(PersistableBundle b) {
        if (b == null) return false;
        if (!hasNrAdvancedIconToken(b.getString("5g_icon_configuration_string", ""))) {
            return false;
        }
        int[] bands = b.getIntArray("additional_nr_advanced_bands_int_array");
        return (bands != null && bands.length > 0)
                || b.getBoolean("nr_advanced_sa_icon_supported_bool", false);
    }

    public static boolean hasNrAdvancedIconToken(String iconCfg) {
        if (iconCfg == null || iconCfg.isEmpty()) return false;
        for (String item : iconCfg.split(",")) {
            int colon = item.indexOf(':');
            if (colon <= 0) continue;
            String state = item.substring(0, colon).trim();
            String icon = item.substring(colon + 1).trim();
            if ("connected_mmwave".equalsIgnoreCase(state)
                    && "5g_plus".equalsIgnoreCase(icon)) {
                return true;
            }
        }
        return false;
    }

    public static void applyNrAdvancedConfig(PersistableBundle b) {
        int[] bands = android.os.Build.VERSION.SDK_INT >= 33
                ? NR_ADVANCED_GLOBAL_BANDS.clone()
                : NR_ADVANCED_WIDEBAND_TDD_BANDS.clone();
        b.putString("5g_icon_configuration_string", NR_ICON_CFG_5G_PLUS);
        b.putInt("nr_advanced_threshold_bandwidth_khz_int", NR_ADVANCED_SUB6_THRESHOLD_KHZ);
        b.putBoolean("include_lte_for_nr_advanced_threshold_bandwidth_bool", false);
        b.putBoolean("nr_advanced_requires_single_cc_above_bandwidth_threshold", false);
        b.putIntArray("additional_nr_advanced_bands_int_array", bands);
        b.putBoolean("nr_advanced_sa_icon_supported_bool", true);
        b.putInt("nr_advanced_capable_pco_id_int", 0);
        b.putBoolean("enable_nr_advanced_for_roaming_bool", true);
        b.putBoolean("ratchet_nr_advanced_bandwidth_if_rrc_idle_bool", true);
    }

    private static boolean hasNrSa(int[] arr) {
        if (arr == null) return false;
        for (int v : arr) {
            if (v == 2) return true;
        }
        return false;
    }

    /**
     * Non-codec AOSP IMS keys ignored by ShannonImsService when enabling the AOSP audio codec
     * pipeline (`vendor.ims.carrier_config_use_aosp_ims_config_bool`), so non-codec SIP/IPsec/XCAP
     * settings stay on Shannon's native carrier/modem defaults.
     */
    private static final String[] SHANNON_IGNORED_AOSP_KEYS = new String[] {
            "ims.registration_event_package_supported_bool",
            "ims.geolocation_pidf_in_sip_register_support_int_array",
            "ims.geolocation_pidf_in_sip_invite_support_int_array",
            "imsemergency.emergency_callback_mode_supported_bool",
            "imsemergency.emergency_over_ims_supported_rats_int_array",
            "imsvt.video_codec_capability_payload_types_bundle",
            "imsvt.h264_payload_description_bundle",
            "imsvoice.session_refresh_method_int",
            "ims.sip_over_ipsec_enabled_bool",
            "imsvoice.conference_factory_uri_string",
            "imsvoice.conference_subscribe_type_int",
            "imsvoice.dedicated_bearer_wait_timer_millis_int",
            "imsss.ut_as_server_fqdn_string",
            "imsss.ut_as_server_port_int",
            "bsf.bsf_server_fqdn_string",
            "bsf.bsf_server_port_int",
            "ims.sip_server_port_number_int",
            "ims.gruu_enabled_bool",
            "ims.ipsec_authentication_algorithms_int_array",
            "ims.ipsec_encryption_algorithms_int_array",
            "ims.sip_preferred_transport_int",
            "imsrtt.text_codec_capability_payload_types_bundle"
    };

    // Cleanup ignore list omits sip_preferred_transport_int, conference_factory_uri_string,
    // ut_as_server_*, and bsf_server_* so buildEvsCleanup() and buildForeignSlotScrub() also
    // clear any custom URIs/ports or AIMS_SIP_PREFERRED_TRANSPORT=1 back to stock defaults.
    private static final String[] SHANNON_CLEANUP_IGNORED_AOSP_KEYS = new String[] {
            "ims.registration_event_package_supported_bool",
            "ims.geolocation_pidf_in_sip_register_support_int_array",
            "ims.geolocation_pidf_in_sip_invite_support_int_array",
            "imsemergency.emergency_callback_mode_supported_bool",
            "imsemergency.emergency_over_ims_supported_rats_int_array",
            "imsvt.video_codec_capability_payload_types_bundle",
            "imsvt.h264_payload_description_bundle",
            "imsvoice.session_refresh_method_int",
            "ims.sip_over_ipsec_enabled_bool",
            "imsvoice.conference_subscribe_type_int",
            "imsvoice.dedicated_bearer_wait_timer_millis_int",
            "ims.sip_server_port_number_int",
            "ims.gruu_enabled_bool",
            "ims.ipsec_authentication_algorithms_int_array",
            "ims.ipsec_encryption_algorithms_int_array",
            "imsrtt.text_codec_capability_payload_types_bundle"
    };

    // Network-based Call Waiting (SUPPLEMENTARY_SERVICE_CW = 0 included on server, OIR = 10 terminal)
    private static final int[] SERVER_BASED_SS_WITH_CW = new int[] {
            20, 12, 18, 14, 19, 21, 15, 16, 17, 13, 1, 3, 4, 7, 6, 5, 2, 0, 8, 9, 11
    };
    private static final int[] TERMINAL_BASED_SS_OIR_ONLY = new int[] { 10 };

    private static String[] buildShannonIgnoredKeys(CarrierDb.Entry entry, boolean ut) {
        if (entry == null) return SHANNON_IGNORED_AOSP_KEYS;
        boolean hasConf = !entry.confUri.isEmpty();
        CarrierDb.UtSpec u = entry.utSpec;
        boolean hasUtFqdn = ut && !u.fqdn.isEmpty();
        boolean hasUtPort = ut && (!u.fqdn.isEmpty() || u.port != 80 || u.tls);
        boolean hasBsfFqdn = ut && !u.bsfFqdn.isEmpty();
        boolean hasBsfPort = ut && (!u.bsfFqdn.isEmpty() || u.bsfPort != 80);
        if (!hasConf && !hasUtFqdn && !hasUtPort && !hasBsfFqdn && !hasBsfPort) {
            return SHANNON_IGNORED_AOSP_KEYS;
        }
        java.util.ArrayList<String> list = new java.util.ArrayList<>(SHANNON_IGNORED_AOSP_KEYS.length);
        for (String k : SHANNON_IGNORED_AOSP_KEYS) {
            if (hasConf && "imsvoice.conference_factory_uri_string".equals(k)) continue;
            if (hasUtFqdn && "imsss.ut_as_server_fqdn_string".equals(k)) continue;
            if (hasUtPort && "imsss.ut_as_server_port_int".equals(k)) continue;
            if (hasBsfFqdn && "bsf.bsf_server_fqdn_string".equals(k)) continue;
            if (hasBsfPort && "bsf.bsf_server_port_int".equals(k)) continue;
            list.add(k);
        }
        return list.toArray(new String[0]);
    }

    /** Computes standard 3GPP Home Network Domain `ims.mnc<MNC3>.mcc<MCC>.3gppnetwork.org` from PLMN. */
    public static String buildImsDomain(String plmn) {
        if (plmn == null) return "";
        String digits = plmn.trim();
        if (digits.length() < 5 || digits.length() > 6) return "";
        for (int i = 0; i < digits.length(); i++) {
            if (!Character.isDigit(digits.charAt(i))) return "";
        }
        String mcc = digits.substring(0, 3);
        String mnc = digits.substring(3);
        if (mnc.length() == 2) mnc = "0" + mnc;
        return "ims.mnc" + mnc + ".mcc" + mcc + ".3gppnetwork.org";
    }

    public static int resolveSipMtu(int carrierSipMtu, boolean vowifi) {
        int base = (carrierSipMtu >= 576 && carrierSipMtu <= 1500)
                ? carrierSipMtu : CarrierDb.DEFAULT_SIP_MTU;
        return vowifi ? Math.min(base, CarrierDb.VOWIFI_SAFE_SIP_MTU) : base;
    }

    /**
     * Resolves RFC 3312 voice QoS precondition support (`imsvoice.voice_qos_precondition_supported_bool`)
     * across Pixel 6–10 (`ShannonImsService` `AIMS_QOS_PRECONDITION_ENABLED_FOR_MEDIA`) and Pixel 11+
     * (`com.android.imsstack`). When `entry == null` (unknown carrier fallback), defaults to `true`
     * per GSMA PRD TS.32 Profile #4 / #6 (`VxLTE1.13 = Activate`) and Samsung `TS32_DEFAULT`
     * (`use_precondition = true`). For `CARRIER_DB` entries, keeps `true` whenever the carrier's
     * IMS core uses preconditions on cellular (`qos_lte`) or on Wi-Fi (`qos_wifi`): both stacks
     * natively mark local `IWLAN` QoS satisfied (`a=curr:qos local sendrecv`) on outgoing Wi-Fi
     * calls while advertising `Supported: precondition` so incoming `Require: precondition`
     * VoWiFi `INVITE`s are accepted instead of rejected with `SIP 420 Bad Extension`.
     */
    public static boolean resolveVoiceQosPrecond(CarrierDb.Entry entry, boolean vowifi) {
        if (entry == null) return true;
        return entry.qosPrecondLte || (vowifi && entry.qosPrecondWifi);
    }

    /**
     * Returns true if at least one non-stock feature is requested above Google's certified
     * `.pb` profile (`base`). Features already enabled in `base` (plus S26 UA / EVS / APNs)
     * are locked to Google's stock profile and do not count as deltas.
     */
    public static boolean hasGoogleDelta(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                         boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                         boolean crossSim, boolean allowApn, boolean ltePlus,
                                         Baseline base) {
        return hasGoogleDelta(volte, vonr, sa, vowifi, wfcRoaming, vt,
                ut, ussdIms, crossSim, allowApn, ltePlus, false, base);
    }

    public static boolean hasGoogleDelta(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                         boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                         boolean crossSim, boolean allowApn,
                                         boolean ltePlus, boolean nrPlus,
                                         Baseline base) {
        return hasGoogleDelta(volte, vonr, sa, vowifi, wfcRoaming, vt,
                ut, ussdIms, crossSim, allowApn, ltePlus, nrPlus, ExtraOpts.NONE, base);
    }

    public static boolean hasGoogleDelta(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                         boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                         boolean crossSim, boolean allowApn,
                                         boolean ltePlus, boolean nrPlus, ExtraOpts extra,
                                         Baseline base) {
        if (base == null) return true;
        ExtraOpts ex = extra != null ? extra : ExtraOpts.NONE;
        boolean anyWfc = vowifi || base.vowifi;
        boolean any5g = sa || base.sa || vonr || base.vonr;
        return (volte && !base.volte)
                || (vowifi && !base.vowifi)
                || (anyWfc && wfcRoaming && !base.wfcRoaming)
                || (anyWfc && ex.wfcMode >= 0)
                || (vonr && !base.vonr)
                || (sa && !base.sa)
                || (vt && !base.vt)
                || (ut && !base.ut)
                || (ussdIms && !base.ussdIms)
                || (anyWfc && crossSim)
                || (ltePlus && !base.ltePlus)
                || (any5g && nrPlus && !base.nrPlus)
                || (ex.show4g && !base.show4g)
                || !ex.vanityName.isEmpty()
                || (allowApn && !base.allowApn);
    }

    /**
     * Builds a surgical delta CarrierConfig bundle for a Google-certified SIM (`entry == null` and
     * `base.hasAnyStockIms()`), emitting ONLY keys for features absent from Google's `.pb` profile
     * while leaving all certified IMS, codec, SIP, Iwlan/ePDG, UT/XCAP, USSD, and WFC-SPN settings
     * 100% untouched. Returns {@code null} when no non-stock delta is requested.
     */
    public static PersistableBundle buildGoogleCertified(
            boolean volte, boolean vonr, boolean sa, boolean vowifi,
            boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
            boolean crossSim, boolean allowApn, boolean ltePlus,
            Baseline base, int subId) {
        return buildGoogleCertified(volte, vonr, sa, vowifi, wfcRoaming, vt,
                ut, ussdIms, crossSim, allowApn, ltePlus, false, base, subId, null, null);
    }

    public static PersistableBundle buildGoogleCertified(
            boolean volte, boolean vonr, boolean sa, boolean vowifi,
            boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
            boolean crossSim, boolean allowApn, boolean ltePlus,
            Baseline base, int subId, ImsStack stack, String plmn) {
        return buildGoogleCertified(volte, vonr, sa, vowifi, wfcRoaming, vt,
                ut, ussdIms, crossSim, allowApn, ltePlus, false, base, subId, stack, plmn);
    }

    public static PersistableBundle buildGoogleCertified(
            boolean volte, boolean vonr, boolean sa, boolean vowifi,
            boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
            boolean crossSim, boolean allowApn, boolean ltePlus, boolean nrPlus,
            Baseline base, int subId, ImsStack stack, String plmn) {
        return buildGoogleCertified(volte, vonr, sa, vowifi, wfcRoaming, vt,
                ut, ussdIms, crossSim, allowApn, ltePlus, nrPlus, ExtraOpts.NONE,
                base, subId, stack, plmn);
    }

    public static PersistableBundle buildGoogleCertified(
            boolean volte, boolean vonr, boolean sa, boolean vowifi,
            boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
            boolean crossSim, boolean allowApn, boolean ltePlus, boolean nrPlus,
            ExtraOpts extra, Baseline base, int subId, ImsStack stack, String plmn) {
        ExtraOpts ex = extra != null ? extra : ExtraOpts.NONE;
        PersistableBundle b = new PersistableBundle();
        if (volte && !base.volte) {
            b.putPersistableBundle("ims.mmtel_requires_provisioning_bundle", new PersistableBundle());
            b.putBoolean("imsserviceentitlement.ims_provisioning_bool", false);
            b.putBoolean("carrier_volte_provisioning_required_bool", false);
            b.putBoolean("carrier_volte_available_bool", true);
            b.putBoolean("carrier_volte_roaming_available_bool", true);
            b.putBoolean("imsvoice.carrier_volte_roaming_available_bool", true);
            b.putBoolean("carrier_default_volte_roaming_enabled_bool", true);
            b.putBoolean("enhanced_4g_lte_on_by_default_bool", true);
            b.putBoolean("hide_enhanced_4g_lte_bool", false);
            b.putBoolean("editable_enhanced_4g_lte_bool", true);
            b.putBoolean("carrier_volte_provisioned_bool", true);
        }
        if (vowifi && !base.vowifi) {
            int defMode = ex.wfcMode >= 0 ? ex.wfcMode : 2;
            b.putPersistableBundle("ims.mmtel_requires_provisioning_bundle", new PersistableBundle());
            b.putBoolean("imsserviceentitlement.ims_provisioning_bool", false);
            b.putBoolean("carrier_wfc_ims_available_bool", true);
            b.putBoolean("carrier_wfc_ims_roaming_available_bool", wfcRoaming);
            b.putBoolean("carrier_default_wfc_ims_enabled_bool", true);
            b.putBoolean("carrier_default_wfc_ims_roaming_enabled_bool", wfcRoaming);
            b.putInt("carrier_default_wfc_ims_mode_int", defMode);
            if (wfcRoaming) {
                b.putInt("carrier_default_wfc_ims_roaming_mode_int", defMode);
            }
            b.putInt("wfc_spn_format_idx_int", 6);
            b.putBoolean("carrier_wfc_ims_provisioned_bool", true);
            b.putBoolean("carrier_wfc_supports_wifi_only_bool", true);
            b.putBoolean("editable_wfc_mode_bool", true);
            b.putBoolean("editable_wfc_roaming_mode_bool", true);
            b.putBoolean("show_wifi_calling_icon_in_status_bar_bool", true);
            b.putBoolean("carrier_supports_ims_sms_bool", true);
            b.putBoolean("imssms.sms_over_ims_supported_bool", true);
            b.putBoolean("imssms.sms_csfb_retry_on_failure_bool", true);
            b.putIntArray("imssms.sms_over_ims_supported_rats_int_array", new int[] { 3, 6, 5 });
            if (!volte && !base.volte) {
                b.putInt("iwlan.dpd_timer_sec_int", IWLAN_DPD_FAST_VOWIFI_ONLY_SEC);
                b.putIntArray("iwlan.retransmit_timer_sec_int_array",
                        IWLAN_RETRANSMIT_FAST_VOWIFI_ONLY_MS.clone());
                b.putInt("imsvoice.mo_call_request_timeout_millis_int",
                        DEFAULT_MO_CALL_REQUEST_TIMEOUT_MS);
            }
        } else {
            if (base.vowifi && wfcRoaming && !base.wfcRoaming) {
                b.putBoolean("carrier_wfc_ims_roaming_available_bool", true);
                b.putBoolean("carrier_default_wfc_ims_roaming_enabled_bool", true);
                b.putBoolean("editable_wfc_roaming_mode_bool", true);
            }
            if ((vowifi || base.vowifi) && ex.wfcMode >= 0) {
                b.putInt("carrier_default_wfc_ims_mode_int", ex.wfcMode);
                b.putBoolean("editable_wfc_mode_bool", true);
                if (ex.wfcMode == WFC_MODE_WIFI_ONLY) {
                    b.putBoolean("carrier_wfc_supports_wifi_only_bool", true);
                }
                if (wfcRoaming || base.wfcRoaming) {
                    b.putInt("carrier_default_wfc_ims_roaming_mode_int", ex.wfcMode);
                    b.putBoolean("editable_wfc_roaming_mode_bool", true);
                }
            }
        }
        if (vonr && !base.vonr) {
            b.putBoolean("vonr_enabled_bool", true);
            b.putBoolean("vonr_setting_visibility_bool", true);
        }
        if ((sa && !base.sa) || (vonr && !base.vonr)) {
            b.putInt("ims.sa_disable_policy_int", 0);
            b.putInt("ims.sa_disable_policy_for_emergency_int", 0);
            b.putIntArray("carrier_nr_availabilities_int_array", new int[] { 1, 2 });
            b.putIntArray("5g_nr_ssrsrp_thresholds_int_array", new int[] {
                    -128, /* SIGNAL_STRENGTH_POOR */
                    -118, /* SIGNAL_STRENGTH_MODERATE */
                    -108, /* SIGNAL_STRENGTH_GOOD */
                    -98   /* SIGNAL_STRENGTH_GREAT */
            });
        }
        if (vt && !base.vt) {
            b.putBoolean("carrier_vt_available_bool", true);
            if (stack == ImsStack.PIXEL_AOSP) {
                applyPixelAospVilteConfig(b, plmn);
            }
        }
        if (ut && !base.ut) {
            b.putBoolean("carrier_supports_ss_over_ut_bool", true);
            b.putIntArray("imsss.xcap_over_ut_supported_rats_int_array",
                    (vowifi || base.vowifi) ? new int[] { 6, 3, 5, 1, 2 } : new int[] { 6, 3, 1, 2 });
        }
        if (ussdIms && !base.ussdIms) {
            b.putInt("carrier_ussd_method_int", 1);
            b.putBoolean("imsss.network_initiated_ussd_over_ims_supported_bool", true);
        }
        if ((vowifi || base.vowifi) && crossSim) {
            if (!base.crossSim) {
                b.putBoolean("carrier_cross_sim_ims_available_bool", true);
            }
            b.putBoolean("enable_cross_sim_calling_on_opportunistic_data_bool", true);
        }
        if (ltePlus && !base.ltePlus) {
            b.putBoolean("hide_lte_plus_data_icon_bool", false);
            b.putInt("lte_plus_threshold_bandwidth_khz_int", 0);
        }
        if ((sa || base.sa || vonr || base.vonr) && nrPlus && !base.nrPlus) {
            applyNrAdvancedConfig(b);
        }
        if (ex.show4g && !base.show4g) {
            b.putBoolean("show_4g_for_lte_data_icon_bool", true);
        }
        if (!ex.vanityName.isEmpty()) {
            b.putBoolean("carrier_name_override_bool", true);
            b.putString("carrier_name_string", ex.vanityName);
            b.putBoolean("wfc_carrier_name_override_by_pnn_bool", false);
        }
        if (allowApn && !base.allowApn) {
            b.putBoolean("allow_adding_apns_bool", true);
            b.putBoolean("hide_ims_apn_bool", false);
            b.putStringArray("read_only_apn_types_string_array", new String[0]);
        }
        if (b.isEmpty()) {
            return null;
        }
        b.putInt(CONFIG_VERSION_KEY, CONFIG_VERSION);
        if (subId > 0) {
            b.putInt(CONFIG_SUB_ID_KEY, subId);
        }
        b.putBoolean(CONFIG_IN_GOOGLE_KEY, true);
        return b;
    }

    /**
     * Build merged CarrierConfig overrides across Google Pixel 6–10 (`ShannonImsService`),
     * Pixel 11+ (`com.android.imsstack`), Qualcomm QTI (`org.codeaurora.ims`), MediaTek
     * (`com.mediatek.ims`), and generic AOSP / Custom ROMs.
     */
    public static PersistableBundle build(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                          boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                          boolean crossSim, boolean allowApn, boolean ltePlus,
                                          String imsUserAgent, boolean evs, boolean shannonIms,
                                          CarrierDb.Entry entry, String plmn) {
        return build(volte, vonr, sa, vowifi, wfcRoaming, vt, ut, ussdIms, crossSim,
                allowApn, ltePlus, imsUserAgent, evs, shannonIms, entry, plmn, false, false);
    }

    public static PersistableBundle build(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                          boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                          boolean crossSim, boolean allowApn, boolean ltePlus,
                                          String imsUserAgent, boolean evs, boolean shannonIms,
                                          CarrierDb.Entry entry, String plmn,
                                          boolean baseVolte, boolean baseVowifi) {
        return build(volte, vonr, sa, vowifi, wfcRoaming, vt, ut, ussdIms, crossSim,
                allowApn, ltePlus, imsUserAgent, evs, shannonIms, entry, plmn, baseVolte, baseVowifi, 0);
    }

    public static PersistableBundle build(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                          boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                          boolean crossSim, boolean allowApn, boolean ltePlus,
                                          String imsUserAgent, boolean evs, boolean shannonIms,
                                          CarrierDb.Entry entry, String plmn,
                                          boolean baseVolte, boolean baseVowifi, int subId) {
        return build(volte, vonr, sa, vowifi, wfcRoaming, vt, ut, ussdIms, crossSim,
                allowApn, ltePlus, imsUserAgent, evs,
                shannonIms ? ImsStack.SHANNON : ImsStack.PIXEL_AOSP,
                true, true, true,
                entry, plmn, baseVolte, baseVowifi, subId);
    }

    public static PersistableBundle build(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                          boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                          boolean crossSim, boolean allowApn, boolean ltePlus,
                                          String imsUserAgent, boolean evs,
                                          ImsStack stack, boolean aospIwlan,
                                          boolean supports5gNr, boolean googleCarrierSettings,
                                          CarrierDb.Entry entry, String plmn,
                                          boolean baseVolte, boolean baseVowifi, int subId) {
        return build(volte, vonr, sa, vowifi, wfcRoaming, vt, ut, ussdIms, crossSim,
                allowApn, ltePlus, supports5gNr, imsUserAgent, evs,
                stack, aospIwlan, supports5gNr, googleCarrierSettings,
                entry, plmn, baseVolte, baseVowifi, subId);
    }

    public static PersistableBundle build(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                          boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                          boolean crossSim, boolean allowApn,
                                          boolean ltePlus, boolean nrPlus,
                                          String imsUserAgent, boolean evs,
                                          ImsStack stack, boolean aospIwlan,
                                          boolean supports5gNr, boolean googleCarrierSettings,
                                          CarrierDb.Entry entry, String plmn,
                                          boolean baseVolte, boolean baseVowifi, int subId) {
        return build(volte, vonr, sa, vowifi, wfcRoaming, vt, ut, ussdIms, crossSim,
                allowApn, ltePlus, nrPlus, ExtraOpts.NONE, imsUserAgent, evs,
                stack, aospIwlan, supports5gNr, googleCarrierSettings,
                entry, plmn, baseVolte, baseVowifi, subId);
    }

    public static PersistableBundle build(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                          boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                          boolean crossSim, boolean allowApn,
                                          boolean ltePlus, boolean nrPlus, ExtraOpts extra,
                                          String imsUserAgent, boolean evs,
                                          ImsStack stack, boolean aospIwlan,
                                          boolean supports5gNr, boolean googleCarrierSettings,
                                          CarrierDb.Entry entry, String plmn,
                                          boolean baseVolte, boolean baseVowifi, int subId) {
        ExtraOpts ex = extra != null ? extra : ExtraOpts.NONE;
        if (stack == null) stack = ImsStack.GENERIC_AOSP;
        if (!supports5gNr) {
            vonr = false;
            sa = false;
            nrPlus = false;
        }
        final boolean shannonIms = (stack == ImsStack.SHANNON);
        final boolean aospCodec = stack.supportsAospCodecAndSipConfig();
        final boolean aospSubBundles = stack.supportsAospSubBundles();
        if (!aospCodec) {
            imsUserAgent = null;
            evs = false;
        }

        PersistableBundle b = new PersistableBundle();
        b.putInt(CONFIG_VERSION_KEY, CONFIG_VERSION);
        if (subId > 0) {
            b.putInt(CONFIG_SUB_ID_KEY, subId);
        }

        if (imsUserAgent != null && !imsUserAgent.isEmpty()) {
            b.putString("ims.ims_user_agent_string", imsUserAgent);
        }

        final boolean anyIms = volte || vowifi || vonr;
        // Priority rule: if the carrier is already certified in Google's CarrierSettings on Pixel
        // (`googleCarrierSettings && entry == null` and stock VoLTE or VoWiFi is enabled), preserve
        // Google's stock IMS codecs, QoS, XCAP/SMS RATs, and Iwlan/ePDG settings unless overridden.
        final boolean inGoogle = googleCarrierSettings && (entry == null) && (baseVolte || baseVowifi);
        final CarrierDb.EvsSpec spec = (entry != null && entry.evsSpec != null)
                ? entry.evsSpec : CarrierDb.DEFAULT_EVS_SPEC;
        final CarrierDb.AmrSpec amr = (entry != null && entry.amrSpec != null)
                ? entry.amrSpec : CarrierDb.DEFAULT_AMR_SPEC;
        final int carrierSipMtu = entry != null ? entry.sipMtu : CarrierDb.DEFAULT_SIP_MTU;

        // On Shannon (Pixel 6–10), enter the AOSP SIP/codec pipeline only when EVS is enabled
        // (when EVS is off, Shannon stays on its internal SIM Configuration).
        // On Pixel 11+ (`PIXEL_AOSP`, `com.android.imsstack`), AOSP CarrierConfig is always live:
        // apply S26 SIP safeguards + MTU cap + clean codec list for uncertified/CARRIER_DB networks.
        // On QTI / MediaTek / generic vendor stacks, codecs & SIP MTU live in modem firmware.
        if (anyIms && aospCodec && (evs || (stack == ImsStack.PIXEL_AOSP && !inGoogle))) {
            int sipMtu = resolveSipMtu(carrierSipMtu, vowifi);
            if (shannonIms) {
                b.putBoolean("vendor.ims.carrier_config_use_aosp_ims_config_bool", true);
                b.putStringArray("vendor.ims.carrier_ignored_aosp_ims_carrierconfig_key_list_string_array",
                        buildShannonIgnoredKeys(entry, ut));
            }
            // Apply per-carrier RFC 3312 voice QoS Preconditions (`use_precondition` /
            // `wifi_precondition_enabled` from Samsung S26 `imsprofile.json`) and 100rel PRACK.
            // Keep stock 5000ms MO call timeout on Pixel 11+ (`PIXEL_AOSP`) and VoWiFi-only mode
            // so SIP INVITEs over a lost Wi-Fi tunnel fail fast instead of hanging.
            b.putBoolean("imsvoice.voice_qos_precondition_supported_bool",
                    resolveVoiceQosPrecond(entry, vowifi));
            b.putBoolean("imsvt.video_qos_precondition_supported_bool", false);
            b.putBoolean("imsrtt.text_qos_precondition_supported_bool", false);
            b.putBoolean("imsemergency.emergency_qos_precondition_supported_bool", false);
            b.putBoolean("imsvoice.prack_supported_for_18x_bool", true);
            if (shannonIms) {
                b.putInt("imsvoice.mo_call_request_timeout_millis_int",
                        volte ? 0 : DEFAULT_MO_CALL_REQUEST_TIMEOUT_MS);
            } else if (!volte) {
                b.putInt("imsvoice.mo_call_request_timeout_millis_int",
                        DEFAULT_MO_CALL_REQUEST_TIMEOUT_MS);
            }
            // 1 = REQUEST_URI_FORMAT_SIP (sip:...@ims.mnc...;user=phone) + valid 3GPP phone-context
            // so short/service numbers (e.g. 100 / 150 / 411) do not fail with an empty phone-context,
            // and per-carrier S26 SIP MTU (`mss_size`, capped at 1200 when VoWiFi 1280-MTU IPsec is enabled)
            b.putInt("ims.request_uri_type_int", 1);
            String imsDomain = buildImsDomain(plmn);
            if (!imsDomain.isEmpty()) {
                b.putString("ims.phone_context_domain_name_string", imsDomain);
            }
            b.putInt("ims.ipv4_sip_mtu_size_cellular_int", sipMtu);
            b.putInt("ims.ipv6_sip_mtu_size_cellular_int", sipMtu);

            PersistableBundle payloadTypes = new PersistableBundle();
            payloadTypes.putIntArray("imsvoice.evs_payload_type_int_array",
                    evs ? new int[] { spec.payload } : new int[0]);
            payloadTypes.putIntArray("imsvoice.amrwb_payload_type_int_array", new int[] { 100, 105 });
            payloadTypes.putIntArray("imsvoice.amrnb_payload_type_int_array", new int[] { 98, 103 });
            payloadTypes.putIntArray("imsvoice.dtmfwb_payload_type_int_array", new int[] { amr.dtmfWb });
            payloadTypes.putIntArray("imsvoice.dtmfnb_payload_type_int_array", new int[] { amr.dtmfNb });
            b.putPersistableBundle("imsvoice.audio_codec_capability_payload_types_bundle", payloadTypes);

            if (evs) {
                PersistableBundle evsPt = new PersistableBundle();
                evsPt.putInt("imsvoice.evs_codec_attribute_bandwidth_int", spec.bw);
                evsPt.putIntArray("imsvoice.evs_codec_attribute_bitrate_int_array",
                        new int[] { spec.brMin, spec.brMax });
                evsPt.putInt("imsvoice.evs_codec_attribute_ch_aw_recv_int", spec.chAwRecv);
                if (spec.cmr > 0) {
                    evsPt.putInt("imsvoice.codec_attribute_cmr_int", spec.cmr);
                }
                if (spec.hfOnly >= 0) {
                    evsPt.putInt("imsvoice.evs_codec_attribute_hf_only_int", spec.hfOnly);
                }
                if (spec.modeSwitch >= 0) {
                    evsPt.putInt("imsvoice.evs_codec_attribute_mode_switch_int", spec.modeSwitch);
                }
                if (!spec.dtx) {
                    evsPt.putBoolean("imsvoice.evs_codec_attribute_dtx_bool", false);
                }
                if (!spec.dtxRecv) {
                    evsPt.putBoolean("imsvoice.evs_codec_attribute_dtx_recv_bool", false);
                }
                PersistableBundle evsDesc = new PersistableBundle();
                evsDesc.putPersistableBundle(String.valueOf(spec.payload), evsPt);
                b.putPersistableBundle("imsvoice.evs_payload_description_bundle", evsDesc);
            } else {
                b.putPersistableBundle("imsvoice.evs_payload_description_bundle", new PersistableBundle());
            }

            PersistableBundle amrWb105 = new PersistableBundle();
            amrWb105.putInt("imsvoice.amr_codec_attribute_payload_format_int", 1);
            PersistableBundle amrWb100 = new PersistableBundle();
            if (amr.wbModes != null) {
                amrWb105.putIntArray("imsvoice.amr_codec_attribute_modeset_int_array", amr.wbModes);
                amrWb100.putIntArray("imsvoice.amr_codec_attribute_modeset_int_array", amr.wbModes);
            }
            PersistableBundle amrWbDesc = new PersistableBundle();
            amrWbDesc.putPersistableBundle("105", amrWb105);
            amrWbDesc.putPersistableBundle("100", amrWb100);
            b.putPersistableBundle("imsvoice.amrwb_payload_description_bundle", amrWbDesc);

            PersistableBundle amrNb103 = new PersistableBundle();
            amrNb103.putInt("imsvoice.amr_codec_attribute_payload_format_int", 1);
            PersistableBundle amrNb98 = new PersistableBundle();
            if (amr.nbModes != null) {
                amrNb103.putIntArray("imsvoice.amr_codec_attribute_modeset_int_array", amr.nbModes);
                amrNb98.putIntArray("imsvoice.amr_codec_attribute_modeset_int_array", amr.nbModes);
            }
            PersistableBundle amrNbDesc = new PersistableBundle();
            amrNbDesc.putPersistableBundle("103", amrNb103);
            amrNbDesc.putPersistableBundle("98", amrNb98);
            b.putPersistableBundle("imsvoice.amrnb_payload_description_bundle", amrNbDesc);
        }

        if (anyIms) {
            // Bypass Android 14-17 MMTEL & Entitlement provisioning locks
            b.putPersistableBundle("ims.mmtel_requires_provisioning_bundle", new PersistableBundle());
            b.putBoolean("imsserviceentitlement.ims_provisioning_bool", false);
            b.putBoolean("carrier_volte_provisioning_required_bool", false);
            b.putBoolean("show_ims_registration_status_bool", true);
            b.putBoolean("carrier_cross_sim_ims_available_bool", vowifi && crossSim);
            b.putBoolean("enable_cross_sim_calling_on_opportunistic_data_bool", vowifi && crossSim);
            b.putBoolean("carrier_supports_ss_over_ut_bool", ut);

            // SMS over IMS / Wi-Fi (LTE=3, NGRAN=6, IWLAN=5) with automatic CS/SG-SMS retry on failure;
            // preserve Google's stock SMS-over-IMS config when the carrier is already Google-certified
            // unless unlocking VoWiFi on a VoLTE-only Google profile.
            if (!inGoogle || (vowifi && !baseVowifi)) {
                boolean smsIms = (entry == null) || entry.smsIms;
                b.putBoolean("carrier_supports_ims_sms_bool", smsIms);
                if (smsIms && aospSubBundles) {
                    b.putBoolean("imssms.sms_over_ims_supported_bool", true);
                    b.putBoolean("imssms.sms_csfb_retry_on_failure_bool", true);
                    b.putIntArray("imssms.sms_over_ims_supported_rats_int_array",
                            vowifi
                                    ? (supports5gNr ? new int[] { 3, 6, 5 } : new int[] { 3, 5 })
                                    : (supports5gNr ? new int[] { 3, 6 } : new int[] { 3 }));
                }
            }

            // Per-carrier S26 voice & supplementary service parameters
            if (entry != null) {
                if (entry.ect) {
                    b.putBoolean("carrier_allow_transfer_ims_call_bool", true);
                }
                if (aospSubBundles) {
                    if (!entry.confUri.isEmpty()) {
                        b.putString("imsvoice.conference_factory_uri_string", entry.confUri);
                    }
                    if (entry.oipFrom) {
                        b.putBoolean("imsvoice.oip_source_from_header_bool", true);
                    }
                    if (entry.ringSec > 0) {
                        b.putInt("imsvoice.ringing_timer_millis_int", entry.ringSec * 1000);
                    }
                    if (entry.ringbackSec > 0) {
                        b.putInt("imsvoice.ringback_timer_millis_int", entry.ringbackSec * 1000);
                    }
                    if (entry.sessExp > 0) {
                        b.putInt("imsvoice.session_expires_timer_sec_int", entry.sessExp);
                    }
                    if (entry.minSe > 0) {
                        b.putInt("imsvoice.minimum_session_expires_timer_sec_int", entry.minSe);
                    }
                    if (entry.imsSpec != null && !inGoogle) {
                        applyImsSpec(b, entry.imsSpec, shannonIms, vowifi, supports5gNr && (sa || vonr));
                    }
                }
            } else if (!inGoogle && aospSubBundles) {
                applyGsmaProfile4Ims(b, shannonIms, vowifi, supports5gNr && (sa || vonr));
            }
            if (shannonIms && !inGoogle && (entry == null || !entry.pixelOk)) {
                applyShannonInvalidPcscfPolicy(b, entry);
            }

            // USSD over IMS (3GPP USSI) with automatic 3G/2G CS fallback:
            // 1 = USSD_OVER_IMS_PREFERRED (Samsung "PSCS"): uses IMS on 4G/5G/VoWiFi, silent-redials
            // over 3G CS on SIP 380 / CSFB_REQ (146), and runs natively over 3G/2G when IMS is absent
            // (never 3 = USSD_OVER_IMS_ONLY, which blocks 3G USSD).
            // 0 = USSD_OVER_CS_PREFERRED: prefers 3G/2G CS while keeping VoWiFi USSD when CS is absent.
            b.putInt("carrier_ussd_method_int", ussdIms ? 1 : 0);
            if (aospSubBundles && (ussdIms || (entry != null && entry.ussi))) {
                b.putBoolean("imsss.network_initiated_ussd_over_ims_supported_bool", true);
            }

            // UT / XCAP & BSF / GBA supplementary services configuration
            if (ut) {
                if (aospSubBundles && (!inGoogle || (vowifi && !baseVowifi))) {
                    b.putIntArray("imsss.xcap_over_ut_supported_rats_int_array",
                            vowifi
                                    ? (supports5gNr ? new int[] { 6, 3, 5, 1, 2 } : new int[] { 3, 5, 1, 2 })
                                    : (supports5gNr ? new int[] { 6, 3, 1, 2 } : new int[] { 3, 1, 2 }));
                }
                if (entry != null) {
                    CarrierDb.UtSpec u = entry.utSpec;
                    if (u.gba != null) {
                        b.putBoolean("carrier_ims_gba_required_bool", u.gba.booleanValue());
                    }
                    if (aospSubBundles) {
                        b.putBoolean("imsss.ut_supported_when_roaming_bool", u.roam);
                        if (!inGoogle && u.reqReg) {
                            b.putBoolean("imsss.ut_requires_ims_registration_bool", true);
                        }
                        if (!u.fqdn.isEmpty()) {
                            b.putString("imsss.ut_as_server_fqdn_string", u.fqdn);
                        }
                        if (!u.fqdn.isEmpty() || u.port != 80 || u.tls) {
                            b.putInt("imsss.ut_as_server_port_int", u.port);
                        }
                        if (u.tls) {
                            b.putInt("imsss.ut_transport_type_int", 3); // PREFERRED_TRANSPORT_TLS
                        }
                        if (!u.bsfFqdn.isEmpty()) {
                            b.putString("bsf.bsf_server_fqdn_string", u.bsfFqdn);
                        }
                        if (!u.bsfFqdn.isEmpty() || u.bsfPort != 80) {
                            b.putInt("bsf.bsf_server_port_int", u.bsfPort);
                            if (u.bsfPort == 443) {
                                b.putInt("bsf.bsf_transport_type_int", 3); // PREFERRED_TRANSPORT_TLS
                            }
                        }
                        if (u.cwNet) {
                            b.putIntArray("imsss.ut_server_based_services_int_array", SERVER_BASED_SS_WITH_CW);
                            b.putIntArray("imsss.ut_terminal_based_services_int_array", TERMINAL_BASED_SS_OIR_ONLY);
                            b.putInt("imsss.terminal_based_call_waiting_sync_type_int", 0);
                        }
                    }
                } else if (!inGoogle && aospSubBundles) {
                    b.putBoolean("imsss.ut_supported_when_roaming_bool", true);
                }
            }
        }

        if (volte) {
            // VoLTE, roaming VoLTE
            b.putBoolean("carrier_volte_available_bool", true);
            b.putBoolean("carrier_volte_roaming_available_bool", true);
            if (aospSubBundles) {
                b.putBoolean("imsvoice.carrier_volte_roaming_available_bool", true);
            }
            b.putBoolean("carrier_default_volte_roaming_enabled_bool", true);
            b.putBoolean("enhanced_4g_lte_on_by_default_bool", true);
            b.putBoolean("hide_enhanced_4g_lte_bool", false);
            b.putBoolean("editable_enhanced_4g_lte_bool", true);
            b.putBoolean("carrier_volte_provisioned_bool", true);
        }

        if (volte || vowifi || vonr || vt) {
            b.putBoolean("carrier_vt_available_bool", vt);
        }
        if (vt && stack == ImsStack.PIXEL_AOSP && !inGoogle) {
            b.putBoolean("imsvt.video_qos_precondition_supported_bool", false);
            applyPixelAospVilteConfig(b, plmn);
        }

        if (ltePlus) {
            // Carrier Aggregation / LTE+ status bar display & bandwidth threshold bypass
            b.putBoolean("hide_lte_plus_data_icon_bool", false);
            b.putInt("lte_plus_threshold_bandwidth_khz_int", 0);
        }

        if ((sa || vonr) && nrPlus && !inGoogle) {
            applyNrAdvancedConfig(b);
        }
        if (ex.show4g) {
            b.putBoolean("show_4g_for_lte_data_icon_bool", true);
        }
        if (!ex.vanityName.isEmpty()) {
            b.putBoolean("carrier_name_override_bool", true);
            b.putString("carrier_name_string", ex.vanityName);
            b.putBoolean("wfc_carrier_name_override_by_pnn_bool", false);
        }

        if (allowApn) {
            b.putBoolean("allow_adding_apns_bool", true);
            b.putBoolean("hide_ims_apn_bool", false);
            b.putStringArray("read_only_apn_types_string_array", new String[0]);
        }

        if (vonr) {
            b.putBoolean("vonr_enabled_bool", true);
            b.putBoolean("vonr_setting_visibility_bool", true);
        }
        if (sa || vonr) {
            // 0 = SA_DISABLE_POLICY_NONE (prevent IMS stack from disabling 5G SA on normal or emergency calls)
            b.putInt("ims.sa_disable_policy_int", 0);
            b.putInt("ims.sa_disable_policy_for_emergency_int", 0);
            // 1 = NSA, 2 = SA
            b.putIntArray("carrier_nr_availabilities_int_array", new int[] { 1, 2 });
            // Aligned with standard Android 4G LTE RSRP scale (Pixel 6 - 11)
            b.putIntArray("5g_nr_ssrsrp_thresholds_int_array", new int[] {
                    -128, /* SIGNAL_STRENGTH_POOR */
                    -118, /* SIGNAL_STRENGTH_MODERATE */
                    -108, /* SIGNAL_STRENGTH_GOOD */
                    -98   /* SIGNAL_STRENGTH_GREAT */
            });
        }
        if (vowifi) {
            b.putBoolean("carrier_wfc_ims_available_bool", true);
            b.putBoolean("carrier_wfc_ims_roaming_available_bool", wfcRoaming);
            b.putBoolean("carrier_default_wfc_ims_enabled_bool", true);
            b.putBoolean("carrier_default_wfc_ims_roaming_enabled_bool", wfcRoaming);
            if (!inGoogle || !baseVowifi || ex.wfcMode >= 0) {
                // On Qualcomm legacy modem IWLAN (`QTI` without `com.google.android.iwlan`),
                // default to 1 = CELLULAR_PREFERRED so missing carrier ePDG MBNs (`WiFi_Error07`)
                // never drop active 4G VoLTE on Wi-Fi while still allowing automatic indoor/no-cell
                // VoWiFi fallback when the modem MBN supports it. On all other stacks (Pixel, MTK,
                // AP-assisted QTI), keep 2 = WIFI_PREFERRED unless the user explicitly selected a mode.
                int defWfcMode = ex.wfcMode >= 0
                        ? ex.wfcMode
                        : ((stack == ImsStack.QTI && !aospIwlan) ? 1 : 2);
                b.putInt("carrier_default_wfc_ims_mode_int", defWfcMode);
                if (wfcRoaming) {
                    b.putInt("carrier_default_wfc_ims_roaming_mode_int",
                            ex.wfcMode >= 0 ? ex.wfcMode : 2);
                }
                if (!inGoogle || !baseVowifi) {
                    b.putInt("wfc_spn_format_idx_int", 6);
                }
            }
            b.putBoolean("carrier_wfc_ims_provisioned_bool", true);
            b.putBoolean("carrier_wfc_supports_wifi_only_bool", true);
            b.putBoolean("editable_wfc_mode_bool", true);
            b.putBoolean("editable_wfc_roaming_mode_bool", true);
            b.putBoolean("show_wifi_calling_icon_in_status_bar_bool", true);

            // Per-carrier Samsung S26 ePDG / IKEv2 stabilization (`epdg_apns_conf.xml`) or GSMA
            // PRD TS.32 Profile #6 fallback whenever AOSP `com.google.android.iwlan` is present.
            if (aospIwlan) {
                if (!baseVowifi) {
                    if (entry != null && entry.iwlanSpec != null && entry.iwlanSpec.hasAny()) {
                        applyIwlanSpec(b, entry.iwlanSpec);
                    } else if (entry == null && !inGoogle) {
                        applyGsmaProfile6Iwlan(b);
                    }
                }
                if (!volte && !inGoogle) {
                    // VoWiFi-only (`!volte && vowifi`): AOSP QNS skips teardown when Wi-Fi drops
                    // without cellular VoPS (`WLAN=false, WWAN=false`); 20s DPD + 6.5s retransmit
                    // clears the suspended tunnel in ~15–26.5s instead of ~125s while tolerating
                    // Mesh Wi-Fi handoffs and slower roaming EAP-AKA authentication.
                    b.putInt("iwlan.dpd_timer_sec_int", IWLAN_DPD_FAST_VOWIFI_ONLY_SEC);
                    b.putIntArray("iwlan.retransmit_timer_sec_int_array",
                            IWLAN_RETRANSMIT_FAST_VOWIFI_ONLY_MS.clone());
                }
            }
        }
        return b;
    }

    /**
     * Applies GSMA PRD TS.32 Profile #4 / Samsung `TS32_DEFAULT` IMS fallback settings for unknown
     * uncertified SIMs (`entry == null && !inGoogle`) across Pixel 6–10 (`ShannonImsService`) and
     * Pixel 11+ (`com.android.imsstack`).
     */
    private static void applyGsmaProfile4Ims(PersistableBundle b, boolean shannonIms,
                                             boolean vowifi, boolean nrEnabled) {
        if (shannonIms) {
            // TS32_DEFAULT: use_usim_on_invalid_isim = true / block_regi_on_invalid_isim = false
            b.putBoolean("vendor.ims.carrier_skip_check_isim_domain_for_block_ims_regi_bool", true);
        } else {
            b.putBoolean("ims.gruu_enabled_bool", true);
            if (nrEnabled) {
                b.putIntArray("imsemergency.emergency_over_ims_supported_rats_int_array",
                        vowifi ? new int[] { 6, 3, 5 } : new int[] { 6, 3 });
            }
        }
        // GSMA TS.32 VxLTE1.08–1.12 & TS32_DEFAULT SIP transaction, ringing, and retry timers
        b.putInt("imsvoice.ringing_timer_millis_int", 90000);
        b.putInt("imsvoice.ringback_timer_millis_int", 90000);
        b.putInt("ims.sip_timer_t1_millis_int", 2000);
        b.putInt("ims.sip_timer_t2_millis_int", 16000);
        b.putInt("ims.sip_timer_t4_millis_int", 17000);
        b.putInt("ims.registration_retry_base_timer_millis_int", 30000);
        b.putInt("ims.registration_retry_max_timer_millis_int", 1800000);
    }

    /**
     * Applies GSMA PRD TS.32 Profile #6 (`Voice & SMS over WiFi`) ePDG / IKEv2 fallback timers
     * (`VxLTE1.24 = 18h` rekey, `VxLTE1.25 = 20s` NAT-T keep-alive, `120s` DPD,
     * and MODP 2048/3072/4096/1024/1536 DH groups, keeping standard PLMN-derived 3GPP ePDG FQDN).
     */
    private static void applyGsmaProfile6Iwlan(PersistableBundle b) {
        b.putIntArray("iwlan.diffie_hellman_groups_int_array", new int[] { 14, 15, 16, 2, 5 });
        b.putInt("iwlan.ike_rekey_soft_timer_sec_int", 64800);
        b.putInt("iwlan.ike_rekey_hard_timer_in_sec", 65400);
        b.putInt("iwlan.natt_keep_alive_timer_sec_int", 20);
        b.putInt("iwlan.dpd_timer_sec_int", IWLAN_DPD_DEFAULT_SEC);
    }

    private static void applyIwlanSpec(PersistableBundle b, CarrierDb.IwlanSpec iw) {
        if (!iw.epdg.isEmpty()) {
            // 0 = EPDG_ADDRESS_STATIC primary, 1 = EPDG_ADDRESS_PLMN fallback (bypasses 127.0.0.1
            // bogon & NXDOMAIN on unallocated 3GPP FQDNs while keeping standard PLMN FQDN fallback)
            b.putString("iwlan.epdg_static_address_string", iw.epdg);
            b.putIntArray("iwlan.epdg_address_priority_int_array", new int[] { 0, 1 });
        }
        if (iw.devId) {
            b.putBoolean("iwlan.ike_device_identity_supported_bool", true);
        }
        if (iw.dhGroups != null && iw.dhGroups.length > 0) {
            b.putIntArray("iwlan.diffie_hellman_groups_int_array", iw.dhGroups);
        }
        if (iw.rekeyKe) {
            b.putBoolean("iwlan.add_ke_to_child_session_rekey_bool", true);
        }
        if (iw.fastReauth) {
            b.putBoolean("iwlan.supports_eap_aka_fast_reauth_bool", true);
        }
        if (iw.ikeHardSec > 0 && iw.ikeSoftSec > 0) {
            b.putInt("iwlan.ike_rekey_hard_timer_in_sec", iw.ikeHardSec);
            b.putInt("iwlan.ike_rekey_soft_timer_sec_int", iw.ikeSoftSec);
        }
        if (iw.espHardSec > 0 && iw.espSoftSec > 0) {
            b.putInt("iwlan.child_sa_rekey_hard_timer_sec_int", iw.espHardSec);
            b.putInt("iwlan.child_sa_rekey_soft_timer_sec_int", iw.espSoftSec);
        }
        if (iw.singleSa) {
            b.putBoolean("iwlan.supports_ike_session_multiple_sa_proposals_bool", false);
            b.putBoolean("iwlan.supports_child_session_multiple_sa_proposals_bool", false);
        }
    }

    private static void applyImsSpec(PersistableBundle b, CarrierDb.ImsSpec ic,
                                     boolean shannonIms, boolean vowifi, boolean nrEnabled) {
        // 0. Top-level conference event package override & Shannon USIM/ISIM fallback
        if (ic.confPkgOff) {
            b.putBoolean("support_ims_conference_event_package_bool", false);
        }
        if (shannonIms && ic.skipIsim) {
            b.putBoolean("vendor.ims.carrier_skip_check_isim_domain_for_block_ims_regi_bool", true);
        }

        // 1. RTP / RTCP inactivity timers & Call Hold protection (`RTCP_INACTIVITY_ON_HOLD = 0`)
        if (ic.rtpSec >= 0) {
            b.putInt("imsvoice.audio_rtp_inactivity_timer_millis_int", ic.rtpSec * 1000);
        }
        if (ic.rtcpSec >= 0) {
            b.putInt("imsvoice.audio_rtcp_inactivity_timer_millis_int", ic.rtcpSec * 1000);
        }
        if (ic.holdNoRtcp || ic.rtpSec == 0) {
            int[] reasons;
            if (ic.rtpSec == 0 && ic.holdNoRtcp) {
                reasons = new int[] { 4 };        // E911_RTP_INACTIVITY_ON_CONNECTED only
            } else if (ic.rtpSec == 0) {
                reasons = new int[] { 0, 4 };     // RTCP_INACTIVITY_ON_HOLD + E911_RTP
            } else {
                reasons = new int[] { 2, 4 };     // RTP_INACTIVITY_ON_CONNECTED + E911_RTP (no hold drop)
            }
            b.putIntArray("imsvoice.audio_inactivity_call_end_reasons_int_array", reasons);
        }

        // 2. SIP transport, port, IPsec SA / ciphers, GRUU, reg-event, and session-refresh method:
        // On Pixel 6–10 (`shannonIms`), Shannon's baseband modem handles these natively (and
        // `SipPreferredTransportUpdater` in ShannonIms lacks a `-1` reset path), so emit them
        // strictly on Pixel 11+ (`!shannonIms`, `com.android.imsstack`).
        if (!shannonIms) {
            if (ic.sipPort > 0) {
                b.putInt("ims.sip_server_port_number_int", ic.sipPort);
            }
            if (ic.sipTransport >= 0) {
                b.putInt("ims.sip_preferred_transport_int", ic.sipTransport);
            }
            if (ic.ipsecEnabled != null) {
                b.putBoolean("ims.sip_over_ipsec_enabled_bool", ic.ipsecEnabled.booleanValue());
            }
            if (ic.ipsecEnc != null) {
                b.putIntArray("ims.ipsec_encryption_algorithms_int_array", ic.ipsecEnc);
            }
            if (ic.ipsecAuth != null) {
                b.putIntArray("ims.ipsec_authentication_algorithms_int_array", ic.ipsecAuth);
            }
            if (ic.gruu) {
                b.putBoolean("ims.gruu_enabled_bool", true);
            }
            if (Boolean.FALSE.equals(ic.regSubscribe)) {
                b.putBoolean("ims.registration_event_package_supported_bool", false);
            }
            if (ic.sessRefreshMethod == 0) {
                b.putInt("imsvoice.session_refresh_method_int", 0);
            }
            if (ic.confSubType >= 0) {
                b.putInt("imsvoice.conference_subscribe_type_int", ic.confSubType);
            }
            if (ic.emcNr && nrEnabled) {
                b.putIntArray("imsemergency.emergency_over_ims_supported_rats_int_array",
                        vowifi ? new int[] { 6, 3, 5 } : new int[] { 6, 3 });
            }
        }

        // 3. SIP transaction timers (`timer`), `reg_expires`, `reg_retry`, and `session_refresher`
        // (supported & cleanly resettable on both Pixel 6–10 ShannonIms and Pixel 11+ ImsStack)
        if (ic.timerT1 > 0) b.putInt("ims.sip_timer_t1_millis_int", ic.timerT1);
        if (ic.timerT2 > 0) b.putInt("ims.sip_timer_t2_millis_int", ic.timerT2);
        if (ic.timerT4 > 0) b.putInt("ims.sip_timer_t4_millis_int", ic.timerT4);
        if (ic.timerB > 0) b.putInt("ims.sip_timer_b_millis_int", ic.timerB);
        if (ic.timerC > 0) b.putInt("ims.sip_timer_c_millis_int", ic.timerC);
        if (ic.timerD > 0) b.putInt("ims.sip_timer_d_millis_int", ic.timerD);
        if (ic.timerF > 0) b.putInt("ims.sip_timer_f_millis_int", ic.timerF);
        if (ic.timerH > 0) b.putInt("ims.sip_timer_h_millis_int", ic.timerH);
        if (ic.timerJ > 0) b.putInt("ims.sip_timer_j_millis_int", ic.timerJ);
        if (ic.regExpirySec > 0) {
            b.putInt("ims.registration_expiry_timer_sec_int", ic.regExpirySec);
        }
        if (ic.regRetryBaseSec > 0 && ic.regRetryMaxSec > 0) {
            b.putInt("ims.registration_retry_base_timer_millis_int", ic.regRetryBaseSec * 1000);
            b.putInt("ims.registration_retry_max_timer_millis_int", ic.regRetryMaxSec * 1000);
        }
        if (ic.sessRefresher == 2) {
            b.putInt("imsvoice.session_refresher_type_int", 2);
        }
    }

    /**
     * Returns true for South Korean PLMNs (`450xx`: SKT, KT, LG U+), the only profiles in
     * Pixel 11 `ims-carrier-config` that intentionally set `imsvt.video_cvo_value_int = -1`.
     */
    public static boolean isKoreanCarrierPlmn(String plmn) {
        return plmn != null && plmn.trim().startsWith("450");
    }

    private static void applyPixelAospVilteConfig(PersistableBundle b, String plmn) {
        if (b == null || isKoreanCarrierPlmn(plmn)) return;
        b.putInt(KEY_PIXEL_IMSVT_CVO_VALUE, PIXEL_IMSVT_CVO_EXTMAP_ID);
        b.putInt(KEY_PIXEL_IMSVT_IFRAME_SEC, PIXEL_IMSVT_IFRAME_INTERVAL_SEC);
        b.putInt(KEY_PIXEL_IMSVT_PERIODIC_SPSPPS, PIXEL_IMSVT_SEND_SPS_PPS_EVERY_SEC);
        PersistableBundle apims = b.getPersistableBundle(KEY_APIMS_CARRIER_CONFIG_BUNDLE);
        if (apims == null) {
            apims = new PersistableBundle();
        }
        apims.putInt(KEY_PIXEL_IMSVT_CVO_VALUE, PIXEL_IMSVT_CVO_EXTMAP_ID);
        apims.putInt(KEY_PIXEL_IMSVT_IFRAME_SEC, PIXEL_IMSVT_IFRAME_INTERVAL_SEC);
        apims.putInt(KEY_PIXEL_IMSVT_PERIODIC_SPSPPS, PIXEL_IMSVT_SEND_SPS_PPS_EVERY_SEC);
        b.putPersistableBundle(KEY_APIMS_CARRIER_CONFIG_BUNDLE, apims);
    }

    /**
     * Applies Samsung S26 invalid/empty P-CSCF recovery policy on ShannonImsService (Pixel 6–10)
     * for uncertified SIMs (`!inGoogle`): 1 retry before blocking (`RETRY_COUNT = 1` instead of
     * Shannon's `default` `0`, absorbing transient 4G->3G attach races on wildcard-APN networks)
     * and Samsung S26 `reg_retry_base_time` (`default = 30s`, or per-carrier `ims_cfg.reg_retry[0]`)
     * instead of Shannon's 30-minute (`1,800,000 ms`) lockout.
     */
    private static void applyShannonInvalidPcscfPolicy(PersistableBundle b, CarrierDb.Entry entry) {
        int retryBaseSec = (entry != null && entry.imsSpec != null && entry.imsSpec.regRetryBaseSec > 0)
                ? entry.imsSpec.regRetryBaseSec : DEFAULT_REG_RETRY_BASE_SEC;
        b.putBoolean(KEY_SHANNON_BLOCK_PDN_INVALID_PCSCF, true);
        b.putInt(KEY_SHANNON_RETRY_COUNT_INVALID_PCSCF, SHANNON_S26_INVALID_PCSCF_RETRY);
        b.putInt(KEY_SHANNON_BLOCK_TIMER_INVALID_PCSCF_MS, retryBaseSec * 1000);
    }

    /**
     * Builds a transient CarrierConfig bundle that instructs ShannonImsService to revert
     * persisted CpIms codec, inactivity, and timer settings back to clean stock defaults
     * before AOSP IMS config mode is turned off.
     */
    public static PersistableBundle buildEvsCleanup(String plmn, boolean vowifi, CarrierDb.Entry entry) {
        int carrierSipMtu = entry != null ? entry.sipMtu : CarrierDb.DEFAULT_SIP_MTU;
        int sipMtu = resolveSipMtu(carrierSipMtu, vowifi);
        PersistableBundle b = new PersistableBundle();
        b.putBoolean("vendor.ims.carrier_config_use_aosp_ims_config_bool", true);
        b.putStringArray("vendor.ims.carrier_ignored_aosp_ims_carrierconfig_key_list_string_array",
                SHANNON_CLEANUP_IGNORED_AOSP_KEYS);
        b.putBoolean("imsvoice.voice_qos_precondition_supported_bool",
                resolveVoiceQosPrecond(entry, vowifi));
        b.putBoolean("imsvt.video_qos_precondition_supported_bool", false);
        b.putBoolean("imsrtt.text_qos_precondition_supported_bool", false);
        b.putBoolean("imsemergency.emergency_qos_precondition_supported_bool", false);
        b.putBoolean("imsvoice.prack_supported_for_18x_bool", true);
        b.putInt("imsvoice.mo_call_request_timeout_millis_int", 0);
        b.putInt("imsvoice.audio_rtp_inactivity_timer_millis_int", 20000);
        b.putInt("imsvoice.audio_rtcp_inactivity_timer_millis_int", 20000);
        b.putIntArray("imsvoice.audio_inactivity_call_end_reasons_int_array", new int[] { 0, 2, 4 });
        b.putInt("imsvoice.session_refresher_type_int", 1);
        b.putString("imsvoice.conference_factory_uri_string", "");
        b.putString("imsss.ut_as_server_fqdn_string", "");
        b.putInt("imsss.ut_as_server_port_int", 80);
        b.putBoolean("imsss.ut_requires_ims_registration_bool", false);
        b.putIntArray("imsss.xcap_over_ut_supported_rats_int_array", new int[] { 3, 5, 6 });
        b.putString("bsf.bsf_server_fqdn_string", "");
        b.putInt("bsf.bsf_server_port_int", 80);
        b.putBoolean("vendor.ims.carrier_skip_check_isim_domain_for_block_ims_regi_bool", false);
        b.putBoolean(KEY_SHANNON_BLOCK_PDN_INVALID_PCSCF, true);
        b.putInt(KEY_SHANNON_RETRY_COUNT_INVALID_PCSCF, SHANNON_STOCK_INVALID_PCSCF_RETRY);
        b.putInt(KEY_SHANNON_BLOCK_TIMER_INVALID_PCSCF_MS, SHANNON_STOCK_INVALID_PCSCF_BLOCK_MS);
        b.putInt("ims.request_uri_type_int", 1);
        b.putInt("ims.sip_preferred_transport_int", 0);
        String imsDomain = buildImsDomain(plmn);
        if (!imsDomain.isEmpty()) {
            b.putString("ims.phone_context_domain_name_string", imsDomain);
        }
        b.putInt("ims.ipv4_sip_mtu_size_cellular_int", sipMtu);
        b.putInt("ims.ipv6_sip_mtu_size_cellular_int", sipMtu);
        b.putInt("ims.sip_timer_t1_millis_int", 2000);
        b.putInt("ims.sip_timer_t2_millis_int", 16000);
        b.putInt("ims.sip_timer_t4_millis_int", 17000);
        b.putInt("ims.sip_timer_b_millis_int", 128000);
        b.putInt("ims.sip_timer_c_millis_int", 210000);
        b.putInt("ims.sip_timer_d_millis_int", 130000);
        b.putInt("ims.sip_timer_f_millis_int", 128000);
        b.putInt("ims.sip_timer_h_millis_int", 128000);
        b.putInt("ims.sip_timer_j_millis_int", 128000);
        b.putInt("ims.registration_expiry_timer_sec_int", 600000);
        b.putInt("ims.registration_retry_base_timer_millis_int", 30000);
        b.putInt("ims.registration_retry_max_timer_millis_int", 1800000);

        PersistableBundle payloadTypes = new PersistableBundle();
        payloadTypes.putIntArray("imsvoice.evs_payload_type_int_array", new int[0]);
        payloadTypes.putIntArray("imsvoice.amrwb_payload_type_int_array", new int[] { 100, 105 });
        payloadTypes.putIntArray("imsvoice.amrnb_payload_type_int_array", new int[] { 98, 103 });
        payloadTypes.putIntArray("imsvoice.dtmfwb_payload_type_int_array", new int[] { 96 });
        payloadTypes.putIntArray("imsvoice.dtmfnb_payload_type_int_array", new int[] { 97 });
        b.putPersistableBundle("imsvoice.audio_codec_capability_payload_types_bundle", payloadTypes);
        b.putPersistableBundle("imsvoice.evs_payload_description_bundle", new PersistableBundle());
        return b;
    }

    /**
     * Builds a transient CarrierConfig bundle for a Google-certified SIM on ShannonImsService
     * after clearing a previous SIM's slot override, scrubbing foreign domain/XCAP/BSF/ConfURI/timer
     * entries in Shannon's SQLite DB while preserving the new SIM's own stock `.pb` audio codecs.
     */
    public static PersistableBundle buildForeignSlotScrub(String plmn) {
        PersistableBundle b = new PersistableBundle();
        b.putBoolean("vendor.ims.carrier_config_use_aosp_ims_config_bool", true);
        b.putStringArray("vendor.ims.carrier_ignored_aosp_ims_carrierconfig_key_list_string_array",
                SHANNON_CLEANUP_IGNORED_AOSP_KEYS);
        b.putInt("ims.sip_preferred_transport_int", 0);
        b.putBoolean("imsss.ut_requires_ims_registration_bool", false);
        b.putIntArray("imsss.xcap_over_ut_supported_rats_int_array", new int[] { 3, 5, 6 });
        b.putBoolean("vendor.ims.carrier_skip_check_isim_domain_for_block_ims_regi_bool", false);
        b.putBoolean(KEY_SHANNON_BLOCK_PDN_INVALID_PCSCF, true);
        b.putInt(KEY_SHANNON_RETRY_COUNT_INVALID_PCSCF, SHANNON_STOCK_INVALID_PCSCF_RETRY);
        b.putInt(KEY_SHANNON_BLOCK_TIMER_INVALID_PCSCF_MS, SHANNON_STOCK_INVALID_PCSCF_BLOCK_MS);
        String imsDomain = buildImsDomain(plmn);
        if (!imsDomain.isEmpty()) {
            b.putString("ims.phone_context_domain_name_string", imsDomain);
        }
        return b;
    }

    private Config() {}
}
