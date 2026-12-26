package com.bp.pixel_ims_apn_tuner;

import android.content.Context;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.telephony.AccessNetworkConstants;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.ims.ImsMmTelManager;
import android.telephony.ims.ImsReasonInfo;
import android.telephony.ims.ImsRegistrationAttributes;
import android.telephony.ims.RegistrationManager;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lightweight CLI tool executed via `CLASSPATH=<apk> app_process /system/bin ...ImsQueryTool`
 * over local loopback ADB to query real-time IMS registration state and unfiltered effective
 * CarrierConfig flags via ICarrierConfigLoader (as shell) without launching `am instrument`.
 */
public final class ImsQueryTool {

    private static final String SHELL_PKG = "com.android.shell";
    private static final long REG_CALLBACK_TIMEOUT_MS = 1_000L;

    private static final int REG_TECH_NONE      = readRegTechConstant("REGISTRATION_TECH_NONE", -1);
    private static final int REG_TECH_LTE       = readRegTechConstant("REGISTRATION_TECH_LTE", 0);
    private static final int REG_TECH_IWLAN     = readRegTechConstant("REGISTRATION_TECH_IWLAN", 1);
    private static final int REG_TECH_CROSS_SIM = readRegTechConstant("REGISTRATION_TECH_CROSS_SIM", 2);
    private static final int REG_TECH_NR        = readRegTechConstant("REGISTRATION_TECH_NR", 3);
    private static final int REG_TECH_3G        = readRegTechConstant("REGISTRATION_TECH_3G", 4);

    private static final Executor DIRECT_EXECUTOR = new Executor() {
        @Override public void execute(Runnable r) { r.run(); }
    };

    /** Point-in-time IMS registration state and active radio technology label. */
    public static final class RegState {
        public final boolean registered;
        public final String tech;
        public final String unregReason;

        public RegState(boolean registered, String tech) {
            this(registered, tech, "");
        }

        public RegState(boolean registered, String tech, String unregReason) {
            this.registered = registered;
            this.tech = tech != null ? tech : "";
            this.unregReason = unregReason != null ? unregReason : "";
        }
    }

    private static final String[] EFFECTIVE_KEYS = new String[] {
            Config.CONFIG_VERSION_KEY,
            Config.CONFIG_SUB_ID_KEY,
            Config.CONFIG_IN_GOOGLE_KEY,
            "carrier_volte_available_bool",
            "carrier_wfc_ims_available_bool",
            "vonr_enabled_bool",
            "carrier_nr_availabilities_int_array",
            "carrier_vt_available_bool",
            "carrier_wfc_ims_roaming_available_bool",
            "carrier_default_wfc_ims_roaming_enabled_bool",
            "editable_wfc_roaming_mode_bool",
            "carrier_supports_ss_over_ut_bool",
            "carrier_ussd_method_int",
            "carrier_cross_sim_ims_available_bool",
            "hide_lte_plus_data_icon_bool",
            "5g_icon_configuration_string",
            "additional_nr_advanced_bands_int_array",
            "nr_advanced_sa_icon_supported_bool",
            "show_4g_for_lte_data_icon_bool",
            "carrier_name_override_bool",
            "carrier_name_string",
            "ims.ims_user_agent_string",
            "vendor.ims.carrier_config_use_aosp_ims_config_bool",
            "imsvoice.audio_codec_capability_payload_types_bundle"
    };

    /** Live IMS registration and effective CarrierConfig flags read from ICarrierConfigLoader. */
    public static final class SlotStatus {
        public final boolean imsRegistered;
        public final String imsRegTech;
        public final boolean hasConfig;
        public final boolean volte;
        public final boolean vowifi;
        public final boolean vonr;
        public final boolean sa;
        public final boolean vt;
        public final boolean wfcRoaming;
        public final boolean ut;
        public final boolean ussi;
        public final boolean crossSim;
        public final boolean ltePlus;
        public final boolean nrPlus;
        public final boolean show4g;
        public final boolean vanityName;
        public final boolean s26Ua;
        public final boolean evs;
        public final boolean staleOverride;

        public SlotStatus(boolean imsRegistered, String imsRegTech, boolean hasConfig,
                          boolean volte, boolean vowifi, boolean vonr, boolean sa,
                          boolean vt, boolean wfcRoaming, boolean ut, boolean ussi,
                          boolean crossSim, boolean ltePlus, boolean s26Ua, boolean evs) {
            this(imsRegistered, imsRegTech, hasConfig,
                    volte, vowifi, vonr, sa, vt, wfcRoaming, ut, ussi, crossSim,
                    ltePlus, false, false, false, s26Ua, evs, false);
        }

        public SlotStatus(boolean imsRegistered, String imsRegTech, boolean hasConfig,
                          boolean volte, boolean vowifi, boolean vonr, boolean sa,
                          boolean vt, boolean wfcRoaming, boolean ut, boolean ussi,
                          boolean crossSim, boolean ltePlus, boolean s26Ua, boolean evs,
                          boolean staleOverride) {
            this(imsRegistered, imsRegTech, hasConfig,
                    volte, vowifi, vonr, sa, vt, wfcRoaming, ut, ussi, crossSim,
                    ltePlus, false, false, false, s26Ua, evs, staleOverride);
        }

        public SlotStatus(boolean imsRegistered, String imsRegTech, boolean hasConfig,
                          boolean volte, boolean vowifi, boolean vonr, boolean sa,
                          boolean vt, boolean wfcRoaming, boolean ut, boolean ussi,
                          boolean crossSim, boolean ltePlus, boolean nrPlus, boolean s26Ua, boolean evs,
                          boolean staleOverride) {
            this(imsRegistered, imsRegTech, hasConfig,
                    volte, vowifi, vonr, sa, vt, wfcRoaming, ut, ussi, crossSim,
                    ltePlus, nrPlus, false, false, s26Ua, evs, staleOverride);
        }

        public SlotStatus(boolean imsRegistered, String imsRegTech, boolean hasConfig,
                          boolean volte, boolean vowifi, boolean vonr, boolean sa,
                          boolean vt, boolean wfcRoaming, boolean ut, boolean ussi,
                          boolean crossSim, boolean ltePlus, boolean nrPlus,
                          boolean show4g, boolean vanityName,
                          boolean s26Ua, boolean evs, boolean staleOverride) {
            this.imsRegistered = imsRegistered;
            this.imsRegTech = imsRegTech != null ? imsRegTech : "";
            this.hasConfig = hasConfig;
            this.volte = volte;
            this.vowifi = vowifi;
            this.vonr = vonr;
            this.sa = sa;
            this.vt = vt;
            this.wfcRoaming = wfcRoaming;
            this.ut = ut;
            this.ussi = ussi;
            this.crossSim = crossSim;
            this.ltePlus = ltePlus;
            this.nrPlus = nrPlus;
            this.show4g = show4g;
            this.vanityName = vanityName;
            this.s26Ua = s26Ua;
            this.evs = evs;
            this.staleOverride = staleOverride;
        }

        public static SlotStatus fromImsOnly(boolean imsRegistered) {
            return fromImsOnly(imsRegistered, "");
        }

        public static SlotStatus fromImsOnly(boolean imsRegistered, String imsRegTech) {
            return new SlotStatus(imsRegistered, imsRegTech, false,
                    false, false, false, false, false, false, false, false, false, false, false, false, false, false);
        }

        public static SlotStatus parse(boolean imsRegistered, String cfgSpec) {
            return parse(imsRegistered, "", cfgSpec);
        }

        public static SlotStatus parse(boolean imsRegistered, String imsRegTech, String cfgSpec) {
            if (cfgSpec == null || cfgSpec.isEmpty()) {
                return fromImsOnly(imsRegistered, imsRegTech);
            }
            boolean volte = false, vowifi = false, vonr = false, sa = false;
            boolean vt = false, wfcRoaming = false, ut = false, ussi = false, crossSim = false;
            boolean ltePlus = false, nrPlus = false, show4g = false, vanity = false;
            boolean s26Ua = false, evs = false;
            boolean stale = false;
            for (String item : cfgSpec.split(",")) {
                int eq = item.indexOf('=');
                if (eq <= 0) continue;
                String k = item.substring(0, eq).trim();
                boolean v = "1".equals(item.substring(eq + 1).trim());
                switch (k) {
                    case "volte":     volte = v; break;
                    case "vowifi":    vowifi = v; break;
                    case "vonr":      vonr = v; break;
                    case "sa":        sa = v; break;
                    case "vt":        vt = v; break;
                    case "wfc_roam":  wfcRoaming = v; break;
                    case "ut":        ut = v; break;
                    case "ussi":      ussi = v; break;
                    case "cross_sim": crossSim = v; break;
                    case "lte_plus":  ltePlus = v; break;
                    case "nr_plus":   nrPlus = v; break;
                    case "show_4g":   show4g = v; break;
                    case "vanity":    vanity = v; break;
                    case "s26_ua":    s26Ua = v; break;
                    case "evs":       evs = v; break;
                    case "stale":     stale = v; break;
                }
            }
            return new SlotStatus(imsRegistered, imsRegTech, true,
                    volte, vowifi, vonr, sa, vt, wfcRoaming, ut, ussi, crossSim,
                    ltePlus, nrPlus, show4g, vanity, s26Ua, evs, stale);
        }

        /** Formats compact summary of features currently active in effective CarrierConfig. */
        public String formatActiveFeatures(String noneLabel) {
            List<String> tags = new ArrayList<>();
            if (volte) tags.add("VoLTE");
            if (vowifi) tags.add("VoWiFi");
            if (vonr) tags.add("VoNR");
            if (sa) tags.add("5G NSA/SA");
            if (vt) tags.add("ViLTE");
            if (wfcRoaming) tags.add("WFC Roam");
            if (ut) tags.add("UT");
            if (ussi) tags.add("USSI");
            if (crossSim) tags.add("Cross-SIM");
            if (ltePlus) tags.add(show4g ? "4G+" : "LTE+");
            else if (show4g) tags.add("4G");
            if (nrPlus) tags.add("5G+");
            if (vanityName) tags.add("SPN");
            if (s26Ua) tags.add("S26 UA");
            if (evs) tags.add("EVS");
            if (tags.isEmpty()) return noneLabel;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < tags.size(); i++) {
                if (i > 0) sb.append(" · ");
                sb.append(tags.get(i));
            }
            return sb.toString();
        }
    }

    public static void main(String[] args) {
        Config.ensureHiddenApiExemptions();

        try {
            if (args != null && args.length > 0) {
                for (String a : args) {
                    if (a == null || a.isEmpty()) continue;
                    String[] parts = a.split(":");
                    int subId = Integer.parseInt(parts[0]);
                    int slot = parts.length > 1 ? Integer.parseInt(parts[1]) : -1;
                    emitSlotStatus(subId, slot);
                }
                return;
            }

            // Standalone mode (no args): query active subId for slots 0 and 1 via ISub
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Method getService = sm.getMethod("getService", String.class);
            IBinder isubBinder = (IBinder) getService.invoke(null, "isub");
            if (isubBinder == null) return;
            Object isub = Class.forName("com.android.internal.telephony.ISub$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, isubBinder);
            Class<?> isubClass = Class.forName("com.android.internal.telephony.ISub");

            Method getSubId = null;
            for (Method m : isubClass.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if ("getSubId".equals(m.getName()) && pt.length == 1 && pt[0] == int.class) {
                    m.setAccessible(true);
                    getSubId = m;
                    break;
                }
            }
            if (getSubId == null) return;

            for (int slot = 0; slot <= 1; slot++) {
                int subId = -1;
                try {
                    Object res = getSubId.invoke(isub, slot);
                    if (res instanceof int[]) {
                        int[] arr = (int[]) res;
                        if (arr.length > 0) subId = arr[0];
                    } else if (res instanceof Integer) {
                        subId = (Integer) res;
                    }
                } catch (Throwable ignored) {}
                if (subId > 0 && subId != Integer.MAX_VALUE) {
                    emitSlotStatus(subId, slot);
                }
            }
        } catch (Throwable t) {
            t.printStackTrace(System.err);
        }
    }

    private static void emitSlotStatus(int subId, int slot) {
        RegState rs = queryImsRegistration(subId, slot);
        System.out.println("IMS:" + subId + ":" + rs.registered);
        if (!rs.tech.isEmpty()) {
            System.out.println("TECH:" + subId + ":" + rs.tech);
        }
        PersistableBundle cfg = readEffectiveCarrierConfig(subId);
        if (cfg != null) {
            System.out.println("CFG:" + subId + ":" + encodeEffectiveConfig(subId, cfg));
        }
    }

    /**
     * Reads unfiltered effective CarrierConfig for subId via ICarrierConfigLoader as shell
     * (which holds READ_PRIVILEGED_PHONE_STATE).
     */
    public static PersistableBundle readEffectiveCarrierConfig(int subId) {
        if (subId <= 0 || subId == Integer.MAX_VALUE) return null;
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "carrier_config");
            if (b == null) return null;
            Object loader = Class.forName("com.android.internal.telephony.ICarrierConfigLoader$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> cls = Class.forName("com.android.internal.telephony.ICarrierConfigLoader");

            // 1. Android 14+ subset query (fastest: marshals only requested keys)
            try {
                Method m = cls.getMethod("getConfigSubsetForSubIdWithFeature",
                        int.class, String.class, String.class, String[].class);
                Object res = m.invoke(loader, subId, SHELL_PKG, null, EFFECTIVE_KEYS);
                if (res instanceof PersistableBundle) return (PersistableBundle) res;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable ignored) {}

            // 2. Android 12+ full config with feature attribution
            try {
                Method m = cls.getMethod("getConfigForSubIdWithFeature",
                        int.class, String.class, String.class);
                Object res = m.invoke(loader, subId, SHELL_PKG, null);
                if (res instanceof PersistableBundle) return (PersistableBundle) res;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable ignored) {}

            // 3. Legacy 2-arg fallback
            try {
                Method m = cls.getMethod("getConfigForSubId", int.class, String.class);
                Object res = m.invoke(loader, subId, SHELL_PKG);
                if (res instanceof PersistableBundle) return (PersistableBundle) res;
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
        return null;
    }

    static String encodeEffectiveConfig(int subId, PersistableBundle b) {
        int tunerVer = b.getInt(Config.CONFIG_VERSION_KEY, 0);
        int tunerSub = b.getInt(Config.CONFIG_SUB_ID_KEY, 0);
        boolean stale = tunerVer > 0 && tunerSub > 0 && subId > 0 && tunerSub != subId;
        boolean nr5g = Config.supports5gNr(null);
        boolean googleCs = Config.hasGoogleCarrierSettings(null);
        Config.ImsStack stack = Config.detectImsStack(null);
        boolean aospCodec = stack.supportsAospCodecAndSipConfig();
        boolean ccVolte = b.getBoolean("carrier_volte_available_bool", false);
        boolean volte = ccVolte || queryPersistentVolteOptInActive(subId);
        boolean vowifi = b.getBoolean("carrier_wfc_ims_available_bool", false);
        boolean vonr = nr5g && b.getBoolean("vonr_enabled_bool", false);
        boolean sa = nr5g && (tunerVer > 0 || googleCs || vonr)
                && hasNrSa(b.getIntArray("carrier_nr_availabilities_int_array"));
        boolean vt = b.getBoolean("carrier_vt_available_bool", false);
        boolean wfcRoam = vowifi && (b.getBoolean("carrier_wfc_ims_roaming_available_bool", false)
                || b.getBoolean("carrier_default_wfc_ims_roaming_enabled_bool", false)
                || b.getBoolean("editable_wfc_roaming_mode_bool", false));
        boolean ut = b.getBoolean("carrier_supports_ss_over_ut_bool", false);
        int ussdMethod = b.getInt("carrier_ussd_method_int", 0);
        boolean ussi = (ussdMethod == 1 || ussdMethod == 3);
        boolean crossSim = vowifi
                && b.getBoolean("carrier_cross_sim_ims_available_bool", false)
                && queryCrossSimSettingEnabled(subId);
        boolean ltePlus = !b.getBoolean("hide_lte_plus_data_icon_bool", true);
        boolean nrPlus = nr5g && Config.hasSub6NrAdvanced(b);
        boolean show4g = b.getBoolean("show_4g_for_lte_data_icon_bool", false);
        String cname = b.getString("carrier_name_string", "");
        boolean vanity = b.getBoolean("carrier_name_override_bool", false)
                && cname != null && !cname.trim().isEmpty();
        String ua = b.getString("ims.ims_user_agent_string", "");
        boolean s26Ua = aospCodec && ua != null && (ua.contains("Samsung") || ua.contains("SM-S9"));
        boolean stockOrGoogleCert = (tunerVer == 0 || b.getBoolean(Config.CONFIG_IN_GOOGLE_KEY, false))
                && (ccVolte || vowifi || vonr);
        boolean evs = aospCodec && (stack != Config.ImsStack.SHANNON || stockOrGoogleCert
                || b.getBoolean("vendor.ims.carrier_config_use_aosp_ims_config_bool", false))
                && Config.hasEvsPayload(b);
        return "volte=" + (volte ? 1 : 0)
                + ",vowifi=" + (vowifi ? 1 : 0)
                + ",vonr=" + (vonr ? 1 : 0)
                + ",sa=" + (sa ? 1 : 0)
                + ",vt=" + (vt ? 1 : 0)
                + ",wfc_roam=" + (wfcRoam ? 1 : 0)
                + ",ut=" + (ut ? 1 : 0)
                + ",ussi=" + (ussi ? 1 : 0)
                + ",cross_sim=" + (crossSim ? 1 : 0)
                + ",lte_plus=" + (ltePlus ? 1 : 0)
                + ",nr_plus=" + (nrPlus ? 1 : 0)
                + ",show_4g=" + (show4g ? 1 : 0)
                + ",vanity=" + (vanity ? 1 : 0)
                + ",s26_ua=" + (s26Ua ? 1 : 0)
                + ",evs=" + (evs ? 1 : 0)
                + ",stale=" + (stale ? 1 : 0);
    }

    /**
     * Returns true when persistent VoLTE opt-in (`KEY_VOIMS_OPT_IN_STATUS == 1` AND
     * `isAdvancedCallingSettingEnabled() == true`) is active in `siminfo`, which enables
     * platform VoLTE in `ImsManager.isVolteEnabledByPlatform()` across reboots even when
     * volatile `CarrierConfig` overrides are absent (`carrier_volte_available_bool == false`).
     */
    private static boolean queryPersistentVolteOptInActive(int subId) {
        if (subId <= 0 || subId == Integer.MAX_VALUE) return false;
        try {
            ensureTelephonyServiceManager();
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (pm == null) return false;
            int keyOptIn = 68; // ProvisioningManager.KEY_VOIMS_OPT_IN_STATUS
            try {
                keyOptIn = pmClass.getField("KEY_VOIMS_OPT_IN_STATUS").getInt(null);
            } catch (Throwable ignored) {}
            Object optInVal = pmClass.getMethod("getProvisioningIntValue", int.class).invoke(pm, keyOptIn);
            if (!(optInVal instanceof Integer) || ((Integer) optInVal).intValue() != 1) {
                return false;
            }
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (mmTel == null) return false;
            Object adv = mmTelClass.getMethod("isAdvancedCallingSettingEnabled").invoke(mmTel);
            return Boolean.TRUE.equals(adv);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean queryCrossSimSettingEnabled(int subId) {
        if (subId <= 0 || subId == Integer.MAX_VALUE) return true;
        try {
            ensureTelephonyServiceManager();
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (mmTel != null) {
                Object res = mmTelClass.getMethod("isCrossSimCallingEnabled").invoke(mmTel);
                if (res instanceof Boolean) return ((Boolean) res).booleanValue();
            }
        } catch (Throwable ignored) {}
        return true;
    }

    private static boolean hasEvsPayload(PersistableBundle b) {
        PersistableBundle pt = b.getPersistableBundle("imsvoice.audio_codec_capability_payload_types_bundle");
        if (pt == null) return false;
        int[] evsArr = pt.getIntArray("imsvoice.evs_payload_type_int_array");
        return evsArr != null && evsArr.length > 0;
    }

    private static boolean hasNrSa(int[] arr) {
        if (arr == null) return false;
        for (int v : arr) {
            if (v == 2) return true;
        }
        return false;
    }

    private static int readRegTechConstant(String fieldName, int fallback) {
        try {
            return Class.forName("android.telephony.ims.stub.ImsRegistrationImplBase")
                    .getField(fieldName).getInt(null);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    /**
     * Initializes TelephonyFrameworkInitializer's TelephonyServiceManager when running in a bare
     * `app_process` JVM where SystemServiceRegistry has not run yet. No-op inside an app process.
     */
    static void ensureTelephonyServiceManager() {
        try {
            Class<?> tfi = Class.forName("android.telephony.TelephonyFrameworkInitializer");
            Method get = tfi.getDeclaredMethod("getTelephonyServiceManager");
            get.setAccessible(true);
            if (get.invoke(null) == null) {
                Class<?> tsm = Class.forName("android.os.TelephonyServiceManager");
                Constructor<?> ctor = tsm.getDeclaredConstructor();
                ctor.setAccessible(true);
                Method set = tfi.getDeclaredMethod("setTelephonyServiceManager", tsm);
                set.setAccessible(true);
                set.invoke(null, ctor.newInstance());
            }
        } catch (Throwable ignored) {}
    }

    private static String resolveRegTechLabel(ImsRegistrationAttributes attr) {
        if (attr == null) return "";
        int rawTech = REG_TECH_NONE;
        try {
            Object v = attr.getClass().getMethod("getRegistrationTechnology").invoke(attr);
            if (v instanceof Integer) rawTech = (Integer) v;
        } catch (Throwable ignored) {}

        int flags = 0;
        try {
            flags = attr.getAttributeFlags();
        } catch (Throwable ignored) {}
        boolean epdgOverCell = (flags & ImsRegistrationAttributes.ATTR_EPDG_OVER_CELL_INTERNET) != 0;

        if (rawTech == REG_TECH_CROSS_SIM || (rawTech == REG_TECH_IWLAN && epdgOverCell)) {
            return "Cross-SIM";
        }
        if (rawTech == REG_TECH_IWLAN) return "VoWiFi";
        if (rawTech == REG_TECH_NR)    return "VoNR";
        if (rawTech == REG_TECH_LTE)   return "VoLTE";
        if (rawTech == REG_TECH_3G)    return "3G";

        try {
            if (attr.getTransportType() == AccessNetworkConstants.TRANSPORT_TYPE_WLAN) {
                return epdgOverCell ? "Cross-SIM" : "VoWiFi";
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static final class OneShotRegCallback extends RegistrationManager.RegistrationCallback {
        private final AtomicReference<RegState> observed;
        private final CountDownLatch latch;

        OneShotRegCallback(AtomicReference<RegState> observed, CountDownLatch latch) {
            this.observed = observed;
            this.latch = latch;
        }

        @Override
        public void onRegistered(ImsRegistrationAttributes attributes) {
            observed.set(new RegState(true, resolveRegTechLabel(attributes)));
            latch.countDown();
        }

        @Override
        public void onRegistering(ImsRegistrationAttributes attributes) {
            observed.compareAndSet(null, new RegState(false, ""));
            latch.countDown();
        }

        @Override
        public void onUnregistered(ImsReasonInfo info) {
            String reason = "";
            if (info != null) {
                try {
                    String extra = info.getExtraMessage();
                    reason = "code=" + info.getCode() + ",extra=" + info.getExtraCode()
                            + (extra != null && !extra.trim().isEmpty() ? " (" + extra.trim() + ")" : "");
                } catch (Throwable ignored) {}
            }
            observed.set(new RegState(false, "", reason));
            latch.countDown();
        }
    }

    /**
     * Queries live IMS registration state and active radio technology (VoLTE / VoWiFi / VoNR /
     * Cross-SIM / 3G) via a one-shot {@link RegistrationManager.RegistrationCallback} on
     * {@link ImsMmTelManager}, falling back to {@link #checkImsRegistered(int, int)} if unavailable.
     */
    public static RegState queryImsRegistration(int subId, int slot) {
        if (subId <= 0 || subId == Integer.MAX_VALUE) {
            return new RegState(false, "");
        }
        ensureTelephonyServiceManager();
        ImsMmTelManager mmTel = null;
        OneShotRegCallback callback = null;
        try {
            Method create = ImsMmTelManager.class.getMethod("createForSubscriptionId", int.class);
            mmTel = (ImsMmTelManager) create.invoke(null, subId);
            if (mmTel != null) {
                AtomicReference<RegState> observed = new AtomicReference<>(null);
                CountDownLatch latch = new CountDownLatch(1);
                callback = new OneShotRegCallback(observed, latch);
                mmTel.registerImsRegistrationCallback(DIRECT_EXECUTOR, callback);
                latch.await(REG_CALLBACK_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                RegState rs = observed.get();
                if (rs != null) {
                    return rs;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (mmTel != null && callback != null) {
                try { mmTel.unregisterImsRegistrationCallback(callback); } catch (Throwable ignored) {}
            }
        }
        return new RegState(checkImsRegistered(subId, slot), "");
    }

    /**
     * Checks IMS registration using subId-exact ITelephony variants:
     *   1. isImsRegisteredForSubscriber(subId)
     *   2. isImsRegistered(subId)
     * Never passes `slot` into `isImsRegistered(int)` because that parameter is a `subId` and
     * passing slot 0/1 would query another SIM's subscription on Dual-SIM devices.
     */
    public static boolean checkImsRegistered(int subId, int slot) {
        if (subId <= 0 || subId == Integer.MAX_VALUE) return false;
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "phone");
            if (b == null) return false;
            Object phone = Class.forName("com.android.internal.telephony.ITelephony$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> itel = Class.forName("com.android.internal.telephony.ITelephony");

            Boolean r = invokeSingleIntBool(itel, phone, "isImsRegisteredForSubscriber", subId);
            if (r != null) return r;

            r = invokeSingleIntBool(itel, phone, "isImsRegistered", subId);
            if (r != null) return r;

            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Boolean invokeSingleIntBool(Class<?> iface, Object target, String name, int arg) {
        try {
            for (Method m : iface.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (name.equals(m.getName()) && pt.length == 1 && pt[0] == int.class) {
                    m.setAccessible(true);
                    Object res = m.invoke(target, arg);
                    if (res instanceof Boolean) return (Boolean) res;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Resolves a valid logical SIM slot index (0 or 1) for a subscription, handling eSIM profiles
     * on Tensor/Pixel devices that sometimes report simSlotIndex < 0 in activeSubscriptionInfoList.
     */
    public static int resolveSlot(Context ctx, int subId, int rawSlot) {
        if (rawSlot >= 0) return rawSlot;
        try {
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            if (sm == null) return rawSlot;
            int occupiedSlot = -1;
            for (int s = 0; s <= 1; s++) {
                try {
                    SubscriptionInfo info = sm.getActiveSubscriptionInfoForSimSlotIndex(s);
                    if (info != null && !Config.isNonTerrestrialSim(info)
                            && info.getSubscriptionId() != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                        if (info.getSubscriptionId() == subId) return s;
                        occupiedSlot = s;
                    }
                } catch (Throwable ignored) {}
            }
            List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list != null) {
                for (SubscriptionInfo info : list) {
                    if (Config.isNonTerrestrialSim(info)) continue;
                    if (info.getSubscriptionId() == subId && info.getSimSlotIndex() >= 0) {
                        return info.getSimSlotIndex();
                    }
                    if (info.getSubscriptionId() != subId && info.getSimSlotIndex() >= 0) {
                        occupiedSlot = info.getSimSlotIndex();
                    }
                }
            }
            if (occupiedSlot == 0) return 1;
            if (occupiedSlot == 1) return 0;
            return 1;
        } catch (Throwable ignored) {
            return rawSlot;
        }
    }

    private ImsQueryTool() {}
}
