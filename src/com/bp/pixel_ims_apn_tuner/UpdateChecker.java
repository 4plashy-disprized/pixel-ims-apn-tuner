package com.bp.pixel_ims_apn_tuner;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;

/**
 * On-demand GitHub Releases update checker.
 * Runs strictly on explicit user tap with zero background or startup network requests.
 */
public final class UpdateChecker {

    private static final String API_LATEST_URL =
            "https://api.github.com/repos/4plashy-disprized/pixel-ims-apn-tuner/releases/latest";
    public static final String FALLBACK_RELEASE_URL =
            "https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest";
    private static final String ALLOWED_RELEASE_PREFIX =
            "https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/";

    private static final int TIMEOUT_MS = 6_000;
    private static final int MAX_RESPONSE_BYTES = 65_536;

    public static final int STATE_NONE = 0;
    public static final int STATE_UP_TO_DATE = 1;
    public static final int STATE_UPDATE_AVAILABLE = 2;
    public static final int STATE_ERROR = 3;

    public static final class Result {
        public final int state;
        public final String versionLabel;
        public final String releaseUrl;
        public final String errorDetail;

        private Result(int state, String versionLabel, String releaseUrl, String errorDetail) {
            this.state = state;
            this.versionLabel = versionLabel != null ? versionLabel : "";
            this.releaseUrl = releaseUrl != null ? releaseUrl : FALLBACK_RELEASE_URL;
            this.errorDetail = errorDetail != null ? errorDetail : "";
        }

        public static Result upToDate(String versionLabel, String releaseUrl) {
            return new Result(STATE_UP_TO_DATE, versionLabel, releaseUrl, "");
        }

        public static Result updateAvailable(String versionLabel, String releaseUrl) {
            return new Result(STATE_UPDATE_AVAILABLE, versionLabel, releaseUrl, "");
        }

        public static Result error(String errorDetail) {
            return new Result(STATE_ERROR, "", FALLBACK_RELEASE_URL, errorDetail);
        }
    }

    private UpdateChecker() {}

    public static Result checkLatest(String installedVersion) {
        String localNorm = normalizeVersion(installedVersion);
        HttpsURLConnection conn = null;
        try {
            URL url = new URL(API_LATEST_URL);
            conn = (HttpsURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent",
                    "Pixel-IMS-APN-Tuner/" + (localNorm.isEmpty() ? "1.0" : localNorm));
            conn.setRequestProperty("Connection", "close");

            int code = conn.getResponseCode();
            if (code != 200) {
                return Result.error("HTTP " + code);
            }

            String body = readBoundedUtf8(conn.getInputStream(), MAX_RESPONSE_BYTES);
            if (body == null || body.isEmpty()) {
                return Result.error("Empty response");
            }

            JSONObject obj = new JSONObject(body);
            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
                return Result.upToDate(formatVersionLabel(localNorm), FALLBACK_RELEASE_URL);
            }

            String tag = obj.optString("tag_name", "").trim();
            if (!isValidVersion(tag)) {
                return Result.error("Invalid response");
            }

            String safeUrl = sanitizeReleaseUrl(obj.optString("html_url", ""));
            if (!localNorm.isEmpty() && compareVersions(tag, localNorm) > 0) {
                return Result.updateAvailable(formatVersionLabel(tag), safeUrl);
            }
            String shown = !localNorm.isEmpty() ? localNorm : normalizeVersion(tag);
            return Result.upToDate(formatVersionLabel(shown), safeUrl);
        } catch (SocketTimeoutException e) {
            return Result.error("Timeout");
        } catch (UnknownHostException e) {
            return Result.error("Offline");
        } catch (Throwable t) {
            String name = t.getClass().getSimpleName();
            return Result.error(name.isEmpty() ? "Error" : name);
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    private static String readBoundedUtf8(InputStream in, int maxBytes) throws Exception {
        if (in == null) return "";
        try (InputStream src = in; ByteArrayOutputStream out = new ByteArrayOutputStream(4096)) {
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = src.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IllegalStateException("Response too large");
                }
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    static String sanitizeReleaseUrl(String rawUrl) {
        if (rawUrl == null) return FALLBACK_RELEASE_URL;
        String s = rawUrl.trim();
        if (!s.startsWith(ALLOWED_RELEASE_PREFIX)) return FALLBACK_RELEASE_URL;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c <= 0x20 || c == '"' || c == '\'' || c == '<' || c == '>') {
                return FALLBACK_RELEASE_URL;
            }
        }
        return s;
    }

    public static String normalizeVersion(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1).trim();
        }
        return s;
    }

    public static String formatVersionLabel(String raw) {
        String norm = normalizeVersion(raw);
        return norm.isEmpty() ? "" : ("v" + norm);
    }

    public static boolean isValidVersion(String raw) {
        String norm = normalizeVersion(raw);
        if (norm.isEmpty()) return false;
        char first = norm.charAt(0);
        if (first < '0' || first > '9') return false;
        for (int i = 0; i < norm.length(); i++) {
            char c = norm.charAt(i);
            boolean ok = (c >= '0' && c <= '9')
                    || (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || c == '.' || c == '-' || c == '_' || c == '+';
            if (!ok) return false;
        }
        return true;
    }

    /**
     * Compares two semantic version strings (with or without leading 'v').
     * Returns > 0 if a > b, < 0 if a < b, and 0 if equal.
     */
    public static int compareVersions(String a, String b) {
        String na = stripBuildMeta(normalizeVersion(a));
        String nb = stripBuildMeta(normalizeVersion(b));
        if (na.equals(nb)) return 0;

        String coreA = na;
        String preA = "";
        int dashA = na.indexOf('-');
        if (dashA >= 0) {
            coreA = na.substring(0, dashA);
            preA = na.substring(dashA + 1);
        }

        String coreB = nb;
        String preB = "";
        int dashB = nb.indexOf('-');
        if (dashB >= 0) {
            coreB = nb.substring(0, dashB);
            preB = nb.substring(dashB + 1);
        }

        String[] partsA = coreA.split("\\.");
        String[] partsB = coreB.split("\\.");
        int max = Math.max(partsA.length, partsB.length);
        for (int i = 0; i < max; i++) {
            String segA = i < partsA.length ? partsA[i] : "0";
            String segB = i < partsB.length ? partsB[i] : "0";
            long numA = parseLeadingNumber(segA);
            long numB = parseLeadingNumber(segB);
            if (numA != numB) {
                return Long.compare(numA, numB);
            }
            String tailA = stripLeadingDigits(segA);
            String tailB = stripLeadingDigits(segB);
            int cmpTail = tailA.toLowerCase(Locale.US).compareTo(tailB.toLowerCase(Locale.US));
            if (cmpTail != 0) return cmpTail;
        }

        if (preA.isEmpty() && preB.isEmpty()) return 0;
        if (preA.isEmpty()) return 1;  // Final release > pre-release (e.g. 1.2.4 > 1.2.4-rc1)
        if (preB.isEmpty()) return -1;
        return preA.toLowerCase(Locale.US).compareTo(preB.toLowerCase(Locale.US));
    }

    private static String stripBuildMeta(String v) {
        int plus = v.indexOf('+');
        return plus >= 0 ? v.substring(0, plus) : v;
    }

    private static long parseLeadingNumber(String seg) {
        if (seg == null || seg.isEmpty()) return 0L;
        long val = 0L;
        int digits = 0;
        for (int i = 0; i < seg.length(); i++) {
            char c = seg.charAt(i);
            if (c >= '0' && c <= '9') {
                if (digits < 15) {
                    val = val * 10L + (c - '0');
                    digits++;
                }
            } else {
                break;
            }
        }
        return val;
    }

    private static String stripLeadingDigits(String seg) {
        if (seg == null || seg.isEmpty()) return "";
        int i = 0;
        while (i < seg.length() && seg.charAt(i) >= '0' && seg.charAt(i) <= '9') {
            i++;
        }
        return i >= seg.length() ? "" : seg.substring(i);
    }
}
