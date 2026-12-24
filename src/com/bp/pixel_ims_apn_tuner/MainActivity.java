package com.bp.pixel_ims_apn_tuner;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int REQ_PHONE = 1001;
    private static final int REQ_NOTIF = 1002;
    private static final int REQ_PAIR  = 1003;

    private static final String STATE_ADV_SUBS   = "state_adv_subs";
    private static final String STATE_STEPS_OPEN = "state_steps_open";
    private static final String STATE_CP_OPEN    = "state_cp_open";
    private static final String STATE_CP_DIRTY   = "state_cp_dirty";
    private static final String STATE_CP_PRESET  = "state_cp_preset";
    private static final String STATE_DRAFT_CODE = "state_draft_code";
    private static final String STATE_LOG_TEXT   = "state_log_text";
    private static final String STATE_SCROLL_Y   = "state_scroll_y";

    private static volatile MainActivity foregroundInstance = null;

    public static boolean isActiveInForeground() {
        MainActivity inst = foregroundInstance;
        return inst != null && !inst.isScreenLockedOrOff();
    }

    private boolean isScreenLockedOrOff() {
        try {
            android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
            if (km != null && km.isKeyguardLocked()) return true;
            android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
            return pm != null && !pm.isInteractive();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private ScrollView scrollView;
    private LinearLayout root;
    private LinearLayout adbBox;
    private LinearLayout simBox;
    private LinearLayout cpBox;
    private TextView autoStopNoteView;
    private TextView logView;
    private Insets lastInsets = Insets.NONE;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private static final long AUTO_STOP_IDLE_MS = 60_000L;

    private volatile boolean busy = false;
    private volatile boolean cpBusy = false;
    private volatile boolean probing = false;
    private volatile boolean queryingIms = false;
    private boolean awaitingPermDialog = false;
    private volatile boolean externalFlowActive = false;
    private boolean adbStandby = false;
    private String pendingPairCode = null;
    private String draftPairCode = "";
    private boolean stepsExpanded = false;
    private boolean cpExpanded = false;
    private boolean cpDraftDirty = false;
    private String cpDraftPresetId = "";
    private String cpProbeText = null;
    private Boolean cpProbeOk = null;
    private int pendingRestoreScrollY = 0;
    private volatile boolean visible = false;
    private volatile boolean destroyed = false;
    private volatile boolean recreating = false;
    private Boolean adbOk = null;   // null = not probed yet
    private final Map<Integer, ImsQueryTool.SlotStatus> slotLive = new HashMap<>();
    private final Set<Integer> pollingSubs = new HashSet<>();
    private final Set<Integer> reconcilingSubs = new HashSet<>();
    private final Map<Integer, Integer> pollGen = new HashMap<>();
    private final Set<Integer> expandedAdvanced = new HashSet<>();
    private boolean subListenerRegistered = false;
    private String lastSubSig = null;

    private final Runnable idleSuspendRunnable = new Runnable() {
        @Override public void run() {
            if (destroyed || !visible || busy || cpBusy || probing || queryingIms || !pollingSubs.isEmpty()) return;
            if (!Boolean.TRUE.equals(adbOk) || adbStandby) return;
            if (!Adb.canWakeWirelessDebugging(MainActivity.this)) return;
            if (!Config.prefs(MainActivity.this).getBoolean(Config.K_AUTO_STOP_ADB, false)) return;
            final Context app = getApplicationContext();
            new Thread(new Runnable() {
                @Override public void run() {
                    if (destroyed || !visible || busy || cpBusy || probing || queryingIms || !pollingSubs.isEmpty()) return;
                    if (!Adb.canWakeWirelessDebugging(app)) return;
                    Adb.setKeepAlive(false);
                    final boolean suspended = Adb.suspendWirelessDebugging(app);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (destroyed || !visible) return;
                            if (busy || cpBusy || probing || queryingIms || !pollingSubs.isEmpty()) {
                                Adb.setKeepAlive(true);
                                return;
                            }
                            if (suspended) {
                                adbStandby = true;
                                adbOk = false;
                                log(getString(R.string.adb_standby_log));
                                render();
                            }
                        }
                    });
                }
            }, "adb-idle-suspend").start();
        }
    };

    private final Runnable onSubsChangedDebounced = new Runnable() {
        @Override public void run() {
            if (destroyed || !visible) return;
            String sig = computeActiveSubsSignature();
            if (sig.equals(lastSubSig)) return;
            lastSubSig = sig;
            reconcilingSubs.clear();
            render();
            if (adbStandby && !busy && !probing) {
                adbStandby = false;
                adbOk = null;
                render();
                probeAdb();
            } else if (Boolean.TRUE.equals(adbOk) && !busy && !queryingIms) {
                queryImsLive();
            }
        }
    };

    private final SubscriptionManager.OnSubscriptionsChangedListener subChangedListener =
            new SubscriptionManager.OnSubscriptionsChangedListener() {
                @Override public void onSubscriptionsChanged() {
                    ui.removeCallbacks(onSubsChangedDebounced);
                    ui.postDelayed(onSubsChangedDebounced, 350L);
                }
            };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Config.migratePrefsIfNeeded(this);
        setTitle(getString(R.string.app_name));

        String restoredLog = null;
        if (b != null) {
            int[] adv = b.getIntArray(STATE_ADV_SUBS);
            if (adv != null) {
                for (int id : adv) expandedAdvanced.add(id);
            }
            stepsExpanded = b.getBoolean(STATE_STEPS_OPEN, false);
            cpExpanded = b.getBoolean(STATE_CP_OPEN, false);
            cpDraftDirty = b.getBoolean(STATE_CP_DIRTY, false);
            cpDraftPresetId = b.getString(STATE_CP_PRESET, "");
            draftPairCode = b.getString(STATE_DRAFT_CODE, "");
            restoredLog = b.getString(STATE_LOG_TEXT, null);
            pendingRestoreScrollY = b.getInt(STATE_SCROLL_Y, 0);
        }

        int winBg = windowBg();
        final FrameLayout container = new FrameLayout(this) {
            @Override protected void onMeasure(int ws, int hs) {
                applyResponsivePadding(MeasureSpec.getSize(ws));
                super.onMeasure(ws, hs);
            }
        };
        container.setBackgroundColor(winBg);
        container.setForceDarkAllowed(false);

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setClipToPadding(false);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(28));
        scrollView.addView(root);

        final View statusScrim = new View(this);
        statusScrim.setBackgroundColor(winBg);

        container.addView(scrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        container.addView(statusScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.TOP));

        container.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                lastInsets = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout()
                        | WindowInsets.Type.ime());
                applyResponsivePadding(v.getWidth());
                ViewGroup.LayoutParams sp = statusScrim.getLayoutParams();
                if (sp.height != lastInsets.top) {
                    sp.height = lastInsets.top;
                    statusScrim.setLayoutParams(sp);
                }
                return insets;
            }
        });
        setContentView(container);

        // Configure edge-to-edge & system bar appearance strictly AFTER setContentView() installs
        // DecorView (on Android 12–16 with NoActionBar themes, PhoneWindow.mDecor is null beforehand).
        Window win = getWindow();
        if (win != null) {
            try {
                win.setDecorFitsSystemWindows(false);
                WindowInsetsController ic = container.getWindowInsetsController();
                if (ic == null) ic = win.getInsetsController();
                if (ic != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ic.setSystemBarsAppearance(night() ? 0 : mask, mask);
                }
            } catch (Throwable ignored) {}
        }

        root.addView(headerRow());
        root.addView(text(getString(R.string.intro), 13, false, muted()));

        root.addView(stepsCard());

        adbBox = new LinearLayout(this);
        adbBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(adbBox);

        simBox = new LinearLayout(this);
        simBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(simBox);

        cpBox = new LinearLayout(this);
        cpBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(cpBox);

        root.addView(optionsCard());

        LinearLayout logCard = card();
        logCard.addView(text(getString(R.string.log_title), 12, true, muted()));
        logView = text(restoredLog != null ? restoredLog : "—", 12, false, muted());
        logView.setTypeface(Typeface.MONOSPACE);
        logCard.addView(logView);
        root.addView(logCard);

        List<String> startupPerms = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            startupPerms.add(Manifest.permission.READ_PHONE_STATE);
        }
        if (Config.needsLocalNetworkPermission(this)) {
            startupPerms.add(Config.PERM_LOCAL_NETWORK);
        }
        if (!startupPerms.isEmpty()) {
            awaitingPermDialog = true;
            requestPermissions(startupPerms.toArray(new String[0]), REQ_PHONE);
        }
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (ev != null && ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            if (Boolean.TRUE.equals(adbOk) && !adbStandby) {
                scheduleIdleSuspendIfNeeded();
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean isAdbUsable() {
        return Boolean.TRUE.equals(adbOk) || adbStandby;
    }

    private void cancelIdleSuspend() {
        ui.removeCallbacks(idleSuspendRunnable);
    }

    private void scheduleIdleSuspendIfNeeded() {
        ui.removeCallbacks(idleSuspendRunnable);
        if (destroyed || !visible || busy || cpBusy || probing || queryingIms || !pollingSubs.isEmpty()) return;
        if (!Boolean.TRUE.equals(adbOk) || adbStandby) return;
        if (!Adb.canWakeWirelessDebugging(this)) return;
        if (Config.prefs(this).getBoolean(Config.K_AUTO_STOP_ADB, false)) {
            ui.postDelayed(idleSuspendRunnable, AUTO_STOP_IDLE_MS);
        }
    }

    @Override
    public void recreate() {
        recreating = true;
        super.recreate();
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        recreating = false;
        foregroundInstance = this;
        if (!isScreenLockedOrOff()) {
            Adb.setKeepAlive(true);
        }
        registerSubListenerIfPermitted();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (!destroyed && visible) {
            render();
            if (!isScreenLockedOrOff() && Boolean.TRUE.equals(adbOk)
                    && !busy && !queryingIms && pollingSubs.isEmpty()) {
                queryImsLive();
            }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        externalFlowActive = false;
        lastSubSig = computeActiveSubsSignature();
        render();
        if (pendingRestoreScrollY > 0 && scrollView != null) {
            final int sy = pendingRestoreScrollY;
            pendingRestoreScrollY = 0;
            scrollView.post(new Runnable() {
                @Override public void run() {
                    if (scrollView != null) scrollView.scrollTo(0, sy);
                }
            });
        }
        onUnlockedResume();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            onUnlockedResume();
        }
    }

    private void onUnlockedResume() {
        if (!visible || destroyed || isScreenLockedOrOff()) return;
        Adb.setKeepAlive(true);
        // When returning to the app after entering the pairing code in the notification shade,
        // the channel may have just become ready; re-probe so the UI updates automatically.
        if (!awaitingPermDialog && !probing && !Boolean.TRUE.equals(adbOk)) {
            adbStandby = false;
            probeAdb();
        } else if (Boolean.TRUE.equals(adbOk) && !busy && !queryingIms && pollingSubs.isEmpty()) {
            queryImsLive();
        } else {
            scheduleIdleSuspendIfNeeded();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (!expandedAdvanced.isEmpty()) {
            int[] adv = new int[expandedAdvanced.size()];
            int idx = 0;
            for (Integer id : expandedAdvanced) adv[idx++] = id;
            out.putIntArray(STATE_ADV_SUBS, adv);
        }
        out.putBoolean(STATE_STEPS_OPEN, stepsExpanded);
        out.putBoolean(STATE_CP_OPEN, cpExpanded);
        out.putBoolean(STATE_CP_DIRTY, cpDraftDirty);
        if (cpDraftPresetId != null && !cpDraftPresetId.isEmpty()) {
            out.putString(STATE_CP_PRESET, cpDraftPresetId);
        }
        if (draftPairCode != null && !draftPairCode.isEmpty()) {
            out.putString(STATE_DRAFT_CODE, draftPairCode);
        }
        if (logView != null && logView.getText() != null) {
            out.putString(STATE_LOG_TEXT, logView.getText().toString());
        }
        if (scrollView != null) {
            out.putInt(STATE_SCROLL_Y, scrollView.getScrollY());
        }
    }

    @Override protected void onStop() {
        super.onStop();
        visible = false;
        cancelIdleSuspend();
        ui.removeCallbacks(onSubsChangedDebounced);
        unregisterSubListener();
        if (!isChangingConfigurations() && !recreating) {
            if (foregroundInstance == this) {
                foregroundInstance = null;
            }
            pollingSubs.clear();
            if (foregroundInstance == null && !externalFlowActive && !awaitingPermDialog
                    && Config.prefs(this).getBoolean(Config.K_AUTO_STOP_ADB, false)) {
                final Context app = getApplicationContext();
                new Thread(new Runnable() {
                    @Override public void run() {
                        // Wait for any in-flight ADB work (Apply/Reset/probe/query) to finish
                        // before turning off Wireless Debugging so a trailing call cannot re-wake it.
                        long deadline = android.os.SystemClock.elapsedRealtime() + 45_000L;
                        while ((busy || cpBusy || probing || queryingIms) && !isActiveInForeground()
                                && android.os.SystemClock.elapsedRealtime() < deadline) {
                            try { Thread.sleep(200L); } catch (InterruptedException e) { return; }
                        }
                        if (isActiveInForeground()
                                || !Config.prefs(app).getBoolean(Config.K_AUTO_STOP_ADB, false)) {
                            return;
                        }
                        Adb.setKeepAlive(false);
                        final boolean suspended = Adb.suspendWirelessDebugging(app);
                        if (suspended) {
                            ui.post(new Runnable() {
                                @Override public void run() {
                                    if (destroyed) return;
                                    adbStandby = false;
                                    adbOk = null;
                                    if (visible && !isScreenLockedOrOff()
                                            && !probing && !awaitingPermDialog) {
                                        Adb.setKeepAlive(true);
                                        probeAdb();
                                    }
                                }
                            });
                        }
                    }
                }, "adb-auto-stop").start();
            } else if (foregroundInstance == null) {
                Adb.closeWhenIdle();
            }
        }
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (foregroundInstance == this) {
            foregroundInstance = null;
        }
        cancelIdleSuspend();
        if (!isChangingConfigurations() && !recreating && foregroundInstance == null) {
            Adb.closeWhenIdle();
        }
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        awaitingPermDialog = false;
        if (req == REQ_NOTIF) {
            if (!Config.needsLocalNetworkPermission(this) && hasPostNotificationsPermission()) {
                PairReceiver.prompt(this);
                openWirelessDebugging();
                log(getString(R.string.pair_notif_posted));
            } else if (Config.needsLocalNetworkPermission(this)
                    && !shouldShowRequestPermissionRationale(Config.PERM_LOCAL_NETWORK)) {
                openAppPermissionSettings();
            }
        } else if (req == REQ_PAIR) {
            String codeToPair = pendingPairCode;
            pendingPairCode = null;
            if (!Config.needsLocalNetworkPermission(this) && codeToPair != null) {
                runManualPair(codeToPair);
                return;
            } else if (Config.needsLocalNetworkPermission(this)
                    && !shouldShowRequestPermissionRationale(Config.PERM_LOCAL_NETWORK)) {
                openAppPermissionSettings();
            }
        }
        if (!Boolean.TRUE.equals(adbOk) && !probing) {
            adbOk = null;
            render();
            if (visible) probeAdb();
        } else {
            registerSubListenerIfPermitted();
            render();
            if (req == REQ_PHONE && Boolean.TRUE.equals(adbOk)) queryImsLive();
        }
    }

    private void registerSubListenerIfPermitted() {
        if (subListenerRegistered) return;
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) return;
        try {
            SubscriptionManager sm = getSystemService(SubscriptionManager.class);
            if (sm != null) {
                lastSubSig = computeActiveSubsSignature();
                sm.addOnSubscriptionsChangedListener(subChangedListener);
                subListenerRegistered = true;
            }
        } catch (Throwable ignored) {}
    }

    private void unregisterSubListener() {
        if (!subListenerRegistered) return;
        subListenerRegistered = false;
        try {
            SubscriptionManager sm = getSystemService(SubscriptionManager.class);
            if (sm != null) sm.removeOnSubscriptionsChangedListener(subChangedListener);
        } catch (Throwable ignored) {}
    }

    private String computeActiveSubsSignature() {
        List<SubscriptionInfo> subs = getActiveSims();
        if (subs == null || subs.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (SubscriptionInfo si : subs) {
            if (sb.length() > 0) sb.append(',');
            sb.append(si.getSubscriptionId()).append(':')
              .append(si.getSimSlotIndex()).append(':')
              .append(CarrierDb.resolvePlmn(this, si));
        }
        return sb.toString();
    }

    private boolean hasPostNotificationsPermission() {
        return android.os.Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void openAppPermissionSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", getPackageName(), null));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) {}
    }

    // ---------------- ADB channel ----------------

    private void probeAdb() {
        if (probing) return;
        cancelIdleSuspend();
        probing = true;
        adbStandby = false;
        Adb.setKeepAlive(true);
        log(getString(R.string.adb_probe));
        new Thread(new Runnable() {
            @Override public void run() {
                boolean probedOk = false;
                try {
                    probedOk = Adb.check(MainActivity.this);
                    if (probedOk) {
                        Broker.grantSelfPermissions(MainActivity.this);
                    }
                } catch (Throwable ignored) {}
                final boolean ok = probedOk;
                ui.post(new Runnable() {
                    @Override public void run() {
                        probing = false;
                        if (destroyed) return;
                        adbOk = ok;
                        adbStandby = false;
                        if (ok) PairReceiver.dismiss(MainActivity.this);
                        log(ok ? getString(R.string.adb_ready_log)
                                : getString(R.string.adb_unavail_log));
                        render();
                        if (ok && visible) {
                            queryImsLive();
                            scheduleIdleSuspendIfNeeded();
                        }
                    }
                });
            }
        }).start();
    }

    private void queryImsLive() {
        if (destroyed || !visible || queryingIms || busy || !Boolean.TRUE.equals(adbOk)) return;
        final List<SubscriptionInfo> subs = getActiveSims();
        if (subs == null || subs.isEmpty()) {
            scheduleIdleSuspendIfNeeded();
            return;
        }
        cancelIdleSuspend();
        queryingIms = true;
        render();
        new Thread(new Runnable() {
            @Override public void run() {
                Map<Integer, ImsQueryTool.SlotStatus> queried;
                try {
                    queried = Broker.querySlotStatus(MainActivity.this, subs);
                } catch (Throwable ignored) {
                    queried = new HashMap<>();
                }
                final Map<Integer, ImsQueryTool.SlotStatus> result = queried;
                ui.post(new Runnable() {
                    @Override public void run() {
                        queryingIms = false;
                        if (!result.isEmpty()) {
                            slotLive.clear();
                            slotLive.putAll(result);
                        }
                        render();
                        scheduleIdleSuspendIfNeeded();
                    }
                });
            }
        }).start();
    }

    private List<SubscriptionInfo> getActiveSims() {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) return null;
        try {
            SubscriptionManager sm = getSystemService(SubscriptionManager.class);
            List<SubscriptionInfo> raw = sm != null ? sm.getActiveSubscriptionInfoList() : null;
            if (raw == null) return null;
            List<SubscriptionInfo> out = new ArrayList<>(raw.size());
            for (SubscriptionInfo si : raw) {
                if (!Config.isNonTerrestrialSim(si)) {
                    out.add(si);
                }
            }
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private View adbCard() {
        LinearLayout c = card();
        c.addView(text(getString(R.string.adb_card_title), 12, true, muted()));

        if (adbOk == null && !adbStandby) {
            c.addView(text(getString(R.string.checking), 14, false, null));
            return c;
        }
        if (isAdbUsable()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(2), 0, 0);

            TextView ready = text(getString(adbStandby ? R.string.adb_standby : R.string.adb_ready),
                    14, !adbStandby, adbStandby ? muted() : null);
            LinearLayout.LayoutParams lpReady = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lpReady.setMarginEnd(dp(8));
            row.addView(ready, lpReady);

            Button b = pillButton(getString(R.string.recheck), false, true);
            b.setSingleLine(true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    adbStandby = false;
                    adbOk = null;
                    slotLive.clear();
                    render();
                    probeAdb();
                }
            });
            row.addView(b);
            c.addView(row);
            return c;
        }

        c.addView(text(getString(R.string.not_connected), 15, true, null));
        addNumberedSteps(c, getString(R.string.pair_steps), muted());
        if (Config.isMiuiOrHyperOs()) {
            TextView oemHint = text(getString(R.string.adb_oem_miui_hint), 12, false, muted());
            oemHint.setPadding(0, dp(4), 0, dp(2));
            c.addView(oemHint);
        } else if (Config.isOplusRom()) {
            TextView oemHint = text(getString(R.string.adb_oem_oplus_hint), 12, false, muted());
            oemHint.setPadding(0, dp(4), 0, dp(2));
            c.addView(oemHint);
        }

        Button go = pillButton(getString(R.string.start_pairing), true, false);
        LinearLayout.LayoutParams lpGo = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpGo.topMargin = dp(8);
        lpGo.bottomMargin = dp(6);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                List<String> needed = new ArrayList<>();
                if (!hasPostNotificationsPermission()) {
                    needed.add(Manifest.permission.POST_NOTIFICATIONS);
                }
                if (Config.needsLocalNetworkPermission(MainActivity.this)) {
                    needed.add(Config.PERM_LOCAL_NETWORK);
                }
                if (!needed.isEmpty()) {
                    awaitingPermDialog = true;
                    requestPermissions(needed.toArray(new String[0]), REQ_NOTIF);
                    return;
                }
                PairReceiver.prompt(MainActivity.this);
                openWirelessDebugging();
                log(getString(R.string.pair_notif_posted));
            }
        });
        c.addView(go, lpGo);

        c.addView(text(getString(R.string.manual_hint), 11, false, muted()));

        LinearLayout pairRow = new LinearLayout(this);
        pairRow.setOrientation(LinearLayout.HORIZONTAL);
        pairRow.setGravity(Gravity.CENTER_VERTICAL);
        pairRow.setPadding(0, dp(4), 0, 0);

        final EditText code = new EditText(this);
        code.setHint(getString(R.string.code_hint));
        code.setInputType(InputType.TYPE_CLASS_NUMBER);
        code.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        code.setTextColor(primaryText());
        code.setHintTextColor(muted());
        if (draftPairCode != null && !draftPairCode.isEmpty()) {
            code.setText(draftPairCode);
            code.setSelection(draftPairCode.length());
        }
        code.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                draftPairCode = s != null ? s.toString() : "";
            }
        });
        GradientDrawable codeBg = new GradientDrawable();
        codeBg.setCornerRadius(dp(12));
        codeBg.setColor(windowBg());
        codeBg.setStroke(Math.max(1, dp(1)), cardStroke());
        code.setBackground(codeBg);
        code.setPadding(dp(12), dp(9), dp(12), dp(9));
        LinearLayout.LayoutParams lpCode = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpCode.setMarginEnd(dp(8));
        pairRow.addView(code, lpCode);

        Button pair = pillButton(getString(R.string.pair), false, false);
        pair.setSingleLine(true);
        pair.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final String s = code.getText().toString().trim();
                if (s.isEmpty()) { log(getString(R.string.enter_code_first)); return; }
                if (Config.needsLocalNetworkPermission(MainActivity.this)) {
                    pendingPairCode = s;
                    awaitingPermDialog = true;
                    requestPermissions(new String[] { Config.PERM_LOCAL_NETWORK }, REQ_PAIR);
                    return;
                }
                runManualPair(s);
            }
        });
        pairRow.addView(pair);
        c.addView(pairRow);
        return c;
    }

    private void runManualPair(final String s) {
        log(getString(R.string.pairing));
        new Thread(new Runnable() {
            @Override public void run() {
                String msg;
                boolean ok = false;
                try {
                    Adb.pair(MainActivity.this, s);
                    ok = Adb.check(MainActivity.this);
                    if (ok) {
                        Broker.grantSelfPermissions(MainActivity.this);
                    }
                    msg = ok ? getString(R.string.paired_ok)
                            : getString(R.string.paired_recheck);
                } catch (Throwable t) {
                    String m = t.getMessage();
                    msg = getString(R.string.pair_failed, (m == null || m.isEmpty())
                            ? t.getClass().getSimpleName() : m);
                }
                final String fm = msg;
                final boolean fo = ok;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (fo) draftPairCode = "";
                        adbStandby = false;
                        adbOk = fo;
                        log(fm);
                        render();
                        if (fo && visible) {
                            queryImsLive();
                            scheduleIdleSuspendIfNeeded();
                        }
                    }
                });
            }
        }).start();
    }

    // ---------------- Rendering ----------------

    private void render() {
        refreshAutoStopNote();
        adbBox.removeAllViews();
        adbBox.addView(adbCard());
        renderCaptivePortalBox();

        simBox.removeAllViews();
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            LinearLayout c = card();
            c.addView(text(getString(R.string.need_phone_perm), 14, false, null));
            simBox.addView(c);
            return;
        }
        SubscriptionManager sm = getSystemService(SubscriptionManager.class);
        List<SubscriptionInfo> rawList = null;
        try { rawList = sm.getActiveSubscriptionInfoList(); } catch (Throwable ignored) {}
        List<SubscriptionInfo> list = new ArrayList<>();
        if (rawList != null) {
            for (SubscriptionInfo si : rawList) {
                if (!Config.isNonTerrestrialSim(si)) {
                    list.add(si);
                }
            }
        }
        if (list.isEmpty()) {
            LinearLayout c = card();
            c.addView(text(getString(R.string.no_sim), 14, false, null));
            simBox.addView(c);
            return;
        }
        for (SubscriptionInfo si : list) simBox.addView(simCard(si));
        if (list.size() >= 2) {
            final List<SubscriptionInfo> allSims = list;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            row.setPadding(0, dp(12), 0, 0);
            Button applyAllBtn = rowActionButton(getString(R.string.btn_apply_all), true);
            applyAllBtn.setEnabled(isAdbUsable() && !busy);
            applyAllBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { applyAllSims(allSims); }
            });
            row.addView(applyAllBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
            simBox.addView(row);
        }
    }

    private View simCard(final SubscriptionInfo si) {
        final int subId = si.getSubscriptionId();
        final int slot = ImsQueryTool.resolveSlot(this, subId, si.getSimSlotIndex());
        final SharedPreferences p = Config.prefs(this);
        LinearLayout c = card();

        CharSequence name = si.getDisplayName();
        if (name == null || name.length() == 0) name = si.getCarrierName();
        String plmn = CarrierDb.resolvePlmn(this, si);
        c.addView(text("SIM " + (slot >= 0 ? (slot + 1) : "?") + " · " + name, 16, true, null));
        c.addView(text("subId " + subId + " · slot " + slot
                + (plmn.isEmpty() ? "" : " · PLMN " + plmn), 11, false, muted()));

        CarrierDb.Entry dbEntry = CarrierDb.lookup(this, subId, plmn);
        Config.Baseline base = Config.readBaseline(this, subId);
        final Config.ImsStack stack = Config.detectImsStack(this);
        final boolean nr5g = Config.supports5gNr(this);
        final boolean aospCodec = stack.supportsAospCodecAndSipConfig();
        final boolean qtiLegacyIwlan = (stack == Config.ImsStack.QTI) && !Config.hasAospIwlan(this);
        final boolean inDb = dbEntry != null;
        final boolean inGoogle = Config.isGoogleCertifiedSim(this, dbEntry, base);

        if (stack == Config.ImsStack.SAMSUNG_ONEUI) {
            c.addView(text(getString(R.string.sim_samsung_oneui_note), 12, false, muted()));
        }
        if (inDb) {
            c.addView(text(getString(R.string.sim_carrier_db_match,
                    dbEntry.mnoName, dbEntry.capabilityTag(), dbEntry.inetName, dbEntry.remainingApnNames()),
                    12, false, muted()));
        } else if (inGoogle) {
            c.addView(text(getString(R.string.sim_google_certified), 12, false, accentOk()));
        } else if (!plmn.isEmpty()) {
            c.addView(text(getString(R.string.sim_carrier_db_none), 12, false, muted()));
        }

        c.addView(text(base.hasOverride
                ? getString(R.string.status_custom)
                : getString(R.string.status_system), 13, false, null));

        if (isAdbUsable()) {
            ImsQueryTool.SlotStatus st = slotLive.get(subId);
            final boolean isForeignSwap = base.foreignOverride || (st != null && st.staleOverride);
            final boolean missingBaseSnapshot = base.hasOverride
                    && !Config.hasValidBaseSnapshot(p, subId);
            boolean needsReconcile = (isForeignSwap || missingBaseSnapshot)
                    && !busy && reconcilingSubs.add(subId);
            if (needsReconcile) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        reconcileHotSwappedSim(subId, slot, isForeignSwap);
                    }
                });
            }
            if (st != null && !st.staleOverride && !needsReconcile) {
                String imsLabel = getString(st.imsRegistered ? R.string.ims_live_reg : R.string.ims_live_unreg);
                if (st.imsRegistered && !st.imsRegTech.isEmpty()) {
                    imsLabel = imsLabel + " (" + st.imsRegTech + ")";
                }
                c.addView(imsBadge(imsLabel, st.imsRegistered));
                if (st.hasConfig) {
                    String active = st.formatActiveFeatures(getString(R.string.eff_cfg_none));
                    c.addView(text(getString(R.string.eff_cfg_fmt, active), 12, false, muted()));
                }
            } else if (queryingIms || pollingSubs.contains(subId) || needsReconcile || busy) {
                c.addView(text(getString(R.string.ims_live_checking), 12, false, muted()));
            }
        }

        // 1. In CARRIER_DB: prefill APN/VoLTE/VoWiFi from CARRIER_DB, VoNR/5G SA from CarrierConfig; all editable.
        // 2. Not in CARRIER_DB, certified in Google profile: lock all stock-enabled features (Main + Advanced),
        //    disable S26 UA & APN, and allow applying surgical deltas only for missing capabilities.
        // 3. Neither in CARRIER_DB nor in Google profile: GSMA Profile #4 / #6 fallback (VoLTE pre-checked,
        //    optional standard 3GPP `ims` APN available as an opt-in without touching Internet APNs).
        final Config.Baseline baseRef = base;
        final boolean defApn        = inDb;
        final boolean defVolte      = inDb ? !"WIFI_ONLY".equals(dbEntry.ratMode) : (inGoogle ? base.volte : true);
        final boolean defVowifi     = inDb
                ? ("LTE_WIFI".equals(dbEntry.ratMode) || "WIFI_ONLY".equals(dbEntry.ratMode))
                : base.vowifi;
        final boolean defVonr       = nr5g && base.vonr;
        final boolean defSa         = nr5g && base.sa;

        final boolean disableApn     = inGoogle;
        final boolean lockVolte      = inGoogle && base.volte;
        final boolean lockVowifi     = inGoogle && base.vowifi;
        final boolean lockVonr       = nr5g && inGoogle && base.vonr;
        final boolean lockSa         = nr5g && inGoogle && base.sa;

        final boolean valVolte      = lockVolte  ? true  : p.getBoolean(Config.keyVolte(subId), defVolte);
        final boolean valVowifi     = lockVowifi ? true  : p.getBoolean(Config.keyVowifi(subId), defVowifi);
        final boolean valVonr       = nr5g && (lockVonr ? true : p.getBoolean(Config.keyVonr(subId), defVonr));
        final boolean valSa         = nr5g && (lockSa   ? true : p.getBoolean(Config.keySa(subId), defSa));
        final boolean valApn        = disableApn ? false : p.getBoolean(Config.keyApn(subId), defApn);

        final boolean disableS26Ua   = inGoogle || !aospCodec;
        final boolean lockEvs        = aospCodec && inGoogle && base.evs;
        final boolean lockVt         = inGoogle && base.vt;
        final boolean lockWfcRoaming = inGoogle && base.vowifi && base.wfcRoaming;
        final boolean lockUt         = inGoogle && base.ut;
        final boolean lockUssdIms    = inGoogle && base.ussdIms;
        final boolean lockCrossSim   = false;
        final boolean lockLtePlus    = inGoogle && base.ltePlus;
        final boolean lockAllowApn   = inGoogle && base.allowApn;

        final boolean defS26Ua      = aospCodec && inDb && dbEntry.hasCustomUa;
        final boolean defEvs        = aospCodec && (inDb ? dbEntry.evsEnabled : base.evs);
        final boolean defVt         = base.vt;
        final boolean defWfcRoaming = inGoogle ? (base.vowifi && base.wfcRoaming) : true;
        final boolean defUt         = inGoogle ? base.ut : true;
        final boolean defUssdIms    = inDb ? dbEntry.ussi : base.ussdIms;
        final boolean defCrossSim   = false;
        final boolean defLtePlus    = inGoogle ? base.ltePlus : true;
        final boolean defAllowApn   = inGoogle ? base.allowApn : true;

        final boolean valS26Ua      = disableS26Ua ? false : p.getBoolean(Config.keyS26Ua(subId), defS26Ua);
        final boolean valEvs        = !aospCodec   ? false : (lockEvs ? true : p.getBoolean(Config.keyEvs(subId), defEvs));
        final boolean valVt         = lockVt         ? true  : p.getBoolean(Config.keyVt(subId), defVt);
        final boolean valWfcRoaming = lockWfcRoaming ? true  : p.getBoolean(Config.keyWfcRoaming(subId), defWfcRoaming);
        final boolean valUt         = lockUt         ? true  : p.getBoolean(Config.keyUt(subId), defUt);
        final boolean valUssdIms    = lockUssdIms    ? true  : p.getBoolean(Config.keyUssdIms(subId), defUssdIms);
        final boolean valCrossSim   = lockCrossSim   ? true  : p.getBoolean(Config.keyCrossSim(subId), defCrossSim);
        final boolean valLtePlus    = lockLtePlus    ? true  : p.getBoolean(Config.keyLtePlus(subId), defLtePlus);
        final boolean valAllowApn   = lockAllowApn   ? true  : p.getBoolean(Config.keyAllowApn(subId), defAllowApn);

        final CheckBox cbVolte  = simCheck(getString(R.string.opt_volte),  valVolte,  lockVolte,  false, Config.keyVolte(subId));
        final CheckBox cbVowifi = simCheck(getString(R.string.opt_vowifi), valVowifi, lockVowifi, false, Config.keyVowifi(subId));
        final CheckBox cbVonr   = simCheck(getString(R.string.opt_vonr),   valVonr,   lockVonr,   false, Config.keyVonr(subId));
        final CheckBox cbSa     = simCheck(getString(R.string.opt_sa),     valSa,     lockSa,     false, Config.keySa(subId));
        final String apnLabel = (!inDb && !inGoogle)
                ? getString(R.string.opt_apn_gsma)
                : getString(R.string.opt_apn, CarrierDb.count(this));
        final CheckBox cbApn    = simCheck(apnLabel, valApn, false, disableApn, Config.keyApn(subId));

        final CheckBox cbS26Ua      = simCheck(getString(R.string.opt_s26_ua),      valS26Ua,      false,          disableS26Ua, Config.keyS26Ua(subId));
        final CheckBox cbEvs        = simCheck(getString(R.string.opt_evs),         valEvs,        lockEvs,        false,        Config.keyEvs(subId));
        final CheckBox cbVt         = simCheck(getString(R.string.opt_vt),          valVt,         lockVt,         false,        Config.keyVt(subId));
        final CheckBox cbWfcRoaming = simCheck(getString(R.string.opt_wfc_roaming), valWfcRoaming, lockWfcRoaming, false,        Config.keyWfcRoaming(subId));
        final CheckBox cbUt         = simCheck(getString(R.string.opt_ut),          valUt,         lockUt,         false,        Config.keyUt(subId));
        final CheckBox cbUssdIms    = simCheck(getString(R.string.opt_ussd_ims),    valUssdIms,    lockUssdIms,    false,        Config.keyUssdIms(subId));
        final CheckBox cbCrossSim   = simCheck(getString(R.string.opt_cross_sim),   valCrossSim,   lockCrossSim,   false,        Config.keyCrossSim(subId));
        final CheckBox cbLtePlus    = simCheck(getString(R.string.opt_lte_plus),    valLtePlus,    lockLtePlus,    false,        Config.keyLtePlus(subId));
        final CheckBox cbAllowApn   = simCheck(getString(R.string.opt_allow_apn),   valAllowApn,   lockAllowApn,   false,        Config.keyAllowApn(subId));

        c.addView(cbVolte);
        c.addView(cbVowifi);
        final TextView qtiWfcNote;
        if (qtiLegacyIwlan) {
            qtiWfcNote = text(getString(R.string.qti_legacy_wfc_note), 11, false, muted());
            qtiWfcNote.setPadding(dp(8), 0, 0, dp(4));
            qtiWfcNote.setVisibility(valVowifi ? View.VISIBLE : View.GONE);
            c.addView(qtiWfcNote);
        } else {
            qtiWfcNote = null;
        }
        if (nr5g) {
            c.addView(cbVonr);
            c.addView(cbSa);
        }
        c.addView(cbApn);

        // Collapsible per-SIM Advanced options
        final boolean advOpen = expandedAdvanced.contains(subId);
        final String advCollapsed = getString(R.string.adv_collapsed);
        final String advExpanded  = getString(R.string.adv_expanded);
        final TextView advHeader = text(advOpen ? advExpanded : advCollapsed, 12, true, muted());
        advHeader.setPadding(0, dp(6), 0, dp(4));
        c.addView(advHeader);

        final LinearLayout advBody = new LinearLayout(this);
        advBody.setOrientation(LinearLayout.VERTICAL);
        advBody.setPadding(dp(8), 0, 0, dp(4));
        advBody.setVisibility(advOpen ? View.VISIBLE : View.GONE);
        if (aospCodec) {
            advBody.addView(cbS26Ua);
            advBody.addView(cbEvs);
        }
        advBody.addView(cbVt);
        advBody.addView(cbWfcRoaming);
        advBody.addView(cbUt);
        advBody.addView(cbUssdIms);
        advBody.addView(cbCrossSim);
        advBody.addView(cbLtePlus);
        advBody.addView(cbAllowApn);
        c.addView(advBody);

        advHeader.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean show = advBody.getVisibility() != View.VISIBLE;
                advBody.setVisibility(show ? View.VISIBLE : View.GONE);
                advHeader.setText(show ? advExpanded : advCollapsed);
                if (show) expandedAdvanced.add(subId); else expandedAdvanced.remove(subId);
            }
        });

        final boolean hasOverrideOrApplied = base.hasOverride || p.getBoolean(Config.keyOn(subId), false);
        final Button applyBtn = rowActionButton(getString(R.string.btn_apply), true);
        final Button resetBtn = rowActionButton(getString(R.string.btn_reset), false);

        CompoundButton.OnCheckedChangeListener onOptionChanged = new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean checked) {
                if (v == cbVowifi && qtiWfcNote != null) {
                    qtiWfcNote.setVisibility(checked ? View.VISIBLE : View.GONE);
                }
                if (!v.isPressed()) return;
                String key = (String) v.getTag();
                p.edit().putBoolean(key, checked).putBoolean(Config.keyEdited(subId), true).apply();
                boolean hasDelta = !inGoogle || Config.hasGoogleDelta(
                        cbVolte.isChecked(), cbVonr.isChecked(), cbSa.isChecked(),
                        cbVowifi.isChecked(), cbWfcRoaming.isChecked(), cbVt.isChecked(),
                        cbUt.isChecked(), cbUssdIms.isChecked(), cbCrossSim.isChecked(),
                        cbAllowApn.isChecked(), cbLtePlus.isChecked(), baseRef);
                applyBtn.setEnabled(isAdbUsable() && !busy && (hasOverrideOrApplied || hasDelta));
                boolean canSystemReset = isAdbUsable() && (hasOverrideOrApplied || !inGoogle);
                boolean canLocalReset = !hasOverrideOrApplied && p.getBoolean(Config.keyEdited(subId), false);
                resetBtn.setEnabled(!busy && (canSystemReset || canLocalReset));
            }
        };
        cbVolte.setOnCheckedChangeListener(onOptionChanged);
        cbVowifi.setOnCheckedChangeListener(onOptionChanged);
        cbVonr.setOnCheckedChangeListener(onOptionChanged);
        cbSa.setOnCheckedChangeListener(onOptionChanged);
        cbApn.setOnCheckedChangeListener(onOptionChanged);
        cbS26Ua.setOnCheckedChangeListener(onOptionChanged);
        cbEvs.setOnCheckedChangeListener(onOptionChanged);
        cbVt.setOnCheckedChangeListener(onOptionChanged);
        cbWfcRoaming.setOnCheckedChangeListener(onOptionChanged);
        cbUt.setOnCheckedChangeListener(onOptionChanged);
        cbUssdIms.setOnCheckedChangeListener(onOptionChanged);
        cbCrossSim.setOnCheckedChangeListener(onOptionChanged);
        cbLtePlus.setOnCheckedChangeListener(onOptionChanged);
        cbAllowApn.setOnCheckedChangeListener(onOptionChanged);

        float btnTextPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 13f, getResources().getDisplayMetrics());
        BalancedActionRow actions = new BalancedActionRow(
                this, dp(8), dp(42), dp(10), btnTextPx);
        actions.setPadding(0, dp(10), 0, 0);

        boolean initialHasDelta = !inGoogle || Config.hasGoogleDelta(
                valVolte, valVonr, valSa, valVowifi, valWfcRoaming, valVt,
                valUt, valUssdIms, valCrossSim, valAllowApn, valLtePlus, base);
        applyBtn.setEnabled(isAdbUsable() && !busy && (hasOverrideOrApplied || initialHasDelta));
        applyBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SharedPreferences.Editor ed = p.edit()
                        .putBoolean(Config.keyVolte(subId),      cbVolte.isChecked())
                        .putBoolean(Config.keyVowifi(subId),     cbVowifi.isChecked())
                        .putBoolean(Config.keyVonr(subId),       cbVonr.isChecked())
                        .putBoolean(Config.keySa(subId),         cbSa.isChecked())
                        .putBoolean(Config.keyS26Ua(subId),      cbS26Ua.isChecked())
                        .putBoolean(Config.keyEvs(subId),        cbEvs.isChecked())
                        .putBoolean(Config.keyVt(subId),         cbVt.isChecked())
                        .putBoolean(Config.keyWfcRoaming(subId), cbWfcRoaming.isChecked())
                        .putBoolean(Config.keyUt(subId),         cbUt.isChecked())
                        .putBoolean(Config.keyUssdIms(subId),    cbUssdIms.isChecked())
                        .putBoolean(Config.keyCrossSim(subId),   cbCrossSim.isChecked())
                        .putBoolean(Config.keyLtePlus(subId),    cbLtePlus.isChecked())
                        .putBoolean(Config.keyAllowApn(subId),   cbAllowApn.isChecked());
                if (disableApn) {
                    ed.remove(Config.keyApn(subId));
                } else {
                    ed.putBoolean(Config.keyApn(subId), cbApn.isChecked());
                }
                ed.apply();
                applySim(subId, slot);
            }
        });

        boolean canSystemReset = isAdbUsable() && (hasOverrideOrApplied || !inGoogle);
        boolean canLocalReset = !hasOverrideOrApplied && p.getBoolean(Config.keyEdited(subId), false);
        resetBtn.setEnabled(!busy && (canSystemReset || canLocalReset));
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (isAdbUsable() && (hasOverrideOrApplied || !inGoogle)) {
                    resetSim(subId, slot);
                } else {
                    Config.clearSimPrefs(MainActivity.this, subId);
                    log(getString(R.string.reset_local_ok, subId));
                    render();
                }
            }
        });

        Button simSettingsBtn = rowActionButton(getString(R.string.btn_sim_settings), false);
        simSettingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSimSettings(subId); }
        });

        actions.addView(applyBtn);
        actions.addView(resetBtn);
        actions.addView(simSettingsBtn);
        c.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return c;
    }

    private CheckBox simCheck(String label, boolean checked, boolean lockedBySystem,
                              boolean disabledPlain, String key) {
        CheckBox cb = new CheckBox(this);
        cb.setText(lockedBySystem ? getString(R.string.opt_system_profile, label) : label);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cb.setChecked(checked);
        cb.setEnabled(!lockedBySystem && !disabledPlain && !busy);
        cb.setTag(key);
        styleCheckBox(cb);
        return cb;
    }

    private View stepsCard() {
        final String collapsed = getString(R.string.steps_collapsed);
        final String expanded  = getString(R.string.steps_expanded);
        LinearLayout c = card();
        final TextView header = text(stepsExpanded ? expanded : collapsed, 13, true, muted());
        header.setPadding(0, dp(2), 0, dp(2));
        c.addView(header);

        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setVisibility(stepsExpanded ? View.VISIBLE : View.GONE);
        body.setPadding(0, dp(6), 0, 0);

        TextView setupTitle = text(getString(R.string.setup_title), 14, true, null);
        setupTitle.setPadding(0, dp(2), 0, dp(4));
        body.addView(setupTitle);
        addNumberedSteps(body, getString(R.string.setup_body), null);
        if (Config.isMiuiOrHyperOs()) {
            TextView oemHint = text(getString(R.string.adb_oem_miui_hint), 12, false, muted());
            oemHint.setPadding(0, dp(4), 0, dp(2));
            body.addView(oemHint);
        } else if (Config.isOplusRom()) {
            TextView oemHint = text(getString(R.string.adb_oem_oplus_hint), 12, false, muted());
            oemHint.setPadding(0, dp(4), 0, dp(2));
            body.addView(oemHint);
        }

        TextView dailyTitle = text(getString(R.string.daily_title), 14, true, null);
        dailyTitle.setPadding(0, dp(10), 0, dp(4));
        body.addView(dailyTitle);
        addNumberedSteps(body, getString(R.string.daily_body), null);
        c.addView(body);

        header.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean show = body.getVisibility() != View.VISIBLE;
                stepsExpanded = show;
                body.setVisibility(show ? View.VISIBLE : View.GONE);
                header.setText(show ? expanded : collapsed);
            }
        });
        return c;
    }

    // ---------------- Captive Portal ----------------

    private boolean canWriteCaptivePortal() {
        return Adb.canWriteSecureSettings(this) || isAdbUsable();
    }

    private void renderCaptivePortalBox() {
        if (cpBox == null) return;
        cpBox.removeAllViews();
        cpBox.addView(captivePortalCard());
    }

    private String formatCaptivePortalActiveStatus(CaptivePortalHelper.State st) {
        if (!st.hasOverride()) {
            return getString(R.string.cp_status_default);
        }
        if (st.matchedPreset != null) {
            return getString(st.matchedPreset.nameRes);
        }
        String host = CaptivePortalHelper.extractHost(
                !st.httpsUrl.isEmpty() ? st.httpsUrl : st.httpUrl);
        return getString(R.string.cp_status_custom, host);
    }

    private CaptivePortalHelper.Preset resolveSelectedCaptivePortalPreset(CaptivePortalHelper.State st) {
        if (cpDraftDirty) {
            CaptivePortalHelper.Preset byId = CaptivePortalHelper.findPresetById(cpDraftPresetId);
            if (byId != null) return byId;
        }
        return st.defaultOrMatchedPreset();
    }

    private View captivePortalCard() {
        final CaptivePortalHelper.State st = CaptivePortalHelper.readState(this);
        final CaptivePortalHelper.Preset selectedPreset = resolveSelectedCaptivePortalPreset(st);
        final boolean canWrite = canWriteCaptivePortal();

        final String activeStatus = formatCaptivePortalActiveStatus(st);
        final String collapsedTitle = getString(R.string.cp_collapsed, activeStatus);
        final String expandedTitle  = getString(R.string.cp_expanded, activeStatus);

        LinearLayout c = card();
        final TextView header = text(cpExpanded ? expandedTitle : collapsedTitle,
                13, true, st.hasOverride() ? accentOk() : muted());
        header.setPadding(0, dp(2), 0, dp(2));
        c.addView(header);

        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setVisibility(cpExpanded ? View.VISIBLE : View.GONE);
        body.setPadding(0, dp(6), 0, 0);

        TextView desc = text(getString(R.string.cp_desc), 12, false, muted());
        desc.setPadding(0, 0, 0, dp(4));
        body.addView(desc);

        if (st.overlay.overridesSettingsGlobal()) {
            TextView rroNote = text(
                    getString(R.string.cp_rro_note, st.overlay.activeOverlayHost()),
                    11, false, accentWarn());
            rroNote.setPadding(0, 0, 0, dp(6));
            body.addView(rroNote);
        }

        // Preset selector row
        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetRow.setGravity(Gravity.CENTER_VERTICAL);
        presetRow.setPadding(0, dp(2), 0, dp(2));

        TextView presetLabel = text(getString(R.string.cp_preset_label), 13, true, null);
        LinearLayout.LayoutParams lpPresetLbl = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpPresetLbl.setMarginEnd(dp(8));
        presetRow.addView(presetLabel, lpPresetLbl);

        String pickerLabel = selectedPreset != null
                ? getString(selectedPreset.nameRes)
                : activeStatus;
        final Button presetBtn = pillButton(pickerLabel + "  \u25BE", false, true);
        presetBtn.setSingleLine(true);
        presetBtn.setEllipsize(TextUtils.TruncateAt.END);
        presetBtn.setMaxWidth(dp(236));
        presetBtn.setEnabled(!cpBusy);
        presetRow.addView(presetBtn);
        body.addView(presetRow);

        final TextView probeView = text(cpProbeText != null ? cpProbeText : "",
                12, cpProbeOk != null,
                cpProbeOk == null ? muted() : (cpProbeOk.booleanValue() ? accentOk() : accentWarn()));
        probeView.setPadding(dp(2), dp(6), dp(2), dp(2));
        probeView.setVisibility(cpProbeText != null ? View.VISIBLE : View.GONE);
        body.addView(probeView);

        presetBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final CaptivePortalHelper.Preset[] presets = CaptivePortalHelper.PRESETS;
                CharSequence[] names = new CharSequence[presets.length];
                int checked = -1;
                for (int i = 0; i < presets.length; i++) {
                    names[i] = getString(presets[i].nameRes);
                    if (selectedPreset != null && selectedPreset.id.equals(presets[i].id)) {
                        checked = i;
                    }
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.cp_preset_label)
                        .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                d.dismiss();
                                if (which < 0 || which >= presets.length) return;
                                CaptivePortalHelper.Preset chosen = presets[which];
                                cpDraftPresetId = chosen.id;
                                cpDraftDirty = true;
                                cpProbeText = null;
                                cpProbeOk = null;
                                renderCaptivePortalBox();
                            }
                        })
                        .show();
            }
        });

        final Button applyBtn = rowActionButton(getString(R.string.btn_apply), true);
        final Button testBtn  = rowActionButton(getString(R.string.cp_btn_test), false);
        final Button resetBtn = rowActionButton(getString(R.string.btn_reset), false);

        applyBtn.setEnabled(!cpBusy && canWrite && selectedPreset != null);
        testBtn.setEnabled(!cpBusy);
        resetBtn.setEnabled(!cpBusy && ((st.hasOverride() && canWrite) || cpDraftDirty));

        applyBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (selectedPreset != null) {
                    applyCaptivePortal(selectedPreset);
                }
            }
        });
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String testHttp = selectedPreset != null
                        ? selectedPreset.httpUrl : st.effectiveProbeHttpUrl();
                String testHttps = selectedPreset != null
                        ? selectedPreset.httpsUrl : st.effectiveProbeHttpsUrl();
                probeCaptivePortal(testHttp, testHttps);
            }
        });
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (st.hasOverride() && canWriteCaptivePortal()) {
                    resetCaptivePortal();
                } else {
                    cpDraftDirty = false;
                    cpDraftPresetId = "";
                    cpProbeText = null;
                    cpProbeOk = null;
                    renderCaptivePortalBox();
                }
            }
        });

        float btnTextPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 13f, getResources().getDisplayMetrics());
        BalancedActionRow actions = new BalancedActionRow(
                this, dp(8), dp(42), dp(10), btnTextPx);
        actions.setPadding(0, dp(8), 0, 0);
        actions.addView(applyBtn);
        actions.addView(testBtn);
        actions.addView(resetBtn);
        body.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(body);

        header.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean show = body.getVisibility() != View.VISIBLE;
                cpExpanded = show;
                body.setVisibility(show ? View.VISIBLE : View.GONE);
                header.setText(show ? expandedTitle : collapsedTitle);
            }
        });
        return c;
    }

    private void probeCaptivePortal(final String httpRaw, final String httpsRaw) {
        if (cpBusy) return;
        cpBusy = true;
        cpProbeText = getString(R.string.cp_probing);
        cpProbeOk = null;
        renderCaptivePortalBox();
        new Thread(new Runnable() {
            @Override public void run() {
                final CaptivePortalHelper.ProbeResult res =
                        CaptivePortalHelper.probeUrls(httpRaw, httpsRaw);
                ui.post(new Runnable() {
                    @Override public void run() {
                        cpBusy = false;
                        if (destroyed) return;
                        boolean ok = res.isOk();
                        cpProbeOk = Boolean.valueOf(ok);
                        cpProbeText = (ok ? "\u2713  " : "\u26A0  ") + res.summary();
                        log(cpProbeText);
                        renderCaptivePortalBox();
                        scheduleIdleSuspendIfNeeded();
                    }
                });
            }
        }, "cp-probe").start();
    }

    private void applyCaptivePortal(final CaptivePortalHelper.Preset preset) {
        if (cpBusy || preset == null) return;
        cancelIdleSuspend();
        cpBusy = true;
        if (!Adb.canWriteSecureSettings(this)) {
            adbStandby = false;
            Adb.setKeepAlive(true);
        }
        renderCaptivePortalBox();
        new Thread(new Runnable() {
            @Override public void run() {
                final CaptivePortalHelper.OpResult res =
                        CaptivePortalHelper.applyPreset(MainActivity.this, preset);
                ui.post(new Runnable() {
                    @Override public void run() {
                        cpBusy = false;
                        if (destroyed) return;
                        if (res.usedAdb && res.ok) {
                            adbOk = true;
                            adbStandby = false;
                        }
                        if (res.ok) {
                            cpDraftDirty = false;
                            cpDraftPresetId = "";
                            cpProbeText = null;
                            cpProbeOk = null;
                        }
                        log(getString(res.ok ? R.string.result_ok : R.string.result_fail, res.message));
                        render();
                        scheduleIdleSuspendIfNeeded();
                    }
                });
            }
        }, "cp-apply").start();
    }

    private void resetCaptivePortal() {
        if (cpBusy) return;
        cancelIdleSuspend();
        cpBusy = true;
        if (!Adb.canWriteSecureSettings(this)) {
            adbStandby = false;
            Adb.setKeepAlive(true);
        }
        renderCaptivePortalBox();
        new Thread(new Runnable() {
            @Override public void run() {
                final CaptivePortalHelper.OpResult res =
                        CaptivePortalHelper.resetToDefault(MainActivity.this);
                ui.post(new Runnable() {
                    @Override public void run() {
                        cpBusy = false;
                        if (destroyed) return;
                        if (res.usedAdb && res.ok) {
                            adbOk = true;
                            adbStandby = false;
                        }
                        if (res.ok) {
                            cpDraftDirty = false;
                            cpDraftPresetId = "";
                            cpProbeText = null;
                            cpProbeOk = null;
                        }
                        log(getString(res.ok ? R.string.result_ok : R.string.result_fail, res.message));
                        render();
                        scheduleIdleSuspendIfNeeded();
                    }
                });
            }
        }, "cp-reset").start();
    }

    private void refreshAutoStopNote() {
        if (autoStopNoteView == null) return;
        boolean manualWake = Adb.isPaired(this) && !Adb.canWakeWirelessDebugging(this)
                && (Adb.isDirectAdbWifiWriteRefused(this) || Boolean.TRUE.equals(adbOk));
        autoStopNoteView.setText(getString(manualWake
                ? R.string.opt_auto_stop_adb_manual_wake_note
                : R.string.opt_auto_stop_adb_note));
    }

    private LinearLayout optionsCard() {
        final SharedPreferences p = Config.prefs(this);
        LinearLayout c = card();
        c.addView(text(getString(R.string.options), 12, true, muted()));
        c.addView(check(getString(R.string.opt_boot), Config.K_BOOT, false, p, null));
        final TextView autoStopNote = text(getString(R.string.opt_auto_stop_adb_note), 11, false, muted());
        autoStopNote.setPadding(dp(8), 0, 0, dp(2));
        autoStopNote.setVisibility(p.getBoolean(Config.K_AUTO_STOP_ADB, false) ? View.VISIBLE : View.GONE);
        autoStopNoteView = autoStopNote;
        refreshAutoStopNote();
        c.addView(check(getString(R.string.opt_auto_stop_adb), Config.K_AUTO_STOP_ADB, false, p, autoStopNote));
        c.addView(autoStopNote);
        return c;
    }

    private CheckBox check(String label, final String key, boolean def, final SharedPreferences p,
                           final TextView subNote) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cb.setChecked(p.getBoolean(key, def));
        styleCheckBox(cb);
        cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                p.edit().putBoolean(key, on).apply();
                if (subNote != null) {
                    subNote.setVisibility(on ? View.VISIBLE : View.GONE);
                }
                if (Config.K_BOOT.equals(key) && !on) {
                    BootReapplyJobService.cancel(MainActivity.this);
                } else if (Config.K_AUTO_STOP_ADB.equals(key)) {
                    refreshAutoStopNote();
                    if (on) {
                        if (Boolean.TRUE.equals(adbOk) && !Adb.canWakeWirelessDebugging(MainActivity.this)) {
                            new Thread(new Runnable() {
                                @Override public void run() {
                                    Broker.grantSelfPermissions(MainActivity.this);
                                    ui.post(new Runnable() {
                                        @Override public void run() {
                                            if (!destroyed) {
                                                refreshAutoStopNote();
                                                scheduleIdleSuspendIfNeeded();
                                            }
                                        }
                                    });
                                }
                            }).start();
                        }
                        scheduleIdleSuspendIfNeeded();
                    } else {
                        cancelIdleSuspend();
                        if (adbStandby && !probing) {
                            adbStandby = false;
                            adbOk = null;
                            render();
                            probeAdb();
                        }
                    }
                }
            }
        });
        return cb;
    }

    // ---------------- Actions ----------------

    private void applySim(final int subId, final int slot) {
        if (busy) return;
        cancelIdleSuspend();
        busy = true;
        adbStandby = false;
        Adb.setKeepAlive(true);
        pollingSubs.remove(subId);
        int gen = nextPollGen(subId);
        render();
        log(getString(R.string.applying, subId));
        final SharedPreferences p = Config.prefs(this);
        final boolean expectIms = p.getBoolean(Config.keyVolte(subId), true)
                || p.getBoolean(Config.keyVowifi(subId), false)
                || p.getBoolean(Config.keyVonr(subId), false);
        final boolean preferWifi = p.getBoolean(Config.keyVowifi(subId), false)
                && Adb.isWifiConnected(this);
        new Thread(new Runnable() {
            @Override public void run() {
                if (!Adb.canWriteSecureSettings(MainActivity.this)) {
                    Broker.grantSelfPermissions(MainActivity.this);
                }
                final Broker.Result r = Broker.apply(MainActivity.this, subId, slot, true, null, false);
                if (r.ok && r.detached) {
                    Config.prefs(MainActivity.this).edit()
                            .putBoolean(Config.keyOn(subId), true).apply();
                }
                ui.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (r.ok) {
                            adbOk = true;
                            adbStandby = false;
                        } else if (!Boolean.TRUE.equals(adbOk)) {
                            adbOk = false;
                        }
                        log(getString(r.ok ? R.string.result_ok : R.string.result_fail, r.text));
                        if (r.ok && !r.detached) {
                            slotLive.remove(subId);
                            pollingSubs.add(subId);
                            render();
                            pollImsAfterApply(subId, expectIms, preferWifi, gen);
                        } else {
                            render();
                            scheduleIdleSuspendIfNeeded();
                        }
                    }
                });
            }
        }).start();
    }

    private int nextPollGen(int subId) {
        Integer prev = pollGen.get(subId);
        int next = (prev == null ? 0 : prev) + 1;
        pollGen.put(subId, next);
        return next;
    }

    /**
     * Non-blocking background IMS & effective CarrierConfig status poll after fast Apply so the UI
     * stays responsive even for data-only / roaming SIMs whose IMS cannot register.
     */
    private void pollImsAfterApply(final int subId, final boolean expectIms,
                                   final boolean preferWifi, final int gen) {
        final boolean isQti = Config.detectImsStack(this) == Config.ImsStack.QTI;
        final long[] delaysMs = expectIms
                ? (isQti ? new long[] { 5_000L, 7_000L, 8_000L, 8_000L } : new long[] { 5_000L, 7_000L })
                : new long[] { 2_000L };
        new Thread(new Runnable() {
            @Override public void run() {
                for (int i = 0; i < delaysMs.length; i++) {
                    try { Thread.sleep(delaysMs[i]); } catch (InterruptedException e) { return; }
                    if (destroyed || !visible) return;
                    // Avoid overlapping with another foreground am instrument call
                    while (busy && !destroyed && visible) {
                        try { Thread.sleep(500L); } catch (InterruptedException e) { return; }
                    }
                    if (destroyed || !visible) return;
                    final List<SubscriptionInfo> subs = getActiveSims();
                    if (subs == null || subs.isEmpty()) break;
                    final Map<Integer, ImsQueryTool.SlotStatus> result =
                            Broker.querySlotStatus(MainActivity.this, subs);
                    final ImsQueryTool.SlotStatus st = result.get(subId);
                    final boolean isLast = (i == delaysMs.length - 1);
                    final boolean matched = (st != null && st.imsRegistered == expectIms);
                    if (matched || isLast) {
                        ui.post(new Runnable() {
                            @Override public void run() {
                                Integer curGen = pollGen.get(subId);
                                if (curGen == null || curGen != gen) return;
                                pollingSubs.remove(subId);
                                if (!result.isEmpty()) slotLive.putAll(result);
                                render();
                                scheduleIdleSuspendIfNeeded();
                            }
                        });
                        // If VoWiFi was requested and cellular VoLTE registered first while the
                        // IWLAN ePDG tunnel is still coming up, quietly refresh once more at +4s.
                        if (matched && expectIms && preferWifi && st != null && "VoLTE".equals(st.imsRegTech)) {
                            try { Thread.sleep(4_000L); } catch (InterruptedException e) { return; }
                            if (destroyed || !visible || busy) return;
                            final List<SubscriptionInfo> subs2 = getActiveSims();
                            if (subs2 != null && !subs2.isEmpty()) {
                                final Map<Integer, ImsQueryTool.SlotStatus> result2 =
                                        Broker.querySlotStatus(MainActivity.this, subs2);
                                if (!result2.isEmpty()) {
                                    ui.post(new Runnable() {
                                        @Override public void run() {
                                            Integer curGen = pollGen.get(subId);
                                            if (curGen == null || curGen != gen) return;
                                            slotLive.putAll(result2);
                                            render();
                                            scheduleIdleSuspendIfNeeded();
                                        }
                                    });
                                }
                            }
                        }
                        return;
                    }
                }
                ui.post(new Runnable() {
                    @Override public void run() {
                        Integer curGen = pollGen.get(subId);
                        if (curGen != null && curGen == gen) {
                            pollingSubs.remove(subId);
                            render();
                            scheduleIdleSuspendIfNeeded();
                        }
                    }
                });
            }
        }).start();
    }

    private void reconcileHotSwappedSim(final int subId, final int slot, final boolean isForeignSwap) {
        if (busy || destroyed) return;
        cancelIdleSuspend();
        busy = true;
        adbStandby = false;
        Adb.setKeepAlive(true);
        pollingSubs.remove(subId);
        nextPollGen(subId);
        render();
        final SharedPreferences p = Config.prefs(this);
        final boolean reapplySaved = isForeignSwap
                ? (p.getBoolean(Config.K_BOOT, false) && p.getBoolean(Config.keyOn(subId), false))
                : true;
        new Thread(new Runnable() {
            @Override public void run() {
                final Broker.Result r = reapplySaved
                        ? Broker.apply(MainActivity.this, subId, slot, true, false, false)
                        : Broker.cleanStaleOverride(MainActivity.this, subId, slot);
                ui.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (r.ok) {
                            adbOk = true;
                            adbStandby = false;
                        }
                        slotLive.remove(subId);
                        if (!destroyed) {
                            if (isForeignSwap) {
                                log(getString(reapplySaved
                                        ? R.string.swap_notif_title_ok
                                        : R.string.swap_notif_title_clean));
                            }
                            render();
                            if (visible && Boolean.TRUE.equals(adbOk)) {
                                queryImsLive();
                            } else {
                                scheduleIdleSuspendIfNeeded();
                            }
                        }
                    }
                });
            }
        }, "reconcile-sim-" + subId).start();
    }

    private void resetSim(final int subId, final int slot) {
        if (busy) return;
        cancelIdleSuspend();
        busy = true;
        adbStandby = false;
        Adb.setKeepAlive(true);
        pollingSubs.remove(subId);
        nextPollGen(subId);
        render();
        log(getString(R.string.resetting, subId));
        final SharedPreferences p = Config.prefs(this);
        final boolean wasOn = p.getBoolean(Config.keyOn(subId), false);
        p.edit().putBoolean(Config.keyOn(subId), false).apply();
        new Thread(new Runnable() {
            @Override public void run() {
                if (!Adb.canWriteSecureSettings(MainActivity.this)) {
                    Broker.grantSelfPermissions(MainActivity.this);
                }
                final Broker.Result r = Broker.apply(MainActivity.this, subId, slot, false);
                if (r.ok && !r.detached) {
                    Config.clearSimPrefs(MainActivity.this, subId);
                } else if (!r.ok && wasOn) {
                    p.edit().putBoolean(Config.keyOn(subId), true).apply();
                }
                ui.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (r.ok) {
                            adbOk = true;
                            adbStandby = false;
                        } else if (!Boolean.TRUE.equals(adbOk)) {
                            adbOk = false;
                        }
                        slotLive.remove(subId);
                        if (r.ims != null) {
                            slotLive.put(subId, ImsQueryTool.SlotStatus.fromImsOnly(r.ims, r.imsTech));
                        }
                        log(getString(r.ok ? R.string.result_ok : R.string.result_fail, r.text));
                        render();
                        if (r.ok && !r.detached && visible) {
                            queryImsLive();
                            ui.postDelayed(new Runnable() {
                                @Override public void run() {
                                    if (!destroyed && visible && !busy && !queryingIms) {
                                        queryImsLive();
                                    }
                                }
                            }, 4_000L);
                        } else {
                            scheduleIdleSuspendIfNeeded();
                        }
                    }
                });
            }
        }).start();
    }

    private boolean ensureSimResolvedPrefsSaved(SubscriptionInfo si) {
        final int subId = si.getSubscriptionId();
        final SharedPreferences p = Config.prefs(this);
        String plmn = CarrierDb.resolvePlmn(this, si);
        CarrierDb.Entry dbEntry = CarrierDb.lookup(this, subId, plmn);
        Config.Baseline base = Config.readBaseline(this, subId);
        boolean nr5g = Config.supports5gNr(this);
        boolean aospCodec = Config.detectImsStack(this).supportsAospCodecAndSipConfig();

        boolean inDb = dbEntry != null;
        boolean inGoogle = Config.isGoogleCertifiedSim(this, dbEntry, base);

        boolean defApn    = inDb;
        boolean defVolte  = inDb ? !"WIFI_ONLY".equals(dbEntry.ratMode) : (inGoogle ? base.volte : true);
        boolean defVowifi = inDb
                ? ("LTE_WIFI".equals(dbEntry.ratMode) || "WIFI_ONLY".equals(dbEntry.ratMode))
                : base.vowifi;
        boolean defVonr   = nr5g && base.vonr;
        boolean defSa     = nr5g && base.sa;

        boolean disableApn     = inGoogle;
        boolean lockVolte      = inGoogle && base.volte;
        boolean lockVowifi     = inGoogle && base.vowifi;
        boolean lockVonr       = nr5g && inGoogle && base.vonr;
        boolean lockSa         = nr5g && inGoogle && base.sa;
        boolean disableS26Ua   = inGoogle || !aospCodec;
        boolean lockEvs        = aospCodec && inGoogle && base.evs;
        boolean lockVt         = inGoogle && base.vt;
        boolean lockWfcRoaming = inGoogle && base.vowifi && base.wfcRoaming;
        boolean lockUt         = inGoogle && base.ut;
        boolean lockUssdIms    = inGoogle && base.ussdIms;
        boolean lockCrossSim   = false;
        boolean lockLtePlus    = inGoogle && base.ltePlus;
        boolean lockAllowApn   = inGoogle && base.allowApn;

        boolean defS26Ua      = aospCodec && inDb && dbEntry.hasCustomUa;
        boolean defEvs        = aospCodec && (inDb ? dbEntry.evsEnabled : base.evs);
        boolean defVt         = base.vt;
        boolean defWfcRoaming = inGoogle ? (base.vowifi && base.wfcRoaming) : true;
        boolean defUt         = inGoogle ? base.ut : true;
        boolean defUssdIms    = inDb ? dbEntry.ussi : base.ussdIms;
        boolean defCrossSim   = false;
        boolean defLtePlus    = inGoogle ? base.ltePlus : true;
        boolean defAllowApn   = inGoogle ? base.allowApn : true;

        boolean valVolte      = lockVolte      ? true  : p.getBoolean(Config.keyVolte(subId), defVolte);
        boolean valVowifi     = lockVowifi     ? true  : p.getBoolean(Config.keyVowifi(subId), defVowifi);
        boolean valVonr       = nr5g && (lockVonr ? true : p.getBoolean(Config.keyVonr(subId), defVonr));
        boolean valSa         = nr5g && (lockSa   ? true : p.getBoolean(Config.keySa(subId), defSa));
        boolean valS26Ua      = disableS26Ua ? false : p.getBoolean(Config.keyS26Ua(subId), defS26Ua);
        boolean valEvs        = !aospCodec   ? false : (lockEvs ? true : p.getBoolean(Config.keyEvs(subId), defEvs));
        boolean valVt         = lockVt         ? true  : p.getBoolean(Config.keyVt(subId), defVt);
        boolean valWfcRoaming = lockWfcRoaming ? true  : p.getBoolean(Config.keyWfcRoaming(subId), defWfcRoaming);
        boolean valUt         = lockUt         ? true  : p.getBoolean(Config.keyUt(subId), defUt);
        boolean valUssdIms    = lockUssdIms    ? true  : p.getBoolean(Config.keyUssdIms(subId), defUssdIms);
        boolean valCrossSim   = lockCrossSim   ? true  : p.getBoolean(Config.keyCrossSim(subId), defCrossSim);
        boolean valLtePlus    = lockLtePlus    ? true  : p.getBoolean(Config.keyLtePlus(subId), defLtePlus);
        boolean valAllowApn   = lockAllowApn   ? true  : p.getBoolean(Config.keyAllowApn(subId), defAllowApn);

        SharedPreferences.Editor ed = p.edit()
                .putBoolean(Config.keyVolte(subId),      valVolte)
                .putBoolean(Config.keyVowifi(subId),     valVowifi)
                .putBoolean(Config.keyVonr(subId),       valVonr)
                .putBoolean(Config.keySa(subId),         valSa)
                .putBoolean(Config.keyS26Ua(subId),      valS26Ua)
                .putBoolean(Config.keyEvs(subId),        valEvs)
                .putBoolean(Config.keyVt(subId),         valVt)
                .putBoolean(Config.keyWfcRoaming(subId), valWfcRoaming)
                .putBoolean(Config.keyUt(subId),         valUt)
                .putBoolean(Config.keyUssdIms(subId),    valUssdIms)
                .putBoolean(Config.keyCrossSim(subId),   valCrossSim)
                .putBoolean(Config.keyLtePlus(subId),    valLtePlus)
                .putBoolean(Config.keyAllowApn(subId),   valAllowApn);
        if (disableApn) {
            ed.remove(Config.keyApn(subId));
        } else {
            ed.putBoolean(Config.keyApn(subId), p.getBoolean(Config.keyApn(subId), defApn));
        }
        ed.apply();

        boolean hasDelta = !inGoogle || Config.hasGoogleDelta(
                valVolte, valVonr, valSa, valVowifi, valWfcRoaming, valVt,
                valUt, valUssdIms, valCrossSim, valAllowApn, valLtePlus, base);
        return hasDelta || base.hasOverride || p.getBoolean(Config.keyOn(subId), false);
    }

    private void applyAllSims(final List<SubscriptionInfo> sims) {
        if (busy || sims == null || sims.isEmpty()) return;
        final List<SubscriptionInfo> targetSims = new java.util.ArrayList<>();
        final Map<Integer, Integer> gens = new HashMap<>();
        final Map<Integer, Boolean> expects = new HashMap<>();
        final Map<Integer, Boolean> preferWifis = new HashMap<>();
        final SharedPreferences p = Config.prefs(this);
        final boolean wifiUp = Adb.isWifiConnected(this);
        for (SubscriptionInfo si : sims) {
            if (!ensureSimResolvedPrefsSaved(si)) continue;
            targetSims.add(si);
            int subId = si.getSubscriptionId();
            pollingSubs.remove(subId);
            gens.put(subId, nextPollGen(subId));
            boolean wantVowifi = p.getBoolean(Config.keyVowifi(subId), false);
            boolean expectIms = p.getBoolean(Config.keyVolte(subId), true)
                    || wantVowifi
                    || p.getBoolean(Config.keyVonr(subId), false);
            expects.put(subId, expectIms);
            preferWifis.put(subId, wantVowifi && wifiUp);
        }
        if (targetSims.isEmpty()) {
            render();
            return;
        }
        cancelIdleSuspend();
        busy = true;
        adbStandby = false;
        Adb.setKeepAlive(true);
        render();
        log(getString(R.string.applying_all));
        new Thread(new Runnable() {
            @Override public void run() {
                if (!Adb.canWriteSecureSettings(MainActivity.this)) {
                    Broker.grantSelfPermissions(MainActivity.this);
                }
                final StringBuilder summary = new StringBuilder();
                boolean allOk = true;
                final List<Integer> okSubs = new java.util.ArrayList<>();
                for (SubscriptionInfo si : targetSims) {
                    int subId = si.getSubscriptionId();
                    int slot = ImsQueryTool.resolveSlot(MainActivity.this, subId, si.getSimSlotIndex());
                    Broker.Result r = Broker.apply(MainActivity.this, subId, slot, true, null, false);
                    if (r.ok) {
                        okSubs.add(subId);
                    } else {
                        allOk = false;
                    }
                    if (summary.length() > 0) summary.append(" | ");
                    summary.append("SIM ").append(slot >= 0 ? (slot + 1) : subId).append(": ").append(r.text);
                }
                final boolean finalOk = allOk;
                final String finalText = summary.toString();
                ui.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (!okSubs.isEmpty()) {
                            adbOk = true;
                            adbStandby = false;
                        } else if (!Boolean.TRUE.equals(adbOk)) {
                            adbOk = false;
                        }
                        log(getString(finalOk ? R.string.result_ok : R.string.result_fail, finalText));
                        for (Integer subId : okSubs) {
                            slotLive.remove(subId);
                            pollingSubs.add(subId);
                        }
                        render();
                        if (okSubs.isEmpty()) {
                            scheduleIdleSuspendIfNeeded();
                        } else {
                            for (Integer subId : okSubs) {
                                Integer g = gens.get(subId);
                                Boolean exp = expects.get(subId);
                                Boolean pw = preferWifis.get(subId);
                                if (g != null && exp != null) {
                                    pollImsAfterApply(subId, exp, Boolean.TRUE.equals(pw), g);
                                }
                            }
                        }
                    }
                });
            }
        }).start();
    }

    private void openSimSettings(int subId) {
        try {
            Intent i = new Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                i.putExtra(Settings.EXTRA_SUB_ID, subId);
            }
            startActivity(i);
            return;
        } catch (Throwable ignored) {}
        try {
            Intent i = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) {}
    }

    private void openWirelessDebugging() {
        externalFlowActive = true;
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            i.putExtra(":settings:fragment_args_key", "toggle_adb_wireless");
            startActivity(i);
        } catch (Throwable t) {
            log(getString(R.string.no_dev_settings));
        }
    }

    private void log(String s) { if (logView != null) logView.setText(s); }

    // ---------------- Language ----------------

    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(L.wrap(base));
    }

    /** Title + installed version subtitle + language selector button in the top-right corner. */
    private View headerRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(getString(R.string.app_name), 24, true, null);
        title.setPadding(0, 0, 0, 0);
        titleBox.addView(title);
        String ver = appVersionLabel();
        if (!ver.isEmpty()) {
            TextView verView = text(ver, 12, false, muted());
            verView.setPadding(0, dp(2), 0, dp(2));
            titleBox.addView(verView);
        }
        LinearLayout.LayoutParams lpTitle = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpTitle.setMarginEnd(dp(8));
        row.addView(titleBox, lpTitle);

        Button lang = pillButton(L.NAMES[L.index(this)] + "  ▾", false, true);
        lang.setSingleLine(true);
        lang.setEllipsize(TextUtils.TruncateAt.END);
        lang.setMaxWidth(dp(156));
        lang.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickLanguage(); }
        });
        row.addView(lang);
        return row;
    }

    private String appVersionLabel() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (v != null && !v.isEmpty()) {
                return (v.startsWith("v") || v.startsWith("V")) ? v : ("v" + v);
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private void pickLanguage() {
        final int cur = L.index(this);
        new AlertDialog.Builder(this)
                .setTitle(R.string.language)
                .setSingleChoiceItems(L.NAMES, cur, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        if (which == cur) return;
                        L.set(MainActivity.this, which);
                        recreate();
                    }
                })
                .show();
    }

    // ---------------- Helpers ----------------

    /**
     * Applies edge-to-edge system/cutout/IME insets and centers the content column (`<= 600dp`)
     * on wide screens (Pixel Fold / 9–11 Pro Fold inner displays, Pixel Tablet, and Landscape).
     */
    private void applyResponsivePadding(int containerWidth) {
        if (root == null) return;
        int basePadH = dp(16);
        int safeW = Math.max(0, containerWidth - lastInsets.left - lastInsets.right);
        int maxCol = dp(600);
        int extraSide = safeW > maxCol ? (safeW - maxCol) / 2 : 0;
        int pl = basePadH + lastInsets.left + extraSide;
        int pt = dp(14) + lastInsets.top;
        int pr = basePadH + lastInsets.right + extraSide;
        int pb = dp(24) + lastInsets.bottom;
        if (root.getPaddingLeft() != pl || root.getPaddingTop() != pt
                || root.getPaddingRight() != pr || root.getPaddingBottom() != pb) {
            root.setPadding(pl, pt, pr, pb);
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private boolean night() {
        int m = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return m == Configuration.UI_MODE_NIGHT_YES;
    }

    private int sysColor(int resId, int fallback) {
        try {
            return getColor(resId);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int withAlpha(int rgb, int alpha) {
        return (rgb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private int windowBg() {
        return night()
                ? sysColor(android.R.color.system_neutral1_900, 0xFF131318)
                : sysColor(android.R.color.system_neutral1_50, 0xFFF5F6FA);
    }

    private int cardBg() {
        return night()
                ? sysColor(android.R.color.system_neutral1_800, 0xFF1F1F26)
                : sysColor(android.R.color.system_neutral1_0, 0xFFFFFFFF);
    }

    private int cardStroke() {
        return night()
                ? sysColor(android.R.color.system_neutral2_700, 0xFF353542)
                : sysColor(android.R.color.system_neutral2_100, 0xFFE1E2EC);
    }

    private int primaryText() {
        return night()
                ? sysColor(android.R.color.system_neutral1_50, 0xFFE5E4EC)
                : sysColor(android.R.color.system_neutral1_900, 0xFF1B1B21);
    }

    private Integer muted() {
        return night()
                ? sysColor(android.R.color.system_neutral2_200, 0xFFC6C5D4)
                : sysColor(android.R.color.system_neutral2_600, 0xFF5C5D6B);
    }

    private int accentFill() {
        return night()
                ? sysColor(android.R.color.system_accent1_200, 0xFFA8C7FA)
                : sysColor(android.R.color.system_accent1_600, 0xFF1B6EF3);
    }

    private int onAccentFill() {
        return night()
                ? sysColor(android.R.color.system_accent1_800, 0xFF062E6F)
                : sysColor(android.R.color.system_accent1_0, 0xFFFFFFFF);
    }

    private int tonalFill() {
        return night()
                ? sysColor(android.R.color.system_neutral2_700, 0xFF323344)
                : sysColor(android.R.color.system_accent2_100, 0xFFE2E3F8);
    }

    private int onTonalFill() {
        return night()
                ? sysColor(android.R.color.system_neutral1_100, 0xFFE2E2F2)
                : sysColor(android.R.color.system_accent2_800, 0xFF262B61);
    }

    private Integer accentOk() {
        return night() ? 0xFF81C995 : 0xFF146C2E;
    }

    private Integer accentWarn() {
        return night() ? 0xFFFDD663 : 0xFF9A5000;
    }

    private View imsBadge(String label, boolean ok) {
        TextView t = new TextView(this);
        t.setText("\u25CF  " + label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        int fg = ok ? accentOk() : accentWarn();
        int fill;
        int stroke;
        if (night()) {
            fill = withAlpha(fg, 0x24);
            stroke = withAlpha(fg, 0x52);
        } else {
            fill = ok ? 0xFFE6F4EA : 0xFFFEF3E2;
            stroke = ok ? 0xFFC4E5CE : 0xFFFAD8A5;
        }
        t.setTextColor(fg);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        bg.setColor(fill);
        bg.setStroke(Math.max(1, dp(1)), stroke);
        t.setBackground(bg);
        t.setPadding(dp(11), dp(4), dp(11), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(2);
        t.setLayoutParams(lp);
        return t;
    }

    private Button pillButton(String label, boolean primary, boolean compact) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setStateListAnimator(null);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, compact ? 12.5f : 13f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

        int fill = primary ? accentFill() : tonalFill();
        int fg = primary ? onAccentFill() : onTonalFill();
        int disBase = primaryText();
        int disFill = withAlpha(disBase, 0x17);
        int disFg = withAlpha(disBase, night() ? 0x5C : 0x61);

        GradientDrawable activeShape = new GradientDrawable();
        activeShape.setCornerRadius(dp(999));
        activeShape.setColor(fill);

        GradientDrawable maskShape = new GradientDrawable();
        maskShape.setCornerRadius(dp(999));
        maskShape.setColor(Color.WHITE);

        RippleDrawable ripple = new RippleDrawable(
                ColorStateList.valueOf(withAlpha(fg, 0x26)), activeShape, maskShape);

        GradientDrawable disabledShape = new GradientDrawable();
        disabledShape.setCornerRadius(dp(999));
        disabledShape.setColor(disFill);

        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] { android.R.attr.state_enabled }, ripple);
        bg.addState(new int[] {}, disabledShape);
        b.setBackground(bg);

        b.setTextColor(new ColorStateList(
                new int[][] { new int[] { android.R.attr.state_enabled }, new int[] {} },
                new int[] { fg, disFg }));

        int padH = dp(compact ? 12 : 16);
        int padV = dp(compact ? 8 : 9);
        b.setPadding(padH, padV, padH, padV);
        return b;
    }

    /** Equal-width single-line pill button for full-width SIM action rows (auto-shrinks long labels). */
    private Button rowActionButton(String label, boolean primary) {
        Button b = pillButton(label, primary, false);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, TypedValue.COMPLEX_UNIT_SP);
        return b;
    }

    private void styleCheckBox(CheckBox cb) {
        int txt = primaryText();
        int acc = accentFill();
        int unchecked = night()
                ? sysColor(android.R.color.system_neutral2_400, 0xFF9090A0)
                : sysColor(android.R.color.system_neutral2_500, 0xFF757684);
        cb.setTextColor(new ColorStateList(
                new int[][] {
                        new int[] { android.R.attr.state_enabled },
                        new int[] {}
                },
                new int[] {
                        txt,
                        withAlpha(txt, 0x9E)
                }));
        cb.setButtonTintList(new ColorStateList(
                new int[][] {
                        new int[] {  android.R.attr.state_enabled,  android.R.attr.state_checked },
                        new int[] { -android.R.attr.state_enabled,  android.R.attr.state_checked },
                        new int[] {  android.R.attr.state_enabled, -android.R.attr.state_checked },
                        new int[] {}
                },
                new int[] {
                        acc,
                        withAlpha(acc, 0x70),
                        unchecked,
                        withAlpha(txt, 0x48)
                }));
    }

    private void addNumberedSteps(LinearLayout parent, String raw, Integer color) {
        int textColor = color != null ? color : primaryText();
        int numColor = muted();
        int numWidth = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 19, getResources().getDisplayMetrics()));
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            int dot = line.indexOf(". ");
            if (dot > 0 && dot <= 2 && Character.isDigit(line.charAt(0))) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(2), 0, i == lines.length - 1 ? dp(2) : dp(4));

                TextView num = new TextView(this);
                num.setText(line.substring(0, dot + 1));
                num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                num.setTypeface(Typeface.DEFAULT_BOLD);
                num.setTextColor(numColor);
                num.setSingleLine(true);
                num.setGravity(Gravity.START);
                row.addView(num, new LinearLayout.LayoutParams(
                        numWidth, ViewGroup.LayoutParams.WRAP_CONTENT));

                TextView item = new TextView(this);
                item.setText(line.substring(dot + 2).trim());
                item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                item.setTextColor(textColor);
                item.setGravity(Gravity.START);
                item.setLineSpacing(dp(1), 1.05f);
                row.addView(item, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                parent.addView(row);
            } else {
                parent.addView(text(line, 13, false, color));
            }
        }
    }

    private TextView text(String s, int sp, boolean bold, Integer color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(color != null ? color : primaryText());
        t.setPadding(0, dp(3), 0, dp(3));
        t.setGravity(Gravity.START);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(cardBg());
        bg.setStroke(Math.max(1, dp(1)), cardStroke());
        c.setBackground(bg);
        c.setPadding(dp(15), dp(14), dp(15), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    /**
     * Full-width single-row button bar using water-filling width allocation:
     * all buttons get equal width when labels fit inside 1/N; if one label is longer,
     * it receives its exact full-font width while shorter neighbors share the remaining width equally.
     */
    private static final class BalancedActionRow extends ViewGroup {
        private final int gap;
        private final int rowHeight;
        private final int minPadH;
        private final float targetTextPx;

        BalancedActionRow(android.content.Context ctx, int gap, int rowHeight,
                          int minPadH, float targetTextPx) {
            super(ctx);
            this.gap = gap;
            this.rowHeight = rowHeight;
            this.minPadH = minPadH;
            this.targetTextPx = targetTextPx;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int padL = getPaddingLeft();
            int padR = getPaddingRight();
            int padT = getPaddingTop();
            int padB = getPaddingBottom();
            int totalW = MeasureSpec.getSize(widthMeasureSpec);
            int count = getChildCount();
            if (count == 0) {
                setMeasuredDimension(padL + padR, padT + padB);
                return;
            }

            int availW = Math.max(0, totalW - padL - padR - gap * (count - 1));
            int[] nat = new int[count];
            int sumNat = 0;
            for (int i = 0; i < count; i++) {
                View ch = getChildAt(i);
                if (ch instanceof TextView) {
                    TextView tv = (TextView) ch;
                    android.text.TextPaint tp = new android.text.TextPaint(tv.getPaint());
                    tp.setTextSize(targetTextPx);
                    CharSequence cs = tv.getText();
                    float tw = (cs != null && cs.length() > 0)
                            ? tp.measureText(cs, 0, cs.length()) : 0f;
                    nat[i] = (int) Math.ceil(tw) + 2 * minPadH;
                } else {
                    nat[i] = availW / count;
                }
                sumNat += nat[i];
            }

            int[] widths = new int[count];
            if (availW <= 0) {
                for (int i = 0; i < count; i++) widths[i] = nat[i];
            } else if (sumNat <= availW) {
                boolean[] locked = new boolean[count];
                int remW = availW;
                int remCnt = count;
                while (remCnt > 0) {
                    int share = remW / remCnt;
                    boolean lockedAny = false;
                    for (int i = 0; i < count; i++) {
                        if (!locked[i] && nat[i] > share) {
                            locked[i] = true;
                            widths[i] = nat[i];
                            remW -= nat[i];
                            remCnt--;
                            lockedAny = true;
                        }
                    }
                    if (!lockedAny) {
                        int extra = remW - share * remCnt;
                        for (int i = 0; i < count; i++) {
                            if (!locked[i]) {
                                widths[i] = share + (extra > 0 ? 1 : 0);
                                if (extra > 0) extra--;
                            }
                        }
                        break;
                    }
                }
            } else {
                int assigned = 0;
                for (int i = 0; i < count; i++) {
                    widths[i] = (i == count - 1)
                            ? Math.max(0, availW - assigned)
                            : Math.round((float) nat[i] * availW / sumNat);
                    assigned += widths[i];
                }
            }

            int hSpec = MeasureSpec.makeMeasureSpec(rowHeight, MeasureSpec.EXACTLY);
            for (int i = 0; i < count; i++) {
                getChildAt(i).measure(
                        MeasureSpec.makeMeasureSpec(widths[i], MeasureSpec.EXACTLY), hSpec);
            }
            setMeasuredDimension(
                    resolveSize(totalW, widthMeasureSpec),
                    resolveSize(rowHeight + padT + padB, heightMeasureSpec));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int padL = getPaddingLeft();
            int padR = getPaddingRight();
            int padT = getPaddingTop();
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int x = rtl ? ((r - l) - padR) : padL;
            int count = getChildCount();
            for (int i = 0; i < count; i++) {
                View ch = getChildAt(i);
                int cw = ch.getMeasuredWidth();
                int chH = ch.getMeasuredHeight();
                if (rtl) {
                    ch.layout(x - cw, padT, x, padT + chH);
                    x -= cw + gap;
                } else {
                    ch.layout(x, padT, x + cw, padT + chH);
                    x += cw + gap;
                }
            }
        }
    }
}
