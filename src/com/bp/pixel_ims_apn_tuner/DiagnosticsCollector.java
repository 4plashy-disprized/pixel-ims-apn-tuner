package com.bp.pixel_ims_apn_tuner;

import android.Manifest;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.provider.Settings;
import android.telephony.AccessNetworkConstants;
import android.telephony.CellIdentity;
import android.telephony.CellIdentityLte;
import android.telephony.CellIdentityNr;
import android.telephony.NetworkRegistrationInfo;
import android.telephony.ServiceState;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Collects a comprehensive, strictly PII-redacted diagnostic report for troubleshooting IMS
 * (VoLTE / VoWiFi / VoNR / ViLTE / Backup Calling), 5G NR / EN-DC / 5G+, APN bitmasks, and
 * Captive Portal connectivity across Google Pixel 6–11 and Android 12–18+ OEM devices.
 *
 * <p>Operates in two modes:
 * <ul>
 *   <li><b>In-app orchestrator</b> ({@link #collect}): gathers app/OS/ROM metadata, package health,
 *       conflicting CarrierConfig tools, permissions, network/VPN/Private-DNS/Captive-Portal state,
 *       per-SIM UI preferences, {@code CarrierDb} profile match, recent {@link ApplicationExitInfo},
 *       and (when Local ADB is available) invokes {@link #main(String[])} via {@code app_process}
 *       for privileged {@code CarrierConfig}, {@code siminfo}, {@code ServiceState}, physical
 *       channels, APNs, and sanitized radio/IMS log lines.</li>
 *   <li><b>Privileged CLI helper</b> ({@link #main}): runs under {@code shell} UID (2000) in a
 *       single sub-second {@code app_process} call without starting {@code am instrument}.</li>
 * </ul>
 */
public final class DiagnosticsCollector {

    public static final String GITHUB_ISSUE_URL =
            "https://github.com/4plashy-disprized/pixel-ims-apn-tuner/issues/new?template=bug_report.yml";

    private static final String SHELL_PKG = "com.android.shell";
    private static final long NR_BITMASK = TelephonyManager.NETWORK_TYPE_BITMASK_NR; // 1L << 19 (524288)
    private static final long IWLAN_BITMASK = 1L << 17;   // 131072 (NETWORK_TYPE_IWLAN / BEARER_IWLAN)
    private static final int POLICY_AUTO_DATA_SWITCH = 3; // TelephonyManager.MOBILE_DATA_POLICY_AUTO_DATA_SWITCH (@SystemApi)
    private static final int REASON_POWER = 1;            // TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_POWER (@SystemApi)
    private static final int REASON_ENABLE_2G = 3;        // TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G (@SystemApi)
    private static final long LEGACY_2G_3G_MASK =
            (1L << 0)    // GPRS
            | (1L << 1)  // EDGE
            | (1L << 2)  // UMTS
            | (1L << 3)  // CDMA
            | (1L << 4)  // EVDO_0
            | (1L << 5)  // EVDO_A
            | (1L << 6)  // 1xRTT
            | (1L << 7)  // HSDPA
            | (1L << 8)  // HSUPA
            | (1L << 9)  // HSPA
            | (1L << 10) // IDEN
            | (1L << 11) // EVDO_B
            | (1L << 13) // EHRPD
            | (1L << 14) // HSPAP
            | (1L << 15) // GSM
            | (1L << 16);// TD_SCDMA

    /** Known competing tools that write volatile CarrierConfig overrides. */
    private static final String[][] COMPETING_TOOLS = new String[][] {
            { "dev.bluehouse.enablevolte",             "Pixel IMS (classic)",        "auto" },
            { "io.github.bkaganovich_stack.pixelimsx", "Pixel IMS X",                "auto" },
            { "io.github.vvb2060.ims",                 "vvb2060 / TensorIMS / Carrier IMS", "auto" },
            { "io.github.vvb2060.ims.mod",             "vvb2060 IMS Mod",            "auto" },
            { "app.mystery0.ims.tensor",               "TensorIMS",                  "auto" },
            { "io.github.turboims.pixel",              "TurboIMS",                   "auto" },
            { "io.github.xin0aini.pixelimsnext",       "Pixel IMS Next",             "auto" },
            { "com.takaisaisei.pixelims",              "TakaiSaisei Pixel IMS",      "auto" },
            { "com.nirmala.pixel5gims",                "Pixel-IMS-5G",               "auto" },
            { "me.ikirby.pixelutils",                  "PixelCarrierSettings",       "manual" },
            { "com.svenuks.imsforpixel",               "IMS for Pixel",              "manual" },
            { "com.xcl.volte",                         "XCL VoLTE",                  "manual" },
            { "com.ackites.nrfr",                      "Nrfr",                       "manual" }
    };

    /** Critical system MMTel / IWLAN / CarrierConfig packages whose disablement breaks registration. */
    private static final String[] CRITICAL_SYSTEM_PKGS = new String[] {
            "com.shannon.imsservice",
            "com.android.imsstack",
            "com.google.android.iwlan",
            "com.google.android.carrier",
            "org.codeaurora.ims",
            "com.qualcomm.qti.ims",
            "vendor.qti.iwlan",
            "com.mediatek.ims",
            "com.mediatek.wfo.impl",
            "com.sec.imsservice",
            "com.spreadtrum.ims",
            "com.unisoc.ims"
    };

    /** Informational RCS / auxiliary packages (often disabled by default on stock Pixel ROMs). */
    private static final String[] OPTIONAL_SYSTEM_PKGS = new String[] {
            "com.shannon.rcsservice",
            "com.google.android.ims"
    };

    /** Public well-known DoT hostnames safe to show unmasked; custom IDs (e.g. abc123.dns.nextdns.io) are masked. */
    private static final Set<String> PUBLIC_DNS_HOSTS = new LinkedHashSet<>(Arrays.asList(
            "dns.google",
            "dns64.dns.google",
            "one.one.one.one",
            "1dot1dot1dot1.cloudflare-dns.com",
            "security.cloudflare-dns.com",
            "family.cloudflare-dns.com",
            "dns.quad9.net",
            "dns9.quad9.net",
            "dns11.quad9.net",
            "dns.adguard-dns.com",
            "unfiltered.adguard-dns.com",
            "family.adguard-dns.com",
            "wikimedia-dns.org",
            "dns0.eu",
            "zero.dns0.eu",
            "dns.mullvad.net",
            "base.dns.mullvad.net",
            "freedns.controld.com"
    ));

    // Strict PII redaction patterns for raw system / dumpsys / logcat lines
    private static final Pattern SENSITIVE_KV = Pattern.compile(
            "(?i)\\b(m?iccid|iccId|m?imsi|imei|imeisv|meid|eid|msisdn|phoneNumber|line1Number|"
            + "subscriberId|suci|supi|guti|tmsi|serial|m?ssid|m?bssid|mac|macAddress|"
            + "m?ci|m?cid|m?nci|m?pci|m?tac|m?lac|mPhysicalCellId|mDownlinkChannelNumber|"
            + "mUplinkChannelNumber|mChannelNumber|m?earfcn|m?nrarfcn|arfcn|latitude|longitude|"
            + "p_associated_uri|impi|impu|username|user|password|passwd|auth_token)"
            + "\\s*[=:]\\s*(?:\"[^\"]*\"|'[^']*'|\\[?[^,\\s;\\])}\"']+\\]?)");
    private static final Pattern SIP_TEL_URI = Pattern.compile(
            "(?i)\\b(sip|sips|tel):[^\\s>;,\"')\\]]+");
    private static final Pattern EMAIL_ADDR = Pattern.compile(
            "(?i)\\b[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}\\b");
    private static final Pattern UUID_TOKEN = Pattern.compile(
            "(?i)\\b[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\\b");
    private static final Pattern HEX_TOKEN = Pattern.compile(
            "\\b(?=[0-9a-fA-F]*[a-fA-F])[0-9a-fA-F]{16,}\\b");
    private static final Pattern MAC_ADDR = Pattern.compile(
            "(?i)(?<![0-9a-f:])(?:[0-9a-f]{2}:){5}[0-9a-f]{2}(?![0-9a-f:])");
    private static final Pattern IPV4_ADDR = Pattern.compile(
            "(?<![\\d.])(?:(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(?![\\d.])");
    private static final Pattern IPV6_ADDR = Pattern.compile(
            "(?i)(?<![0-9a-f:])(?:(?:[0-9a-f]{1,4}:){4,7}[0-9a-f]{1,4}|"
            + "(?:[0-9a-f]{1,4}:){1,6}:(?:[0-9a-f]{1,4}(?::[0-9a-f]{1,4}){0,5})?|"
            + "::(?:[0-9a-f]{1,4}:){0,5}[0-9a-f]{1,4})(?![0-9a-f:])");
    private static final Pattern LONG_SUBSCRIBER_NUM = Pattern.compile(
            "(?<![\\w.-])(?:\\+\\d[\\d -]{7,}\\d|\\d{9,22})(?![\\w.-])");
    private static final Pattern RADIO_LOG_FILTER = Pattern.compile(
            "(?i)(ImsPhone|ImsManager|ImsService|RegistrationManager|ProvisioningManager|"
            + "ShannonIms|ShannonQns|Iwlan|EpdgTunnel|IkeSession|DataNetworkController|"
            + "DataStallRecovery|NetworkTypeController|ENDCCapaInd|OnEndcCapability|"
            + "EndcCapability|scg[ _-]?fail|SipTransport|ImsReasonInfo|P-CSCF|pcscf|"
            + "BLOCK_PDN|CarrierConfigLoader|VolteInstr|PixelIms|BootReapply)");
    private static final Pattern PHYS_CHAN_ENTRY = Pattern.compile("\\{mConnectionStatus=[^}]+\\}");

    public static final class Report {
        public final String text;
        public final String suggestedFileName;
        public final int warnCount;
        public final int failCount;
        public final boolean privilegedReadback;

        Report(String text, String suggestedFileName, int warnCount, int failCount, boolean privilegedReadback) {
            this.text = text;
            this.suggestedFileName = suggestedFileName;
            this.warnCount = warnCount;
            this.failCount = failCount;
            this.privilegedReadback = privilegedReadback;
        }
    }

    private DiagnosticsCollector() {}

    // =========================================================================
    // In-App Report Collector
    // =========================================================================

    public static Report collect(Context ctx, boolean tryAdb, String lastUiLog) {
        long t0 = System.currentTimeMillis();
        List<String> findings = new ArrayList<>();
        int[] counts = new int[] { 0, 0 }; // [0]=warn, [1]=fail

        String appVer = readAppVersion(ctx);
        SimpleDateFormat isoFmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US);
        isoFmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        String nowStr = isoFmt.format(new Date());
        SimpleDateFormat fileFmt = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
        fileFmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        String devSlug = sanitizeFileSlug(Build.DEVICE != null ? Build.DEVICE : Build.MODEL);
        String fileName = "pixel-ims-diag-" + devSlug + "-" + fileFmt.format(new Date()) + ".txt";

        Config.ImsStack stack = Config.detectImsStack(ctx);
        boolean googleCs = Config.hasGoogleCarrierSettings(ctx);
        boolean aospIwlan = Config.hasAospIwlan(ctx);
        boolean nr5g = Config.supports5gNr(ctx);
        boolean shellApn = Config.canShellWriteApnSettings(ctx);
        int dbCount = CarrierDb.count(ctx);

        // Subscriptions
        List<SubscriptionInfo> subs = queryActiveTerrestrialSims(ctx);
        int defaultDataSub = SubscriptionManager.getDefaultDataSubscriptionId();
        int defaultVoiceSub = SubscriptionManager.getDefaultVoiceSubscriptionId();
        int defaultSmsSub = SubscriptionManager.getDefaultSmsSubscriptionId();

        // Execute privileged single-shot app_process probe if ADB is usable
        PrivilegedSnapshot priv = null;
        String adbError = null;
        if (tryAdb) {
            try {
                priv = runPrivilegedHelper(ctx, subs);
            } catch (Throwable t) {
                adbError = t.getClass().getSimpleName() + ": " + safeMsg(t.getMessage());
            }
        }
        boolean hasPriv = priv != null && priv.ok;

        // 1. System package health & competing CarrierConfig apps
        List<String> sysPkgLines = new ArrayList<>();
        List<String> disabledCritical = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : CRITICAL_SYSTEM_PKGS) {
            String st = queryPkgState(pm, pkg, priv);
            if (!"absent".equals(st)) {
                sysPkgLines.add("  " + pkg + ": " + st);
                if (st.startsWith("DISABLED")) {
                    disabledCritical.add(pkg + " (" + st + ")");
                }
            }
        }
        for (String pkg : OPTIONAL_SYSTEM_PKGS) {
            String st = queryPkgState(pm, pkg, priv);
            if (!"absent".equals(st)) {
                sysPkgLines.add("  " + pkg + ": " + st + " (optional/RCS)");
            }
        }
        if (!disabledCritical.isEmpty()) {
            addFinding(findings, counts, "FAIL",
                    "Critical system IMS/IWLAN package disabled (debloater damage): "
                    + joinList(disabledCritical, ", "));
        }

        List<String> conflictLines = new ArrayList<>();
        List<String> conflictNames = new ArrayList<>();
        for (String[] tool : COMPETING_TOOLS) {
            String pkg = tool[0];
            String label = tool[1];
            String mode = tool[2];
            String st = queryPkgState(pm, pkg, priv);
            if (!"absent".equals(st) && !st.startsWith("DISABLED")) {
                conflictLines.add("  " + label + " (" + pkg + ", " + mode + "-apply): " + st);
                conflictNames.add(label);
            }
        }
        if (!conflictNames.isEmpty()) {
            addFinding(findings, counts, "WARN",
                    "Competing CarrierConfig tool installed (" + joinList(conflictNames, ", ")
                    + ") — Android keeps only one override per SIM; uninstall other IMS tools to prevent overrides being reverted");
        }

        // 2. Local ADB & permissions check
        boolean permPhone = ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                == PackageManager.PERMISSION_GRANTED;
        boolean permNotif = Build.VERSION.SDK_INT < 33
                || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        boolean permLocalNet = !Config.needsLocalNetworkPermission(ctx)
                || ctx.checkSelfPermission(Config.PERM_LOCAL_NETWORK)
                == PackageManager.PERMISSION_GRANTED;
        boolean permWriteSec = Adb.canWriteSecureSettings(ctx);
        boolean paired = Adb.isPaired(ctx);
        int adbWifiEnabled = readGlobalInt(ctx, "adb_wifi_enabled", -1);

        if (hasPriv) {
            addFinding(findings, counts, "OK",
                    "Local ADB privileged readback succeeded (CarrierConfig, siminfo, APNs, radio & log digest captured)");
        } else {
            addFinding(findings, counts, "WARN",
                    "Local ADB privileged readback unavailable ("
                    + (adbError != null ? redactRawLog(adbError) : (paired ? "not connected" : "not paired"))
                    + ") — showing unprivileged snapshot only");
        }
        if (!permPhone) {
            addFinding(findings, counts, "FAIL",
                    "READ_PHONE_STATE permission is not granted — active SIM cards cannot be enumerated");
        }
        if (!permLocalNet) {
            addFinding(findings, counts, "FAIL",
                    "Nearby Wi-Fi / Local Network permission is denied — Android 17+ blocks local loopback ADB sockets without it");
        }

        // 3. Connectivity, VPN, Private DNS & Captive Portal
        NetSnapshot net = readNetworkSnapshot(ctx);
        CaptivePortalHelper.State cpState = CaptivePortalHelper.readState(ctx);
        String wifiCc = hasPriv ? priv.wifiCountry : "";
        if ("00".equals(wifiCc) && net.wifiActive) {
            addFinding(findings, counts, "WARN",
                    "Wi-Fi regulatory domain is '00' (world safe mode) — 5 GHz / 6 GHz channels and VoWiFi stability may be degraded");
        }
        if (net.wifiActive && !net.validated) {
            addFinding(findings, counts, "WARN",
                    "Active Wi-Fi lacks NET_CAPABILITY_VALIDATED (captivePortal=" + net.captivePortal
                    + ") — Android IWLAN (VoWiFi) often refuses unvalidated Wi-Fi; check Captive Portal server preset");
        }
        if (cpState.overlay.overridesSettingsGlobal()) {
            addFinding(findings, counts, "WARN",
                    "ROM NetworkStack overlay (" + cpState.overlay.activeOverlayHost()
                    + ") overrides Settings.Global Captive Portal URLs");
        }

        // 4. Per-SIM findings & sections
        SharedPreferences prefs = Config.prefs(ctx);
        StringBuilder simSection = new StringBuilder();
        if (subs.isEmpty()) {
            simSection.append("  No active terrestrial SIM subscriptions reported.\n");
        }
        for (SubscriptionInfo si : subs) {
            int subId = si.getSubscriptionId();
            int slot = ImsQueryTool.resolveSlot(ctx, subId, si.getSimSlotIndex());
            String rawMcc = si.getMccString();
            String rawMnc = si.getMncString();
            String rawPlmn = CarrierDb.normalizePlmn(rawMcc, rawMnc);
            String plmn = CarrierDb.resolvePlmn(ctx, si);
            CarrierDb.Entry dbEntry = CarrierDb.lookup(ctx, subId, plmn);
            CarrierDb.Entry rawDbEntry = CarrierDb.lookup(ctx, subId, plmn, false);
            Config.Baseline bl = Config.readBaseline(ctx, subId);
            boolean googleCert = Config.isGoogleCertifiedSim(ctx, dbEntry, bl);
            boolean isDds = (subId == defaultDataSub);
            boolean isVoiceDef = (subId == defaultVoiceSub);
            boolean isSmsDef = (subId == defaultSmsSub);
            boolean simApplied = prefs.getBoolean(Config.keyOn(subId), false);
            boolean simEdited = prefs.getBoolean(Config.keyEdited(subId), false);

            // Saved UI toggles (resolved from canonical Config.resolveSimDefaults)
            boolean hasBl = bl != null;
            Config.SimDefaults sd = Config.resolveSimDefaults(ctx, prefs, subId, dbEntry, bl);
            boolean uiVolte = sd.valVolte;
            boolean uiVowifi = sd.valVowifi;
            boolean uiVonr = sd.valVonr;
            boolean uiSa = sd.valSa;
            boolean uiVt = sd.valVt;
            boolean uiWfcRoam = sd.effWfcRoaming;
            boolean uiUt = sd.valUt;
            boolean uiUssi = sd.valUssdIms;
            boolean uiCrossSim = sd.effCrossSim;
            boolean uiLtePlus = sd.valLtePlus;
            boolean uiNrPlus = sd.effNrPlus;
            boolean uiS26Ua = sd.valS26Ua;
            boolean uiEvs = sd.valEvs;
            boolean uiApn = sd.valApn;
            boolean uiAllowApn = sd.valAllowApn;
            Config.ExtraOpts uiExtra = sd.effExtra;
            boolean uiHasVanity = !uiExtra.vanityName.isEmpty();
            String uiWfcModeStr = uiExtra.wfcMode == 0 ? "WIFI_ONLY(0)"
                    : (uiExtra.wfcMode == 1 ? "CELL_PREF(1)"
                    : (uiExtra.wfcMode == 2 ? "WIFI_PREF(2)" : "DEFAULT"));

            String simTag = "SIM " + (slot >= 0 ? (slot + 1) : "?") + " (subId=" + subId + ")";
            SimPrivData sp = (hasPriv && priv.sims.containsKey(subId)) ? priv.sims.get(subId) : null;

            simSection.append("  --- ").append(simTag).append(" ---\n");
            simSection.append("  Slot / Type      : slot=").append(slot)
                    .append(", embedded(eSIM)=").append(si.isEmbedded())
                    .append(", roles=[")
                    .append(isDds ? "DefaultData " : "")
                    .append(isVoiceDef ? "DefaultVoice " : "")
                    .append(isSmsDef ? "DefaultSMS" : "")
                    .append("]\n");
            simSection.append("  PLMN / Country   : resolved=").append(emptyDash(plmn))
                    .append(rawPlmn.equals(plmn) ? "" : " (subscription=" + emptyDash(rawPlmn) + ")")
                    .append(", iso=").append(emptyDash(si.getCountryIso()))
                    .append(", carrier=").append(sanitizeCarrierDisplayName(si.getCarrierName())).append('\n');
            if (rawDbEntry != null) {
                simSection.append("  CARRIER_DB Match : ").append(rawDbEntry.mnoName)
                        .append(" [").append(rawDbEntry.capabilityTag()).append("]")
                        .append(", pixelOk=").append(rawDbEntry.pixelOk)
                        .append(", sipMtu=").append(rawDbEntry.sipMtu)
                        .append(", apnsInDb=").append(rawDbEntry.apns.size()).append('\n');
            } else {
                simSection.append("  CARRIER_DB Match : none (GSMA fallback IMS domain: ")
                        .append(plmn.isEmpty() ? "n/a" : Config.buildImsDomain(plmn)).append(")\n");
            }
            simSection.append("  Baseline / Mode  : saved=").append(hasBl)
                    .append(", googleCertified=").append(googleCert)
                    .append(", baseVer=").append(hasBl ? emptyDash(singleLine(bl.version)) : "—")
                    .append(", appApplied=").append(simApplied)
                    .append(", userEdited=").append(simEdited).append('\n');

            if (sp != null) {
                if (sp.foreignVvbMarker) {
                    addFinding(findings, counts, "FAIL",
                            simTag + ": foreign override key `vvb2060_config_version` is active in live CarrierConfig — another app overwrote this SIM");
                }
                if (sp.effStatus != null && sp.effStatus.staleOverride) {
                    addFinding(findings, counts, "WARN",
                            simTag + ": stale CarrierConfig override detected (written for a previous SIM subscription) — tap Apply to refresh");
                }
                simSection.append("  IMS Registration : ")
                        .append(sp.imsRegistered ? "REGISTERED" : "NOT REGISTERED")
                        .append(sp.imsTech.isEmpty() ? "" : " (" + sp.imsTech + ")")
                        .append(sp.imsUnregReason.isEmpty() ? "" : " | lastUnreg=" + redactRawLog(sp.imsUnregReason))
                        .append('\n');
                simSection.append("  MMTel / siminfo  : ").append(emptyDash(sp.mmtelSummary)).append('\n');

                if (sp.imsRegistered && "VoWiFi".equals(sp.imsTech)) {
                    addFinding(findings, counts, "OK", simTag + ": IMS registered over Wi-Fi (VoWiFi)");
                } else if (sp.imsRegistered) {
                    addFinding(findings, counts, "OK",
                            simTag + ": IMS registered" + (sp.imsTech.isEmpty() ? "" : " (" + sp.imsTech + ")"));
                } else if (simApplied && (uiVolte || uiVowifi)) {
                    addFinding(findings, counts, "WARN",
                            simTag + ": IMS is currently NOT registered"
                            + (sp.imsUnregReason.isEmpty() ? "" : " (" + redactRawLog(sp.imsUnregReason) + ")"));
                }

                if (net.vpnActive && uiVowifi && (!sp.imsRegistered || !"VoWiFi".equals(sp.imsTech))) {
                    addFinding(findings, counts, "WARN",
                            simTag + ": VPN is active while VoWiFi is not registered — some VPN apps block carrier ePDG DNS or UDP 500/4500 IPsec");
                }

                // Check system toggles vs CarrierConfig
                if (sp.effStatus != null) {
                    if (sp.effStatus.vowifi && "false".equals(sp.mmtelWfcEnabled)) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": VoWiFi is enabled in CarrierConfig, but 'Wi-Fi Calling' is turned OFF in Android SIM Settings");
                    }
                    if (sp.effStatus.volte && "false".equals(sp.mmtelVolteEnabled)) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": VoLTE is enabled in CarrierConfig, but 'VoLTE / 4G Calling' is turned OFF in Android SIM Settings");
                    }
                    if (subs.size() > 1 && sp.effStatus.crossSim && "false".equals(sp.autoDataSwitch)) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": Backup Calling (Cross-SIM) is enabled, but 'Switch mobile data automatically' (AUTO_DATA_SWITCH) is OFF on this SIM");
                    }
                }

                // UI toggles vs Effective CarrierConfig diff
                ImsQueryTool.SlotStatus es = sp.effStatus;
                List<String> mismatches = new ArrayList<>();
                simSection.append("  UI vs Effective  : ");
                simSection.append(diffPair("VoLTE", uiVolte, es != null && es.volte, simApplied, mismatches)).append(", ");
                simSection.append(diffPair("VoWiFi", uiVowifi, es != null && es.vowifi, simApplied, mismatches)).append(", ");
                if (nr5g) {
                    simSection.append(diffPair("VoNR", uiVonr, es != null && es.vonr, simApplied, mismatches)).append(", ");
                    simSection.append(diffPair("5G_SA", uiSa, es != null && es.sa, simApplied, mismatches)).append(", ");
                    simSection.append(diffPair("5G+", uiNrPlus, es != null && es.nrPlus, simApplied && (uiSa || uiVonr), mismatches)).append(", ");
                }
                simSection.append(diffPair("ViLTE", uiVt, es != null && es.vt, simApplied, mismatches)).append(", ");
                simSection.append(diffPair("WFC_Roam", uiWfcRoam, es != null && es.wfcRoaming, simApplied && uiVowifi, mismatches)).append(", ");
                simSection.append(diffPair("UT", uiUt, es != null && es.ut, simApplied, mismatches)).append(", ");
                simSection.append(diffPair("USSI", uiUssi, es != null && es.ussi, simApplied, mismatches)).append(", ");
                simSection.append(diffPair("CrossSIM", uiCrossSim, es != null && es.crossSim, simApplied && uiVowifi, mismatches)).append(", ");
                simSection.append(diffPair("LTE+", uiLtePlus, es != null && es.ltePlus, simApplied, mismatches)).append(", ");
                simSection.append(diffPair("4G_Icon", uiExtra.show4g, es != null && es.show4g, simApplied, mismatches)).append(", ");
                simSection.append(diffPair("VanitySPN", uiHasVanity, es != null && es.vanityName, simApplied, mismatches));
                if (stack.supportsAospCodecAndSipConfig()) {
                    simSection.append(", ").append(diffPair("S26_UA", uiS26Ua, es != null && es.s26Ua, simApplied, mismatches));
                    simSection.append(", ").append(diffPair("EVS", uiEvs, es != null && es.evs, simApplied, mismatches));
                }
                simSection.append(", WFC_Pref=").append(uiWfcModeStr)
                        .append(", WriteAPN=").append(onOff(uiApn))
                        .append(", AllowAPN=").append(onOff(uiAllowApn)).append('\n');

                if (simApplied && !mismatches.isEmpty()) {
                    addFinding(findings, counts, "WARN",
                            simTag + ": UI vs live CarrierConfig mismatch on [" + joinList(mismatches, ", ")
                            + "] — overrides may not have been applied yet or were reset by OS/carrier service");
                }

                simSection.append("  Key CarrierCfg   : ").append(emptyDash(sp.cfgDetails)).append('\n');
                String regSs = priv.regSsBySlot.get(slot);
                String combinedRadio = sp.radioSummary;
                if (regSs != null && !regSs.isEmpty()) {
                    combinedRadio = combinedRadio.isEmpty() ? regSs : (combinedRadio + ", " + regSs);
                }
                simSection.append("  Radio & 5G Gate  : ").append(emptyDash(combinedRadio)).append('\n');
                String pdn = priv.pdnBySlot.get(slot);
                if (pdn != null && !pdn.isEmpty()) {
                    simSection.append("  Active PDN Links : ").append(pdn).append('\n');
                    if (pdn.contains("[WARN:empty-PCSCF]")) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": IMS PDN is connected without any P-CSCF address — VoLTE/VoWiFi SIP registration cannot proceed");
                    }
                    for (String failCause : extractImsPdnFailures(pdn)) {
                        addFinding(findings, counts, "WARN", formatImsPdnFailureFinding(simTag, failCause));
                    }
                }
                String phys = priv.physBySlot.get(slot);
                if (phys != null && !phys.isEmpty()) {
                    simSection.append("  Live Channels    : ").append(phys).append('\n');
                }
                String disp = priv.displayBySlot.get(slot);
                String sig = priv.signalBySlot.get(slot);
                if ((disp != null && !disp.isEmpty()) || (sig != null && !sig.isEmpty())) {
                    simSection.append("  Display / Signal : ")
                            .append(disp != null && !disp.isEmpty() ? disp : "—")
                            .append(sig != null && !sig.isEmpty() ? " | " + sig : "")
                            .append('\n');
                }
                String callDisc = priv.callDiscBySlot.get(slot);
                if (callDisc != null && !callDisc.isEmpty()) {
                    simSection.append("  Last Call Cause  : ").append(callDisc).append('\n');
                }

                String effEnDc = !"?".equals(sp.enDcAvailable) ? sp.enDcAvailable
                        : safeVal(priv.enDcBySlot.get(slot));
                String effDcRestr = !"?".equals(sp.dcNrRestricted) ? sp.dcNrRestricted
                        : safeVal(priv.dcRestrBySlot.get(slot));
                String effNrState = !"?".equals(sp.nrState) ? sp.nrState
                        : safeVal(priv.nrStateBySlot.get(slot));
                String vops = safeVal(priv.vopsBySlot.get(slot));
                if (uiVolte && "3".equals(vops)) {
                    addFinding(findings, counts, "WARN",
                            simTag + ": LTE network reports VoPS NOT SUPPORTED (mVopsSupport=3) — "
                            + "VoLTE is disabled on this subscriber line in carrier HSS/billing "
                            + "(check carrier USSD/app activation or IMEI whitelist) or not supported on this cell");
                }

                // 5G NR gating checks when 5G is supported & requested
                if (nr5g && uiSa) {
                    if ("false".equals(sp.userAllowsNr)) {
                        addFinding(findings, counts, "FAIL",
                                simTag + ": 5G NR is enabled in app, but Preferred Network Type in Android SIM Settings excludes 5G (USER bitmask)");
                    }
                    if (!sp.otherNrBlockers.isEmpty()) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": 5G NR is currently masked off by [" + sp.otherNrBlockers + "] (e.g. Battery Saver or Carrier restriction)");
                    }
                    if (!isDds && subs.size() > 1) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": Not the Default Data SIM — dual-SIM modems typically activate 5G NR only on the data SIM");
                    }
                    if ("true".equals(effDcRestr) && "true".equals(effEnDc)) {
                        addFinding(findings, counts, "FAIL",
                                simTag + ": Serving LTE cell supports EN-DC, but operator core network restricts 5G for this SIM/plan (isDcNrRestricted=true)");
                    } else if ("true".equals(effEnDc) && ("NOT_RESTRICTED".equals(effNrState) || effNrState.isEmpty() || "?".equals(effNrState))
                            && stack == Config.ImsStack.SHANNON) {
                        addFinding(findings, counts, "OK",
                                simTag + ": Serving LTE anchor advertises 5G EN-DC (note: NSA attaches 5G SCG under active data traffic, unless blocked by "
                                + describeTensorModemGate(Build.getRadioVersion()) + ")");
                    }
                }

                // APN health checks (on Android 12 / restricted OEM ROMs where Shell lacks
                // WRITE_APN_SETTINGS, fall back to in-process ContentResolver via CarrierPrivileges)
                if ((sp.apnQueryFailed || sp.apnLines.isEmpty())
                        && Config.hasSelfCarrierPrivileges(ctx, subId)) {
                    List<String> appApns = querySanitizedApnsInProcess(ctx, subId, slot, plmn);
                    if (!appApns.isEmpty()) {
                        sp.apnLines.clear();
                        sp.apnLines.addAll(appApns);
                        sp.apnQueryFailed = false;
                    }
                }
                simSection.append("  Provisioned APNs : ")
                        .append(!sp.apnLines.isEmpty() ? sp.apnLines.size() + " entry(ies)"
                                : (sp.apnQueryFailed
                                        ? "unreadable via Shell on Android " + Build.VERSION.RELEASE
                                                + " (requires active CarrierPrivileges)"
                                        : "none returned"))
                        .append('\n');
                boolean hasDefaultApn = false;
                boolean hasImsApn = false;
                boolean anyImsAllowsIwlan = false;
                boolean imsHasLegacy2g3g = false;
                for (String apnLine : sp.apnLines) {
                    simSection.append("    - ").append(apnLine).append('\n');
                    if (apnLine.contains("enabled=1") || apnLine.contains("enabled=true") || !apnLine.contains("enabled=0")) {
                        String lower = apnLine.toLowerCase(Locale.US);
                        if (lower.contains("default") || lower.contains("type=*")) {
                            hasDefaultApn = true;
                        }
                        if (lower.contains("ims")) {
                            hasImsApn = true;
                            if (!apnLine.contains("[no-IWLAN-bitmask]")) {
                                anyImsAllowsIwlan = true;
                            }
                            if (apnLine.contains("[WARN:2G/3G-bitmask-on-IMS]")) {
                                imsHasLegacy2g3g = true;
                            }
                        }
                    }
                }
                if (!sp.apnQueryFailed) {
                    if (!hasDefaultApn) {
                        addFinding(findings, counts, "FAIL",
                                simTag + ": No active 'default' (Internet) APN found for PLMN " + emptyDash(plmn)
                                + " — mobile data will not connect until Internet APN is written/selected");
                    }
                    if (uiVolte && !hasImsApn && (stack == Config.ImsStack.SHANNON
                            || stack == Config.ImsStack.PIXEL_AOSP || stack == Config.ImsStack.QTI)) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": No 'ims' APN found for PLMN " + emptyDash(plmn)
                                + " — VoLTE registration typically requires an IMS APN");
                    }
                    if (uiVowifi && hasImsApn && !anyImsAllowsIwlan && aospIwlan) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": VoWiFi is enabled, but none of the active 'ims' APNs include IWLAN (Wi-Fi bit 1<<17) in network/bearer bitmasks");
                    }
                    if (imsHasLegacy2g3g && stack == Config.ImsStack.SHANNON) {
                        addFinding(findings, counts, "WARN",
                                simTag + ": IMS APN includes 2G/3G radio bitmasks — on Pixel Tensor (Shannon) this can trigger 30-min P-CSCF lockouts during 2G/3G fallback");
                    }
                }
            } else {
                simSection.append("  Saved UI Prefs   : VoLTE=").append(onOff(uiVolte))
                        .append(", VoWiFi=").append(onOff(uiVowifi))
                        .append(nr5g ? ", VoNR=" + onOff(uiVonr) + ", 5G=" + onOff(uiSa) + ", 5G+=" + onOff(uiNrPlus) : "")
                        .append(", ViLTE=").append(onOff(uiVt))
                        .append(", WFC_Roam=").append(onOff(uiWfcRoam))
                        .append(", UT=").append(onOff(uiUt))
                        .append(", USSI=").append(onOff(uiUssi))
                        .append(", CrossSIM=").append(onOff(uiCrossSim))
                        .append(", LTE+=").append(onOff(uiLtePlus))
                        .append(", WriteAPN=").append(onOff(uiApn)).append('\n');
            }
        }

        // 5. Recent app exits (Android 11+ ApplicationExitInfo)
        List<String> exitLines = readRecentAppExits(ctx);
        for (String el : exitLines) {
            if (el.contains("reason=CRASH") || el.contains("reason=ANR")) {
                addFinding(findings, counts, "WARN", "Recent app crash/ANR recorded in system exit history (see Section [5])");
                break;
            }
        }

        long elapsedMs = System.currentTimeMillis() - t0;

        // Assemble clean, structured report
        StringBuilder out = new StringBuilder(8192);
        out.append("=== Pixel IMS & APN Tuner — Diagnostics Report ===\n");
        out.append("Privacy (GDPR Art. 5(1)(c)): Generated locally; phone numbers, IMSI, ICCID, IMEI/EID, MAC, SSID, custom domains, external IPs, Cell IDs, PCI & ARFCNs are redacted.\n\n");

        out.append("[0] Automated Health Check (")
                .append(counts[1]).append(" fail, ")
                .append(counts[0]).append(" warn)\n");
        if (findings.isEmpty()) {
            out.append("  [OK] No configuration issues detected.\n");
        } else {
            for (String f : findings) {
                out.append("  ").append(f).append('\n');
            }
        }
        out.append('\n');

        out.append("[1] Environment & Device\n");
        out.append("  App Version      : ").append(appVer)
                .append(" (schema=").append(Config.PREFS_SCHEMA_VERSION)
                .append(", carrierDb=").append(dbCount).append(")\n");
        out.append("  Generated At     : ").append(nowStr)
                .append(" (").append(elapsedMs).append(" ms)\n");
        out.append("  Device           : ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (device=").append(Build.DEVICE)
                .append(", product=").append(Build.PRODUCT)
                .append(", hw=").append(Build.HARDWARE).append(")\n");
        out.append("  SoC / Baseband   : soc=").append(readSocLabel())
                .append(", radio=").append(emptyDash(Build.getRadioVersion()))
                .append(stack == Config.ImsStack.SHANNON
                        ? " [" + describeTensorModemGate(Build.getRadioVersion()) + "]" : "")
                .append('\n');
        out.append("  Android / ROM    : Android ").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT)
                .append(", build=").append(Build.ID)
                .append(", patch=").append(Build.VERSION.SECURITY_PATCH).append(")\n");
        out.append("  OS Distribution  : ").append(detectRomFlavor(ctx)).append('\n');
        out.append("  IMS / Radio Cap  : stack=").append(stack.name())
                .append(", googleCarrierSettings=").append(googleCs)
                .append(", aospIwlan=").append(aospIwlan)
                .append(", supports5gNr=").append(nr5g)
                .append(", shellWriteApn=").append(shellApn).append("\n\n");

        out.append("[2] Privilege, Permissions & System Packages\n");
        out.append("  Local ADB        : paired=").append(paired)
                .append(", adb_wifi_enabled=").append(adbWifiEnabled)
                .append(", privilegedReadback=").append(hasPriv)
                .append(adbError != null ? " (err=" + redactRawLog(adbError) + ")" : "").append('\n');
        out.append("  Permissions      : READ_PHONE_STATE=").append(permPhone)
                .append(", POST_NOTIFICATIONS=").append(permNotif)
                .append(", LOCAL_NETWORK=").append(permLocalNet)
                .append(", WRITE_SECURE_SETTINGS=").append(permWriteSec).append('\n');
        out.append("  Global Options   : reApplyOnBoot=").append(prefs.getBoolean(Config.K_BOOT, false))
                .append(", autoStopAdb=").append(prefs.getBoolean(Config.K_AUTO_STOP_ADB, false))
                .append(", bootAlreadyApplied=").append(Config.isBootAlreadyApplied(ctx))
                .append(", forceReapplyPending=").append(Config.isForceReapplyPending(ctx)).append('\n');
        out.append("  System Packages  :\n");
        if (sysPkgLines.isEmpty()) {
            out.append("    (none detected)\n");
        } else {
            for (String l : sysPkgLines) out.append("  ").append(l).append('\n');
        }
        out.append("  Competing Tools  : ");
        if (conflictLines.isEmpty()) {
            out.append("none installed\n\n");
        } else {
            out.append('\n');
            for (String l : conflictLines) out.append("  ").append(l).append('\n');
            out.append('\n');
        }

        out.append("[3] Connectivity, Captive Portal & Private DNS\n");
        out.append("  Active Network   : ").append(net.summary)
                .append(!wifiCc.isEmpty() ? ", wifiRegDomain=" + wifiCc : "").append('\n');
        out.append("  Private DNS      : ").append(readPrivateDnsSummary(ctx)).append('\n');
        CaptivePortalHelper.Preset matched = cpState.defaultOrMatchedPreset();
        out.append("  Captive Portal   : mode=").append(cpState.mode)
                .append(", preset=").append(matched != null ? matched.id : "custom")
                .append(", hasGlobalOverride=").append(cpState.hasOverride())
                .append(", rroOverrides=").append(cpState.overlay.overridesSettingsGlobal()).append('\n');
        out.append("  Effective 204    : https=").append(sanitizeEndpointUrl(cpState.effectiveProbeHttpsUrl()))
                .append(" | http=").append(sanitizeEndpointUrl(cpState.effectiveProbeHttpUrl())).append("\n\n");

        out.append("[4] Subscriptions, CarrierConfig, Radio & APNs (defaultData=")
                .append(defaultDataSub).append(", defaultVoice=").append(defaultVoiceSub)
                .append(", defaultSms=").append(defaultSmsSub).append(")\n");
        out.append(simSection).append('\n');

        out.append("[5] Recent App Exit History & UI Log\n");
        out.append("  Last UI Log      : ").append(lastUiLog != null && !lastUiLog.trim().isEmpty()
                ? redactRawLog(lastUiLog.trim().replace('\n', ' ')) : "—").append('\n');
        if (exitLines.isEmpty()) {
            out.append("  Process Exits    : none recorded\n");
        } else {
            for (String el : exitLines) {
                out.append("  Process Exit     : ").append(el).append('\n');
            }
        }
        out.append('\n');

        out.append("[6] Sanitized IMS / IWLAN / Radio Event Digest\n");
        if (hasPriv && !priv.logLines.isEmpty()) {
            for (String ll : priv.logLines) {
                out.append("  ").append(ll).append('\n');
            }
        } else if (hasPriv) {
            out.append("  (no matching IMS/IWLAN/EN-DC error or transition events in recent logcat buffer)\n");
        } else {
            out.append("  (unavailable — pair/connect Wireless Debugging and tap Diagnostics again for radio log digest)\n");
        }

        return new Report(out.toString(), fileName, counts[0], counts[1], hasPriv);
    }

    // =========================================================================
    // Privileged CLI Entry Point (executed as UID 2000 shell via app_process)
    // =========================================================================

    public static void main(String[] args) {
        Config.ensureHiddenApiExemptions();

        try {
            System.out.println("DIAG_OK:1");

            // 1. Installed & disabled packages + non-privileged Wi-Fi regulatory country code
            emitShellPackageStates();
            emitWifiRegulatoryCountry();

            // 2. Live physical channels, DisplayInfo & SignalStrength from telephony.registry (stops before local logs)
            emitRegistryLiveState();

            // 3. Per-SIM privileged CarrierConfig, siminfo, MMTel, ServiceState & APNs
            if (args != null) {
                for (String a : args) {
                    if (a == null || a.isEmpty()) continue;
                    String[] parts = a.split(":", 3);
                    int subId = Integer.parseInt(parts[0]);
                    int slot = parts.length > 1 ? Integer.parseInt(parts[1]) : -1;
                    String plmn = parts.length > 2 ? parts[2].trim() : "";
                    emitSimPrivilegedState(subId, slot, plmn);
                }
            }

            // 4. Bounded, PII-redacted radio + main logcat digest
            emitSanitizedLogDigest();
        } catch (Throwable t) {
            System.out.println("DIAG_ERR:" + redactRawLog(t.getClass().getSimpleName() + ": " + safeMsg(t.getMessage())));
        }
    }

    private static void emitWifiRegulatoryCountry() {
        for (String line : runCmdLines(new String[] { "cmd", "wifi", "get-country-code" }, 1500, 10)) {
            int eq = line.indexOf('=');
            if (eq > 0) {
                String cc = line.substring(eq + 1).trim().toUpperCase(Locale.US);
                if (cc.matches("^[A-Z0-9]{2}$")) {
                    System.out.println("WIFI_CC:" + cc);
                    return;
                }
            }
        }
    }

    private static void emitShellPackageStates() {
        Set<String> check = new LinkedHashSet<>();
        check.addAll(Arrays.asList(CRITICAL_SYSTEM_PKGS));
        check.addAll(Arrays.asList(OPTIONAL_SYSTEM_PKGS));
        for (String[] t : COMPETING_TOOLS) check.add(t[0]);
        Set<String> allInstalled = new LinkedHashSet<>();
        Set<String> disabled = new LinkedHashSet<>();
        for (String line : runCmdLines(new String[] { "pm", "list", "packages" }, 3000, 4000)) {
            if (line.startsWith("package:")) allInstalled.add(line.substring(8).trim());
        }
        for (String line : runCmdLines(new String[] { "pm", "list", "packages", "-d" }, 3000, 1000)) {
            if (line.startsWith("package:")) disabled.add(line.substring(8).trim());
        }
        for (String pkg : check) {
            if (disabled.contains(pkg)) {
                System.out.println("PKG:" + pkg + ":DISABLED");
            } else if (allInstalled.contains(pkg)) {
                System.out.println("PKG:" + pkg + ":ENABLED");
            }
        }
    }

    private static void emitRegistryLiveState() {
        Process p = null;
        try {
            p = new ProcessBuilder("dumpsys", "telephony.registry")
                    .redirectErrorStream(true)
                    .start();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                int phoneId = -1;
                String line;
                int guard = 0;
                while ((line = br.readLine()) != null && guard++ < 2500) {
                    String s = line.trim();
                    if (s.regionMatches(true, 0, "local logs", 0, 10)) {
                        break;
                    }
                    if (s.startsWith("Phone Id=")) {
                        try {
                            phoneId = Integer.parseInt(s.substring(9).trim());
                        } catch (NumberFormatException e) {
                            phoneId = -1;
                        }
                        continue;
                    }
                    if (phoneId < 0 || phoneId > 3) continue;
                    if (s.startsWith("mServiceState=")) {
                        emitParsedRegistryServiceState(phoneId, s);
                    } else if (s.startsWith("mPreciseDataConnectionStates=")) {
                        String pdn = summarizePreciseDataStates(s);
                        if (!pdn.isEmpty()) {
                            System.out.println("PDN:" + phoneId + ":" + singleLine(pdn));
                        }
                    } else if (s.startsWith("mImsCallDisconnectCause=")) {
                        String cause = s.substring("mImsCallDisconnectCause=".length()).trim();
                        if (!cause.isEmpty() && !"null".equalsIgnoreCase(cause)) {
                            System.out.println("CALL_DISC:" + phoneId + ":" + singleLine(redactRawLog(cause)));
                        }
                    } else if (s.startsWith("mTelephonyDisplayInfo=")) {
                        String net = extractToken(s, "network=");
                        String ovr = extractToken(s, "overrideNetwork=");
                        String roam = extractToken(s, "isRoaming=");
                        System.out.println("DISP:" + phoneId + ":network=" + emptyDash(net)
                                + ",override=" + emptyDash(ovr)
                                + (roam.isEmpty() ? "" : ",roaming=" + roam));
                    } else if (s.startsWith("mSignalStrength=")) {
                        String sig = summarizeSignalStrength(s);
                        if (!sig.isEmpty()) {
                            System.out.println("SIG:" + phoneId + ":" + sig);
                        }
                    } else if (s.startsWith("mPhysicalChannelConfigs=")) {
                        String phys = summarizePhysicalChannels(s);
                        if (!phys.isEmpty()) {
                            System.out.println("PHYS:" + phoneId + ":" + phys);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (p != null) {
                try { p.destroy(); } catch (Throwable ignored) {}
            }
        }
    }

    private static void emitParsedRegistryServiceState(int phoneId, String s) {
        List<String> parts = new ArrayList<>();
        String vReg = extractToken(s, "mVoiceRegState=");
        String dReg = extractToken(s, "mDataRegState=");
        String vRat = extractToken(s, "getRilVoiceRadioTechnology=");
        String dRat = extractToken(s, "getRilDataRadioTechnology=");
        String ca = extractBoolToken(s, "isUsingCarrierAggregation");
        String iwlanPref = extractBoolToken(s, "mIsIwlanPreferred");
        if (!vReg.isEmpty()) parts.add("voice=" + vReg);
        if (!dReg.isEmpty()) parts.add("data=" + dReg);
        if (!vRat.isEmpty()) parts.add("voiceRat=" + vRat);
        if (!dRat.isEmpty()) parts.add("dataRat=" + dRat);
        if (!"?".equals(ca)) parts.add("ca=" + ca);
        if (!"?".equals(iwlanPref)) parts.add("iwlanPref=" + iwlanPref);

        String enDc = "?";
        String dcRestr = "?";
        String nrSt = "?";
        String vops = "?";
        // Locate PS WWAN NetworkRegistrationInfo block (split on NetworkRegistrationInfo{ so inner [...] arrays do not truncate)
        String[] nriBlocks = s.split("NetworkRegistrationInfo\\{");
        for (int i = 1; i < nriBlocks.length; i++) {
            String ps = nriBlocks[i];
            if (!ps.contains("domain=PS") || !ps.contains("transportType=WWAN")) continue;
            String psRat = extractToken(ps, "accessNetworkTechnology=");
            Matcher bm = Pattern.compile("mBands=\\[([0-9,\\s]*)\\]\\s*mBandwidth=(\\d+)").matcher(ps);
            String bandDesc = "";
            if (bm.find()) {
                String bList = bm.group(1).trim();
                int bwKhz = parseIntSafe(bm.group(2), 0);
                if (!bList.isEmpty()) {
                    String prefix = "NR".equalsIgnoreCase(psRat) ? "n" : "B";
                    bandDesc = prefix + bList.replace(" ", "") + (bwKhz > 0 && bwKhz < 1_000_000 ? " " + formatMhz(bwKhz) : "");
                }
            }
            parts.add("wwanPs=" + emptyDash(psRat) + (bandDesc.isEmpty() ? "" : "(" + bandDesc + ")"));
            enDc = extractBoolToken(ps, "isEnDcAvailable");
            String nrAv = extractBoolToken(ps, "isNrAvailable");
            dcRestr = extractBoolToken(ps, "isDcNrRestricted");
            Matcher vm = Pattern.compile("mVopsSupport\\s*=\\s*(\\d+)").matcher(ps);
            if (vm.find()) vops = vm.group(1);
            String rawNr = extractToken(ps, "nrState=");
            if (!rawNr.isEmpty() && !rawNr.contains("*")) nrSt = rawNr;
            parts.add("endc=" + enDc + ",nrAvail=" + nrAv + ",dcRestr=" + dcRestr
                    + (!"?".equals(vops) ? ",vops=" + vops : "")
                    + (!"?".equals(nrSt) ? ",nrState=" + nrSt : ""));
            break;
        }
        System.out.println("REG_SS:" + phoneId + ":"
                + enDc + "|" + dcRestr + "|" + nrSt + "|" + vops + "|"
                + sanitizePipe(singleLine(joinList(parts, ", "))));
    }

    static String summarizePreciseDataStates(String s) {
        String[] pairs = s.split("Pair\\{");
        List<String> items = new ArrayList<>();
        for (int i = 1; i < pairs.length; i++) {
            String p = pairs[i];
            String apnName = "";
            Matcher am = Pattern.compile("\\[ApnSetting\\]\\s*([^,]+),\\s*\\d+,\\s*\\d+,\\s*([^,]+),").matcher(p);
            if (am.find()) {
                apnName = redactApnLabel(am.group(2).trim());
            }
            if (apnName.isEmpty()) apnName = "pdn" + i;
            String state = extractAfterColon(p, "}= state:");
            if (state.isEmpty()) state = extractAfterColon(p, "state:");
            String transport = extractAfterColon(p, "transport:");
            String netType = extractAfterColon(p, "network type:");
            String mtu = extractAfterColon(p, "MTU:");
            String fail = extractAfterColon(p, "fail cause:");

            int pcscfCount = -1;
            Matcher pm = Pattern.compile("PcscfAddresses:\\s*\\[([^\\]]*)\\]").matcher(p);
            if (pm.find()) {
                String inner = pm.group(1).trim();
                pcscfCount = inner.isEmpty() ? 0 : inner.split(",").length;
            }

            boolean isIms = "ims".equalsIgnoreCase(apnName) || p.toLowerCase(Locale.US).contains(", ims,");
            StringBuilder sb = new StringBuilder();
            sb.append(apnName).append('=').append(emptyDash(state));
            if (!transport.isEmpty()) sb.append('/').append(transport);
            if (!netType.isEmpty()) sb.append('(').append(netType).append(')');
            if (pcscfCount >= 0) sb.append(",pcscf=").append(pcscfCount);
            if (!mtu.isEmpty() && !"0".equals(mtu)) sb.append(",mtu=").append(mtu);
            if (!fail.isEmpty()) sb.append(",fail=").append(fail);
            if (isIms && "CONNECTED".equalsIgnoreCase(state) && pcscfCount == 0) {
                sb.append(" [WARN:empty-PCSCF]");
            }
            if (isIms && !fail.isEmpty() && !fail.startsWith("NONE") && !"0".equals(fail)) {
                sb.append(" [WARN:IMS-PDN-fail]");
            }
            items.add(sb.toString());
        }
        return joinList(items, " | ");
    }

    static List<String> extractImsPdnFailures(String pdnSummary) {
        List<String> causes = new ArrayList<>();
        if (pdnSummary == null || !pdnSummary.contains("[WARN:IMS-PDN-fail]")) {
            return causes;
        }
        String[] segments = pdnSummary.split("\\s*\\|\\s*");
        for (String seg : segments) {
            if (!seg.contains("[WARN:IMS-PDN-fail]")) continue;
            int failIdx = seg.indexOf(",fail=");
            if (failIdx < 0) continue;
            int start = failIdx + ",fail=".length();
            int warnIdx = seg.indexOf(" [WARN:", start);
            String cause = (warnIdx >= 0 ? seg.substring(start, warnIdx) : seg.substring(start)).trim();
            if (!cause.isEmpty() && !causes.contains(cause)) {
                causes.add(cause);
            }
        }
        return causes;
    }

    static String formatImsPdnFailureFinding(String simTag, String failCause) {
        String u = failCause.toUpperCase(Locale.US);
        if (u.contains("IWLAN_IKEV2_AUTH_FAILURE") || u.contains("(0X4001)") || "16385".equals(u)) {
            return simTag + ": Wi-Fi Calling (IWLAN) failed with " + failCause
                    + " — carrier ePDG rejected IKEv2/EAP-AKA authentication; "
                    + "VoWiFi is typically not activated on this subscriber line in carrier HSS/billing "
                    + "(check carrier USSD/app activation) or restricted in roaming";
        }
        if (u.contains("IWLAN_NO_APN_SUBSCRIPTION") || u.contains("IWLAN_AUTHORIZATION_REJECTED")
                || u.contains("IWLAN_NON_3GPP_ACCESS_TO_EPC_NOT_ALLOWED") || u.contains("IWLAN_USER_UNKNOWN")) {
            return simTag + ": Wi-Fi Calling (IWLAN) failed with " + failCause
                    + " — carrier HSS/AAA rejected VoWiFi subscription on this line "
                    + "(check carrier USSD/app VoWiFi activation)";
        }
        if (u.contains("IWLAN_IMEI_NOT_ACCEPTED") || u.contains("IWLAN_ILLEGAL_ME")) {
            return simTag + ": Wi-Fi Calling (IWLAN) failed with " + failCause
                    + " — carrier ePDG rejected this device IMEI (carrier VoWiFi device whitelist)";
        }
        if (u.contains("IWLAN_DNS_RESOLUTION")) {
            return simTag + ": Wi-Fi Calling (IWLAN) failed with " + failCause
                    + " — carrier ePDG hostname failed DNS lookup "
                    + "(carrier may not offer VoWiFi, or Private DNS / VPN / geo-DNS blocked ePDG)";
        }
        if (u.contains("IWLAN_IKEV2_MSG_TIMEOUT")) {
            return simTag + ": Wi-Fi Calling (IWLAN) failed with " + failCause
                    + " — carrier ePDG did not respond over UDP 500/4500 "
                    + "(Wi-Fi firewall/ISP/VPN may block IPsec, or carrier geo-blocks foreign IPs)";
        }
        if (u.contains("IWLAN_PLMN_NOT_ALLOWED") || u.contains("IWLAN_RAT_TYPE_NOT_ALLOWED")) {
            return simTag + ": Wi-Fi Calling (IWLAN) failed with " + failCause
                    + " — carrier ePDG disallows VoWiFi in the current network/roaming state";
        }
        if (u.startsWith("IWLAN_")) {
            return simTag + ": Wi-Fi Calling (IWLAN) PDN reported failure (" + failCause
                    + ") — carrier ePDG rejected or dropped the VoWiFi tunnel";
        }
        if (u.contains("SERVICE_OPTION_NOT_SUBSCRIBED")) {
            return simTag + ": IMS PDN failed with " + failCause
                    + " — VoLTE/IMS is not provisioned on this subscriber line in carrier HSS/billing "
                    + "(check carrier USSD/app activation)";
        }
        if (u.contains("MISSING_UNKNOWN_APN")) {
            return simTag + ": IMS PDN failed with " + failCause
                    + " — carrier network rejected the 'ims' APN";
        }
        if (u.contains("USER_AUTHENTICATION")) {
            return simTag + ": IMS PDN failed with " + failCause
                    + " — carrier network rejected IMS APN authentication";
        }
        if (u.contains("ONLY_IPV4_ALLOWED") || u.contains("ONLY_IPV6_ALLOWED")
                || u.contains("PDN_IPV4_CALL_DISALLOWED") || u.contains("PDN_IPV6_CALL_DISALLOWED")) {
            return simTag + ": IMS PDN failed with " + failCause
                    + " — IMS APN IP protocol mismatch with carrier PDN requirements";
        }
        return simTag + ": IMS PDN reported data failure (" + failCause + ")";
    }

    private static String extractAfterColon(String text, String label) {
        int idx = text.indexOf(label);
        if (idx < 0) return "";
        int start = idx + label.length();
        while (start < text.length() && text.charAt(start) == ' ') start++;
        int end = start;
        while (end < text.length()) {
            char c = text.charAt(end);
            if (c == ',' || c == '}' || c == ']' || c == '\n' || c == '\r'
                    || (c == ' ' && !label.equals("fail cause:"))) {
                break;
            }
            end++;
        }
        return text.substring(start, end).trim();
    }

    private static String summarizePhysicalChannels(String rawLine) {
        List<String> items = new ArrayList<>();
        Matcher m = PHYS_CHAN_ENTRY.matcher(rawLine);
        while (m.find()) {
            String block = m.group();
            String statusRaw = extractToken(block, "mConnectionStatus=");
            String role;
            if ("PrimaryServing".equalsIgnoreCase(statusRaw) || "PRIMARY_SERVING".equalsIgnoreCase(statusRaw) || "1".equals(statusRaw)) {
                role = "Primary";
            } else if ("SecondaryServing".equalsIgnoreCase(statusRaw) || "SECONDARY_SERVING".equalsIgnoreCase(statusRaw) || "2".equals(statusRaw)) {
                role = "Secondary";
            } else {
                continue;
            }
            String ratRaw = extractToken(block, "mNetworkType=");
            String rat;
            if ("NR".equalsIgnoreCase(ratRaw) || "20".equals(ratRaw)) {
                rat = "NR";
            } else if ("LTE".equalsIgnoreCase(ratRaw) || "13".equals(ratRaw)
                    || "LTE_CA".equalsIgnoreCase(ratRaw) || "19".equals(ratRaw)) {
                rat = "LTE";
            } else {
                rat = ratRaw;
            }
            int band = parsePositiveInt(extractToken(block, "mBand="));
            int dlKhz = parsePositiveInt(extractToken(block, "mCellBandwidthDownlinkKhz="));
            int ulKhz = parsePositiveInt(extractToken(block, "mCellBandwidthUplinkKhz="));
            StringBuilder sb = new StringBuilder();
            sb.append(role).append(' ').append(rat);
            if (band > 0) {
                sb.append(' ').append("NR".equals(rat) ? "n" : "B").append(band);
            }
            if (dlKhz > 0) {
                sb.append(" (DL ").append(formatMhz(dlKhz));
                if (ulKhz > 0) sb.append(" / UL ").append(formatMhz(ulKhz));
                sb.append(')');
            }
            // Deliberately omits mPhysicalCellId, mDownlinkChannelNumber, mUplinkChannelNumber & mContextIds
            String entry = sb.toString();
            if (!items.contains(entry)) items.add(entry);
        }
        return joinList(items, " + ");
    }

    private static String summarizeSignalStrength(String rawLine) {
        List<String> parts = new ArrayList<>();
        String rsrp = extractSignedIntAfter(rawLine, "rsrp=");
        String rsrq = extractSignedIntAfter(rawLine, "rsrq=");
        String rssnr = extractSignedIntAfter(rawLine, "rssnr=");
        String ssRsrp = extractSignedIntAfter(rawLine, "ssRsrp=");
        String ssSinr = extractSignedIntAfter(rawLine, "ssSinr=");
        if (isValidDbm(rsrp)) parts.add("LTE RSRP=" + rsrp + "dBm");
        if (isValidDbm(rsrq)) parts.add("RSRQ=" + rsrq + "dB");
        if (isValidSinr(rssnr)) parts.add("RSSNR=" + rssnr + "dB");
        if (isValidDbm(ssRsrp)) parts.add("NR ssRSRP=" + ssRsrp + "dBm");
        if (isValidSinr(ssSinr)) parts.add("ssSINR=" + ssSinr + "dB");
        return joinList(parts, ", ");
    }

    private static void emitSimPrivilegedState(int subId, int slot, String plmn) {
        ImsQueryTool.ensureTelephonyServiceManager();

        // 1. Live IMS registration + last unregister reason
        ImsQueryTool.RegState rs = ImsQueryTool.queryImsRegistration(subId, slot);
        System.out.println("SIM_IMS:" + subId + ":" + rs.registered
                + "|" + sanitizePipe(rs.tech)
                + "|" + sanitizePipe(redactRawLog(rs.unregReason)));

        // 2. Full unfiltered CarrierConfig
        PersistableBundle cfg = readFullCarrierConfig(subId);
        if (cfg != null) {
            System.out.println("SIM_CFG:" + subId + ":" + ImsQueryTool.encodeEffectiveConfig(subId, cfg));
            boolean foreignVvb = cfg.get("vvb2060_config_version") != null;
            System.out.println("SIM_FOREIGN:" + subId + ":" + (foreignVvb ? "1" : "0"));
            System.out.println("SIM_CFGDETAIL:" + subId + ":" + formatCarrierConfigDetails(cfg));
        }

        // 3. ImsMmTelManager + ProvisioningManager + AUTO_DATA_SWITCH
        emitMmtelAndProvisioning(subId);

        // 4. Radio Access Family, AllowedNetworkTypes & ServiceState (EN-DC / NR state / serving band)
        emitRadioAndServiceState(subId, slot);

        // 5. Sanitized APN rows & preferred APN ID
        emitSanitizedApns(subId, plmn);
    }

    private static PersistableBundle readFullCarrierConfig(int subId) {
        if (subId <= 0 || subId == Integer.MAX_VALUE) return null;
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "carrier_config");
            if (b == null) return null;
            Object loader = Class.forName("com.android.internal.telephony.ICarrierConfigLoader$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> cls = Class.forName("com.android.internal.telephony.ICarrierConfigLoader");
            try {
                Method m = cls.getMethod("getConfigForSubIdWithFeature",
                        int.class, String.class, String.class);
                Object res = m.invoke(loader, subId, SHELL_PKG, null);
                if (res instanceof PersistableBundle) return (PersistableBundle) res;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable ignored) {}
            try {
                Method m = cls.getMethod("getConfigForSubId", int.class, String.class);
                Object res = m.invoke(loader, subId, SHELL_PKG);
                if (res instanceof PersistableBundle) return (PersistableBundle) res;
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
        return ImsQueryTool.readEffectiveCarrierConfig(subId);
    }

    private static String formatCarrierConfigDetails(PersistableBundle b) {
        List<String> kv = new ArrayList<>();
        String ccVer = singleLine(b.getString("carrier_config_version_string", ""));
        kv.add("ccVer=" + emptyDash(ccVer));
        int tunerVer = b.getInt(Config.CONFIG_VERSION_KEY, 0);
        if (tunerVer > 0) {
            kv.add("tunerVer=" + tunerVer + "(sub=" + b.getInt(Config.CONFIG_SUB_ID_KEY, 0)
                    + ",inGoogle=" + b.getBoolean(Config.CONFIG_IN_GOOGLE_KEY, false) + ")");
        }
        int[] nrAvail = b.getIntArray("carrier_nr_availabilities_int_array");
        kv.add("nrAvail=" + formatIntArray(nrAvail));
        kv.add("saDisablePolicy=" + b.getInt("ims.sa_disable_policy_int", -1));
        kv.add("5gIcon=" + emptyDash(singleLine(b.getString("5g_icon_configuration_string", ""))));
        kv.add("nrAdvBwKhz=" + b.getInt("nr_advanced_threshold_bandwidth_khz_int", 0));
        kv.add("nrAdvSaIcon=" + b.getBoolean("nr_advanced_sa_icon_supported_bool", false));
        int[] nrBands = b.getIntArray("additional_nr_advanced_bands_int_array");
        kv.add("nrAdvBandsCount=" + (nrBands != null ? nrBands.length : 0));
        kv.add("ussdMethod=" + b.getInt("carrier_ussd_method_int", -1));
        kv.add("wfcSpnIdx=" + b.getInt("wfc_spn_format_idx_int", -1));
        kv.add("wfcWifiOnly=" + b.getBoolean("carrier_wfc_supports_wifi_only_bool", false));
        kv.add("sipMtu=" + b.getInt("ims.ipv4_sip_mtu_size_cellular_int", 0));
        String ua = singleLine(b.getString("ims.ims_user_agent_string", ""));
        if (!ua.isEmpty()) {
            kv.add("ua=\"" + redactRawLog(ua) + "\"");
        }
        PersistableBundle ut = b.getPersistableBundle("imsss");
        String utFqdn = singleLine(b.getString("imsss.ut_as_server_fqdn_string",
                ut != null ? ut.getString("imsss.ut_as_server_fqdn_string", "") : ""));
        if (!utFqdn.isEmpty()) {
            int utPort = b.getInt("imsss.ut_as_server_port_int",
                    ut != null ? ut.getInt("imsss.ut_as_server_port_int", 0) : 0);
            kv.add("xcap=" + redactDomainIfPersonal(utFqdn) + (utPort > 0 ? ":" + utPort : ""));
        }
        PersistableBundle iwlan = b.getPersistableBundle("iwlan");
        String epdg = singleLine(b.getString("iwlan.epdg_static_address_string",
                iwlan != null ? iwlan.getString("iwlan.epdg_static_address_string", "") : ""));
        if (!epdg.isEmpty()) {
            kv.add("epdg=" + redactEpdgEndpoint(epdg));
        }
        if (b.containsKey(Config.KEY_SHANNON_BLOCK_TIMER_INVALID_PCSCF_MS)) {
            kv.add("shannonPcscfTimerMs=" + b.getInt(Config.KEY_SHANNON_BLOCK_TIMER_INVALID_PCSCF_MS, -1));
        }
        return singleLine(joinList(kv, ", "));
    }

    private static void emitMmtelAndProvisioning(int subId) {
        String volteEn = "?";
        String wfcEn = "?";
        String wfcMode = "?";
        String wfcRoamEn = "?";
        String vtEn = "?";
        String crossEn = "?";
        String vonrEn = "?";
        String optIn = "?";
        String autoSwitch = "?";

        try {
            Class<?> mmTelClass = Class.forName("android.telephony.ims.ImsMmTelManager");
            Object mmTel = mmTelClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (mmTel != null) {
                volteEn = invokeBoolStr(mmTel, "isAdvancedCallingSettingEnabled");
                wfcEn = invokeBoolStr(mmTel, "isVoWiFiSettingEnabled");
                wfcRoamEn = invokeBoolStr(mmTel, "isVoWiFiRoamingSettingEnabled");
                vtEn = invokeBoolStr(mmTel, "isVtSettingEnabled");
                crossEn = invokeBoolStr(mmTel, "isCrossSimCallingEnabled");
                vonrEn = invokeBoolStr(mmTel, "isVoNrEnabled");
                try {
                    Object m = mmTelClass.getMethod("getVoWiFiModeSetting").invoke(mmTel);
                    if (m instanceof Integer) {
                        int mv = (Integer) m;
                        wfcMode = mv == 0 ? "WIFI_ONLY(0)"
                                : (mv == 1 ? "CELLULAR_PREFERRED(1)"
                                : (mv == 2 ? "WIFI_PREFERRED(2)" : String.valueOf(mv)));
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}

        try {
            Class<?> pmClass = Class.forName("android.telephony.ims.ProvisioningManager");
            Object pm = pmClass.getMethod("createForSubscriptionId", int.class).invoke(null, subId);
            if (pm != null) {
                int keyOptIn = 68;
                try {
                    keyOptIn = pmClass.getField("KEY_VOIMS_OPT_IN_STATUS").getInt(null);
                } catch (Throwable ignored) {}
                Object v = pmClass.getMethod("getProvisioningIntValue", int.class).invoke(pm, keyOptIn);
                if (v instanceof Integer) optIn = String.valueOf(v);
            }
        } catch (Throwable ignored) {}

        Object phone = getITelephony();
        if (phone != null) {
            try {
                Method m = phone.getClass().getMethod("isMobileDataPolicyEnabled", int.class, int.class);
                Object v = m.invoke(phone, subId, POLICY_AUTO_DATA_SWITCH);
                if (v instanceof Boolean) autoSwitch = String.valueOf(v);
            } catch (Throwable ignored) {}
        }

        System.out.println("SIM_MMTEL:" + subId + ":"
                + volteEn + "|" + wfcEn + "|" + autoSwitch + "|"
                + "volteSetting=" + volteEn
                + ", wfcSetting=" + wfcEn
                + ", wfcMode=" + wfcMode
                + ", wfcRoam=" + wfcRoamEn
                + ", vtSetting=" + vtEn
                + ", crossSimSetting=" + crossEn
                + ", vonrSetting=" + vonrEn
                + ", voimsOptIn=" + optIn
                + ", autoDataSwitch=" + autoSwitch);
    }

    private static void emitRadioAndServiceState(int subId, int slot) {
        Object phone = getITelephony();
        String rafHasNr = "?";
        String userAllowsNr = "?";
        List<String> nrBlockers = new ArrayList<>();
        List<String> summary = new ArrayList<>();

        if (phone != null) {
            // RadioAccessFamily on slot
            if (slot >= 0) {
                try {
                    Long raf = invokePhoneLong(phone, "getRadioAccessFamily", slot);
                    if (raf != null && raf > 0) {
                        boolean hasNr = (raf & NR_BITMASK) != 0L;
                        rafHasNr = String.valueOf(hasNr);
                        summary.add("hwNr=" + hasNr);
                    }
                } catch (Throwable ignored) {}
            }

            // AllowedNetworkTypes bitmasks (USER=0, POWER=1, CARRIER=2, ENABLE_2G=3)
            Long userMask = queryAllowedNetMask(phone, subId, TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER);
            if (userMask != null) {
                boolean nrOk = (userMask & NR_BITMASK) != 0L;
                userAllowsNr = String.valueOf(nrOk);
                summary.add("userAllowsNr=" + nrOk + "(0x" + Long.toHexString(userMask) + ")");
            }
            checkMaskBlocker(phone, subId, TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER, "CARRIER", nrBlockers);
            checkMaskBlocker(phone, subId, REASON_POWER, "POWER/BatterySaver", nrBlockers);
            checkMaskBlocker(phone, subId, REASON_ENABLE_2G, "ENABLE_2G", nrBlockers);
            if (!nrBlockers.isEmpty()) {
                summary.add("nrMaskedBy=[" + joinList(nrBlockers, ",") + "]");
            }
        }

        // ServiceState & PS NetworkRegistrationInfo
        String nrStateStr = "?";
        String enDcStr = "?";
        String nrAvailStr = "?";
        String dcRestrStr = "?";
        ServiceState ss = queryServiceState(phone, subId, slot);
        if (ss != null) {
            summary.add("voiceReg=" + regStateLabel(ss.getState()));
            summary.add("roaming=" + ss.getRoaming());
            List<NetworkRegistrationInfo> regs = ss.getNetworkRegistrationInfoList();
            if (regs != null) {
                NetworkRegistrationInfo psWwan = null;
                NetworkRegistrationInfo csWwan = null;
                NetworkRegistrationInfo wlan = null;
                for (NetworkRegistrationInfo nri : regs) {
                    if (nri == null) continue;
                    if (nri.getTransportType() == AccessNetworkConstants.TRANSPORT_TYPE_WLAN && nri.isRegistered()) {
                        wlan = nri;
                    } else if (nri.getTransportType() == AccessNetworkConstants.TRANSPORT_TYPE_WWAN) {
                        if ((nri.getDomain() & NetworkRegistrationInfo.DOMAIN_PS) != 0) {
                            if (psWwan == null || nri.isRegistered()) psWwan = nri;
                        } else if ((nri.getDomain() & NetworkRegistrationInfo.DOMAIN_CS) != 0) {
                            if (csWwan == null || nri.isRegistered()) csWwan = nri;
                        }
                    }
                }
                if (csWwan != null) {
                    summary.add("csRat=" + netTypeName(csWwan.getAccessNetworkTechnology()));
                }
                if (psWwan != null) {
                    String psRat = netTypeName(psWwan.getAccessNetworkTechnology());
                    String band = resolveSafeCellBand(psWwan.getCellIdentity());
                    summary.add("psRat=" + psRat + (band.isEmpty() ? "" : "(" + band + ")")
                            + (psWwan.isRegistered() ? "" : "[unreg]"));
                    String rawNri = String.valueOf(psWwan);
                    nrStateStr = readNrState(psWwan, rawNri);
                    enDcStr = extractBoolToken(rawNri, "isEnDcAvailable");
                    nrAvailStr = extractBoolToken(rawNri, "isNrAvailable");
                    dcRestrStr = extractBoolToken(rawNri, "isDcNrRestricted");
                    summary.add("nrState=" + nrStateStr);
                    if (!"?".equals(enDcStr) || !"?".equals(nrAvailStr) || !"?".equals(dcRestrStr)) {
                        summary.add("endcAvail=" + enDcStr + ",nrAvail=" + nrAvailStr + ",dcNrRestricted=" + dcRestrStr);
                    }
                }
                if (wlan != null) {
                    summary.add("iwlanReg=true");
                }
            }
        }

        System.out.println("SIM_RADIO:" + subId + ":"
                + rafHasNr + "|" + userAllowsNr + "|" + sanitizePipe(joinList(nrBlockers, ", "))
                + "|" + nrStateStr + "|" + enDcStr + "|" + dcRestrStr
                + "|" + sanitizePipe(joinList(summary, ", ")));
    }

    private static void emitSanitizedApns(int subId, String plmn) {
        String prefId = "";
        List<String> prefRows = runCmdLines(new String[] {
                "content", "query", "--uri", "content://telephony/carriers/preferapn/subId/" + subId
        }, 2500, 20);
        for (String r : prefRows) {
            if (r.startsWith("Row:")) {
                Map<String, String> m = parseContentRow(r);
                String id = m.get("_id");
                if (id != null && !id.isEmpty()) {
                    prefId = id;
                    break;
                }
            }
        }

        // Prefer MVNO-aware sim_apn_list/filtered/subId/<subId>, falling back to numeric='<plmn>'
        List<String> rows = runCmdLines(new String[] {
                "content", "query", "--uri",
                "content://telephony/carriers/sim_apn_list/filtered/subId/" + subId
        }, 3000, 80);
        boolean hasValidRow = false;
        for (String r : rows) {
            if (r.startsWith("Row:")) {
                hasValidRow = true;
                break;
            }
        }
        if (!hasValidRow && plmn != null && plmn.matches("^\\d{5,6}$")) {
            rows = runCmdLines(new String[] {
                    "content", "query", "--uri", "content://telephony/carriers",
                    "--where", "numeric='" + plmn + "'"
            }, 3000, 80);
            for (String r : rows) {
                if (r.startsWith("Row:")) {
                    hasValidRow = true;
                    break;
                }
            }
        }

        boolean queryError = false;
        for (String r : rows) {
            if (r.contains("Error while accessing provider") || r.contains("SecurityException")) {
                queryError = true;
            }
        }
        if (queryError && !hasValidRow) {
            System.out.println("SIM_APN_ERR:" + subId + ":1");
            return;
        }

        int emitted = 0;
        for (String r : rows) {
            if (!r.startsWith("Row:") || emitted >= 25) continue;
            Map<String, String> m = parseContentRow(r);
            String formatted = formatSanitizedApnFields(
                    prefId,
                    safeVal(m.get("_id")),
                    safeVal(m.get("name")),
                    safeVal(m.get("apn")),
                    safeVal(m.get("type")),
                    safeVal(m.get("protocol")),
                    safeVal(m.get("roaming_protocol")),
                    safeVal(m.get("network_type_bitmask")),
                    safeVal(m.get("bearer_bitmask")),
                    safeVal(m.get("mtu")),
                    safeVal(m.get("mtu_v4")),
                    safeVal(m.get("mtu_v6")),
                    safeVal(m.get("carrier_enabled")),
                    safeVal(m.get("edited")),
                    safeVal(m.get("user")));
            System.out.println("SIM_APN:" + subId + ":" + formatted);
            emitted++;
        }
    }

    private static List<String> querySanitizedApnsInProcess(Context ctx, int subId, int slot, String plmn) {
        List<String> out = new ArrayList<>();
        if (ctx == null || subId <= 0) return out;
        try {
            android.content.ContentResolver cr = ctx.getContentResolver();
            String prefId = "";
            try (android.database.Cursor pc = cr.query(
                    android.net.Uri.parse("content://telephony/carriers/preferapn/subId/" + subId),
                    new String[] { "_id" }, null, null, null)) {
                if (pc != null && pc.moveToFirst()) {
                    prefId = safeVal(pc.getString(0));
                }
            } catch (Throwable ignored) {}

            android.net.Uri[] uris = new android.net.Uri[] {
                    android.net.Uri.parse("content://telephony/carriers/sim_apn_list/filtered/subId/" + subId),
                    android.net.Uri.withAppendedPath(android.provider.Telephony.Carriers.SIM_APN_URI, String.valueOf(subId))
            };
            boolean found = false;
            for (android.net.Uri u : uris) {
                if (found) break;
                try (android.database.Cursor c = cr.query(u, null, null, null, "_id ASC")) {
                    if (c != null && c.getCount() > 0) {
                        found = true;
                        appendCursorApns(c, prefId, out);
                    }
                } catch (Throwable ignored) {}
            }
            if (!found && plmn != null && plmn.matches("^\\d{5,6}$")) {
                try (android.database.Cursor c = cr.query(
                        android.net.Uri.parse("content://telephony/carriers"),
                        null, "numeric=?", new String[] { plmn }, "_id ASC")) {
                    if (c != null && c.getCount() > 0) {
                        appendCursorApns(c, prefId, out);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static void appendCursorApns(android.database.Cursor c, String prefId, List<String> out) {
        while (c.moveToNext() && out.size() < 25) {
            int editedVal = cursorInt(c, "edited", 0);
            if (editedVal == 2 || editedVal == 3 || editedVal == 5 || editedVal == 6) continue;
            out.add(formatSanitizedApnFields(
                    prefId,
                    cursorStr(c, "_id"),
                    cursorStr(c, "name"),
                    cursorStr(c, "apn"),
                    cursorStr(c, "type"),
                    cursorStr(c, "protocol"),
                    cursorStr(c, "roaming_protocol"),
                    cursorStr(c, "network_type_bitmask"),
                    cursorStr(c, "bearer_bitmask"),
                    cursorStr(c, "mtu"),
                    cursorStr(c, "mtu_v4"),
                    cursorStr(c, "mtu_v6"),
                    cursorStr(c, "carrier_enabled"),
                    cursorStr(c, "edited"),
                    cursorStr(c, "user")));
        }
    }

    private static String cursorStr(android.database.Cursor c, String col) {
        int idx = c.getColumnIndex(col);
        if (idx < 0 || c.isNull(idx)) return "";
        String v = c.getString(idx);
        return v == null ? "" : v;
    }

    private static int cursorInt(android.database.Cursor c, String col, int def) {
        int idx = c.getColumnIndex(col);
        if (idx < 0 || c.isNull(idx)) return def;
        try { return c.getInt(idx); } catch (Throwable ignored) { return def; }
    }

    private static String formatSanitizedApnFields(
            String prefId, String id, String rawName, String rawApn, String type,
            String proto, String roamProto, String netMaskStr, String bearerMaskStr,
            String mtu, String mtu4, String mtu6, String enabled, String edited, String user) {
        String name = redactApnLabel(rawName);
        String apn = redactApnLabel(rawApn);
        boolean hasAuth = !user.isEmpty() && !"NULL".equalsIgnoreCase(user);

        long netMask = parseLongSafe(netMaskStr, 0L);
        long bearerMask = parseLongSafe(bearerMaskStr, 0L);
        String lowerType = type.toLowerCase(Locale.US);
        boolean hasImsInType = lowerType.contains("ims") || "*".equals(lowerType.trim());
        boolean isDedicatedIms = lowerType.contains("ims") && !lowerType.contains("default");
        boolean legacyOnIms = isDedicatedIms && netMask > 0 && (netMask & LEGACY_2G_3G_MASK) != 0L;
        boolean missingIwlanOnIms = hasImsInType
                && ((netMask > 0 && (netMask & IWLAN_BITMASK) == 0L)
                    || (bearerMask > 0 && (bearerMask & IWLAN_BITMASK) == 0L));

        StringBuilder sb = new StringBuilder();
        if (!prefId.isEmpty() && prefId.equals(id)) {
            sb.append("[PREFERRED] ");
        }
        sb.append("apn=\"").append(apn).append("\"")
                .append(" (name=\"").append(name).append("\")")
                .append(", type=").append(emptyDash(type))
                .append(", proto=").append(emptyDash(proto)).append('/').append(emptyDash(roamProto))
                .append(", netMask=").append(emptyDash(netMaskStr))
                .append(", bearerMask=").append(emptyDash(bearerMaskStr))
                .append(", mtu=").append(emptyDash(mtu));
        if (!mtu4.isEmpty() && !"0".equals(mtu4) && !"NULL".equalsIgnoreCase(mtu4)) {
            sb.append("/v4=").append(mtu4);
        }
        if (!mtu6.isEmpty() && !"0".equals(mtu6) && !"NULL".equalsIgnoreCase(mtu6)) {
            sb.append("/v6=").append(mtu6);
        }
        sb.append(", enabled=").append(emptyDash(enabled))
                .append(", edited=").append(emptyDash(edited));
        if (hasAuth) sb.append(", auth=present(redacted)");
        if (missingIwlanOnIms) sb.append(" [no-IWLAN-bitmask]");
        if (legacyOnIms) sb.append(" [WARN:2G/3G-bitmask-on-IMS]");
        return sb.toString();
    }

    private static void emitSanitizedLogDigest() {
        List<String> raw = runCmdLines(new String[] {
                "logcat", "-b", "radio,main", "-d", "-t", "700"
        }, 3000, 800);
        List<String> matched = new ArrayList<>();
        String prevNormalized = "";
        for (String line : raw) {
            if (line == null || line.isEmpty() || line.startsWith("---------")) continue;
            if (!RADIO_LOG_FILTER.matcher(line).find()) continue;
            String clean = redactRawLog(line.trim());
            if (clean.length() > 240) {
                clean = clean.substring(0, 240) + "...";
            }
            // Collapse adjacent duplicate messages (ignoring timestamp prefix)
            String body = clean.length() > 19 ? clean.substring(19).trim() : clean;
            if (body.equals(prevNormalized)) continue;
            prevNormalized = body;
            matched.add(clean);
        }
        int start = Math.max(0, matched.size() - 35);
        for (int i = start; i < matched.size(); i++) {
            System.out.println("LOG:" + matched.get(i));
        }
    }

    // =========================================================================
    // In-App Helper Execution & Parsing
    // =========================================================================

    private static final class SimPrivData {
        boolean imsRegistered;
        String imsTech = "";
        String imsUnregReason = "";
        ImsQueryTool.SlotStatus effStatus;
        boolean foreignVvbMarker;
        String cfgDetails = "";
        String mmtelVolteEnabled = "?";
        String mmtelWfcEnabled = "?";
        String autoDataSwitch = "?";
        String mmtelSummary = "";
        String rafHasNr = "?";
        String userAllowsNr = "?";
        String otherNrBlockers = "";
        String nrState = "?";
        String enDcAvailable = "?";
        String dcNrRestricted = "?";
        String radioSummary = "";
        boolean apnQueryFailed;
        final List<String> apnLines = new ArrayList<>();
    }

    private static final class PrivilegedSnapshot {
        boolean ok;
        String wifiCountry = "";
        final Map<String, String> pkgStates = new HashMap<>();
        final Map<Integer, String> regSsBySlot = new HashMap<>();
        final Map<Integer, String> enDcBySlot = new HashMap<>();
        final Map<Integer, String> dcRestrBySlot = new HashMap<>();
        final Map<Integer, String> nrStateBySlot = new HashMap<>();
        final Map<Integer, String> vopsBySlot = new HashMap<>();
        final Map<Integer, String> pdnBySlot = new HashMap<>();
        final Map<Integer, String> callDiscBySlot = new HashMap<>();
        final Map<Integer, String> displayBySlot = new HashMap<>();
        final Map<Integer, String> signalBySlot = new HashMap<>();
        final Map<Integer, String> physBySlot = new HashMap<>();
        final Map<Integer, SimPrivData> sims = new HashMap<>();
        final List<String> logLines = new ArrayList<>();

        SimPrivData getOrCreateSim(int subId) {
            SimPrivData d = sims.get(subId);
            if (d == null) {
                d = new SimPrivData();
                sims.put(subId, d);
            }
            return d;
        }
    }

    private static PrivilegedSnapshot runPrivilegedHelper(Context ctx, List<SubscriptionInfo> subs) throws Exception {
        String apk = ctx.getApplicationInfo().sourceDir;
        if (apk == null || apk.isEmpty()) {
            throw new IllegalStateException("APK sourceDir unavailable");
        }
        StringBuilder cmd = new StringBuilder();
        cmd.append("CLASSPATH='").append(apk.replace("'", "'\\''"))
                .append("' app_process /system/bin ").append(DiagnosticsCollector.class.getName());
        if (subs != null) {
            for (SubscriptionInfo si : subs) {
                int subId = si.getSubscriptionId();
                int slot = ImsQueryTool.resolveSlot(ctx, subId, si.getSimSlotIndex());
                String plmn = CarrierDb.resolvePlmn(ctx, si);
                String safePlmn = (plmn != null && plmn.matches("^\\d{5,6}$")) ? plmn : "";
                cmd.append(' ').append(subId).append(':').append(slot).append(':').append(safePlmn);
            }
        }
        Adb.Out out = Adb.exec(ctx, cmd.toString());
        PrivilegedSnapshot snap = new PrivilegedSnapshot();
        if (out == null || out.text == null) return snap;

        for (String raw : out.text.split("\n")) {
            String s = raw.trim();
            if (s.isEmpty()) continue;
            if (s.startsWith("DIAG_OK:")) {
                snap.ok = true;
            } else if (s.startsWith("WIFI_CC:")) {
                snap.wifiCountry = s.substring(8).trim();
            } else if (s.startsWith("PKG:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) snap.pkgStates.put(p[1], p[2]);
            } else if (s.startsWith("REG_SS:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int slot = parseIntSafe(p[1], -1);
                    String[] f = p[2].split("\\|", 5);
                    if (slot >= 0 && f.length == 5) {
                        snap.enDcBySlot.put(slot, f[0]);
                        snap.dcRestrBySlot.put(slot, f[1]);
                        snap.nrStateBySlot.put(slot, f[2]);
                        snap.vopsBySlot.put(slot, f[3]);
                        snap.regSsBySlot.put(slot, f[4]);
                    }
                }
            } else if (s.startsWith("PDN:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int slot = parseIntSafe(p[1], -1);
                    if (slot >= 0) snap.pdnBySlot.put(slot, p[2]);
                }
            } else if (s.startsWith("CALL_DISC:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int slot = parseIntSafe(p[1], -1);
                    if (slot >= 0) snap.callDiscBySlot.put(slot, p[2]);
                }
            } else if (s.startsWith("DISP:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int slot = parseIntSafe(p[1], -1);
                    if (slot >= 0) snap.displayBySlot.put(slot, p[2]);
                }
            } else if (s.startsWith("SIG:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int slot = parseIntSafe(p[1], -1);
                    if (slot >= 0) snap.signalBySlot.put(slot, p[2]);
                }
            } else if (s.startsWith("PHYS:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int slot = parseIntSafe(p[1], -1);
                    if (slot >= 0) snap.physBySlot.put(slot, p[2]);
                }
            } else if (s.startsWith("SIM_IMS:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int subId = parseIntSafe(p[1], -1);
                    if (subId > 0) {
                        SimPrivData sd = snap.getOrCreateSim(subId);
                        String[] f = p[2].split("\\|", 3);
                        sd.imsRegistered = f.length > 0 && "true".equals(f[0]);
                        sd.imsTech = f.length > 1 ? f[1] : "";
                        sd.imsUnregReason = f.length > 2 ? f[2] : "";
                    }
                }
            } else if (s.startsWith("SIM_CFG:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int subId = parseIntSafe(p[1], -1);
                    if (subId > 0) {
                        SimPrivData sd = snap.getOrCreateSim(subId);
                        sd.effStatus = ImsQueryTool.SlotStatus.parse(sd.imsRegistered, sd.imsTech, p[2]);
                    }
                }
            } else if (s.startsWith("SIM_FOREIGN:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int subId = parseIntSafe(p[1], -1);
                    if (subId > 0) snap.getOrCreateSim(subId).foreignVvbMarker = "1".equals(p[2]);
                }
            } else if (s.startsWith("SIM_CFGDETAIL:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int subId = parseIntSafe(p[1], -1);
                    if (subId > 0) snap.getOrCreateSim(subId).cfgDetails = p[2];
                }
            } else if (s.startsWith("SIM_MMTEL:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int subId = parseIntSafe(p[1], -1);
                    if (subId > 0) {
                        SimPrivData sd = snap.getOrCreateSim(subId);
                        String[] f = p[2].split("\\|", 4);
                        if (f.length == 4) {
                            sd.mmtelVolteEnabled = f[0];
                            sd.mmtelWfcEnabled = f[1];
                            sd.autoDataSwitch = f[2];
                            sd.mmtelSummary = f[3];
                        }
                    }
                }
            } else if (s.startsWith("SIM_RADIO:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int subId = parseIntSafe(p[1], -1);
                    if (subId > 0) {
                        SimPrivData sd = snap.getOrCreateSim(subId);
                        String[] f = p[2].split("\\|", 7);
                        if (f.length == 7) {
                            sd.rafHasNr = f[0];
                            sd.userAllowsNr = f[1];
                            sd.otherNrBlockers = f[2];
                            sd.nrState = f[3];
                            sd.enDcAvailable = f[4];
                            sd.dcNrRestricted = f[5];
                            sd.radioSummary = f[6];
                        }
                    }
                }
            } else if (s.startsWith("SIM_APN:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int subId = parseIntSafe(p[1], -1);
                    if (subId > 0) snap.getOrCreateSim(subId).apnLines.add(p[2]);
                }
            } else if (s.startsWith("SIM_APN_ERR:")) {
                String[] p = s.split(":", 3);
                if (p.length == 3) {
                    int subId = parseIntSafe(p[1], -1);
                    if (subId > 0) snap.getOrCreateSim(subId).apnQueryFailed = true;
                }
            } else if (s.startsWith("LOG:")) {
                snap.logLines.add(redactRawLog(s.substring(4)));
            }
        }
        return snap;
    }

    // =========================================================================
    // PII Redaction & Safe Formatting Utilities
    // =========================================================================

    /**
     * Strictly redacts subscriber identifiers (IMSI, ICCID, IMEI, MSISDN), cell tower location
     * fields (CellID, PCI, TAC, LAC, EARFCN/NRARFCN), Wi-Fi SSID/BSSID/MACs, SIP/tel URIs, and
     * non-loopback IPv4/IPv6 addresses from raw system/log lines.
     */
    public static String redactRawLog(String input) {
        if (input == null || input.isEmpty()) return "";
        String s = SENSITIVE_KV.matcher(input).replaceAll("$1=[redacted]");
        s = SIP_TEL_URI.matcher(s).replaceAll("$1:[redacted]");
        s = EMAIL_ADDR.matcher(s).replaceAll("[redacted-email]");
        s = UUID_TOKEN.matcher(s).replaceAll("[redacted-uuid]");
        s = MAC_ADDR.matcher(s).replaceAll("[redacted-mac]");
        s = replaceNonLoopbackIpv4(s);
        s = replaceNonLoopbackIpv6(s);
        s = HEX_TOKEN.matcher(s).replaceAll("[redacted-hex]");
        s = LONG_SUBSCRIBER_NUM.matcher(s).replaceAll("[redacted-id]");
        return s;
    }

    private static String replaceNonLoopbackIpv4(String s) {
        Matcher m = IPV4_ADDR.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String ip = m.group();
            if ("127.0.0.1".equals(ip) || "0.0.0.0".equals(ip)) {
                m.appendReplacement(sb, Matcher.quoteReplacement(ip));
            } else {
                m.appendReplacement(sb, "[redacted-ip]");
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String replaceNonLoopbackIpv6(String s) {
        Matcher m = IPV6_ADDR.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String ip = m.group();
            if ("::1".equals(ip) || "::".equals(ip)) {
                m.appendReplacement(sb, Matcher.quoteReplacement(ip));
            } else {
                m.appendReplacement(sb, "[redacted-ip]");
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String sanitizeCarrierDisplayName(CharSequence raw) {
        if (raw == null) return "—";
        String s = raw.toString().trim();
        if (s.isEmpty()) return "—";
        // Users sometimes rename their SIM card label to their own phone number
        return redactRawLog(s);
    }

    private static String redactApnLabel(String raw) {
        if (raw == null || raw.isEmpty() || "NULL".equalsIgnoreCase(raw)) return "";
        String s = raw.trim();
        if (s.contains("@")) {
            int at = s.indexOf('@');
            s = "[redacted]@" + s.substring(at + 1);
        }
        return redactRawLog(s);
    }

    private static String redactEpdgEndpoint(String epdg) {
        if (epdg == null || epdg.isEmpty()) return "";
        // Carrier ePDG FQDNs (epdg.epc.mncXXX.mccYYY.pub.3gppnetwork.org) are public carrier
        // endpoints, whereas static raw IPv4/IPv6 addresses are noted without exposing custom IPs
        if (IPV4_ADDR.matcher(epdg).matches() || IPV6_ADDR.matcher(epdg).matches()) {
            return "[static-ip]";
        }
        return redactDomainIfPersonal(epdg);
    }

    private static String redactDomainIfPersonal(String host) {
        if (host == null) return "";
        String h = host.trim().toLowerCase(Locale.US);
        if (h.isEmpty()) return "";
        if (PUBLIC_DNS_HOSTS.contains(h)
                || h.endsWith(".3gppnetwork.org")
                || h.endsWith(".ims.mnc")
                || h.startsWith("epdg.")) {
            return h;
        }
        // Mask personal profile prefixes on NextDNS / AdGuard / ControlD (e.g. abc123.dns.nextdns.io)
        String[] labels = h.split("\\.");
        if (labels.length >= 3 && (h.endsWith(".nextdns.io")
                || h.endsWith(".adguard-dns.com")
                || h.endsWith(".controld.com")
                || h.endsWith(".cleanbrowsing.org")
                || h.endsWith(".rethinkdns.com"))) {
            StringBuilder sb = new StringBuilder("[id]");
            for (int i = 1; i < labels.length; i++) {
                sb.append('.').append(labels[i]);
            }
            return sb.toString();
        }
        // Redact any personal / self-hosted domain name completely (GDPR Art. 4(1) indirect identifier)
        return "[custom-redacted-fqdn]";
    }

    private static String sanitizeEndpointUrl(String url) {
        if (url == null || url.isEmpty()) return "—";
        for (CaptivePortalHelper.Preset p : CaptivePortalHelper.PRESETS) {
            if (url.equalsIgnoreCase(p.httpUrl) || url.equalsIgnoreCase(p.httpsUrl)) {
                return url;
            }
        }
        if (url.equalsIgnoreCase(CaptivePortalHelper.DEFAULT_GOOGLE_HTTP)
                || url.equalsIgnoreCase(CaptivePortalHelper.DEFAULT_GOOGLE_HTTPS)) {
            return url;
        }
        String host = CaptivePortalHelper.extractHost(url);
        String scheme = url.toLowerCase(Locale.US).startsWith("https:") ? "https://" : "http://";
        return scheme + redactDomainIfPersonal(host) + "/...";
    }

    // =========================================================================
    // Device, Network, ROM & Telephony Helpers
    // =========================================================================

    private static final class NetSnapshot {
        final boolean wifiActive;
        final boolean vpnActive;
        final boolean validated;
        final boolean captivePortal;
        final String summary;

        NetSnapshot(boolean wifiActive, boolean vpnActive, boolean validated,
                    boolean captivePortal, String summary) {
            this.wifiActive = wifiActive;
            this.vpnActive = vpnActive;
            this.validated = validated;
            this.captivePortal = captivePortal;
            this.summary = summary;
        }
    }

    private static NetSnapshot readNetworkSnapshot(Context ctx) {
        try {
            ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
            if (cm == null) return new NetSnapshot(false, false, false, false, "ConnectivityManager unavailable");
            Network active = cm.getActiveNetwork();
            if (active == null) return new NetSnapshot(false, false, false, false, "none (offline)");
            NetworkCapabilities nc = cm.getNetworkCapabilities(active);
            if (nc == null) return new NetSnapshot(false, false, false, false, "active (no capabilities)");
            boolean wifi = nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            boolean cell = nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
            boolean vpn = nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
            boolean eth = nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
            // Also check all networks in case VPN is a separate overlay network
            if (!vpn) {
                try {
                    for (Network n : cm.getAllNetworks()) {
                        NetworkCapabilities c = cm.getNetworkCapabilities(n);
                        if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                            vpn = true;
                            break;
                        }
                    }
                } catch (Throwable ignored) {}
            }
            boolean validated = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            boolean portal = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL);
            boolean notMetered = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
            List<String> tr = new ArrayList<>();
            if (wifi) tr.add("Wi-Fi");
            if (cell) tr.add("Cellular");
            if (eth) tr.add("Ethernet");
            if (vpn) tr.add("VPN");
            if (tr.isEmpty()) tr.add("Other");
            String sum = "transports=[" + joinList(tr, "+") + "]"
                    + ", validated=" + validated
                    + ", captivePortal=" + portal
                    + ", unmetered=" + notMetered;
            return new NetSnapshot(wifi, vpn, validated, portal, sum);
        } catch (Throwable t) {
            return new NetSnapshot(false, false, false, false, "error: " + t.getClass().getSimpleName());
        }
    }

    private static String readPrivateDnsSummary(Context ctx) {
        try {
            String mode = Settings.Global.getString(ctx.getContentResolver(), "private_dns_mode");
            String spec = Settings.Global.getString(ctx.getContentResolver(), "private_dns_specifier");
            if (mode == null || mode.isEmpty()) mode = "default(opportunistic)";
            if ("hostname".equalsIgnoreCase(mode) && spec != null && !spec.trim().isEmpty()) {
                return "mode=hostname, provider=" + redactDomainIfPersonal(spec.trim());
            }
            return "mode=" + mode;
        } catch (Throwable t) {
            return "unavailable";
        }
    }

    private static String detectRomFlavor(Context ctx) {
        List<String> tags = new ArrayList<>();
        String lineage = Config.getSystemProp("ro.lineage.version", "");
        String pixelos = Config.getSystemProp("org.pixelos.version", "");
        String crdroid = Config.getSystemProp("ro.crdroid.version", "");
        String evo = Config.getSystemProp("org.evolution.build_version", "");
        String miui = Config.getSystemProp("ro.miui.ui.version.name", "");
        String hyper = Config.getSystemProp("ro.mi.os.version.name", "");
        String oplus = Config.getSystemProp("ro.build.version.oplusrom", "");
        String oneui = Config.getSystemProp("ro.build.version.oneui", "");
        String display = Build.DISPLAY != null ? Build.DISPLAY : "";
        if (!hyper.isEmpty()) tags.add("HyperOS " + hyper);
        else if (!miui.isEmpty()) tags.add("MIUI " + miui);
        if (!oplus.isEmpty()) tags.add("ColorOS/OOS " + oplus);
        if (!oneui.isEmpty()) tags.add("OneUI " + oneui);
        if (!lineage.isEmpty()) tags.add("LineageOS " + lineage);
        if (!pixelos.isEmpty()) tags.add("PixelOS " + pixelos);
        if (!crdroid.isEmpty()) tags.add("crDroid " + crdroid);
        if (!evo.isEmpty()) tags.add("EvolutionX " + evo);
        if (Config.isSystemPkgInstalled(ctx, "app.grapheneos.apps")
                || display.toLowerCase(Locale.US).contains("grapheneos")) {
            tags.add("GrapheneOS");
        }
        if (tags.isEmpty()) {
            // Omit raw Build.DISPLAY so custom `eng.<username>.*` home builds never expose OS usernames
            tags.add("Stock / AOSP");
        }
        return joinList(tags, " | ");
    }

    private static String describeTensorModemGate(String radioVer) {
        String r = radioVer != null ? radioVer.toLowerCase(Locale.US) : "";
        if (r.contains("g5400")) {
            return "Exynos 5400: regional 5G tables cfg.db + uecapconfig/ap_plmn_mapping.binarypb";
        }
        if (r.contains("g5300")) {
            return "Exynos 5300: regional 5G table cfg.db";
        }
        if (r.contains("g5123")) {
            return "Exynos 5123: regional 5G table cfg.db";
        }
        return "Tensor modem regional cfg.db";
    }

    private static String readSocLabel() {
        String soc = "";
        if (Build.VERSION.SDK_INT >= 31) {
            soc = Build.SOC_MODEL != null && !Build.UNKNOWN.equals(Build.SOC_MODEL) ? Build.SOC_MODEL : "";
        }
        String plat = Config.getSystemProp("ro.board.platform", "");
        if (!soc.isEmpty() && !plat.isEmpty() && !soc.equalsIgnoreCase(plat)) {
            return soc + " (" + plat + ")";
        }
        return !soc.isEmpty() ? soc : emptyDash(plat);
    }

    private static List<SubscriptionInfo> queryActiveTerrestrialSims(Context ctx) {
        List<SubscriptionInfo> res = new ArrayList<>();
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            return res;
        }
        try {
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            if (sm == null) return res;
            List<SubscriptionInfo> raw = sm.getActiveSubscriptionInfoList();
            if (raw == null) return res;
            for (SubscriptionInfo si : raw) {
                if (si != null && !Config.isNonTerrestrialSim(si)) {
                    res.add(si);
                }
            }
        } catch (Throwable ignored) {}
        return res;
    }

    private static String queryPkgState(PackageManager pm, String pkg, PrivilegedSnapshot priv) {
        if (priv != null && priv.pkgStates.containsKey(pkg)) {
            return priv.pkgStates.get(pkg);
        }
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            if (ai == null) return "absent";
            return ai.enabled ? "ENABLED" : "DISABLED";
        } catch (PackageManager.NameNotFoundException e) {
            return "absent";
        } catch (Throwable t) {
            return "absent";
        }
    }

    private static List<String> readRecentAppExits(Context ctx) {
        List<String> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT < 30) return out;
        try {
            ActivityManager am = ctx.getSystemService(ActivityManager.class);
            if (am == null) return out;
            List<ApplicationExitInfo> exits = am.getHistoricalProcessExitReasons(ctx.getPackageName(), 0, 5);
            if (exits == null) return out;
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            for (ApplicationExitInfo e : exits) {
                if (e == null) continue;
                int r = e.getReason();
                // Skip routine user/OS process trim entries unless abnormal
                if (r == ApplicationExitInfo.REASON_USER_REQUESTED
                        || r == ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE && e.getStatus() == 0) {
                    continue;
                }
                String desc = e.getDescription();
                out.add(fmt.format(new Date(e.getTimestamp()))
                        + " reason=" + exitReasonName(r)
                        + " status=" + e.getStatus()
                        + (desc != null && !desc.isEmpty() ? " desc=\"" + redactRawLog(desc) + "\"" : ""));
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static String exitReasonName(int reason) {
        switch (reason) {
            case ApplicationExitInfo.REASON_EXIT_SELF: return "EXIT_SELF";
            case ApplicationExitInfo.REASON_SIGNALED: return "SIGNALED";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "LOW_MEMORY";
            case ApplicationExitInfo.REASON_CRASH: return "CRASH";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "CRASH_NATIVE";
            case ApplicationExitInfo.REASON_ANR: return "ANR";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "INIT_FAILURE";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE: return "PERMISSION_CHANGE";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "RESOURCE_USAGE";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "USER_REQUESTED";
            case ApplicationExitInfo.REASON_USER_STOPPED: return "USER_STOPPED";
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED: return "DEPENDENCY_DIED";
            case ApplicationExitInfo.REASON_OTHER: return "OTHER";
            case 14: return "FREEZER";
            case 15: return "PACKAGE_STATE_CHANGE";
            case 16: return "PACKAGE_UPDATED";
            default: return "CODE_" + reason;
        }
    }

    private static String readAppVersion(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            return "v" + pi.versionName + " (" + code + ")";
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static int readGlobalInt(Context ctx, String key, int def) {
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static Object getITelephony() {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "phone");
            if (b == null) return null;
            return Class.forName("com.android.internal.telephony.ITelephony$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, b);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Long invokePhoneLong(Object phone, String name, int arg) {
        for (Method m : phone.getClass().getMethods()) {
            if (!name.equals(m.getName())) continue;
            Class<?>[] pt = m.getParameterTypes();
            try {
                Object v = null;
                if (pt.length == 2 && pt[0] == int.class && pt[1] == String.class) {
                    v = m.invoke(phone, arg, SHELL_PKG);
                } else if (pt.length == 1 && pt[0] == int.class) {
                    v = m.invoke(phone, arg);
                }
                if (v instanceof Number) return ((Number) v).longValue();
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Long queryAllowedNetMask(Object phone, int subId, int reason) {
        try {
            Method m = phone.getClass().getMethod("getAllowedNetworkTypesForReason", int.class, int.class);
            Object v = m.invoke(phone, subId, reason);
            if (v instanceof Number) return ((Number) v).longValue();
        } catch (Throwable ignored) {}
        return null;
    }

    private static void checkMaskBlocker(Object phone, int subId, int reason, String label, List<String> out) {
        Long mask = queryAllowedNetMask(phone, subId, reason);
        if (mask != null && mask > 0 && (mask & NR_BITMASK) == 0L) {
            out.add(label);
        }
    }

    private static ServiceState queryServiceState(Object phone, int subId, int slot) {
        if (phone == null) return null;
        for (Method m : phone.getClass().getMethods()) {
            String n = m.getName();
            Class<?>[] pt = m.getParameterTypes();
            try {
                if ("getServiceStateForSubscriber".equals(n)) {
                    Object v = null;
                    if (pt.length == 3 && pt[0] == int.class && pt[1] == String.class && pt[2] == String.class) {
                        v = m.invoke(phone, subId, SHELL_PKG, null);
                    } else if (pt.length == 2 && pt[0] == int.class && pt[1] == String.class) {
                        v = m.invoke(phone, subId, SHELL_PKG);
                    }
                    if (v instanceof ServiceState) return (ServiceState) v;
                }
            } catch (Throwable ignored) {}
        }
        if (slot >= 0) {
            for (Method m : phone.getClass().getMethods()) {
                String n = m.getName();
                Class<?>[] pt = m.getParameterTypes();
                try {
                    if ("getServiceStateForSlot".equals(n)) {
                        Object v = null;
                        if (pt.length == 3 && pt[0] == int.class && pt[1] == String.class && pt[2] == String.class) {
                            v = m.invoke(phone, slot, SHELL_PKG, null);
                        } else if (pt.length == 2 && pt[0] == int.class && pt[1] == String.class) {
                            v = m.invoke(phone, slot, SHELL_PKG);
                        }
                        if (v instanceof ServiceState) return (ServiceState) v;
                    }
                } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    /** Resolves ONLY the 3GPP band name (e.g. B3, B7, n78) without ever emitting CellID/PCI/TAC/EARFCN. */
    private static String resolveSafeCellBand(CellIdentity ci) {
        if (ci == null) return "";
        try {
            if (ci instanceof CellIdentityNr) {
                int[] bands = ((CellIdentityNr) ci).getBands();
                if (bands != null && bands.length > 0 && bands[0] > 0) {
                    return "n" + bands[0];
                }
                int nrarfcn = ((CellIdentityNr) ci).getNrarfcn();
                Integer b = nrBandFromArfcn(nrarfcn);
                return b != null ? "n" + b : "";
            } else if (ci instanceof CellIdentityLte) {
                int[] bands = ((CellIdentityLte) ci).getBands();
                if (bands != null && bands.length > 0 && bands[0] > 0) {
                    return "B" + bands[0];
                }
                int earfcn = ((CellIdentityLte) ci).getEarfcn();
                Integer b = lteBandFromEarfcn(earfcn);
                return b != null ? "B" + b : "";
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static Integer lteBandFromEarfcn(int earfcn) {
        if (earfcn < 0 || earfcn == Integer.MAX_VALUE) return null;
        if (earfcn <= 599) return 1;
        if (earfcn <= 1199) return 2;
        if (earfcn <= 1949) return 3;
        if (earfcn <= 2399) return 4;
        if (earfcn <= 2649) return 5;
        if (earfcn >= 2750 && earfcn <= 3449) return 7;
        if (earfcn >= 3450 && earfcn <= 3799) return 8;
        if (earfcn >= 5010 && earfcn <= 5179) return 12;
        if (earfcn >= 5180 && earfcn <= 5279) return 13;
        if (earfcn >= 5730 && earfcn <= 5849) return 17;
        if (earfcn >= 6150 && earfcn <= 6449) return 20;
        if (earfcn >= 8040 && earfcn <= 8689) return 25;
        if (earfcn >= 8690 && earfcn <= 9039) return 26;
        if (earfcn >= 9210 && earfcn <= 9659) return 28;
        if (earfcn >= 37750 && earfcn <= 38249) return 38;
        if (earfcn >= 38250 && earfcn <= 38649) return 39;
        if (earfcn >= 38650 && earfcn <= 39649) return 40;
        if (earfcn >= 39650 && earfcn <= 41589) return 41;
        if (earfcn >= 41590 && earfcn <= 43589) return 42;
        if (earfcn >= 66436 && earfcn <= 67335) return 66;
        if (earfcn >= 68586 && earfcn <= 68935) return 71;
        return null;
    }

    private static Integer nrBandFromArfcn(int arfcn) {
        if (arfcn < 0 || arfcn == Integer.MAX_VALUE) return null;
        if (arfcn >= 185000 && arfcn <= 192000) return 8;
        if (arfcn >= 361000 && arfcn <= 376000) return 3;
        if (arfcn >= 460000 && arfcn <= 480000) return 40;
        if (arfcn >= 693334 && arfcn <= 733333) return 79;
        return null;
    }

    private static String readNrState(NetworkRegistrationInfo nri, String rawNri) {
        try {
            Object v = nri.getClass().getMethod("getNrState").invoke(nri);
            if (v instanceof Integer) {
                int st = (Integer) v;
                switch (st) {
                    case 0: return "NONE";
                    case 1: return "RESTRICTED";
                    case 2: return "NOT_RESTRICTED";
                    case 3: return "CONNECTED";
                    default: return String.valueOf(st);
                }
            }
        } catch (Throwable ignored) {}
        String tok = extractToken(rawNri, "nrState=");
        return tok.isEmpty() ? "?" : tok;
    }

    private static String regStateLabel(int st) {
        switch (st) {
            case ServiceState.STATE_IN_SERVICE: return "IN_SERVICE";
            case ServiceState.STATE_OUT_OF_SERVICE: return "OUT_OF_SERVICE";
            case ServiceState.STATE_EMERGENCY_ONLY: return "EMERGENCY_ONLY";
            case ServiceState.STATE_POWER_OFF: return "POWER_OFF";
            default: return String.valueOf(st);
        }
    }

    private static String netTypeName(int type) {
        switch (type) {
            case TelephonyManager.NETWORK_TYPE_NR: return "NR";
            case TelephonyManager.NETWORK_TYPE_LTE: return "LTE";
            case 19: return "LTE_CA";
            case TelephonyManager.NETWORK_TYPE_IWLAN: return "IWLAN";
            case TelephonyManager.NETWORK_TYPE_HSPAP: return "HSPA+";
            case TelephonyManager.NETWORK_TYPE_HSPA: return "HSPA";
            case TelephonyManager.NETWORK_TYPE_HSDPA: return "HSDPA";
            case TelephonyManager.NETWORK_TYPE_HSUPA: return "HSUPA";
            case TelephonyManager.NETWORK_TYPE_UMTS: return "UMTS";
            case TelephonyManager.NETWORK_TYPE_EDGE: return "EDGE";
            case TelephonyManager.NETWORK_TYPE_GPRS: return "GPRS";
            case TelephonyManager.NETWORK_TYPE_GSM: return "GSM";
            case TelephonyManager.NETWORK_TYPE_UNKNOWN: return "UNKNOWN";
            default: return "TYPE_" + type;
        }
    }

    private static Map<String, String> parseContentRow(String rowLine) {
        Map<String, String> map = new LinkedHashMap<>();
        int idx = rowLine.indexOf(' ');
        if (idx < 0) return map;
        // Skip "Row: <N> "
        int second = rowLine.indexOf(' ', idx + 1);
        String body = second > 0 ? rowLine.substring(second + 1) : rowLine.substring(idx + 1);
        Matcher m = Pattern.compile("(?:^|, )([a-zA-Z0-9_]+)=").matcher(body);
        List<String> keys = new ArrayList<>();
        List<Integer> valStarts = new ArrayList<>();
        List<Integer> keyStarts = new ArrayList<>();
        while (m.find()) {
            keys.add(m.group(1));
            keyStarts.add(m.start());
            valStarts.add(m.end());
        }
        for (int i = 0; i < keys.size(); i++) {
            int start = valStarts.get(i);
            int end = (i + 1 < keys.size()) ? keyStarts.get(i + 1) : body.length();
            map.put(keys.get(i), body.substring(start, end).trim());
        }
        return map;
    }

    private static List<String> runCmdLines(String[] cmd, long timeoutMs, int maxLines) {
        List<String> lines = new ArrayList<>();
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null && lines.size() < maxLines) {
                    lines.add(line);
                }
            }
            p.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
        } finally {
            if (p != null) {
                try { p.destroy(); } catch (Throwable ignored) {}
            }
        }
        return lines;
    }

    private static String diffPair(String label, boolean ui, boolean eff,
                                   boolean checkMismatch, List<String> mismatches) {
        if (checkMismatch && ui != eff) {
            mismatches.add(label);
            return label + "=" + onOff(ui) + "->eff:" + onOff(eff) + "[!]";
        }
        return label + "=" + onOff(ui) + "/" + onOff(eff);
    }

    private static void addFinding(List<String> findings, int[] counts, String level, String msg) {
        if ("FAIL".equals(level)) counts[1]++;
        else if ("WARN".equals(level)) counts[0]++;
        findings.add("[" + level + "] " + msg);
    }

    private static String invokeBoolStr(Object target, String method) {
        try {
            Object v = target.getClass().getMethod(method).invoke(target);
            if (v instanceof Boolean) return String.valueOf(v);
        } catch (Throwable ignored) {}
        return "?";
    }

    private static String extractToken(String text, String prefix) {
        if (text == null) return "";
        int i = text.indexOf(prefix);
        if (i < 0) return "";
        int start = i + prefix.length();
        int end = start;
        int parenDepth = 0;
        while (end < text.length()) {
            char c = text.charAt(end);
            if (c == '(') {
                parenDepth++;
            } else if (c == ')') {
                if (parenDepth > 0) {
                    parenDepth--;
                    end++;
                    continue;
                }
                break;
            } else if (c == ',' || c == '}' || c == ']' || Character.isWhitespace(c)) {
                break;
            }
            end++;
        }
        return text.substring(start, end).trim();
    }

    private static String extractBoolToken(String text, String field) {
        if (text == null) return "?";
        Matcher m = Pattern.compile("\\b" + Pattern.quote(field) + "\\s*=\\s*(true|false)\\b").matcher(text);
        return m.find() ? m.group(1) : "?";
    }

    private static String extractSignedIntAfter(String text, String prefix) {
        int i = text.indexOf(prefix);
        if (i < 0) return "";
        int start = i + prefix.length();
        int end = start;
        if (end < text.length() && (text.charAt(end) == '-' || text.charAt(end) == '+')) end++;
        while (end < text.length() && Character.isDigit(text.charAt(end))) end++;
        return end > start ? text.substring(start, end) : "";
    }

    private static boolean isValidDbm(String s) {
        int v = parseIntSafe(s, Integer.MAX_VALUE);
        return v >= -150 && v <= -20;
    }

    private static boolean isValidSinr(String s) {
        int v = parseIntSafe(s, Integer.MAX_VALUE);
        return v >= -30 && v <= 50;
    }

    private static int parsePositiveInt(String s) {
        int v = parseIntSafe(s, -1);
        return (v > 0 && v != Integer.MAX_VALUE) ? v : -1;
    }

    private static int parseIntSafe(String s, int def) {
        if (s == null || s.isEmpty()) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static long parseLongSafe(String s, long def) {
        if (s == null || s.isEmpty()) return def;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static String formatMhz(int khz) {
        if (khz % 1000 == 0) return (khz / 1000) + "MHz";
        return String.format(Locale.US, "%.1fMHz", khz / 1000.0);
    }

    private static String formatIntArray(int[] arr) {
        if (arr == null || arr.length == 0) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(arr[i]);
        }
        return sb.append(']').toString();
    }

    private static String sanitizeFileSlug(String raw) {
        if (raw == null || raw.isEmpty()) return "device";
        String s = raw.toLowerCase(Locale.US).replaceAll("[^a-z0-9_-]+", "-").replaceAll("^-+|-+$", "");
        return s.isEmpty() ? "device" : (s.length() > 24 ? s.substring(0, 24) : s);
    }

    private static String singleLine(String s) {
        if (s == null) return "";
        return s.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').trim();
    }

    private static String sanitizePipe(String s) {
        return s == null ? "" : s.replace('|', '/').replace('\n', ' ').replace('\r', ' ');
    }

    private static String safeVal(String s) {
        return s == null ? "" : s.trim();
    }

    private static String safeMsg(String s) {
        return s == null ? "" : s.trim();
    }

    private static String emptyDash(String s) {
        return (s == null || s.trim().isEmpty()) ? "—" : s.trim();
    }

    private static String onOff(boolean v) {
        return v ? "1" : "0";
    }

    private static String joinList(List<String> items, String sep) {
        if (items == null || items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(items.get(i));
        }
        return sb.toString();
    }
}
