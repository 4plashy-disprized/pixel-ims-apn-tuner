package com.bp.pixel_ims_apn_tuner;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.PersistableBundle;
import android.telephony.CarrierConfigManager;

/** CarrierConfig bundle builder, per-SIM preferences, and stock profile baseline snapshot. */
public final class Config {

    public static final String PREFS = "volte";
    public static final String SHANNON_IMS_PKG = "com.shannon.imsservice";

    public static final String CONFIG_VERSION_KEY = "pixel_ims_tuner_version";
    public static final int CONFIG_VERSION = 1;

    // Global option & boot-idempotency keys
    public static final String K_BOOT            = "opt_boot";          // Re-apply CarrierConfig after reboot
    public static final String K_LAST_BOOT_ID    = "last_boot_id";      // Kernel boot_id already re-applied
    public static final String K_LAST_BOOT_NOTIF = "last_boot_notif";   // Kernel boot_id already alerted for no-ADB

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
    public static String keyS26Ua(int subId)      { return "opt_s26_ua_" + subId; }
    public static String keyEvs(int subId)        { return "opt_evs_" + subId; }
    public static String keyUssdIms(int subId)    { return "opt_ussd_ims_" + subId; }

    // Per-SIM cached stock Google CarrierConfig snapshot (captured when our override is absent)
    public static String keyBaseSaved(int subId)   { return "base_saved_" + subId; }
    public static String keyBaseVersion(int subId) { return "base_ver_" + subId; }
    public static String keyBaseVolte(int subId)   { return "base_volte_" + subId; }
    public static String keyBaseVowifi(int subId)  { return "base_vowifi_" + subId; }
    public static String keyBaseVonr(int subId)    { return "base_vonr_" + subId; }
    public static String keyBaseSa(int subId)      { return "base_sa_" + subId; }
    public static String keyBaseVt(int subId)      { return "base_vt_" + subId; }
    public static String keyBaseUssdIms(int subId) { return "base_ussd_ims_" + subId; }

    // Per-SIM pre-override radio gate state (restored when 5G / LTE+ is unchecked or on Reset)
    public static String keyOrigNetUser(int subId)    { return "orig_net_user_" + subId; }
    public static String keyOrigNetCarrier(int subId) { return "orig_net_carrier_" + subId; }
    public static String keyOrigEndcOff(int subId)    { return "orig_endc_off_" + subId; }
    public static String keyOrigRilCaOff(int subId)   { return "orig_ril_ca_off_" + subId; }

    // Per-slot monotonic elapsedRealtime timestamp of the last resetIms() call
    public static String keyLastImsResetElapsed(int slot) { return "last_ims_reset_elapsed_" + slot; }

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

    /**
     * Returns true on Samsung Shannon IMS devices (Pixel 6–10: `com.shannon.imsservice`),
     * or false on AOSP/Pixel ImsStack devices (Pixel 11+ MediaTek M90: `com.android.imsstack`).
     */
    public static boolean hasShannonIms(Context c) {
        if (c != null) {
            try {
                c.getPackageManager().getPackageInfo(SHANNON_IMS_PKG, 0);
                return true;
            } catch (Throwable ignored) {}
        }
        return hasShannonImsFiles();
    }

    public static boolean hasShannonImsFiles() {
        return new java.io.File("/system_ext/priv-app/ShannonIms/ShannonIms.apk").exists()
                || new java.io.File("/system/priv-app/ShannonIms/ShannonIms.apk").exists()
                || new java.io.File("/product/priv-app/ShannonIms/ShannonIms.apk").exists();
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
                .remove(keyS26Ua(subId))
                .remove(keyEvs(subId))
                .remove(keyUssdIms(subId))
                .remove(keyBaseSaved(subId))
                .remove(keyBaseVersion(subId))
                .remove(keyBaseVolte(subId))
                .remove(keyBaseVowifi(subId))
                .remove(keyBaseVonr(subId))
                .remove(keyBaseSa(subId))
                .remove(keyBaseVt(subId))
                .remove(keyBaseUssdIms(subId))
                .remove(keyOrigNetUser(subId))
                .remove(keyOrigNetCarrier(subId))
                .remove(keyOrigEndcOff(subId))
                .remove(keyOrigRilCaOff(subId))
                .apply();
    }

    /** Stock Google CarrierConfig snapshot for a SIM. */
    public static final class Baseline {
        public final boolean volte;
        public final boolean vowifi;
        public final boolean vonr;
        public final boolean sa;
        public final boolean vt;
        public final boolean ussdIms;
        public final String version;
        public final boolean hasOverride;

        public Baseline(boolean volte, boolean vowifi, boolean vonr, boolean sa,
                        boolean vt, boolean ussdIms, String version, boolean hasOverride) {
            this.volte = volte;
            this.vowifi = vowifi;
            this.vonr = vonr;
            this.sa = sa;
            this.vt = vt;
            this.ussdIms = ussdIms;
            this.version = version == null ? "" : version;
            this.hasOverride = hasOverride;
        }

        public boolean hasAnyStockIms() {
            return volte || vowifi || vonr || sa;
        }
    }

    /**
     * Reads CarrierConfig for subId. When our override marker (CONFIG_VERSION_KEY) is absent,
     * snapshots the stock Google CarrierConfig flags and version into SharedPreferences.
     * When our override is active, returns the cached stock snapshot so overrides are not
     * mistaken for stock Google profile capabilities.
     */
    public static Baseline readBaseline(Context c, int subId) {
        SharedPreferences p = prefs(c);
        try {
            CarrierConfigManager ccm = c.getSystemService(CarrierConfigManager.class);
            PersistableBundle b = ccm.getConfigForSubId(subId,
                    CONFIG_VERSION_KEY,
                    "carrier_config_version_string",
                    "carrier_volte_available_bool",
                    "carrier_wfc_ims_available_bool",
                    "vonr_enabled_bool",
                    "carrier_nr_availabilities_int_array",
                    "carrier_vt_available_bool",
                    "carrier_ussd_method_int");
            if (b != null) {
                boolean hasOverride = b.getInt(CONFIG_VERSION_KEY, 0) > 0;
                String ver = b.getString("carrier_config_version_string", "");
                if (!hasOverride) {
                    boolean volte = b.getBoolean("carrier_volte_available_bool", false);
                    boolean vowifi = b.getBoolean("carrier_wfc_ims_available_bool", false);
                    boolean vonr = b.getBoolean("vonr_enabled_bool", false);
                    boolean sa = hasNrSa(b.getIntArray("carrier_nr_availabilities_int_array"));
                    boolean vt = b.getBoolean("carrier_vt_available_bool", false);
                    int ussdMethod = b.getInt("carrier_ussd_method_int", 0);
                    boolean ussdIms = (ussdMethod == 1 || ussdMethod == 3);
                    p.edit()
                            .putBoolean(keyBaseSaved(subId), true)
                            .putString(keyBaseVersion(subId), ver == null ? "" : ver)
                            .putBoolean(keyBaseVolte(subId), volte)
                            .putBoolean(keyBaseVowifi(subId), vowifi)
                            .putBoolean(keyBaseVonr(subId), vonr)
                            .putBoolean(keyBaseSa(subId), sa)
                            .putBoolean(keyBaseVt(subId), vt)
                            .putBoolean(keyBaseUssdIms(subId), ussdIms)
                            .apply();
                    return new Baseline(volte, vowifi, vonr, sa, vt, ussdIms, ver, false);
                }
                if (p.getBoolean(keyBaseSaved(subId), false)) {
                    return new Baseline(
                            p.getBoolean(keyBaseVolte(subId), false),
                            p.getBoolean(keyBaseVowifi(subId), false),
                            p.getBoolean(keyBaseVonr(subId), false),
                            p.getBoolean(keyBaseSa(subId), false),
                            p.getBoolean(keyBaseVt(subId), false),
                            p.getBoolean(keyBaseUssdIms(subId), false),
                            p.getString(keyBaseVersion(subId), ver),
                            true);
                }
                return new Baseline(false, false, false, false, false, false, ver, true);
            }
        } catch (Throwable ignored) {}

        if (p.getBoolean(keyBaseSaved(subId), false)) {
            return new Baseline(
                    p.getBoolean(keyBaseVolte(subId), false),
                    p.getBoolean(keyBaseVowifi(subId), false),
                    p.getBoolean(keyBaseVonr(subId), false),
                    p.getBoolean(keyBaseSa(subId), false),
                    p.getBoolean(keyBaseVt(subId), false),
                    p.getBoolean(keyBaseUssdIms(subId), false),
                    p.getString(keyBaseVersion(subId), ""),
                    p.getBoolean(keyOn(subId), false));
        }
        return new Baseline(false, false, false, false, false, false, "", p.getBoolean(keyOn(subId), false));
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
     * from Samsung S26 `imsprofile.json` (`use_precondition` on cellular, `wifi_precondition_enabled`
     * when VoWiFi is enabled), defaulting to `false` when unlisted.
     */
    public static boolean resolveVoiceQosPrecond(CarrierDb.Entry entry, boolean vowifi) {
        if (entry == null) return false;
        return vowifi ? (entry.qosPrecondLte && entry.qosPrecondWifi) : entry.qosPrecondLte;
    }

    /**
     * Build merged CarrierConfig overrides (volte-toggle + vvb2060/Ims v3.1 + Samsung S26 CARRIER_DB)
     * across Pixel 6–10 (`ShannonImsService`) and Pixel 11+ (`com.android.imsstack` / MediaTek M90).
     */
    public static PersistableBundle build(boolean volte, boolean vonr, boolean sa, boolean vowifi,
                                          boolean wfcRoaming, boolean vt, boolean ut, boolean ussdIms,
                                          boolean crossSim, boolean allowApn, boolean ltePlus,
                                          String imsUserAgent, boolean evs, boolean shannonIms,
                                          CarrierDb.Entry entry, String plmn) {
        PersistableBundle b = new PersistableBundle();
        b.putInt(CONFIG_VERSION_KEY, CONFIG_VERSION);

        if (imsUserAgent != null && !imsUserAgent.isEmpty()) {
            b.putString("ims.ims_user_agent_string", imsUserAgent);
        }

        final boolean anyIms = volte || vowifi || vonr;
        final CarrierDb.EvsSpec spec = (entry != null && entry.evsSpec != null)
                ? entry.evsSpec : CarrierDb.DEFAULT_EVS_SPEC;
        final CarrierDb.AmrSpec amr = (entry != null && entry.amrSpec != null)
                ? entry.amrSpec : CarrierDb.DEFAULT_AMR_SPEC;
        final int carrierSipMtu = entry != null ? entry.sipMtu : CarrierDb.DEFAULT_SIP_MTU;

        // On Shannon (Pixel 6–10), enter the AOSP SIP/codec pipeline only when EVS is enabled
        // (when EVS is off, Shannon stays on its internal SIM Configuration).
        // On Pixel 11+ (`!shannonIms`, `com.android.imsstack`), AOSP CarrierConfig is always live,
        // so always apply SIP safeguards + MTU cap and explicitly clear stock EVS/127 when EVS is off.
        if (anyIms && (evs || !shannonIms)) {
            int sipMtu = resolveSipMtu(carrierSipMtu, vowifi);
            if (shannonIms) {
                b.putBoolean("vendor.ims.carrier_config_use_aosp_ims_config_bool", true);
                b.putStringArray("vendor.ims.carrier_ignored_aosp_ims_carrierconfig_key_list_string_array",
                        buildShannonIgnoredKeys(entry, ut));
            }
            // Apply per-carrier RFC 3312 voice QoS Preconditions (`use_precondition` /
            // `wifi_precondition_enabled` from Samsung S26 `imsprofile.json`), enable 100rel PRACK,
            // and remove the 5s MO request timeout
            b.putBoolean("imsvoice.voice_qos_precondition_supported_bool",
                    resolveVoiceQosPrecond(entry, vowifi));
            b.putBoolean("imsvt.video_qos_precondition_supported_bool", false);
            b.putBoolean("imsrtt.text_qos_precondition_supported_bool", false);
            b.putBoolean("imsemergency.emergency_qos_precondition_supported_bool", false);
            b.putBoolean("imsvoice.prack_supported_for_18x_bool", true);
            b.putInt("imsvoice.mo_call_request_timeout_millis_int", 0);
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
            b.putBoolean("carrier_cross_sim_ims_available_bool", crossSim);
            b.putBoolean("enable_cross_sim_calling_on_opportunistic_data_bool", crossSim);
            b.putBoolean("carrier_supports_ss_over_ut_bool", ut);

            // SMS over IMS / Wi-Fi (LTE=3, NGRAN=6, IWLAN=5) with automatic CS/SG-SMS retry on failure
            boolean smsIms = (entry == null) || entry.smsIms;
            b.putBoolean("carrier_supports_ims_sms_bool", smsIms);
            if (smsIms) {
                b.putBoolean("imssms.sms_over_ims_supported_bool", true);
                b.putBoolean("imssms.sms_csfb_retry_on_failure_bool", true);
                b.putIntArray("imssms.sms_over_ims_supported_rats_int_array",
                        vowifi ? new int[] { 3, 6, 5 } : new int[] { 3, 6 });
            }

            // Per-carrier S26 voice & supplementary service parameters
            if (entry != null) {
                if (!entry.confUri.isEmpty()) {
                    b.putString("imsvoice.conference_factory_uri_string", entry.confUri);
                }
                if (entry.ect) {
                    b.putBoolean("carrier_allow_transfer_ims_call_bool", true);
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
            }

            // USSD over IMS (3GPP USSI) with automatic 3G/2G CS fallback:
            // 1 = USSD_OVER_IMS_PREFERRED (Samsung "PSCS"): uses IMS on 4G/5G/VoWiFi, silent-redials
            // over 3G CS on SIP 380 / CSFB_REQ (146), and runs natively over 3G/2G when IMS is absent
            // (never 3 = USSD_OVER_IMS_ONLY, which blocks 3G USSD).
            // 0 = USSD_OVER_CS_PREFERRED: prefers 3G/2G CS while keeping VoWiFi USSD when CS is absent.
            b.putInt("carrier_ussd_method_int", ussdIms ? 1 : 0);
            if (ussdIms || (entry != null && entry.ussi)) {
                b.putBoolean("imsss.network_initiated_ussd_over_ims_supported_bool", true);
            }

            // UT / XCAP & BSF / GBA supplementary services configuration
            if (ut) {
                b.putIntArray("imsss.xcap_over_ut_supported_rats_int_array",
                        vowifi ? new int[] { 6, 3, 5, 1, 2 } : new int[] { 6, 3, 1, 2 });
                if (entry != null) {
                    CarrierDb.UtSpec u = entry.utSpec;
                    b.putBoolean("imsss.ut_supported_when_roaming_bool", u.roam);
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
                    if (u.gba != null) {
                        b.putBoolean("carrier_ims_gba_required_bool", u.gba.booleanValue());
                    }
                    if (u.cwNet) {
                        b.putIntArray("imsss.ut_server_based_services_int_array", SERVER_BASED_SS_WITH_CW);
                        b.putIntArray("imsss.ut_terminal_based_services_int_array", TERMINAL_BASED_SS_OIR_ONLY);
                        b.putInt("imsss.terminal_based_call_waiting_sync_type_int", 0);
                    }
                }
            }
        }

        if (volte) {
            // VoLTE, roaming VoLTE
            b.putBoolean("carrier_volte_available_bool", true);
            b.putBoolean("carrier_volte_roaming_available_bool", true);
            b.putBoolean("imsvoice.carrier_volte_roaming_available_bool", true);
            b.putBoolean("carrier_default_volte_roaming_enabled_bool", true);
            b.putBoolean("enhanced_4g_lte_on_by_default_bool", true);
            b.putBoolean("hide_enhanced_4g_lte_bool", false);
            b.putBoolean("editable_enhanced_4g_lte_bool", true);
            b.putBoolean("carrier_volte_provisioned_bool", true);
        }

        if (volte || vowifi || vonr || vt) {
            b.putBoolean("carrier_vt_available_bool", vt);
        }

        if (ltePlus) {
            // Carrier Aggregation / LTE+ status bar display & bandwidth threshold bypass
            b.putBoolean("hide_lte_plus_data_icon_bool", false);
            b.putInt("lte_plus_threshold_bandwidth_khz_int", 0);
        }

        if (allowApn) {
            b.putBoolean("allow_adding_apns_bool", true);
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
            // 2 = WIFI_MODE_WIFI_PREFERRED: prefer Wi-Fi by default (overrides 235+ stock .pb
            // profiles that default to 1 = CELLULAR_PREFERRED, while any mode manually chosen
            // by the user in SIM settings is stored in siminfo and takes precedence)
            b.putInt("carrier_default_wfc_ims_mode_int", 2);
            if (wfcRoaming) {
                b.putInt("carrier_default_wfc_ims_roaming_mode_int", 2);
            }
            b.putBoolean("carrier_wfc_ims_provisioned_bool", true);
            b.putBoolean("carrier_wfc_supports_wifi_only_bool", true);
            b.putBoolean("editable_wfc_mode_bool", true);
            b.putBoolean("editable_wfc_roaming_mode_bool", true);
            b.putBoolean("show_wifi_calling_icon_in_status_bar_bool", true);
            b.putInt("wfc_spn_format_idx_int", 6);
        }
        return b;
    }

    /**
     * Builds a transient CarrierConfig bundle that instructs ShannonImsService to revert
     * persisted CpIms codec policy back to AMR-WB/AMR-NB (AIMS_PREF_AUDIO_CODEC_VAL = 1)
     * and clear AIMS_EVS_PAYLOAD_DESCRIPTION_BASE64 before AOSP IMS config mode is turned off.
     */
    public static PersistableBundle buildEvsCleanup(String plmn, boolean vowifi, CarrierDb.Entry entry) {
        int carrierSipMtu = entry != null ? entry.sipMtu : CarrierDb.DEFAULT_SIP_MTU;
        int sipMtu = resolveSipMtu(carrierSipMtu, vowifi);
        PersistableBundle b = new PersistableBundle();
        b.putBoolean("vendor.ims.carrier_config_use_aosp_ims_config_bool", true);
        b.putStringArray("vendor.ims.carrier_ignored_aosp_ims_carrierconfig_key_list_string_array",
                SHANNON_IGNORED_AOSP_KEYS);
        b.putBoolean("imsvoice.voice_qos_precondition_supported_bool",
                resolveVoiceQosPrecond(entry, vowifi));
        b.putBoolean("imsvt.video_qos_precondition_supported_bool", false);
        b.putBoolean("imsrtt.text_qos_precondition_supported_bool", false);
        b.putBoolean("imsemergency.emergency_qos_precondition_supported_bool", false);
        b.putBoolean("imsvoice.prack_supported_for_18x_bool", true);
        b.putInt("imsvoice.mo_call_request_timeout_millis_int", 0);
        b.putInt("ims.request_uri_type_int", 1);
        String imsDomain = buildImsDomain(plmn);
        if (!imsDomain.isEmpty()) {
            b.putString("ims.phone_context_domain_name_string", imsDomain);
        }
        b.putInt("ims.ipv4_sip_mtu_size_cellular_int", sipMtu);
        b.putInt("ims.ipv6_sip_mtu_size_cellular_int", sipMtu);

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

    private Config() {}
}
