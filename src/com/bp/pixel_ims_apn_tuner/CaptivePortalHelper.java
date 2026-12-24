package com.bp.pixel_ims_apn_tuner;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Manages device-level Captive Portal connectivity check endpoints (`captive_portal_http_url` and
 * `captive_portal_https_url` in `Settings.Global`) across Android 12–18+ Pixel and OEM devices:
 *  - Global presets (Google, Cloudflare, GrapheneOS) for imported CN-ROM phones or de-Googled setups;
 *  - Mainland China / OEM presets (Samsung, Xiaomi, Huawei, vivo, OPPO, V2EX) for GFW networks;
 *  - Live HTTP + HTTPS `204` probe with warm-up and multi-sample averaged latency measurement;
 *  - Runtime detection of `NetworkStack` RRO overlays (`config_captive_portal_*_url`) and factory defaults;
 *  - Instant direct write via `WRITE_SECURE_SETTINGS` with automatic local ADB shell fallback & read-back check.
 */
public final class CaptivePortalHelper {

    public static final String KEY_HTTP_URL = "captive_portal_http_url";
    public static final String KEY_HTTPS_URL = "captive_portal_https_url";
    public static final String KEY_FALLBACK_URL = "captive_portal_fallback_url";
    public static final String KEY_OTHER_FALLBACK_URLS = "captive_portal_other_fallback_urls";
    public static final String KEY_MODE = "captive_portal_mode";

    public static final String DEFAULT_GOOGLE_HTTP = "http://connectivitycheck.gstatic.com/generate_204";
    public static final String DEFAULT_GOOGLE_HTTPS = "https://connectivitycheck.gstatic.com/generate_204";
    private static final String ALT_GOOGLE_HTTPS = "https://www.google.com/generate_204";

    private static final String PROBE_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/60.0.3112.32 Safari/537.36";
    private static final int PROBE_TIMEOUT_MS = 6_000;
    private static final int PROBE_MIN_SAMPLES = 3;
    private static final int PROBE_MAX_SAMPLES = 4;
    private static final long PROBE_SERIES_BUDGET_MS = 4_000L;

    private static final String[] NETWORK_STACK_PKGS = {
            "com.google.android.networkstack",
            "com.android.networkstack",
            "com.android.networkstack.inprocess",
            "com.samsung.android.networkstack"
    };

    public static final class Preset {
        public final String id;
        public final int nameRes;
        public final String httpUrl;
        public final String httpsUrl;

        Preset(String id, int nameRes, String httpUrl, String httpsUrl) {
            this.id = id;
            this.nameRes = nameRes;
            this.httpUrl = httpUrl;
            this.httpsUrl = httpsUrl;
        }
    }

    public static final Preset[] PRESETS = new Preset[] {
            new Preset("google", R.string.cp_preset_google,
                    DEFAULT_GOOGLE_HTTP,
                    DEFAULT_GOOGLE_HTTPS),
            new Preset("cloudflare", R.string.cp_preset_cloudflare,
                    "http://cp.cloudflare.com/generate_204",
                    "https://cp.cloudflare.com/generate_204"),
            new Preset("grapheneos", R.string.cp_preset_grapheneos,
                    "http://connectivitycheck.grapheneos.network/generate_204",
                    "https://connectivitycheck.grapheneos.network/generate_204"),
            new Preset("samsung", R.string.cp_preset_samsung,
                    "http://connectivity.samsung.com.cn/generate_204",
                    "https://connectivity.samsung.com.cn/generate_204"),
            new Preset("xiaomi", R.string.cp_preset_xiaomi,
                    "http://connect.rom.miui.com/generate_204",
                    "https://connect.rom.miui.com/generate_204"),
            new Preset("huawei", R.string.cp_preset_huawei,
                    "http://connectivitycheck.platform.hicloud.com/generate_204",
                    "https://connectivitycheck.platform.hicloud.com/generate_204"),
            new Preset("vivo", R.string.cp_preset_vivo,
                    "http://wifi.vivo.com.cn/generate_204",
                    "https://wifi.vivo.com.cn/generate_204"),
            new Preset("oppo", R.string.cp_preset_oppo,
                    "http://conn1.oppomobile.com/generate_204",
                    "https://conn1.oppomobile.com/generate_204"),
            new Preset("v2ex", R.string.cp_preset_v2ex,
                    "http://captive.v2ex.co/generate_204",
                    "https://captive.v2ex.co/generate_204")
    };

    public static final class OverlayInfo {
        public final String overlayHttpUrl;
        public final String overlayHttpsUrl;
        public final String defaultHttpUrl;
        public final String defaultHttpsUrl;
        public final boolean samsungChc;

        OverlayInfo(String overlayHttpUrl, String overlayHttpsUrl,
                    String defaultHttpUrl, String defaultHttpsUrl, boolean samsungChc) {
            this.overlayHttpUrl = overlayHttpUrl != null ? overlayHttpUrl : "";
            this.overlayHttpsUrl = overlayHttpsUrl != null ? overlayHttpsUrl : "";
            this.defaultHttpUrl = (defaultHttpUrl != null && !defaultHttpUrl.isEmpty())
                    ? defaultHttpUrl : DEFAULT_GOOGLE_HTTP;
            this.defaultHttpsUrl = (defaultHttpsUrl != null && !defaultHttpsUrl.isEmpty())
                    ? defaultHttpsUrl : DEFAULT_GOOGLE_HTTPS;
            this.samsungChc = samsungChc;
        }

        /**
         * True when the ROM defines a non-empty `config_captive_portal_*_url` RRO or Samsung CHC
         * hardcoded China check that takes priority over `Settings.Global` in `NetworkMonitor`.
         */
        public boolean overridesSettingsGlobal() {
            return !overlayHttpUrl.isEmpty() || !overlayHttpsUrl.isEmpty() || samsungChc;
        }

        public String activeOverlayHost() {
            if (samsungChc && overlayHttpUrl.isEmpty() && overlayHttpsUrl.isEmpty()) {
                return "connectivity.samsung.com.cn";
            }
            String u = !overlayHttpsUrl.isEmpty() ? overlayHttpsUrl : overlayHttpUrl;
            return extractHost(u);
        }
    }

    public static final class State {
        public final String httpUrl;
        public final String httpsUrl;
        public final boolean hasFallbackOverride;
        public final int mode;
        public final Preset matchedPreset;
        public final OverlayInfo overlay;

        State(String httpUrl, String httpsUrl, boolean hasFallbackOverride,
              int mode, Preset matchedPreset, OverlayInfo overlay) {
            this.httpUrl = httpUrl;
            this.httpsUrl = httpsUrl;
            this.hasFallbackOverride = hasFallbackOverride;
            this.mode = mode;
            this.matchedPreset = matchedPreset;
            this.overlay = overlay;
        }

        public boolean hasOverride() {
            return !httpUrl.isEmpty() || !httpsUrl.isEmpty() || hasFallbackOverride;
        }

        public String effectiveProbeHttpUrl() {
            if (!httpUrl.isEmpty()) return httpUrl;
            if (!overlay.overlayHttpUrl.isEmpty()) return overlay.overlayHttpUrl;
            return overlay.defaultHttpUrl;
        }

        public String effectiveProbeHttpsUrl() {
            if (!httpsUrl.isEmpty()) return httpsUrl;
            if (!overlay.overlayHttpsUrl.isEmpty()) return overlay.overlayHttpsUrl;
            return overlay.defaultHttpsUrl;
        }

        public Preset defaultOrMatchedPreset() {
            if (matchedPreset != null) return matchedPreset;
            if (!hasOverride()) {
                Preset def = matchPreset(effectiveProbeHttpUrl(), effectiveProbeHttpsUrl());
                return def != null ? def : PRESETS[0];
            }
            return null;
        }
    }

    public static final class EndpointProbe {
        public final boolean ok;
        public final int code;
        public final long elapsedMs;
        public final int samples;
        public final String error;

        EndpointProbe(boolean ok, int code, long elapsedMs, int samples, String error) {
            this.ok = ok;
            this.code = code;
            this.elapsedMs = elapsedMs;
            this.samples = samples;
            this.error = error != null ? error : "";
        }

        public String formatShort(String label) {
            if (code > 0) {
                return label + " " + code + " (" + elapsedMs + " ms)";
            }
            return label + " ERR (" + error + ")";
        }
    }

    public static final class ProbeResult {
        public final EndpointProbe http;
        public final EndpointProbe https;

        ProbeResult(EndpointProbe http, EndpointProbe https) {
            this.http = http;
            this.https = https;
        }

        public boolean isOk() {
            return http.ok && https.ok;
        }

        public String summary() {
            return http.formatShort("HTTP") + " · " + https.formatShort("HTTPS");
        }
    }

    public static final class OpResult {
        public final boolean ok;
        public final boolean usedAdb;
        public final String message;

        OpResult(boolean ok, boolean usedAdb, String message) {
            this.ok = ok;
            this.usedAdb = usedAdb;
            this.message = message != null ? message : "";
        }
    }

    public static State readState(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        String http = trimOrEmpty(Settings.Global.getString(cr, KEY_HTTP_URL));
        String https = trimOrEmpty(Settings.Global.getString(cr, KEY_HTTPS_URL));
        String fb = trimOrEmpty(Settings.Global.getString(cr, KEY_FALLBACK_URL));
        String fbOther = trimOrEmpty(Settings.Global.getString(cr, KEY_OTHER_FALLBACK_URLS));
        int mode = 1;
        try {
            mode = Settings.Global.getInt(cr, KEY_MODE, 1);
        } catch (Throwable ignored) {}
        OverlayInfo ov = detectOverlayInfo(ctx);
        Preset matched = matchPreset(http, https);
        return new State(http, https, !fb.isEmpty() || !fbOther.isEmpty(), mode, matched, ov);
    }

    public static Preset findPresetById(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Preset p : PRESETS) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    public static Preset matchPreset(String httpUrl, String httpsUrl) {
        String h1 = normalizeForCompare(httpUrl);
        String h2 = normalizeForCompare(httpsUrl);
        if (h1.isEmpty() || h2.isEmpty()) return null;
        for (Preset p : PRESETS) {
            if (h1.equals(normalizeForCompare(p.httpUrl))) {
                if (h2.equals(normalizeForCompare(p.httpsUrl))) {
                    return p;
                }
                if ("google".equals(p.id) && h2.equals(normalizeForCompare(ALT_GOOGLE_HTTPS))) {
                    return p;
                }
            }
        }
        return null;
    }

    public static OverlayInfo detectOverlayInfo(Context ctx) {
        String ovHttp = "";
        String ovHttps = "";
        String defHttp = "";
        String defHttps = "";
        PackageManager pm = ctx.getPackageManager();
        if (pm != null) {
            for (String pkg : NETWORK_STACK_PKGS) {
                try {
                    Resources res = pm.getResourcesForApplication(pkg);
                    ovHttp = readNsString(res, pkg, "config_captive_portal_http_url");
                    ovHttps = readNsString(res, pkg, "config_captive_portal_https_url");
                    defHttp = readNsString(res, pkg, "default_captive_portal_http_url");
                    defHttps = readNsString(res, pkg, "default_captive_portal_https_url");
                    break;
                } catch (PackageManager.NameNotFoundException ignored) {
                } catch (Throwable ignored) {}
            }
        }
        String csc = Config.getSystemProp("ro.csc.sales_code", "");
        if (csc.isEmpty()) csc = Config.getSystemProp("ril.sales_code", "");
        boolean samsungChc = "CHC".equalsIgnoreCase(csc.trim())
                && Config.detectImsStack(ctx) == Config.ImsStack.SAMSUNG_ONEUI;
        if (samsungChc && defHttp.isEmpty()) {
            defHttp = "http://connectivity.samsung.com.cn/generate_204";
            defHttps = "https://connectivity.samsung.com.cn/generate_204";
        }
        return new OverlayInfo(ovHttp, ovHttps, defHttp, defHttps, samsungChc);
    }

    private static String readNsString(Resources res, String pkg, String name) {
        try {
            int id = res.getIdentifier(name, "string", pkg);
            if (id != 0) {
                String v = res.getString(id);
                return v != null ? v.trim() : "";
            }
        } catch (Throwable ignored) {}
        return "";
    }

    public static String normalizeUrl(String raw) {
        String s = trimOrEmpty(raw);
        int colon = s.indexOf("://");
        if (colon > 0) {
            s = s.substring(0, colon).toLowerCase(Locale.US) + s.substring(colon);
        }
        return s;
    }

    private static boolean isValidEndpointUrl(String raw, String expectedScheme) {
        if (raw == null || raw.isEmpty()) return false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c <= 0x20 || c == '\'' || c == '"' || c == '`' || c == '\\' || c == ';') {
                return false;
            }
        }
        try {
            URL u = new URL(raw);
            if (!expectedScheme.equalsIgnoreCase(u.getProtocol())) return false;
            String host = u.getHost();
            return host != null && !host.trim().isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Probes HTTP and HTTPS URLs in parallel: runs 1 warm-up request to prime DNS and TLS caches
     * (excluding cold-start overhead), then averages 3–4 measured requests.
     */
    public static ProbeResult probeUrls(final String httpUrl, final String httpsUrl) {
        final EndpointProbe[] out = new EndpointProbe[2];
        Thread tHttp = new Thread(new Runnable() {
            @Override public void run() { out[0] = probeSeries(httpUrl, "http"); }
        }, "cp-probe-http");
        Thread tHttps = new Thread(new Runnable() {
            @Override public void run() { out[1] = probeSeries(httpsUrl, "https"); }
        }, "cp-probe-https");
        tHttp.start();
        tHttps.start();
        long maxJoinMs = (long) (PROBE_MAX_SAMPLES + 1) * PROBE_TIMEOUT_MS + 1500L;
        try { tHttp.join(maxJoinMs); } catch (InterruptedException ignored) {}
        try { tHttps.join(maxJoinMs); } catch (InterruptedException ignored) {}
        if (out[0] == null) out[0] = new EndpointProbe(false, -1, PROBE_TIMEOUT_MS, 0, "Timeout");
        if (out[1] == null) out[1] = new EndpointProbe(false, -1, PROBE_TIMEOUT_MS, 0, "Timeout");
        return new ProbeResult(out[0], out[1]);
    }

    private static EndpointProbe probeSeries(String rawUrl, String expectedScheme) {
        String normalized = normalizeUrl(rawUrl);
        if (!isValidEndpointUrl(normalized, expectedScheme)) {
            return new EndpointProbe(false, -1, 0L, 0, "InvalidUrl");
        }
        // Warm-up request primes DNS resolver, HTTP stack, and TLS session cache.
        EndpointProbe warmup = probeSingle(normalized);
        if (!warmup.ok && warmup.code <= 0 && warmup.elapsedMs < 1_500L) {
            warmup = probeSingle(normalized);
        }
        if (!warmup.ok) {
            return warmup;
        }

        long sumMs = 0L;
        int count = 0;
        int lastCode = warmup.code;
        long seriesStart = SystemClock.elapsedRealtime();
        for (int i = 0; i < PROBE_MAX_SAMPLES; i++) {
            if (count >= PROBE_MIN_SAMPLES
                    && (SystemClock.elapsedRealtime() - seriesStart) >= PROBE_SERIES_BUDGET_MS) {
                break;
            }
            EndpointProbe sample = probeSingle(normalized);
            if (!sample.ok) {
                return sample;
            }
            sumMs += sample.elapsedMs;
            count++;
            lastCode = sample.code;
        }
        long avgMs = count > 0
                ? Math.max(1L, Math.round((double) sumMs / count))
                : warmup.elapsedMs;
        return new EndpointProbe(true, lastCode, avgMs, Math.max(1, count), "");
    }

    private static EndpointProbe probeSingle(String normalizedUrl) {
        long t0 = SystemClock.elapsedRealtime();
        HttpURLConnection conn = null;
        try {
            URL url = new URL(normalizedUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setConnectTimeout(PROBE_TIMEOUT_MS);
            conn.setReadTimeout(PROBE_TIMEOUT_MS);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Connection", "close");
            conn.setRequestProperty("User-Agent", PROBE_USER_AGENT);
            int code = conn.getResponseCode();
            long bodyLen = 0L;
            if (code == 200) {
                try (InputStream is = conn.getInputStream()) {
                    if (is != null) {
                        byte[] buf = new byte[64];
                        int n = is.read(buf);
                        if (n > 0) bodyLen = n;
                    }
                } catch (Throwable ignored) {}
            }
            long elapsed = Math.max(1L, SystemClock.elapsedRealtime() - t0);
            long clHeader = conn.getContentLengthLong();
            boolean valid204 = (code == 204) || (code == 200 && bodyLen == 0L && clHeader <= 0L);
            return new EndpointProbe(valid204, code, elapsed, 1, "");
        } catch (Throwable t) {
            long elapsed = Math.max(1L, SystemClock.elapsedRealtime() - t0);
            String err = t.getClass().getSimpleName();
            return new EndpointProbe(false, -1, elapsed, 1, err);
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    public static OpResult applyPreset(Context ctx, Preset preset) {
        if (preset == null) {
            return new OpResult(false, false, "Invalid preset");
        }
        final String httpUrl = normalizeUrl(preset.httpUrl);
        final String httpsUrl = normalizeUrl(preset.httpsUrl);
        final ContentResolver cr = ctx.getContentResolver();
        final String beforeHttp = Settings.Global.getString(cr, KEY_HTTP_URL);
        final String beforeHttps = Settings.Global.getString(cr, KEY_HTTPS_URL);

        // 1. Fast in-process write when WRITE_SECURE_SETTINGS is already granted (zero ADB wake)
        if (Adb.canWriteSecureSettings(ctx)) {
            try {
                Settings.Global.putString(cr, KEY_HTTP_URL, httpUrl);
                Settings.Global.putString(cr, KEY_HTTPS_URL, httpsUrl);
                deleteGlobalKeyDirect(cr, KEY_FALLBACK_URL);
                deleteGlobalKeyDirect(cr, KEY_OTHER_FALLBACK_URLS);
                if (Settings.Global.getInt(cr, KEY_MODE, 1) == 0) {
                    deleteGlobalKeyDirect(cr, KEY_MODE);
                }
                String rHttp = trimOrEmpty(Settings.Global.getString(cr, KEY_HTTP_URL));
                String rHttps = trimOrEmpty(Settings.Global.getString(cr, KEY_HTTPS_URL));
                if (httpUrl.equals(rHttp) && httpsUrl.equals(rHttps)) {
                    requestActiveNetworkReevaluation(ctx);
                    return new OpResult(true, false, buildAppliedSummary(ctx, httpUrl, httpsUrl));
                }
                restoreDirectQuietly(cr, beforeHttp, beforeHttps);
            } catch (Throwable t) {
                Log.i(VolteInstrumentation.TAG,
                        "Direct Captive Portal write refused, falling back to local ADB", t);
                restoreDirectQuietly(cr, beforeHttp, beforeHttps);
            }
        }

        // 2. Local ADB shell fallback (also grants WRITE_SECURE_SETTINGS for future instant writes)
        try {
            StringBuilder cmd = new StringBuilder();
            cmd.append("settings put global ").append(KEY_HTTP_URL).append(' ')
               .append(shellQuote(httpUrl))
               .append(" && settings put global ").append(KEY_HTTPS_URL).append(' ')
               .append(shellQuote(httpsUrl))
               .append(" && settings delete global ").append(KEY_FALLBACK_URL)
               .append(" >/dev/null 2>&1; settings delete global ").append(KEY_OTHER_FALLBACK_URLS)
               .append(" >/dev/null 2>&1; true");
            int curMode = 1;
            try { curMode = Settings.Global.getInt(cr, KEY_MODE, 1); } catch (Throwable ignored) {}
            if (curMode == 0) {
                cmd.append("; settings delete global ").append(KEY_MODE).append(" >/dev/null 2>&1; true");
            }
            Adb.Out out = Adb.exec(ctx, cmd.toString());
            Broker.grantSelfPermissions(ctx);

            String rHttp = trimOrEmpty(Settings.Global.getString(cr, KEY_HTTP_URL));
            String rHttps = trimOrEmpty(Settings.Global.getString(cr, KEY_HTTPS_URL));
            if (httpUrl.equals(rHttp) && httpsUrl.equals(rHttps)) {
                requestActiveNetworkReevaluation(ctx);
                return new OpResult(true, true, buildAppliedSummary(ctx, httpUrl, httpsUrl));
            }
            String detail = out.text != null && !out.text.trim().isEmpty()
                    ? out.text.trim() : "read-back mismatch";
            return new OpResult(false, true, detail);
        } catch (Throwable t) {
            String m = t.getMessage();
            return new OpResult(false, true,
                    (m == null || m.isEmpty()) ? L.s(ctx, R.string.err_no_adb) : m);
        }
    }

    public static OpResult resetToDefault(Context ctx) {
        final ContentResolver cr = ctx.getContentResolver();
        if (Adb.canWriteSecureSettings(ctx)) {
            try {
                deleteGlobalKeyDirect(cr, KEY_HTTP_URL);
                deleteGlobalKeyDirect(cr, KEY_HTTPS_URL);
                deleteGlobalKeyDirect(cr, KEY_FALLBACK_URL);
                deleteGlobalKeyDirect(cr, KEY_OTHER_FALLBACK_URLS);
                if (Settings.Global.getInt(cr, KEY_MODE, 1) == 0) {
                    deleteGlobalKeyDirect(cr, KEY_MODE);
                }
                if (!readState(ctx).hasOverride()) {
                    requestActiveNetworkReevaluation(ctx);
                    return new OpResult(true, false, L.s(ctx, R.string.cp_reset_ok));
                }
            } catch (Throwable t) {
                Log.i(VolteInstrumentation.TAG,
                        "Direct Captive Portal reset refused, falling back to local ADB", t);
            }
        }

        try {
            String cmd = "settings delete global " + KEY_HTTP_URL
                    + " >/dev/null 2>&1; settings delete global " + KEY_HTTPS_URL
                    + " >/dev/null 2>&1; settings delete global " + KEY_FALLBACK_URL
                    + " >/dev/null 2>&1; settings delete global " + KEY_OTHER_FALLBACK_URLS
                    + " >/dev/null 2>&1; true";
            int curMode = 1;
            try { curMode = Settings.Global.getInt(cr, KEY_MODE, 1); } catch (Throwable ignored) {}
            if (curMode == 0) {
                cmd = cmd + "; settings delete global " + KEY_MODE + " >/dev/null 2>&1; true";
            }
            Adb.Out out = Adb.exec(ctx, cmd);
            Broker.grantSelfPermissions(ctx);
            if (!readState(ctx).hasOverride()) {
                requestActiveNetworkReevaluation(ctx);
                return new OpResult(true, true, L.s(ctx, R.string.cp_reset_ok));
            }
            String detail = out.text != null && !out.text.trim().isEmpty()
                    ? out.text.trim() : "reset read-back failed";
            return new OpResult(false, true, detail);
        } catch (Throwable t) {
            String m = t.getMessage();
            return new OpResult(false, true,
                    (m == null || m.isEmpty()) ? L.s(ctx, R.string.err_no_adb) : m);
        }
    }

    private static void deleteGlobalKeyDirect(ContentResolver cr, String key) {
        try {
            cr.delete(Settings.Global.getUriFor(key), null, null);
        } catch (Throwable ignored) {}
        if (Settings.Global.getString(cr, key) != null) {
            Settings.Global.putString(cr, key, null);
        }
    }

    private static void restoreDirectQuietly(ContentResolver cr, String beforeHttp, String beforeHttps) {
        try {
            if (beforeHttp == null || beforeHttp.isEmpty()) {
                deleteGlobalKeyDirect(cr, KEY_HTTP_URL);
            } else {
                Settings.Global.putString(cr, KEY_HTTP_URL, beforeHttp);
            }
            if (beforeHttps == null || beforeHttps.isEmpty()) {
                deleteGlobalKeyDirect(cr, KEY_HTTPS_URL);
            } else {
                Settings.Global.putString(cr, KEY_HTTPS_URL, beforeHttps);
            }
        } catch (Throwable ignored) {}
    }

    private static void requestActiveNetworkReevaluation(Context ctx) {
        try {
            ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
            if (cm != null) {
                Network net = cm.getActiveNetwork();
                if (net != null) {
                    cm.reportNetworkConnectivity(net, false);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static String buildAppliedSummary(Context ctx, String httpUrl, String httpsUrl) {
        Preset matched = matchPreset(httpUrl, httpsUrl);
        String label = matched != null ? L.s(ctx, matched.nameRes) : extractHost(httpsUrl);
        return L.s(ctx, R.string.cp_apply_ok, label);
    }

    public static String extractHost(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return "";
        try {
            String h = new URL(rawUrl).getHost();
            return h != null ? h : rawUrl;
        } catch (Throwable t) {
            return rawUrl;
        }
    }

    private static String shellQuote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private static String normalizeForCompare(String raw) {
        String s = normalizeUrl(raw);
        while (s.length() > 8 && s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String trimOrEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    private CaptivePortalHelper() {}
}
