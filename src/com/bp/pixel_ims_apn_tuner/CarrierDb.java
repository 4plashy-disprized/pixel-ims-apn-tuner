package com.bp.pixel_ims_apn_tuner;

import android.content.Context;
import android.telephony.SubscriptionInfo;
import android.telephony.TelephonyManager;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Loads the Samsung One UI 9.0 vs Google Pixel CarrierSettings problematic-operator
 * JSON database bundled in res/raw/carrier_db.json (461 PLMNs across 154 countries).
 */
public final class CarrierDb {

    // Mobile Internet (2G / 3G / 4G LTE / 5G NR):
    public static final int INET_BEARER_BITMASK  = 550663;
    public static final int INET_NETTYPE_BITMASK = 545671;

    // IMS bitmasks (excludes 2G/3G to prevent 30-min invalid P-CSCF lockouts):
    public static final int IMS_LTE_WIFI_NETMASK     = 659456; // LTE|IWLAN|LTE_CA|NR
    public static final int IMS_LTE_WIFI_BEARERMASK  = 663552;
    public static final int IMS_LTE_ONLY_NETMASK     = 528384; // LTE|LTE_CA|NR
    public static final int IMS_LTE_ONLY_BEARERMASK  = 532480;
    public static final int IMS_WIFI_ONLY_NETMASK    = 131072; // IWLAN only
    public static final int IMS_WIFI_ONLY_BEARERMASK = 131072;

    // Default VoLTE/VoWiFi SIP User-Agent from Samsung Galaxy S26 (SM-S942B, Exynos 2600 + Shannon 5165, PDA S942BXXS6BZK1)
    public static final String SAMSUNG_S26_IMS_UA = "SM-S942B-BZK1 Samsung IMS 6.0";

    // Canonical SIP UDP->TCP switchover MTU (S26 `mss_size` & Pixel `others.pb`) and VoWiFi IPsec (1280 MTU) cap
    public static final int DEFAULT_SIP_MTU = 1300;
    public static final int VOWIFI_SAFE_SIP_MTU = 1200;

    /**
     * Per-carrier 3GPP EVS (HD+ Voice) SDP parameters extracted from Samsung Galaxy S26
     * `imsprofile.json` and mapped to `CarrierConfigManager.ImsVoice` constants.
     */
    public static final class EvsSpec {
        public final int payload;
        public final int bw;
        public final int brMin;
        public final int brMax;
        public final int chAwRecv;
        public final int cmr;
        public final int hfOnly;
        public final int modeSwitch;
        public final boolean dtx;
        public final boolean dtxRecv;

        public EvsSpec(int payload, int bw, int brMin, int brMax, int chAwRecv,
                       int cmr, int hfOnly, int modeSwitch, boolean dtx, boolean dtxRecv) {
            this.payload = (payload >= 96 && payload <= 127) ? payload : 112;
            this.bw = (bw >= 0 && bw <= 8) ? bw : 5;
            this.brMin = (brMin >= 0 && brMin <= 11) ? brMin : 0;
            this.brMax = (brMax >= this.brMin && brMax <= 11) ? brMax : 6;
            this.chAwRecv = chAwRecv;
            this.cmr = cmr;
            this.hfOnly = hfOnly;
            this.modeSwitch = modeSwitch;
            this.dtx = dtx;
            this.dtxRecv = dtxRecv;
        }
    }

    /** Canonical Samsung S26 EVS profile (payload 112, nb-swb 32 kHz, 5.9–24.4 kbps, ch-aw-recv=-1). */
    public static final EvsSpec DEFAULT_EVS_SPEC =
            new EvsSpec(112, 5, 0, 6, 255, 0, -1, -1, true, true);

    /** Per-carrier Supplementary Services (UT / XCAP & BSF / GBA) settings from S26 `globalsettings.json`. */
    public static final class UtSpec {
        public final String fqdn;
        public final int port;
        public final boolean tls;
        public final String bsfFqdn;
        public final int bsfPort;
        public final Boolean gba;
        public final boolean cwNet;
        public final boolean roam;

        public UtSpec(String fqdn, int port, boolean tls, String bsfFqdn,
                      int bsfPort, Boolean gba, boolean cwNet, boolean roam) {
            this.fqdn = fqdn == null ? "" : fqdn.trim();
            this.port = (port >= 1 && port <= 65535) ? port : (tls ? 443 : 80);
            this.tls = tls || this.port == 443;
            this.bsfFqdn = bsfFqdn == null ? "" : bsfFqdn.trim();
            this.bsfPort = (bsfPort >= 1 && bsfPort <= 65535) ? bsfPort : 80;
            this.gba = gba;
            this.cwNet = cwNet;
            this.roam = roam;
        }
    }

    public static final UtSpec DEFAULT_UT_SPEC =
            new UtSpec("", 80, false, "", 80, null, false, true);

    /** Per-carrier AMR-WB / AMR-NB modesets & custom DTMF payload numbers from S26 `imsprofile.json`. */
    public static final class AmrSpec {
        public final int[] wbModes;
        public final int[] nbModes;
        public final int dtmfWb;
        public final int dtmfNb;

        public AmrSpec(int[] wbModes, int[] nbModes, int dtmfWb, int dtmfNb) {
            this.wbModes = (wbModes != null && wbModes.length > 0) ? wbModes : null;
            this.nbModes = (nbModes != null && nbModes.length > 0) ? nbModes : null;
            this.dtmfWb = (dtmfWb >= 96 && dtmfWb <= 127) ? dtmfWb : 96;
            this.dtmfNb = (dtmfNb >= 96 && dtmfNb <= 127 && dtmfNb != this.dtmfWb) ? dtmfNb : 97;
        }
    }

    public static final AmrSpec DEFAULT_AMR_SPEC = new AmrSpec(null, null, 96, 97);

    public static final class ApnSpec {
        public final String name;
        public final String apn;
        public final String type;
        public final String user;
        public final String password;
        public final int authtype;
        public final String protocol;
        public final String roamingProtocol;
        public final String mmsc;
        public final String mmsproxy;
        public final String mmsport;
        public final String proxy;
        public final String port;
        public final int mtu;

        ApnSpec(String name, String apn, String type, String user, String password,
                int authtype, String protocol, String roamingProtocol,
                String mmsc, String mmsproxy, String mmsport,
                String proxy, String port, int mtu) {
            this.name = name == null ? "" : name;
            this.apn = apn == null ? "" : apn;
            this.type = (type == null || type.isEmpty()) ? "default,supl" : type;
            this.user = user == null ? "" : user;
            this.password = password == null ? "" : password;
            this.authtype = authtype;
            this.protocol = (protocol == null || protocol.isEmpty()) ? "IP" : protocol;
            this.roamingProtocol = (roamingProtocol == null || roamingProtocol.isEmpty())
                    ? ("IPV6".equals(this.protocol) ? "IPV4V6" : this.protocol)
                    : roamingProtocol;
            this.mmsc = mmsc == null ? "" : mmsc;
            this.mmsproxy = mmsproxy == null ? "" : mmsproxy;
            this.mmsport = mmsport == null ? "" : mmsport;
            this.proxy = proxy == null ? "" : proxy;
            this.port = port == null ? "" : port;
            this.mtu = mtu;
        }

        public boolean isIms() {
            return hasType("ims") || "ims".equalsIgnoreCase(apn);
        }

        public boolean isDefault() {
            return hasType("default") && !isIms();
        }

        public boolean hasType(String target) {
            if (target == null || type == null) return false;
            for (String t : type.split(",")) {
                if (target.equalsIgnoreCase(t.trim())) return true;
            }
            return false;
        }
    }

    public static final class Entry {
        public final String numeric;
        public final String mcc;
        public final String mnc;
        public final String mnoName;
        public final String mvnoType;
        public final String mvnoMatchData;
        public final String imsName;
        public final String imsApn;
        public final String imsIp;
        public final String ratMode;
        public final String inetName;
        public final String inetApn;
        public final String inetUser;
        public final String inetPass;
        public final int inetAuth;
        public final String inetIp;
        public final String imsUserAgent;
        public final boolean hasCustomUa;
        public final boolean evsEnabled;
        public final EvsSpec evsSpec;
        public final int sipMtu;
        public final UtSpec utSpec;
        public final String confUri;
        public final boolean ect;
        public final boolean smsIms;
        public final boolean ussi;
        public final boolean qosPrecondLte;
        public final boolean qosPrecondWifi;
        public final boolean oipFrom;
        public final int ringSec;
        public final int ringbackSec;
        public final int sessExp;
        public final int minSe;
        public final AmrSpec amrSpec;
        public final List<ApnSpec> apns;

        Entry(String numeric, String mnoName, String mvnoType, String mvnoMatchData,
              String imsName, String imsApn, String imsIp, String ratMode,
              String inetName, String inetApn, String inetUser, String inetPass,
              int inetAuth, String inetIp, String imsUserAgent, boolean hasCustomUa,
              boolean evsEnabled, EvsSpec evsSpec, int sipMtu,
              UtSpec utSpec, String confUri, boolean ect, boolean smsIms,
              boolean ussi, boolean qosPrecondLte, boolean qosPrecondWifi,
              boolean oipFrom, int ringSec, int ringbackSec,
              int sessExp, int minSe, AmrSpec amrSpec, List<ApnSpec> apns) {
            this.numeric = numeric;
            this.mcc = numeric.length() >= 3 ? numeric.substring(0, 3) : "";
            this.mnc = numeric.length() > 3 ? numeric.substring(3) : "";
            this.mnoName = mnoName;
            this.mvnoType = mvnoType == null ? "" : mvnoType.trim().toLowerCase(java.util.Locale.ROOT);
            this.mvnoMatchData = mvnoMatchData == null ? "" : mvnoMatchData.trim();
            this.imsName = (imsName == null || imsName.isEmpty()) ? (mnoName + " IMS") : imsName;
            this.imsApn = (imsApn == null || imsApn.isEmpty()) ? "ims" : imsApn;
            this.imsIp = (imsIp == null || imsIp.isEmpty()) ? "IPV4V6" : imsIp;
            this.ratMode = (ratMode == null || ratMode.isEmpty()) ? "LTE_ONLY" : ratMode;
            this.inetName = (inetName == null || inetName.isEmpty()) ? (mnoName + " Internet") : inetName;
            this.inetApn = (inetApn == null || inetApn.isEmpty()) ? "internet" : inetApn;
            this.inetUser = inetUser == null ? "" : inetUser;
            this.inetPass = inetPass == null ? "" : inetPass;
            this.inetAuth = inetAuth;
            this.inetIp = (inetIp == null || inetIp.isEmpty()) ? "IP" : inetIp;
            this.imsUserAgent = (imsUserAgent == null || imsUserAgent.isEmpty())
                    ? SAMSUNG_S26_IMS_UA : imsUserAgent;
            this.hasCustomUa = hasCustomUa && !SAMSUNG_S26_IMS_UA.equals(this.imsUserAgent);
            this.evsEnabled = evsEnabled;
            this.evsSpec = evsSpec != null ? evsSpec : DEFAULT_EVS_SPEC;
            this.sipMtu = (sipMtu >= 576 && sipMtu <= 1500) ? sipMtu : DEFAULT_SIP_MTU;
            this.utSpec = utSpec != null ? utSpec : DEFAULT_UT_SPEC;
            this.confUri = confUri == null ? "" : confUri.trim();
            this.ect = ect;
            this.smsIms = smsIms;
            this.ussi = ussi;
            this.qosPrecondLte = qosPrecondLte;
            this.qosPrecondWifi = qosPrecondLte && qosPrecondWifi;
            this.oipFrom = oipFrom;
            this.ringSec = (ringSec >= 15 && ringSec <= 240) ? ringSec : 0;
            this.ringbackSec = (ringbackSec >= 15 && ringbackSec <= 240) ? ringbackSec : 0;
            this.sessExp = (sessExp >= 180 && sessExp <= 7200) ? sessExp : 0;
            this.minSe = (minSe >= 90 && minSe <= 3600) ? minSe : 0;
            this.amrSpec = amrSpec != null ? amrSpec : DEFAULT_AMR_SPEC;
            this.apns = Collections.unmodifiableList(apns);
        }

        public boolean isMvno() {
            return !mvnoType.isEmpty() && !mvnoMatchData.isEmpty();
        }

        public String capabilityTag() {
            StringBuilder sb = new StringBuilder(ratMode);
            if (evsEnabled) sb.append(", EVS");
            if (ussi) sb.append(", USSI");
            if (hasCustomUa) sb.append(", UA");
            if (isMvno()) sb.append(", MVNO");
            return sb.toString();
        }

        public int imsNetmask() {
            if ("LTE_WIFI".equals(ratMode)) return IMS_LTE_WIFI_NETMASK;
            if ("WIFI_ONLY".equals(ratMode)) return IMS_WIFI_ONLY_NETMASK;
            return IMS_LTE_ONLY_NETMASK;
        }

        public int imsBearermask() {
            if ("LTE_WIFI".equals(ratMode)) return IMS_LTE_WIFI_BEARERMASK;
            if ("WIFI_ONLY".equals(ratMode)) return IMS_WIFI_ONLY_BEARERMASK;
            return IMS_LTE_ONLY_BEARERMASK;
        }

        public String ratDescription() {
            if ("LTE_WIFI".equals(ratMode)) return "LTE|IWLAN|LTE_CA|NR";
            if ("WIFI_ONLY".equals(ratMode)) return "IWLAN";
            return "LTE|LTE_CA|NR";
        }

        public boolean supportsWifiCalling() {
            return !"LTE_ONLY".equals(ratMode);
        }

        public String remainingApnNames() {
            if (apns == null || apns.size() <= 1) return imsName;
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < apns.size(); i++) {
                if (sb.length() > 0) sb.append(" / ");
                sb.append(apns.get(i).name);
            }
            return sb.toString();
        }
    }

    private static final class PlmnBucket {
        final Entry baseEntry;
        final List<Entry> mvnos;

        PlmnBucket(Entry baseEntry, List<Entry> mvnos) {
            this.baseEntry = baseEntry;
            this.mvnos = mvnos;
        }
    }

    private static volatile Map<String, PlmnBucket> cache;
    private static volatile int cachedProfileCount = 0;

    private static Map<String, PlmnBucket> load(Context ctx) {
        Map<String, PlmnBucket> existing = cache;
        if (existing != null) return existing;

        Map<String, PlmnBucket> map = new HashMap<>(512);
        int totalProfiles = 0;
        try (InputStream is = ctx.getResources().openRawResource(R.raw.carrier_db);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder(131072);
            char[] buf = new char[8192];
            int n;
            while ((n = br.read(buf)) > 0) {
                sb.append(buf, 0, n);
            }
            JSONObject root = new JSONObject(sb.toString());
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String numeric = keys.next().trim();
                if (numeric.length() < 5) continue;
                JSONObject obj = root.optJSONObject(numeric);
                if (obj == null || map.containsKey(numeric)) continue;

                boolean mvnoOnly = obj.optBoolean("mvno_only", false);
                Entry baseEntry = mvnoOnly ? null : parseEntry(numeric, obj, null, "", "");
                if (baseEntry != null) totalProfiles++;

                List<Entry> mvnoList = new ArrayList<>();
                JSONArray mvArr = obj.optJSONArray("mvnos");
                if (mvArr != null) {
                    for (int i = 0; i < mvArr.length(); i++) {
                        JSONObject mvObj = mvArr.optJSONObject(i);
                        if (mvObj == null) continue;
                        String mt = mvObj.optString("mvno_type", "").trim();
                        String md = mvObj.optString("mvno_match_data", "").trim();
                        if (mt.isEmpty() || md.isEmpty()) continue;
                        boolean ownProfile = mvObj.optBoolean("own_profile", false);
                        Entry inheritFrom = ownProfile ? null : baseEntry;
                        Entry mvEntry = parseEntry(numeric, mvObj, inheritFrom, mt, md);
                        mvnoList.add(mvEntry);
                        totalProfiles++;
                    }
                }

                if (baseEntry != null || !mvnoList.isEmpty()) {
                    map.put(numeric, new PlmnBucket(baseEntry, Collections.unmodifiableList(mvnoList)));
                }
            }
        } catch (Throwable t) {
            Log.e(VolteInstrumentation.TAG, "Failed to load CARRIER_DB JSON", t);
        }
        cachedProfileCount = totalProfiles;
        cache = map;
        return map;
    }

    private static Entry parseEntry(String numeric, JSONObject obj, Entry parent,
                                    String mvnoType, String mvnoMatchData) {
        String mnoName = obj.optString("mno_name", parent != null ? parent.mnoName : "").trim();
        String ratMode = obj.has("rat_mode")
                ? obj.optString("rat_mode", "LTE_ONLY").trim()
                : (parent != null ? parent.ratMode : "LTE_ONLY");

        JSONArray apnsArr = obj.optJSONArray("apns");
        List<ApnSpec> specs = new ArrayList<>();
        ApnSpec inetSpec = null;
        ApnSpec imsSpec = null;

        if (apnsArr != null) {
            for (int i = 0; i < apnsArr.length(); i++) {
                JSONObject a = apnsArr.optJSONObject(i);
                if (a == null) continue;
                String type = a.optString("type", "default,supl").trim();
                int defaultAuth = "ims".equalsIgnoreCase(type) ? -1 : 0;
                String proto = a.optString("protocol", "IP").trim();
                String roamProto = a.optString("roaming_protocol", "").trim();
                ApnSpec spec = new ApnSpec(
                        a.optString("name", "").trim(),
                        a.optString("apn", "").trim(),
                        type,
                        a.optString("user", "").trim(),
                        a.optString("password", "").trim(),
                        a.optInt("authtype", defaultAuth),
                        proto,
                        roamProto,
                        a.optString("mmsc", "").trim(),
                        a.optString("mmsproxy", "").trim(),
                        a.optString("mmsport", "").trim(),
                        a.optString("proxy", "").trim(),
                        a.optString("port", "").trim(),
                        a.optInt("mtu", 0)
                );
                specs.add(spec);
                if (imsSpec == null && spec.isIms()) {
                    imsSpec = spec;
                } else if (inetSpec == null && spec.isDefault()) {
                    inetSpec = spec;
                }
            }
        } else if (parent != null) {
            specs.addAll(parent.apns);
            for (ApnSpec spec : specs) {
                if (imsSpec == null && spec.isIms()) imsSpec = spec;
                else if (inetSpec == null && spec.isDefault()) inetSpec = spec;
            }
        }

        String inetName = inetSpec != null ? inetSpec.name : (mnoName + " Internet");
        String inetApn  = inetSpec != null ? inetSpec.apn : "internet";
        String inetUser = inetSpec != null ? inetSpec.user : "";
        String inetPass = inetSpec != null ? inetSpec.password : "";
        int inetAuth    = inetSpec != null ? inetSpec.authtype : 0;
        String inetIp   = inetSpec != null ? inetSpec.protocol : "IP";

        String imsName  = imsSpec != null ? imsSpec.name : (mnoName + " IMS");
        String imsApn   = imsSpec != null ? imsSpec.apn : "ims";
        String imsIp    = imsSpec != null ? imsSpec.protocol : "IPV4V6";

        boolean hasCustomUa = obj.has("ims_ua")
                ? !obj.optString("ims_ua", "").trim().isEmpty()
                : (parent != null && parent.hasCustomUa);
        String imsUa = obj.has("ims_ua")
                ? obj.optString("ims_ua", SAMSUNG_S26_IMS_UA).trim()
                : (parent != null ? parent.imsUserAgent : SAMSUNG_S26_IMS_UA);
        boolean evsEnabled = obj.has("evs")
                ? obj.optBoolean("evs", false)
                : (parent != null && parent.evsEnabled);
        EvsSpec evsSpec = obj.has("evs_cfg")
                ? parseEvsSpec(obj.optJSONObject("evs_cfg"))
                : (parent != null ? parent.evsSpec : DEFAULT_EVS_SPEC);
        int sipMtu = obj.has("sip_mtu")
                ? obj.optInt("sip_mtu", DEFAULT_SIP_MTU)
                : (parent != null ? parent.sipMtu : DEFAULT_SIP_MTU);
        UtSpec utSpec = obj.has("ut_cfg")
                ? parseUtSpec(obj.optJSONObject("ut_cfg"))
                : (parent != null ? parent.utSpec : DEFAULT_UT_SPEC);
        String confUri = obj.has("conf_uri")
                ? obj.optString("conf_uri", "").trim()
                : (parent != null ? parent.confUri : "");
        boolean ect = obj.has("ect")
                ? obj.optBoolean("ect", false)
                : (parent != null && parent.ect);
        boolean smsIms = obj.has("sms_ims")
                ? obj.optBoolean("sms_ims", true)
                : (parent == null || parent.smsIms);
        boolean ussi = obj.has("ussi")
                ? obj.optBoolean("ussi", false)
                : (parent != null && parent.ussi);
        boolean qosPrecondLte = obj.has("qos_lte")
                ? obj.optBoolean("qos_lte", false)
                : (parent != null && parent.qosPrecondLte);
        boolean qosPrecondWifi = qosPrecondLte && (obj.has("qos_wifi")
                ? obj.optBoolean("qos_wifi", false)
                : (parent != null && parent.qosPrecondWifi));
        boolean oipFrom = obj.has("oip_from")
                ? obj.optBoolean("oip_from", false)
                : (parent != null && parent.oipFrom);
        int ringSec = obj.has("ring_sec")
                ? obj.optInt("ring_sec", 0)
                : (parent != null ? parent.ringSec : 0);
        int ringbackSec = obj.has("ringback_sec")
                ? obj.optInt("ringback_sec", 0)
                : (parent != null ? parent.ringbackSec : 0);
        int sessExp = obj.has("sess_exp")
                ? obj.optInt("sess_exp", 0)
                : (parent != null ? parent.sessExp : 0);
        int minSe = obj.has("min_se")
                ? obj.optInt("min_se", 0)
                : (parent != null ? parent.minSe : 0);
        AmrSpec amrSpec = obj.has("amr_cfg")
                ? parseAmrSpec(obj.optJSONObject("amr_cfg"))
                : (parent != null ? parent.amrSpec : DEFAULT_AMR_SPEC);

        return new Entry(
                numeric, mnoName, mvnoType, mvnoMatchData,
                imsName, imsApn, imsIp, ratMode,
                inetName, inetApn, inetUser, inetPass, inetAuth, inetIp,
                imsUa, hasCustomUa, evsEnabled, evsSpec, sipMtu,
                utSpec, confUri, ect, smsIms, ussi, qosPrecondLte, qosPrecondWifi, oipFrom,
                ringSec, ringbackSec, sessExp, minSe, amrSpec, specs);
    }

    private static UtSpec parseUtSpec(JSONObject u) {
        if (u == null) return DEFAULT_UT_SPEC;
        Boolean gba = u.has("gba") ? Boolean.valueOf(u.optBoolean("gba", true)) : null;
        boolean tls = u.optBoolean("tls", false);
        int port = u.optInt("port", tls ? 443 : 80);
        return new UtSpec(
                u.optString("fqdn", ""),
                port,
                tls,
                u.optString("bsf_fqdn", ""),
                u.optInt("bsf_port", 80),
                gba,
                u.optBoolean("cw_net", false),
                u.optBoolean("roam", true));
    }

    private static AmrSpec parseAmrSpec(JSONObject a) {
        if (a == null) return DEFAULT_AMR_SPEC;
        return new AmrSpec(
                parseIntArray(a.optJSONArray("wb_modes")),
                parseIntArray(a.optJSONArray("nb_modes")),
                a.optInt("dtmf_wb", 96),
                a.optInt("dtmf_nb", 97));
    }

    private static int[] parseIntArray(JSONArray arr) {
        if (arr == null || arr.length() == 0) return null;
        int[] out = new int[arr.length()];
        for (int i = 0; i < arr.length(); i++) {
            out[i] = arr.optInt(i, 0);
        }
        return out;
    }

    private static EvsSpec parseEvsSpec(JSONObject c) {
        if (c == null) return DEFAULT_EVS_SPEC;
        int brMin = 0;
        int brMax = 6;
        JSONArray br = c.optJSONArray("br");
        if (br != null && br.length() >= 2) {
            brMin = br.optInt(0, 0);
            brMax = br.optInt(1, 6);
        }
        return new EvsSpec(
                c.optInt("payload", 112),
                c.optInt("bw", 5),
                brMin,
                brMax,
                c.optInt("ch_aw_recv", 255),
                c.optInt("cmr", 0),
                c.optInt("hf_only", -1),
                c.optInt("mode_sw", -1),
                c.optBoolean("dtx", true),
                c.optBoolean("dtx_recv", true));
    }

    public static String normalizePlmn(String mcc, String mnc) {
        if (mcc == null || mnc == null) return "";
        String c = mcc.trim();
        String n = mnc.trim();
        if (c.isEmpty() || n.isEmpty()) return "";
        if (n.length() == 1) n = "0" + n;
        return c + n;
    }

    /**
     * Resolves PLMN for a subscription. If SubscriptionInfo's MCC+MNC is absent from CARRIER_DB
     * (e.g. multi-IMSI eSIMs like Roamless where SubscriptionInfo reports 20601 while active
     * IMSI / simOperator is 45400), falls back to TelephonyManager.getSimOperator().
     */
    public static String resolvePlmn(Context ctx, int subId, String mcc, String mnc) {
        String primary = normalizePlmn(mcc, mnc);
        if (!primary.isEmpty() && lookup(ctx, subId, primary) != null) {
            return primary;
        }
        try {
            TelephonyManager tm = ctx.getSystemService(TelephonyManager.class);
            if (tm != null && subId >= 0) {
                String simOp = tm.createForSubscriptionId(subId).getSimOperator();
                if (simOp != null) {
                    simOp = simOp.trim();
                    if (simOp.length() >= 5 && (lookup(ctx, subId, simOp) != null || primary.isEmpty())) {
                        return simOp;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return primary;
    }

    public static String resolvePlmn(Context ctx, SubscriptionInfo si) {
        if (si == null) return "";
        return resolvePlmn(ctx, si.getSubscriptionId(), si.getMccString(), si.getMncString());
    }

    public static Entry lookup(Context ctx, int subId, String plmn) {
        if (plmn == null || plmn.isEmpty()) return null;
        PlmnBucket bucket = load(ctx).get(plmn.trim());
        if (bucket == null) return null;
        if (!bucket.mvnos.isEmpty() && subId >= 0) {
            String spn = "";
            String gid1 = "";
            String imsi = "";
            try {
                TelephonyManager tm = ctx.getSystemService(TelephonyManager.class);
                if (tm != null) {
                    TelephonyManager subTm = tm.createForSubscriptionId(subId);
                    if (subTm != null) {
                        try { spn = safeTrim(subTm.getSimOperatorName()); } catch (Throwable ignored) {}
                        try { gid1 = safeTrim(subTm.getGroupIdLevel1()); } catch (Throwable ignored) {}
                        try { imsi = safeTrim(subTm.getSubscriberId()); } catch (Throwable ignored) {}
                    }
                }
            } catch (Throwable ignored) {}

            for (Entry mv : bucket.mvnos) {
                if (mvnoMatches(mv.mvnoType, mv.mvnoMatchData, spn, gid1, imsi)) {
                    return mv;
                }
            }
        }
        return bucket.baseEntry;
    }

    public static Entry lookup(Context ctx, String plmn) {
        return lookup(ctx, -1, plmn);
    }

    public static Entry lookup(Context ctx, String mcc, String mnc) {
        return lookup(ctx, -1, normalizePlmn(mcc, mnc));
    }

    private static String safeTrim(String s) {
        return s == null ? "" : s.trim();
    }

    private static boolean mvnoMatches(String type, String matchData,
                                       String spn, String gid1, String imsi) {
        if (type == null || matchData == null || matchData.isEmpty()) return false;
        if ("spn".equals(type)) {
            return !spn.isEmpty() && spn.equalsIgnoreCase(matchData);
        }
        if ("gid".equals(type)) {
            if (gid1.isEmpty()) return false;
            String s = gid1.toUpperCase(java.util.Locale.ROOT);
            String sStripped = stripTrailingF(s);
            if (sStripped.isEmpty()) return false; // Ignore all-FF blank GID1
            String r = matchData.toUpperCase(java.util.Locale.ROOT);
            String rStripped = stripTrailingF(r);
            if (rStripped.isEmpty()) rStripped = r;
            return s.startsWith(r) || s.startsWith(rStripped);
        }
        if ("imsi".equals(type)) {
            if (imsi.isEmpty() || imsi.length() < matchData.length()) return false;
            for (int i = 0; i < matchData.length(); i++) {
                char rc = matchData.charAt(i);
                if (rc == 'x' || rc == 'X') continue;
                if (imsi.charAt(i) != rc) return false;
            }
            return true;
        }
        return false;
    }

    private static String stripTrailingF(String hex) {
        int end = hex.length();
        while (end > 0 && hex.charAt(end - 1) == 'F') {
            end--;
        }
        return hex.substring(0, end);
    }

    public static int count(Context ctx) {
        load(ctx);
        return cachedProfileCount;
    }

    private CarrierDb() {}
}
