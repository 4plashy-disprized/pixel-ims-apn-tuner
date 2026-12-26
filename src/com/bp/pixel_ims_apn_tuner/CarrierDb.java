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

    // Default VoLTE/VoWiFi SIP User-Agent from Samsung Galaxy S26 (SM-S948B, PDA S948BXXS7BZL3)
    public static final String SAMSUNG_S26_IMS_UA = "SM-S948B-BZL3 Samsung IMS 6.0";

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
        public final boolean reqReg;

        public UtSpec(String fqdn, int port, boolean tls, String bsfFqdn,
                      int bsfPort, Boolean gba, boolean cwNet, boolean roam) {
            this(fqdn, port, tls, bsfFqdn, bsfPort, gba, cwNet, roam, false);
        }

        public UtSpec(String fqdn, int port, boolean tls, String bsfFqdn,
                      int bsfPort, Boolean gba, boolean cwNet, boolean roam, boolean reqReg) {
            this.fqdn = fqdn == null ? "" : fqdn.trim();
            this.port = (port >= 1 && port <= 65535) ? port : (tls ? 443 : 80);
            this.tls = tls || this.port == 443;
            this.bsfFqdn = bsfFqdn == null ? "" : bsfFqdn.trim();
            this.bsfPort = (bsfPort >= 1 && bsfPort <= 65535) ? bsfPort : 80;
            this.gba = gba;
            this.cwNet = cwNet;
            this.roam = roam;
            this.reqReg = reqReg;
        }
    }

    public static final UtSpec DEFAULT_UT_SPEC =
            new UtSpec("", 80, false, "", 80, null, false, true, false);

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

    /**
     * Per-carrier VoWiFi (`Iwlan` / `ePDG`) stabilization parameters extracted from Samsung
     * Galaxy S26 `epdg_apns_conf.xml` (`<epdgsettings>` + `<iwlansettings>`) and bounded to
     * AOSP `EpdgTunnelManager`, `IkeSessionParams`, and `ChildSessionParams` limits across
     * Android 12–17 (Pixel 6–11).
     */
    public static final class IwlanSpec {
        public final String epdg;
        public final boolean devId;
        public final int[] dhGroups;
        public final boolean rekeyKe;
        public final boolean fastReauth;
        public final int ikeSoftSec;
        public final int ikeHardSec;
        public final int espSoftSec;
        public final int espHardSec;
        public final boolean singleSa;

        public IwlanSpec(String epdg, boolean devId, int[] dhGroups,
                         boolean rekeyKe, boolean fastReauth,
                         int ikeSoftSec, int ikeHardSec,
                         int espSoftSec, int espHardSec) {
            this(epdg, devId, dhGroups, rekeyKe, fastReauth,
                    ikeSoftSec, ikeHardSec, espSoftSec, espHardSec, false);
        }

        public IwlanSpec(String epdg, boolean devId, int[] dhGroups,
                         boolean rekeyKe, boolean fastReauth,
                         int ikeSoftSec, int ikeHardSec,
                         int espSoftSec, int espHardSec, boolean singleSa) {
            String cleanEpdg = epdg == null ? "" : epdg.trim();
            if ("none".equalsIgnoreCase(cleanEpdg)
                    || "127.0.0.1".equals(cleanEpdg)
                    || "::1".equals(cleanEpdg)) {
                cleanEpdg = "";
            }
            this.epdg = cleanEpdg;
            this.devId = devId;
            this.dhGroups = sanitizeDhGroups(dhGroups);
            this.rekeyKe = rekeyKe;
            this.fastReauth = fastReauth;
            if (ikeHardSec >= 300 && ikeHardSec <= 86400
                    && ikeSoftSec >= 120 && (ikeHardSec - ikeSoftSec) >= 60) {
                this.ikeSoftSec = ikeSoftSec;
                this.ikeHardSec = ikeHardSec;
            } else {
                this.ikeSoftSec = 0;
                this.ikeHardSec = 0;
            }
            if (espHardSec >= 300 && espHardSec <= 14400
                    && espSoftSec >= 120 && (espHardSec - espSoftSec) >= 60) {
                this.espSoftSec = espSoftSec;
                this.espHardSec = espHardSec;
            } else {
                this.espSoftSec = 0;
                this.espHardSec = 0;
            }
            this.singleSa = singleSa;
        }

        public boolean hasAny() {
            return !epdg.isEmpty() || devId || dhGroups != null
                    || rekeyKe || fastReauth || ikeHardSec > 0 || espHardSec > 0 || singleSa;
        }

        private static int[] sanitizeDhGroups(int[] raw) {
            if (raw == null || raw.length == 0) return null;
            int[] tmp = new int[raw.length];
            int n = 0;
            for (int g : raw) {
                // EpdgTunnelManager.VALID_DH_GROUPS = {2, 5, 14, 15, 16}; MODP_768 (1) is RFC 8247 banned
                if (g != 2 && g != 5 && g != 14 && g != 15 && g != 16) continue;
                boolean dup = false;
                for (int j = 0; j < n; j++) {
                    if (tmp[j] == g) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) tmp[n++] = g;
            }
            if (n == 0) return null;
            int[] out = new int[n];
            System.arraycopy(tmp, 0, out, 0, n);
            return out;
        }
    }

    public static final IwlanSpec DEFAULT_IWLAN_SPEC =
            new IwlanSpec("", false, null, false, false, 0, 0, 0, 0);

    /**
     * Per-carrier IMS media inactivity / Call Hold protection, SIP transport / IPsec / GRUU,
     * and SIP transaction / registration / session-refresh parameters extracted from Samsung
     * Galaxy S26 `imsprofile.json` + `ts32profileupdate.json` and bounded to AOSP
     * `CarrierConfigManager.Ims` and `CarrierConfigManager.ImsVoice` limits (Android 12–17).
     */
    public static final class ImsSpec {
        public final int rtpSec;            // -1 = default (20s), 0 = disabled, [5..180]
        public final int rtcpSec;           // -1 = default (20s), 0 = disabled, [5..180]
        public final boolean holdNoRtcp;    // omit RTCP_INACTIVITY_ON_HOLD (0) on Call Hold
        public final int sipTransport;      // -1 = default (2), 0 = UDP, 1 = TCP, 3 = TLS
        public final int sipPort;           // 0 = default (5060), [1..65535]
        public final Boolean ipsecEnabled;  // null = default (true), Boolean.FALSE = plain SIP
        public final int[] ipsecEnc;        // subset of {0=NULL, 1=3DES, 2=AES_CBC}
        public final int[] ipsecAuth;       // subset of {0=HMAC_MD5, 1=HMAC_SHA1}
        public final boolean gruu;          // true = enable GRUU (AOSP default is false)
        public final int timerT1;
        public final int timerT2;
        public final int timerT4;
        public final int timerB;
        public final int timerC;
        public final int timerD;
        public final int timerF;
        public final int timerH;
        public final int timerJ;
        public final int regExpirySec;      // 0 = default (600000s), [300..86400]
        public final int regRetryBaseSec;   // 0 = default (30s), [5..600]
        public final int regRetryMaxSec;    // 0 = default (1800s), [60..7200]
        public final Boolean regSubscribe;  // null = default (true), Boolean.FALSE = disable SUBSCRIBE reg
        public final int sessRefreshMethod; // -1 = default (1=UPDATE), 0 = INVITE
        public final int sessRefresher;     // -1 = default (1=UAC), 2 = UAS
        public final boolean confPkgOff;    // true = support_ims_conference_event_package_bool = false
        public final int confSubType;       // -1 = default (1=OUT_OF_DIALOG), 0 = IN_DIALOG
        public final boolean skipIsim;      // true = vendor.ims.carrier_skip_check_isim_domain_for_block_ims_regi_bool
        public final boolean emcNr;         // true = PS 5G NR emergency supported (Pixel 11+)

        public ImsSpec(int rtpSec, int rtcpSec, boolean holdNoRtcp,
                       int sipTransport, int sipPort,
                       Boolean ipsecEnabled, int[] ipsecEnc, int[] ipsecAuth, boolean gruu,
                       int timerT1, int timerT2, int timerT4,
                       int timerB, int timerC, int timerD, int timerF, int timerH, int timerJ,
                       int regExpirySec, int regRetryBaseSec, int regRetryMaxSec,
                       Boolean regSubscribe, int sessRefreshMethod, int sessRefresher) {
            this(rtpSec, rtcpSec, holdNoRtcp, sipTransport, sipPort,
                    ipsecEnabled, ipsecEnc, ipsecAuth, gruu,
                    timerT1, timerT2, timerT4, timerB, timerC, timerD, timerF, timerH, timerJ,
                    regExpirySec, regRetryBaseSec, regRetryMaxSec,
                    regSubscribe, sessRefreshMethod, sessRefresher,
                    false, -1, false, false);
        }

        public ImsSpec(int rtpSec, int rtcpSec, boolean holdNoRtcp,
                       int sipTransport, int sipPort,
                       Boolean ipsecEnabled, int[] ipsecEnc, int[] ipsecAuth, boolean gruu,
                       int timerT1, int timerT2, int timerT4,
                       int timerB, int timerC, int timerD, int timerF, int timerH, int timerJ,
                       int regExpirySec, int regRetryBaseSec, int regRetryMaxSec,
                       Boolean regSubscribe, int sessRefreshMethod, int sessRefresher,
                       boolean confPkgOff, int confSubType, boolean skipIsim, boolean emcNr) {
            this.rtpSec = (rtpSec == 0 || (rtpSec >= 5 && rtpSec <= 180)) ? rtpSec : -1;
            this.rtcpSec = (rtcpSec == 0 || (rtcpSec >= 5 && rtcpSec <= 180)) ? rtcpSec : -1;
            this.holdNoRtcp = holdNoRtcp || this.rtcpSec == 0;
            this.sipTransport = (sipTransport == 0 || sipTransport == 1 || sipTransport == 3)
                    ? sipTransport : -1;
            this.sipPort = (sipPort >= 1 && sipPort <= 65535 && sipPort != 5060) ? sipPort : 0;
            this.ipsecEnabled = ipsecEnabled;
            this.ipsecEnc = sanitizeAllowedInts(ipsecEnc, 0, 2);
            this.ipsecAuth = sanitizeAllowedInts(ipsecAuth, 0, 1);
            this.gruu = gruu;
            this.timerT1 = (timerT1 >= 250 && timerT1 <= 10000) ? timerT1 : 0;
            this.timerT2 = (timerT2 >= 2000 && timerT2 <= 64000) ? timerT2 : 0;
            this.timerT4 = (timerT4 >= 2000 && timerT4 <= 64000) ? timerT4 : 0;
            this.timerB = (timerB >= 4000 && timerB <= 300000) ? timerB : 0;
            this.timerC = (timerC >= 30000 && timerC <= 600000) ? timerC : 0;
            this.timerD = (timerD >= 4000 && timerD <= 300000) ? timerD : 0;
            this.timerF = (timerF >= 4000 && timerF <= 300000) ? timerF : 0;
            this.timerH = (timerH >= 4000 && timerH <= 300000) ? timerH : 0;
            this.timerJ = (timerJ >= 4000 && timerJ <= 300000) ? timerJ : 0;
            this.regExpirySec = (regExpirySec >= 300 && regExpirySec <= 86400) ? regExpirySec : 0;
            if (regRetryBaseSec >= 5 && regRetryBaseSec <= 600
                    && regRetryMaxSec >= 60 && regRetryMaxSec <= 7200
                    && regRetryBaseSec <= regRetryMaxSec) {
                this.regRetryBaseSec = regRetryBaseSec;
                this.regRetryMaxSec = regRetryMaxSec;
            } else {
                this.regRetryBaseSec = 0;
                this.regRetryMaxSec = 0;
            }
            this.regSubscribe = regSubscribe;
            this.sessRefreshMethod = (sessRefreshMethod == 0) ? 0 : -1;
            this.sessRefresher = (sessRefresher == 2) ? 2 : -1;
            this.confPkgOff = confPkgOff;
            this.confSubType = (confSubType == 0) ? 0 : -1;
            this.skipIsim = skipIsim;
            this.emcNr = emcNr;
        }

        public boolean hasAny() {
            return rtpSec >= 0 || rtcpSec >= 0 || holdNoRtcp
                    || sipTransport >= 0 || sipPort > 0
                    || ipsecEnabled != null || ipsecEnc != null || ipsecAuth != null || gruu
                    || timerT1 > 0 || timerT2 > 0 || timerT4 > 0
                    || timerB > 0 || timerC > 0 || timerD > 0
                    || timerF > 0 || timerH > 0 || timerJ > 0
                    || regExpirySec > 0 || regRetryBaseSec > 0
                    || regSubscribe != null || sessRefreshMethod >= 0 || sessRefresher >= 0
                    || confPkgOff || confSubType >= 0 || skipIsim || emcNr;
        }

        private static int[] sanitizeAllowedInts(int[] raw, int minVal, int maxVal) {
            if (raw == null || raw.length == 0) return null;
            int[] tmp = new int[raw.length];
            int n = 0;
            for (int v : raw) {
                if (v < minVal || v > maxVal) continue;
                boolean dup = false;
                for (int j = 0; j < n; j++) {
                    if (tmp[j] == v) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) tmp[n++] = v;
            }
            if (n == 0) return null;
            int[] out = new int[n];
            System.arraycopy(tmp, 0, out, 0, n);
            return out;
        }
    }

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
            this.protocol = normalizeProtocol(protocol, "IP");
            this.roamingProtocol = normalizeProtocol(roamingProtocol,
                    "IPV6".equals(this.protocol) ? "IPV4V6" : this.protocol);
            this.mmsc = mmsc == null ? "" : mmsc;
            this.mmsproxy = mmsproxy == null ? "" : mmsproxy;
            this.mmsport = mmsport == null ? "" : mmsport;
            this.proxy = proxy == null ? "" : proxy;
            this.port = port == null ? "" : port;
            this.mtu = mtu;
        }

        private static String normalizeProtocol(String raw, String fallback) {
            if (raw == null) return fallback;
            String s = raw.trim().toUpperCase(java.util.Locale.US);
            if (s.isEmpty()) return fallback;
            if ("IPV4".equals(s)) return "IP";
            return s;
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
        public final boolean utEnabled;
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
        public final ImsSpec imsSpec;
        public final IwlanSpec iwlanSpec;
        public final boolean pixelOk;
        public final List<ApnSpec> apns;

        Entry(String numeric, String mnoName, String mvnoType, String mvnoMatchData,
              String imsName, String imsApn, String imsIp, String ratMode,
              String inetName, String inetApn, String inetUser, String inetPass,
              int inetAuth, String inetIp, String imsUserAgent, boolean hasCustomUa,
              boolean evsEnabled, EvsSpec evsSpec, int sipMtu,
              UtSpec utSpec, String confUri, boolean ect, boolean smsIms,
              boolean ussi, boolean qosPrecondLte, boolean qosPrecondWifi,
              boolean oipFrom, int ringSec, int ringbackSec,
              int sessExp, int minSe, AmrSpec amrSpec,
              ImsSpec imsSpec, IwlanSpec iwlanSpec, List<ApnSpec> apns) {
            this(numeric, mnoName, mvnoType, mvnoMatchData,
                    imsName, imsApn, imsIp, ratMode,
                    inetName, inetApn, inetUser, inetPass,
                    inetAuth, inetIp, imsUserAgent, hasCustomUa,
                    evsEnabled, evsSpec, sipMtu,
                    utSpec, confUri, ect, smsIms,
                    ussi, qosPrecondLte, qosPrecondWifi,
                    oipFrom, ringSec, ringbackSec,
                    sessExp, minSe, amrSpec,
                    imsSpec, iwlanSpec, false, apns);
        }

        Entry(String numeric, String mnoName, String mvnoType, String mvnoMatchData,
              String imsName, String imsApn, String imsIp, String ratMode,
              String inetName, String inetApn, String inetUser, String inetPass,
              int inetAuth, String inetIp, String imsUserAgent, boolean hasCustomUa,
              boolean evsEnabled, EvsSpec evsSpec, int sipMtu,
              UtSpec utSpec, String confUri, boolean ect, boolean smsIms,
              boolean ussi, boolean qosPrecondLte, boolean qosPrecondWifi,
              boolean oipFrom, int ringSec, int ringbackSec,
              int sessExp, int minSe, AmrSpec amrSpec,
              ImsSpec imsSpec, IwlanSpec iwlanSpec, boolean pixelOk, List<ApnSpec> apns) {
            this(numeric, mnoName, mvnoType, mvnoMatchData,
                    imsName, imsApn, imsIp, ratMode,
                    inetName, inetApn, inetUser, inetPass,
                    inetAuth, inetIp, imsUserAgent, hasCustomUa,
                    evsEnabled, evsSpec, sipMtu,
                    hasExplicitUtSupport(utSpec, apns), utSpec, confUri, ect, smsIms,
                    ussi, qosPrecondLte, qosPrecondWifi,
                    oipFrom, ringSec, ringbackSec,
                    sessExp, minSe, amrSpec,
                    imsSpec, iwlanSpec, pixelOk, apns);
        }

        Entry(String numeric, String mnoName, String mvnoType, String mvnoMatchData,
              String imsName, String imsApn, String imsIp, String ratMode,
              String inetName, String inetApn, String inetUser, String inetPass,
              int inetAuth, String inetIp, String imsUserAgent, boolean hasCustomUa,
              boolean evsEnabled, EvsSpec evsSpec, int sipMtu,
              boolean utEnabled, UtSpec utSpec, String confUri, boolean ect, boolean smsIms,
              boolean ussi, boolean qosPrecondLte, boolean qosPrecondWifi,
              boolean oipFrom, int ringSec, int ringbackSec,
              int sessExp, int minSe, AmrSpec amrSpec,
              ImsSpec imsSpec, IwlanSpec iwlanSpec, boolean pixelOk, List<ApnSpec> apns) {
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
            this.utEnabled = utEnabled;
            this.utSpec = utSpec != null ? utSpec : DEFAULT_UT_SPEC;
            this.confUri = confUri == null ? "" : confUri.trim();
            this.ect = ect;
            this.smsIms = smsIms;
            this.ussi = ussi;
            this.qosPrecondLte = qosPrecondLte;
            this.qosPrecondWifi = qosPrecondWifi;
            this.oipFrom = oipFrom;
            this.ringSec = (ringSec >= 15 && ringSec <= 240) ? ringSec : 0;
            this.ringbackSec = (ringbackSec >= 15 && ringbackSec <= 240) ? ringbackSec : 0;
            this.sessExp = (sessExp >= 180 && sessExp <= 7200) ? sessExp : 0;
            this.minSe = (minSe >= 90 && minSe <= 3600) ? minSe : 0;
            this.amrSpec = amrSpec != null ? amrSpec : DEFAULT_AMR_SPEC;
            this.imsSpec = (imsSpec != null && imsSpec.hasAny()) ? imsSpec : null;
            this.iwlanSpec = (iwlanSpec != null && iwlanSpec.hasAny()) ? iwlanSpec : null;
            this.pixelOk = pixelOk;
            this.apns = Collections.unmodifiableList(apns);
        }

        public boolean isMvno() {
            return !mvnoType.isEmpty() && !mvnoMatchData.isEmpty();
        }

        public String capabilityTag() {
            StringBuilder sb = new StringBuilder(ratMode);
            if (evsEnabled) sb.append(", EVS");
            if (utEnabled) sb.append(", UT");
            if (ussi) sb.append(", USSI");
            if (supportsWifiCalling() && iwlanSpec != null) sb.append(", ePDG");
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
    private static volatile int cachedPixelProfileCount = 0;

    private static Map<String, PlmnBucket> load(Context ctx) {
        Map<String, PlmnBucket> existing = cache;
        if (existing != null) return existing;

        Map<String, PlmnBucket> map = new HashMap<>(1024);
        int totalProfiles = 0;
        int pixelProfiles = 0;
        try (InputStream is = ctx.getResources().openRawResource(R.raw.carrier_db);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder(262144);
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
                if (baseEntry != null) {
                    totalProfiles++;
                    if (!baseEntry.pixelOk) pixelProfiles++;
                }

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
                        if (!mvEntry.pixelOk) pixelProfiles++;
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
        cachedPixelProfileCount = pixelProfiles;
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
        boolean utEnabled = obj.has("ut")
                ? obj.optBoolean("ut", false)
                : hasExplicitUtSupport(utSpec, specs);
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
        boolean qosPrecondWifi = obj.has("qos_wifi")
                ? obj.optBoolean("qos_wifi", false)
                : (parent != null && parent.qosPrecondWifi);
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
        ImsSpec imsCfgSpec = obj.has("ims_cfg")
                ? parseImsSpec(obj.optJSONObject("ims_cfg"))
                : (parent != null ? parent.imsSpec : null);
        IwlanSpec iwlanSpec = obj.has("iwlan_cfg")
                ? parseIwlanSpec(obj.optJSONObject("iwlan_cfg"))
                : (parent != null ? parent.iwlanSpec : null);
        boolean pixelOk = obj.optBoolean("pixel_ok", false);

        return new Entry(
                numeric, mnoName, mvnoType, mvnoMatchData,
                imsName, imsApn, imsIp, ratMode,
                inetName, inetApn, inetUser, inetPass, inetAuth, inetIp,
                imsUa, hasCustomUa, evsEnabled, evsSpec, sipMtu,
                utEnabled, utSpec, confUri, ect, smsIms, ussi, qosPrecondLte, qosPrecondWifi, oipFrom,
                ringSec, ringbackSec, sessExp, minSe, amrSpec, imsCfgSpec, iwlanSpec, pixelOk, specs);
    }

    /**
     * Infers UT / XCAP availability from verified carrier data when an explicit boolean `"ut"`
     * flag is absent: true only when the profile provisions an `xcap` APN (`xcap` / `hos`) or
     * carries positive XCAP/BSF/PS-domain parameters in `ut_cfg` (excluding bare `roam: false`
     * or `gba: false` entries on CS-only networks).
     */
    public static boolean hasExplicitUtSupport(UtSpec utSpec, List<ApnSpec> apns) {
        if (apns != null) {
            for (ApnSpec s : apns) {
                if (s == null) continue;
                if (s.hasType("xcap")
                        || "xcap".equalsIgnoreCase(s.apn)
                        || "hos".equalsIgnoreCase(s.apn)) {
                    return true;
                }
            }
        }
        return utSpec != null && (
                !utSpec.fqdn.isEmpty()
                || !utSpec.bsfFqdn.isEmpty()
                || utSpec.reqReg
                || utSpec.cwNet
                || utSpec.tls
                || utSpec.port != 80
                || utSpec.bsfPort != 80
                || Boolean.TRUE.equals(utSpec.gba));
    }

    private static ImsSpec parseImsSpec(JSONObject ic) {
        if (ic == null) return null;
        Boolean ipsec = ic.has("ipsec") ? Boolean.valueOf(ic.optBoolean("ipsec", true)) : null;
        Boolean regSub = ic.has("reg_sub") ? Boolean.valueOf(ic.optBoolean("reg_sub", true)) : null;
        JSONObject st = ic.optJSONObject("sip_timers");
        JSONArray rr = ic.optJSONArray("reg_retry");
        int rrBase = (rr != null && rr.length() >= 2) ? rr.optInt(0, 0) : 0;
        int rrMax = (rr != null && rr.length() >= 2) ? rr.optInt(1, 0) : 0;
        ImsSpec spec = new ImsSpec(
                ic.optInt("rtp_sec", -1),
                ic.optInt("rtcp_sec", -1),
                ic.optBoolean("hold_no_rtcp", false),
                ic.optInt("sip_tx", -1),
                ic.optInt("sip_port", 0),
                ipsec,
                parseIntArray(ic.optJSONArray("ipsec_enc")),
                parseIntArray(ic.optJSONArray("ipsec_auth")),
                ic.optBoolean("gruu", false),
                st != null ? st.optInt("t1", 0) : 0,
                st != null ? st.optInt("t2", 0) : 0,
                st != null ? st.optInt("t4", 0) : 0,
                st != null ? st.optInt("b", 0) : 0,
                st != null ? st.optInt("c", 0) : 0,
                st != null ? st.optInt("d", 0) : 0,
                st != null ? st.optInt("f", 0) : 0,
                st != null ? st.optInt("h", 0) : 0,
                st != null ? st.optInt("j", 0) : 0,
                ic.optInt("reg_exp", 0),
                rrBase,
                rrMax,
                regSub,
                ic.optInt("sess_ref_method", -1),
                ic.optInt("sess_refresher", -1),
                ic.optBoolean("conf_pkg_off", false),
                ic.optInt("conf_sub_type", -1),
                ic.optBoolean("skip_isim", false),
                ic.optBoolean("emc_nr", false));
        return spec.hasAny() ? spec : null;
    }

    private static IwlanSpec parseIwlanSpec(JSONObject iw) {
        if (iw == null) return null;
        int ikeSoft = 0;
        int ikeHard = 0;
        JSONArray ikeRekey = iw.optJSONArray("ike_rekey");
        if (ikeRekey != null && ikeRekey.length() >= 2) {
            ikeSoft = ikeRekey.optInt(0, 0);
            ikeHard = ikeRekey.optInt(1, 0);
        }
        int espSoft = 0;
        int espHard = 0;
        JSONArray espRekey = iw.optJSONArray("esp_rekey");
        if (espRekey != null && espRekey.length() >= 2) {
            espSoft = espRekey.optInt(0, 0);
            espHard = espRekey.optInt(1, 0);
        }
        IwlanSpec spec = new IwlanSpec(
                iw.optString("epdg", ""),
                iw.optBoolean("dev_id", false),
                parseIntArray(iw.optJSONArray("dh")),
                iw.optBoolean("rekey_ke", false),
                iw.optBoolean("fast_reauth", false),
                ikeSoft,
                ikeHard,
                espSoft,
                espHard,
                iw.optBoolean("single_sa", false));
        return spec.hasAny() ? spec : null;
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
                u.optBoolean("roam", true),
                u.optBoolean("req_reg", false));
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
        return lookup(ctx, subId, plmn, Config.hasGoogleCarrierSettings(ctx));
    }

    public static Entry lookup(Context ctx, int subId, String plmn, boolean filterPixelOk) {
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
                    return (filterPixelOk && mv.pixelOk) ? null : mv;
                }
            }
        }
        Entry base = bucket.baseEntry;
        if (base == null || (filterPixelOk && base.pixelOk)) return null;
        return base;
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
        return Config.hasGoogleCarrierSettings(ctx) ? cachedPixelProfileCount : cachedProfileCount;
    }

    private CarrierDb() {}
}
