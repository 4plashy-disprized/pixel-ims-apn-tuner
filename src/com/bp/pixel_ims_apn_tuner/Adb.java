package com.bp.pixel_ims_apn_tuner;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import com.flyfishxu.kadb.Kadb;
import com.flyfishxu.kadb.cert.KadbCert;
import com.flyfishxu.kadb.shell.AdbShellResponse;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Arrays;

import kotlin.Pair;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.jvm.functions.Function2;
import kotlinx.coroutines.BuildersKt;
import kotlinx.coroutines.CoroutineScope;

/**
 * Built-in ADB client: connects to the device's own Wireless Debugging loopback port
 * and runs commands as shell. Requires neither Shizuku nor a PC (except for initial pairing).
 */
public final class Adb {

    private static final String HOST = "127.0.0.1";
    private static final String K_PORT = "adb_port";      // Last working connection port
    private static final String K_PAIRED = "adb_paired";  // True once SPAKE2 pairing has succeeded
    private static final String K_ADB_WIFI_PROBED_FP  = "adb_wifi_probed_fp";  // Build.FINGERPRINT probed for direct adb_wifi_enabled write
    private static final String K_ADB_WIFI_REFUSED_FP = "adb_wifi_refused_fp"; // Build.FINGERPRINT refusing direct write (Android 18+ MANAGE_DEBUGGING)
    private static final String SHELL_SUSPEND_CMD =
            "nohup sh -c \"trap '' HUP; sleep 0.3; settings put global adb_wifi_enabled 0\" </dev/null >/dev/null 2>&1 &";
    private static final Object IO_LOCK = new Object();
    private static boolean keysReady = false;
    private static volatile boolean pairingInProgress = false;
    private static volatile byte[] pinnedServerPubKeyHash = null;
    private static volatile boolean keepAlive = false;
    private static Kadb activeKadb = null;
    private static int activePort = -1;
    private static long lastRecoverAttemptMs = 0L;
    private static final long RECOVER_COOLDOWN_MS = 25_000L;

    // ---------- Wi-Fi & stuck Wireless Debugging recovery ----------

    /** Returns true if the device currently has an active Wi-Fi transport. */
    public static boolean isWifiConnected(Context ctx) {
        try {
            ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active != null) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(active);
                if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
            }
            Network[] all = cm.getAllNetworks();
            if (all != null) {
                for (Network n : all) {
                    NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                    if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static boolean canWriteSecureSettings(Context ctx) {
        return ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static String currentBuildFingerprint() {
        String fp = android.os.Build.FINGERPRINT;
        return fp == null ? "" : fp;
    }

    /**
     * Returns true when this OS build refused direct {@code Settings.Global.putInt("adb_wifi_enabled", ...)}
     * despite holding {@code WRITE_SECURE_SETTINGS} (Android 18+ requires {@code MANAGE_DEBUGGING}).
     */
    public static boolean isDirectAdbWifiWriteRefused(Context ctx) {
        String fp = currentBuildFingerprint();
        return !fp.isEmpty() && fp.equals(Config.prefs(ctx).getString(K_ADB_WIFI_REFUSED_FP, ""));
    }

    /** Returns true when the app process itself can wake Wireless Debugging (`0 -> 1`). */
    public static boolean canWakeWirelessDebugging(Context ctx) {
        return canWriteSecureSettings(ctx) && !isDirectAdbWifiWriteRefused(ctx);
    }

    private static void markDirectAdbWifiWriteProbed(Context ctx, boolean refused) {
        String fp = currentBuildFingerprint();
        if (fp.isEmpty()) return;
        SharedPreferences.Editor ed = Config.prefs(ctx).edit().putString(K_ADB_WIFI_PROBED_FP, fp);
        if (refused) {
            ed.putString(K_ADB_WIFI_REFUSED_FP, fp);
        } else {
            ed.remove(K_ADB_WIFI_REFUSED_FP);
        }
        ed.apply();
    }

    /**
     * Probes once per {@code Build.FINGERPRINT} (while an ADB session is already active, making
     * {@code putInt(..., 1)} a safe no-op in {@code AdbService}) whether the OS allows direct
     * {@code adb_wifi_enabled} writes or enforces {@code MANAGE_DEBUGGING} (Android 18+).
     */
    public static void probeDirectAdbWifiWriteIfConnected(Context ctx) {
        if (ctx == null || !canWriteSecureSettings(ctx)) return;
        String fp = currentBuildFingerprint();
        if (fp.isEmpty() || fp.equals(Config.prefs(ctx).getString(K_ADB_WIFI_PROBED_FP, ""))) return;
        synchronized (IO_LOCK) {
            if (activeKadb == null) return;
            try {
                Settings.Global.putInt(ctx.getContentResolver(), "adb_wifi_enabled", 1);
                markDirectAdbWifiWriteProbed(ctx, false);
            } catch (SecurityException se) {
                markDirectAdbWifiWriteProbed(ctx, true);
                Log.i(VolteInstrumentation.TAG,
                        "Direct adb_wifi_enabled write refused (MANAGE_DEBUGGING); shell auto-stop active");
            } catch (Throwable ignored) {}
        }
    }

    public static boolean isPaired(Context ctx) {
        SharedPreferences p = Config.prefs(ctx);
        return p.getBoolean(K_PAIRED, false) || p.getInt(K_PORT, -1) > 0;
    }

    /**
     * Immediately wakes Wireless Debugging (`adb_wifi_enabled`: `0 -> 1`) when the cached loopback
     * port is closed and the app can write `adb_wifi_enabled` on an active Wi-Fi network.
     *
     * <p>Note: Android 17+ `SettingsProvider` redacts `Settings.Global.getString("adb_wifi_enabled")`
     * to `"0"` for non-system apps (anti-fingerprinting), while `putInt` with `WRITE_SECURE_SETTINGS`
     * remains authorized through Android 17 (Android 18+ requires `MANAGE_DEBUGGING`).</p>
     *
     * @return `true` if `adb_wifi_enabled = 1` was written because `cachedPort` was not open.
     */
    public static boolean ensureWirelessDebuggingAwake(Context ctx, int cachedPort) {
        if (pairingInProgress || Config.needsLocalNetworkPermission(ctx)) return false;
        if (!isWifiConnected(ctx) || !canWakeWirelessDebugging(ctx) || !isPaired(ctx)) return false;
        if (cachedPort > 0 && Discovery.isLoopbackPortOpen(cachedPort)) {
            return false;
        }
        try {
            Settings.Global.putInt(ctx.getContentResolver(), "adb_wifi_enabled", 1);
            markDirectAdbWifiWriteProbed(ctx, false);
            pinnedServerPubKeyHash = null;
            Thread.sleep(400L);
            Log.i(VolteInstrumentation.TAG, "Ensured Wireless Debugging awake (adb_wifi_enabled=1)");
            return true;
        } catch (SecurityException se) {
            markDirectAdbWifiWriteProbed(ctx, true);
            Log.i(VolteInstrumentation.TAG,
                    "Direct adb_wifi_enabled=1 refused (MANAGE_DEBUGGING)");
            return false;
        } catch (Throwable t) {
            Log.w(VolteInstrumentation.TAG, "ensureWirelessDebuggingAwake failed", t);
            return false;
        }
    }

    /**
     * Cleanly sets `adb_wifi_enabled = 0` and closes the cached ADB TLS session to save battery
     * and dismiss the persistent system notification. Tries direct `Settings.Global.putInt` before
     * closing `activeKadb` so Android 18+ (`MANAGE_DEBUGGING`) and OEM ROMs without
     * `WRITE_SECURE_SETTINGS` seamlessly fall back to stopping Wireless Debugging via `shell`
     * (`com.android.shell` holds `MANAGE_DEBUGGING`).
     */
    public static boolean suspendWirelessDebugging(Context ctx) {
        if (pairingInProgress) return false;
        synchronized (IO_LOCK) {
            if (pairingInProgress || !isPaired(ctx)) return false;
            if (canWakeWirelessDebugging(ctx)) {
                try {
                    // Write unconditionally: Android 17+ redacts Settings.Global.getInt("adb_wifi_enabled")
                    // to 0 for non-system apps, whereas putInt(..., 0) is a fast no-op if already 0.
                    Settings.Global.putInt(ctx.getContentResolver(), "adb_wifi_enabled", 0);
                    closeLocked();
                    pinnedServerPubKeyHash = null;
                    markDirectAdbWifiWriteProbed(ctx, false);
                    Log.i(VolteInstrumentation.TAG, "Suspended Wireless Debugging (adb_wifi_enabled=0)");
                    return true;
                } catch (SecurityException se) {
                    markDirectAdbWifiWriteProbed(ctx, true);
                    Log.i(VolteInstrumentation.TAG,
                            "Direct adb_wifi_enabled=0 refused (MANAGE_DEBUGGING), falling back to shell");
                } catch (Throwable t) {
                    Log.w(VolteInstrumentation.TAG,
                            "Direct suspendWirelessDebugging failed, trying shell fallback", t);
                }
            }
            boolean shellSuspended = suspendViaShellLocked(ctx);
            closeLocked();
            if (shellSuspended) {
                pinnedServerPubKeyHash = null;
                Log.i(VolteInstrumentation.TAG, "Suspended Wireless Debugging via shell fallback");
                return true;
            }
            return false;
        }
    }

    private static boolean suspendViaShellLocked(Context ctx) {
        if (activeKadb != null) {
            try {
                AdbShellResponse r = activeKadb.shell(SHELL_SUSPEND_CMD);
                if (r.getExitCode() == 0) return true;
            } catch (Throwable ignored) {
                closeLocked();
            }
        }
        int port = Config.prefs(ctx).getInt(K_PORT, -1);
        if (port <= 0 || !Discovery.isLoopbackPortOpen(port)) {
            if (isWifiConnected(ctx) && !Config.needsLocalNetworkPermission(ctx)) {
                port = Discovery.find(ctx, Discovery.CONNECT, 1500);
            } else {
                port = -1;
            }
        }
        if (port > 0) {
            Kadb tmp = null;
            try {
                initKeys(ctx);
                tmp = Kadb.Companion.create(HOST, port, 3000, 5000);
                AdbShellResponse r = tmp.shell(SHELL_SUSPEND_CMD);
                return r.getExitCode() == 0;
            } catch (Throwable ignored) {
            } finally {
                if (tmp != null) {
                    try { tmp.close(); } catch (Throwable ignored) {}
                }
            }
        }
        return false;
    }

    /**
     * Recovers Wireless Debugging after a reboot or Wi-Fi reconnect when `adbd` fails to publish
     * its TLS port (or when Android resets `adb_wifi_enabled` across reboot). Only runs after the
     * app has been paired at least once (`K_PORT > 0`); `AdbDebuggingManager` itself enforces
     * trusted Wi-Fi BSSID/SSID checks before opening a port.
     */
    public static boolean recoverWirelessDebugging(Context ctx) {
        if (Config.needsLocalNetworkPermission(ctx)) return false;
        if (!isWifiConnected(ctx) || !canWakeWirelessDebugging(ctx) || !isPaired(ctx)) return false;
        long now = SystemClock.elapsedRealtime();
        if (lastRecoverAttemptMs != 0L && (now - lastRecoverAttemptMs) < RECOVER_COOLDOWN_MS) {
            return false;
        }
        try {
            lastRecoverAttemptMs = now;
            Settings.Global.putInt(ctx.getContentResolver(), "adb_wifi_enabled", 0);
            Thread.sleep(600L);
            Settings.Global.putInt(ctx.getContentResolver(), "adb_wifi_enabled", 1);
            markDirectAdbWifiWriteProbed(ctx, false);
            // Allow AdbDebuggingManager + MdnsAdvertiser to start probing the new TLS port
            Thread.sleep(1500L);
            pinnedServerPubKeyHash = null;
            Log.i(VolteInstrumentation.TAG, "Recovered Wireless Debugging via 0->1 toggle");
            return true;
        } catch (SecurityException se) {
            markDirectAdbWifiWriteProbed(ctx, true);
            Log.i(VolteInstrumentation.TAG,
                    "Direct recoverWirelessDebugging refused (MANAGE_DEBUGGING)");
            return false;
        } catch (Throwable t) {
            Log.w(VolteInstrumentation.TAG, "recoverWirelessDebugging failed", t);
            return false;
        }
    }

    // ---------- Keys ----------

    /** Loads or generates this app's ADB key pair (remembered by adbd across reboots once paired). */
    public static synchronized void initKeys(Context ctx) throws Exception {
        if (keysReady) return;
        File cf = new File(ctx.getFilesDir(), "adb_cert.pem");
        File kf = new File(ctx.getFilesDir(), "adb_key.pem");
        if (cf.exists() && kf.exists()) {
            KadbCert.INSTANCE.set(read(cf), read(kf));
        } else {
            long tenYears = System.currentTimeMillis() + 10L * 365 * 24 * 3600 * 1000;
            Pair<byte[], byte[]> p = KadbCert.INSTANCE.get(
                    2048, "PixelImsApnTuner", "PixelImsApnTuner", "PixelImsApnTuner",
                    "PixelImsApnTuner", "PixelImsApnTuner", "US",
                    tenYears, new BigInteger(64, new SecureRandom()));
            write(cf, p.getFirst());
            write(kf, p.getSecond());
        }
        keysReady = true;
    }

    /**
     * Verifies or pins the local adbd TLS server public key fingerprint (TOFU per adbd session).
     * During SPAKE2 pairing, adbd uses a temporary pairing TLS context authenticated via
     * RFC 5705 exported keying material, so pinning applies to the main ADB TLS transport.
     */
    public static synchronized void verifyOrPinServerCert(X509Certificate cert)
            throws CertificateException {
        if (pairingInProgress) return;
        try {
            byte[] encoded = cert.getPublicKey().getEncoded();
            if (encoded == null || encoded.length == 0) {
                throw new CertificateException("Empty server public key encoding");
            }
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(encoded);
            byte[] currentPin = pinnedServerPubKeyHash;
            if (currentPin == null) {
                pinnedServerPubKeyHash = digest;
            } else if (!MessageDigest.isEqual(currentPin, digest)) {
                throw new CertificateException("ADB TLS server public key fingerprint mismatch");
            }
        } catch (CertificateException e) {
            throw e;
        } catch (Exception e) {
            throw new CertificateException("Failed to verify server public key fingerprint", e);
        }
    }

    // ---------- Pairing ----------

    /** Completes one-time pairing using the 6-digit code shown in Wireless Debugging -> Pair device with pairing code. */
    public static void pair(Context ctx, final String code) throws Exception {
        initKeys(ctx);
        close();
        final int port = Discovery.find(ctx, Discovery.PAIRING, 8000);
        if (port <= 0) {
            throw new IllegalStateException(
                    L.s(ctx, R.string.err_no_pair_port));
        }
        pairingInProgress = true;
        pinnedServerPubKeyHash = null;
        try {
            BuildersKt.<Unit>runBlocking(
                    EmptyCoroutineContext.INSTANCE,
                    new Function2<CoroutineScope, Continuation<? super Unit>, Object>() {
                        @Override
                        public Object invoke(CoroutineScope scope, Continuation<? super Unit> cont) {
                            // AdbDebuggingManager splits "<base64_key> <name>" on whitespace ("\\s+")
                            // and takes token[1], so use hyphens instead of spaces.
                            return Kadb.Companion.pair(HOST, port, code, "Pixel-IMS-APN-Tuner", cont);
                        }
                    });
            Config.prefs(ctx).edit().putBoolean(K_PAIRED, true).apply();
        } finally {
            pairingInProgress = false;
        }
    }

    // ---------- Execution ----------

    public static class Out {
        public final int code;
        public final String text;
        Out(int code, String text) { this.code = code; this.text = text; }
    }

    /** Marks whether the UI wants the reusable ADB session kept open across commands. */
    public static void setKeepAlive(boolean active) {
        keepAlive = active;
    }

    /** Closes the cached ADB connection immediately (must be called off the main thread). */
    public static void close() {
        synchronized (IO_LOCK) {
            closeLocked();
        }
    }

    /** Closes the cached ADB connection only when no UI session has requested keep-alive. */
    public static void closeIfNotKeepAlive() {
        synchronized (IO_LOCK) {
            if (!keepAlive) closeLocked();
        }
    }

    /** Marks keep-alive off and closes the cached ADB connection off the main thread once idle. */
    public static void closeWhenIdle() {
        keepAlive = false;
        new Thread(new Runnable() {
            @Override public void run() {
                synchronized (IO_LOCK) {
                    if (!keepAlive) closeLocked();
                }
            }
        }, "adb-close").start();
    }

    private static void closeLocked() {
        Kadb k = activeKadb;
        activeKadb = null;
        activePort = -1;
        if (k != null) {
            try { k.close(); } catch (Throwable ignored) {}
        }
    }

    /**
     * Executes a command as shell, reusing an existing local ADB TLS connection when available
     * so Android does not re-trigger the "Wireless debugging connected" notification on every call.
     */
    public static Out exec(Context ctx, String cmd) throws Exception {
        initKeys(ctx);
        SharedPreferences p = Config.prefs(ctx);

        synchronized (IO_LOCK) {
            // 1. Reuse existing persistent TLS session if open
            if (activeKadb != null) {
                try {
                    AdbShellResponse r = activeKadb.shell(cmd);
                    return new Out(r.getExitCode(), r.getAllOutput());
                } catch (Exception e) {
                    Log.d(VolteInstrumentation.TAG, "Reused ADB connection (port " + activePort + ") failed, reconnecting", e);
                    closeLocked();
                }
            }

            // 2. If Wireless Debugging is currently off (`adb_wifi_enabled == 0`) or its cached
            // port is closed, wake it immediately without wasting 5s on an empty mDNS scan;
            // otherwise try the cached port first, fall back to mDNS rediscovery, and recover
            // stuck adbd if needed.
            int cached = p.getInt(K_PORT, -1);
            Exception last = null;
            boolean wokeFromOff = ensureWirelessDebuggingAwake(ctx, cached);
            boolean recovered = false;
            for (int attempt = wokeFromOff ? 1 : 0; attempt < 3; attempt++) {
                int port;
                if (attempt == 0) {
                    port = Discovery.isLoopbackPortOpen(cached) ? cached : -1;
                } else if (attempt == 1) {
                    port = Discovery.find(ctx, Discovery.CONNECT, wokeFromOff ? 10000 : 5000);
                } else {
                    if (!recovered) break;
                    // Allow up to 12s after adb_wifi_enabled=1 for slower SoCs (e.g. sm6150 ~9s)
                    // while waking immediately as soon as the new mDNS TLS port opens.
                    port = Discovery.find(ctx, Discovery.CONNECT, 12000);
                }
                if (port <= 0) {
                    if (attempt == 1 && recoverWirelessDebugging(ctx)) {
                        recovered = true;
                    }
                    continue;
                }
                if (attempt >= 1 && port != cached) {
                    // When adbd restarts on a new Wireless Debugging port, allow re-pinning its new TLS cert
                    pinnedServerPubKeyHash = null;
                }
                Kadb kadb = null;
                try {
                    kadb = Kadb.Companion.create(HOST, port, 10000, 120000);
                    AdbShellResponse r = kadb.shell(cmd);
                    p.edit().putInt(K_PORT, port).putBoolean(K_PAIRED, true).apply();
                    activeKadb = kadb;
                    activePort = port;
                    return new Out(r.getExitCode(), r.getAllOutput());
                } catch (Exception e) {
                    if (kadb != null) {
                        try { kadb.close(); } catch (Throwable ignored) {}
                    }
                    Log.d(VolteInstrumentation.TAG, "Port " + port + " connection failed", e);
                    last = e;
                    if (attempt == 1) {
                        if (wokeFromOff) {
                            try { Thread.sleep(400L); } catch (InterruptedException ignored) {}
                        } else if (recoverWirelessDebugging(ctx)) {
                            recovered = true;
                        }
                    }
                }
            }
            if (last != null) throw last;
            throw new IllegalStateException(
                    L.s(ctx, R.string.err_no_adb));
        }
    }

    /** Quick self-check. */
    public static boolean check(Context ctx) {
        try {
            return exec(ctx, "echo ok").text.trim().equals("ok");
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------- Helpers ----------

    private static byte[] read(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    private static void write(File f, byte[] b) throws Exception {
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(b); }
        f.setReadable(false, false);
        f.setReadable(true, true);
        f.setWritable(false, false);
        f.setWritable(true, true);
    }

    private Adb() {}
}
