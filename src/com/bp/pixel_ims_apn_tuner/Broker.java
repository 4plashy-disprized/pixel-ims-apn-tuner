package com.bp.pixel_ims_apn_tuner;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.SubscriptionInfo;
import android.util.Log;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs `am instrument` as shell via the built-in ADB client, delegating privileged work to
 * {@link VolteInstrumentation} (which runs under this app's own UID), and runs lightweight
 * `app_process` queries via {@link ImsQueryTool} for live IMS registration & effective CarrierConfig.
 */
public final class Broker {

    static final String TARGET = "com.bp.pixel_ims_apn_tuner/com.bp.pixel_ims_apn_tuner.VolteInstrumentation";
    // Serializes foreground (MainActivity) and background (BootReapplyJobService) instrumentation
    // invocations so Android's ActivityManager never sees two concurrent am instrument runs.
    private static final Object EXEC_LOCK = new Object();

    public static class Result {
        public final boolean ok;
        public final String text;
        public final Boolean ims;
        public final String imsTech;
        public final boolean detached;
        Result(boolean ok, String text, Boolean ims) {
            this(ok, text, ims, "", false);
        }
        Result(boolean ok, String text, Boolean ims, boolean detached) {
            this(ok, text, ims, "", detached);
        }
        Result(boolean ok, String text, Boolean ims, String imsTech, boolean detached) {
            this.ok = ok;
            this.text = text;
            this.ims = ims;
            this.imsTech = imsTech != null ? imsTech : "";
            this.detached = detached;
        }
    }

    public static Result apply(Context ctx, int subId, int slot, boolean on) {
        return apply(ctx, subId, slot, on, null, true);
    }

    public static Result apply(Context ctx, int subId, int slot, boolean on, Boolean apnOverride) {
        return apply(ctx, subId, slot, on, apnOverride, true);
    }

    public static Result apply(Context ctx, int subId, int slot, boolean on,
                               Boolean apnOverride, boolean waitIms) {
        synchronized (EXEC_LOCK) {
            return applyLocked(ctx, subId, slot, on, apnOverride, waitIms);
        }
    }

    private static Result applyLocked(Context ctx, int subId, int slot, boolean on,
                                      Boolean apnOverride, boolean waitIms) {
        int resolvedSlot = ImsQueryTool.resolveSlot(ctx, subId, slot);
        if (Build.VERSION.SDK_INT < 34) {
            return applyViaShellApplier(ctx, subId, resolvedSlot, on, apnOverride, waitIms);
        }
        SharedPreferences p = Config.prefs(ctx);
        String plmn = "";
        try {
            android.telephony.SubscriptionManager sm =
                    ctx.getSystemService(android.telephony.SubscriptionManager.class);
            SubscriptionInfo si = sm != null ? sm.getActiveSubscriptionInfo(subId) : null;
            plmn = si != null ? CarrierDb.resolvePlmn(ctx, si) : CarrierDb.resolvePlmn(ctx, subId, "", "");
        } catch (Throwable ignored) {
            plmn = CarrierDb.resolvePlmn(ctx, subId, "", "");
        }
        CarrierDb.Entry dbEntry = CarrierDb.lookup(ctx, subId, plmn);
        Config.Baseline base = Config.readBaseline(ctx, subId);
        Config.SimDefaults sd = Config.resolveSimDefaults(ctx, p, subId, dbEntry, base);

        boolean bootReapply = (apnOverride != null && !apnOverride.booleanValue());
        String apnArg;
        if (apnOverride != null) {
            apnArg = String.valueOf(apnOverride.booleanValue());
        } else {
            apnArg = String.valueOf(sd.valApn);
        }
        boolean volte = sd.valVolte;
        boolean vonr = sd.valVonr;
        boolean sa = sd.valSa;
        boolean vowifi = sd.valVowifi;
        boolean wfcRoaming = sd.effWfcRoaming;
        boolean vt = sd.valVt;
        boolean ut = sd.valUt;
        boolean crossSim = sd.effCrossSim;
        boolean allowApn = sd.valAllowApn;
        boolean ltePlus = sd.valLtePlus;
        String nrPlus = String.valueOf(sd.effNrPlus);
        String show4g = String.valueOf(sd.valShow4g);
        int wfcModePref = sd.effExtra.wfcMode;
        String vanityRaw = sd.vanityName;
        String vanityB64 = vanityRaw.isEmpty() ? "none"
                : android.util.Base64.encodeToString(
                        vanityRaw.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        android.util.Base64.NO_WRAP);
        String s26Ua = String.valueOf(sd.valS26Ua);
        String evs = String.valueOf(sd.valEvs);
        String ussdIms = String.valueOf(sd.valUssdIms);
        boolean baseVolte = p.getBoolean(Config.keyBaseVolte(subId), false);
        boolean baseVowifi = p.getBoolean(Config.keyBaseVowifi(subId), false);
        boolean baseUssdIms = p.getBoolean(Config.keyBaseUssdIms(subId), false);
        boolean baseCrossSim = p.getBoolean(Config.keyBaseCrossSim(subId), false);

        StringBuilder args = new StringBuilder("am instrument -w --no-hidden-api-checks --no-restart");
        args.append(" -e action ").append(on ? "on" : "off")
            .append(" -e sub ").append(subId)
            .append(" -e slot ").append(resolvedSlot);
        if (!apnArg.isEmpty()) {
            args.append(" -e apn ").append(apnArg);
        }
        args.append(" -e volte ").append(volte)
            .append(" -e vonr ").append(vonr)
            .append(" -e sa ").append(sa)
            .append(" -e vowifi ").append(vowifi)
            .append(" -e wfc_roaming ").append(wfcRoaming)
            .append(" -e vt ").append(vt)
            .append(" -e ut ").append(ut)
            .append(" -e cross_sim ").append(crossSim)
            .append(" -e allow_apn ").append(allowApn)
            .append(" -e lte_plus ").append(ltePlus);
        if (!nrPlus.isEmpty()) {
            args.append(" -e nr_plus ").append(nrPlus);
        }
        if (!show4g.isEmpty()) {
            args.append(" -e show_4g ").append(show4g);
        }
        args.append(" -e wfc_mode_pref ").append(wfcModePref)
            .append(" -e vanity_b64 ").append(vanityB64);
        if (!s26Ua.isEmpty()) {
            args.append(" -e s26_ua ").append(s26Ua);
        }
        if (!evs.isEmpty()) {
            args.append(" -e evs ").append(evs);
        }
        if (!ussdIms.isEmpty()) {
            args.append(" -e ussd_ims ").append(ussdIms);
        }
        args.append(" -e base_volte ").append(baseVolte)
            .append(" -e base_vowifi ").append(baseVowifi)
            .append(" -e base_ussd_ims ").append(baseUssdIms)
            .append(" -e base_cross_sim ").append(baseCrossSim)
            .append(" -e boot_reapply ").append(bootReapply)
            .append(" -e wait ").append(waitIms)
            .append(" -e notify false ")
            .append(TARGET);

        try {
            Config.markApplyInFlight(ctx, 35_000L);
            Adb.Out out = Adb.exec(ctx, args.toString());
            if (Build.VERSION.SDK_INT >= 34 && out.text.contains("setActiveInstrumentation")) {
                out = Adb.exec(ctx, args.toString().replace(" --no-restart", ""));
            }
            Log.d(VolteInstrumentation.TAG, "am instrument:\n" + out.text);
            String line = pick(out.text, "INSTRUMENTATION_RESULT: result=");
            String imsLine = pick(out.text, "INSTRUMENTATION_RESULT: ims=");
            String imsTech = pick(out.text, "INSTRUMENTATION_RESULT: ims_tech=");
            Boolean ims = imsLine != null ? Boolean.valueOf("true".equals(imsLine)) : null;
            if (line != null) {
                if (line.startsWith("ok:")) return new Result(true, line.substring(3), ims, imsTech, false);
                return new Result(false, line.startsWith("err:") ? line.substring(4) : line, ims, imsTech, false);
            }
            if (out.text.contains("INSTRUMENTATION_FAILED")) return new Result(false, out.text.trim(), null);
            return new Result(false, out.text.trim().isEmpty() ? L.s(ctx, R.string.err_no_result) : out.text.trim(), null);
        } catch (Throwable t) {
            String m = t.getMessage();
            return new Result(false, (m == null || m.isEmpty()) ? t.getClass().getSimpleName() : m, null);
        } finally {
            Config.markApplyInFlight(ctx, 2_000L);
        }
    }

    /**
     * In-place synchronous apply on Android 12–13 (API 31–33) via `app_process` ({@link ShellApplier}),
     * keeping {@link MainActivity} open on screen without triggering `ActivityManager` force-stop.
     */
    private static Result applyViaShellApplier(Context ctx, int subId, int resolvedSlot,
                                               boolean want, Boolean apnOverride, boolean waitIms) {
        try {
            String apk = ctx.getApplicationInfo().sourceDir;
            if (apk == null || apk.isEmpty()) {
                return new Result(false, L.s(ctx, R.string.err_no_result), null);
            }
            Config.markApplyInFlight(ctx, 25_000L);
            SharedPreferences prefs = Config.prefs(ctx);

            boolean hadForeignOverride = false;
            Config.Baseline bl = Config.readBaseline(ctx, subId);
            if (subId > 0 && bl.foreignOverride) {
                hadForeignOverride = true;
                cleanStaleViaShellApplier(ctx, subId, resolvedSlot);
                bl = waitForLoadedBaseline(ctx, prefs, subId, 25, 200L);
            } else if (subId > 0 && bl.hasOverride && !Config.hasValidBaseSnapshot(prefs, subId)) {
                cleanStaleViaShellApplier(ctx, subId, resolvedSlot);
                bl = waitForLoadedBaseline(ctx, prefs, subId, 25, 200L);
            } else if (subId > 0 && !Config.hasValidBaseSnapshot(prefs, subId)
                    && !Config.isBaselineReady(ctx, bl)) {
                bl = waitForLoadedBaseline(ctx, prefs, subId, 25, 200L);
            }

            boolean baseVolte = bl.volte || prefs.getBoolean(Config.keyBaseVolte(subId), false);
            boolean baseVowifi = bl.vowifi || prefs.getBoolean(Config.keyBaseVowifi(subId), false);
            boolean baseUssdIms = bl.ussdIms || prefs.getBoolean(Config.keyBaseUssdIms(subId), false);

            String plmn = "";
            try {
                android.telephony.SubscriptionManager sm =
                        ctx.getSystemService(android.telephony.SubscriptionManager.class);
                SubscriptionInfo si = sm != null ? sm.getActiveSubscriptionInfo(subId) : null;
                plmn = si != null ? CarrierDb.resolvePlmn(ctx, si) : CarrierDb.resolvePlmn(ctx, subId, "", "");
            } catch (Throwable ignored) {
                plmn = CarrierDb.resolvePlmn(ctx, subId, "", "");
            }

            CarrierDb.Entry entry = CarrierDb.lookup(ctx, subId, plmn);
            Config.SimDefaults sd = Config.resolveSimDefaults(ctx, prefs, subId, entry, bl);
            Config.ImsStack stack = sd.stack;
            boolean aospIwlan = sd.aospIwlan;
            boolean nr5g = sd.nr5g;
            boolean googleCs = sd.googleCs;
            boolean inGoogle = sd.inGoogle;
            boolean shannonIms = (stack == Config.ImsStack.SHANNON);
            boolean qtiLegacyIwlan = (stack == Config.ImsStack.QTI) && !aospIwlan;

            boolean canShellApn = Config.canShellWriteApnSettings(ctx);
            boolean apn = !inGoogle
                    && (apnOverride != null ? apnOverride.booleanValue() : sd.valApn);
            boolean volte = sd.valVolte;
            boolean vonr = sd.valVonr;
            boolean sa = sd.valSa;
            boolean vowifi = sd.valVowifi;
            boolean wfcRoaming = sd.effWfcRoaming;
            boolean vt = sd.valVt;
            boolean ut = sd.valUt;
            boolean crossSim = sd.effCrossSim;
            boolean allowApn = sd.valAllowApn;
            boolean ltePlus = sd.valLtePlus;
            boolean nrPlus = sd.effNrPlus;
            boolean useS26Ua = sd.valS26Ua;
            boolean useEvs = sd.valEvs;
            boolean useUssdIms = sd.valUssdIms;
            String imsUserAgent = (want && useS26Ua)
                    ? (entry != null ? entry.imsUserAgent : CarrierDb.SAMSUNG_S26_IMS_UA) : null;

            android.os.PersistableBundle scrub = null;
            if (shannonIms && !inGoogle && (!want || !useEvs)) {
                scrub = Config.buildEvsCleanup(plmn, vowifi, entry);
            } else if (shannonIms && inGoogle && hadForeignOverride) {
                scrub = Config.buildForeignSlotScrub(plmn);
            }

            Config.ExtraOpts extra = sd.effExtra;
            if (want && !extra.vanityName.isEmpty() && subId > 0
                    && !prefs.contains(Config.keyOrigDisplayName(subId))) {
                String origDisp = "";
                try {
                    android.telephony.SubscriptionManager sm =
                            ctx.getSystemService(android.telephony.SubscriptionManager.class);
                    SubscriptionInfo si = sm != null ? sm.getActiveSubscriptionInfo(subId) : null;
                    if (si != null && si.getDisplayName() != null) {
                        origDisp = Config.sanitizeVanityName(si.getDisplayName().toString());
                    }
                } catch (Throwable ignored) {}
                if (origDisp.isEmpty()) origDisp = Config.resolveStockCarrierLabel(ctx, subId);
                if (!origDisp.isEmpty() && !origDisp.equals(extra.vanityName)) {
                    prefs.edit().putString(Config.keyOrigDisplayName(subId), origDisp).apply();
                }
            }
            String restoreDispB64 = "none";
            if ((!want || extra.vanityName.isEmpty()) && subId > 0) {
                String targetDisp = prefs.getString(Config.keyOrigDisplayName(subId), "");
                if (targetDisp.isEmpty()) targetDisp = Config.resolveStockCarrierLabel(ctx, subId);
                if (!targetDisp.isEmpty()) {
                    restoreDispB64 = android.util.Base64.encodeToString(
                            targetDisp.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                            android.util.Base64.NO_WRAP);
                }
            }

            android.os.PersistableBundle values;
            if (!want) {
                values = null;
            } else if (inGoogle) {
                values = Config.buildGoogleCertified(volte, vonr, sa, vowifi, wfcRoaming, vt,
                        ut, useUssdIms, crossSim, allowApn, ltePlus, nrPlus, extra,
                        bl, subId, stack, plmn);
            } else {
                values = Config.build(volte, vonr, sa, vowifi, wfcRoaming, vt, ut, useUssdIms, crossSim,
                        allowApn, ltePlus, nrPlus, extra, imsUserAgent, useEvs,
                        stack, aospIwlan, nr5g, googleCs, entry, plmn,
                        baseVolte, baseVowifi, subId);
                if (values != null && !canShellApn) {
                    Config.injectSelfCarrierCertRuleIfNeeded(ctx, subId, values);
                }
            }
            boolean activeOverride = (values != null);

            boolean bootReapply = (apnOverride != null && !apnOverride.booleanValue());

            // On Android 12 / restricted OEM ROMs (`!canShellApn`), restore/remove APNs BEFORE
            // clearing CarrierConfig on Reset while we still hold CarrierPrivileges.
            if (!want && !canShellApn && !inGoogle && Config.hasSelfCarrierPrivileges(ctx, subId)) {
                try {
                    if (entry != null) {
                        ApnProvisioner.restoreDefaultApns(ctx, subId);
                    } else {
                        ApnProvisioner.removeGsmaImsApn(ctx, prefs, subId, plmn);
                    }
                } catch (Throwable t) {
                    Log.w(VolteInstrumentation.TAG, "Pre-reset APN restore via CarrierPrivileges failed", t);
                }
            }

            String apnOp = "none";
            String gsmaSnapArg = "none";
            if (canShellApn) {
                if (entry != null) {
                    if (want && apn) apnOp = "prov_db";
                    else if (!want) apnOp = "restore_db";
                } else if (!inGoogle) {
                    if (want && apn) {
                        apnOp = "prov_gsma";
                    } else if (!want) {
                        apnOp = "rm_gsma";
                        String savedSnap = prefs.getString(Config.keyOrigGsmaImsApn(subId), null);
                        if (savedSnap != null && !savedSnap.isEmpty()) {
                            gsmaSnapArg = android.util.Base64.encodeToString(
                                    savedSnap.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                    android.util.Base64.NO_WRAP);
                        }
                    }
                }
            }

            boolean deferApnViaCertPrivs = want && apn && !canShellApn && !inGoogle && activeOverride;

            boolean samsungOneUi = (stack == Config.ImsStack.SAMSUNG_ONEUI);
            boolean isQti = (stack == Config.ImsStack.QTI);
            boolean keepStockVolte = baseVolte || (samsungOneUi && prefs.getInt(Config.keyOrigMmtelVolte(subId), -1) == 1);
            boolean keepStockVowifi = baseVowifi || (samsungOneUi && prefs.getInt(Config.keyOrigMmtelVowifi(subId), -1) == 1);
            boolean wantIms = volte || vowifi || vonr;
            boolean qtiVt = want ? (wantIms && vt) : bl.vt;

            String volteMode = "skip";
            String wfcMode = "skip";
            boolean keepAdvForIms = isQti ? vonr : wantIms;
            if (inGoogle) {
                if (want) {
                    if (!bl.volte) volteMode = volte ? "optin" : (keepAdvForIms ? "adv_only" : "off");
                    if (!bl.vowifi && vowifi) wfcMode = "on";
                } else {
                    if (!bl.volte) volteMode = "off";
                    if (!bl.vowifi) wfcMode = "off";
                }
            } else if (want) {
                if (volte) volteMode = "optin";
                else if (keepAdvForIms) volteMode = "adv_only";
                else if (wantIms || !keepStockVolte) volteMode = "off";

                if (vowifi) wfcMode = "on";
                else if (!keepStockVowifi) wfcMode = "off";
            } else {
                if (!keepStockVolte) volteMode = "off";
                if (!keepStockVowifi) wfcMode = "off";
            }

            boolean initQtiCell = qtiLegacyIwlan && volte
                    && !prefs.getBoolean(Config.keyQtiWfcCellPref(subId), false);
            boolean forceWifiPref = qtiLegacyIwlan && !volte && vowifi;
            String crossMode = (want && vowifi && crossSim) ? "on" : "off";
            int origAutoSw = prefs.getInt(Config.keyOrigAutoDataSw(subId), -1);

            boolean wantNr = nr5g && activeOverride
                    && ((sa && (!inGoogle || !bl.sa)) || (vonr && (!inGoogle || !bl.vonr)));
            boolean hasSavedNr = prefs.contains(Config.keyOrigNetUser(subId))
                    || prefs.contains(Config.keyOrigNetCarrier(subId))
                    || prefs.getBoolean(Config.keyOrigEndcOff(subId), false);
            String nrMode = wantNr ? "on" : (hasSavedNr ? "off" : "skip");

            String shannonCa = "skip";
            if (shannonIms) {
                boolean wantCa = activeOverride && ltePlus && (!inGoogle || !bl.ltePlus);
                if (wantCa) shannonCa = "on";
                else if (prefs.getBoolean(Config.keyOrigRilCaOff(subId), false)) shannonCa = "off";
            }

            boolean preferWifi = vowifi && (!qtiLegacyIwlan || !volte) && Adb.isWifiConnected(ctx);
            String waitMode = "none";
            if (!deferApnViaCertPrivs) {
                if (activeOverride) {
                    if (waitIms) waitMode = "on";
                } else if (waitIms) {
                    waitMode = (!keepStockVolte && !keepStockVowifi) ? "off_dereg" : "off_quick";
                }
            }

            long lastReset = resolvedSlot >= 0
                    ? prefs.getLong(Config.keyLastImsResetElapsed(resolvedSlot), -1L) : -1L;

            StringBuilder cmd = new StringBuilder();
            cmd.append("CLASSPATH='").append(apk.replace("'", "'\\''"))
               .append("' app_process /system/bin ").append(ShellApplier.class.getName())
               .append(" mode=apply")
               .append(" sub=").append(subId)
               .append(" slot=").append(resolvedSlot)
               .append(" want=").append(want)
               .append(" apn_op=").append(apnOp)
               .append(" gsma_snap=").append(gsmaSnapArg)
               .append(" plmn=").append(plmn)
               .append(" vowifi=").append(vowifi)
               .append(" bundle=").append(ShellApplier.encodeBundle(values))
               .append(" scrub=").append(scrub != null ? ShellApplier.encodeBundle(scrub) : "none")
               .append(" volte_mode=").append(volteMode)
               .append(" qti_prov=").append(isQti)
               .append(" qti_vt=").append(qtiVt)
               .append(" wfc_mode=").append(wfcMode)
               .append(" wfc_roam=").append(wfcRoaming)
               .append(" wfc_mode_pref=").append(extra.wfcMode)
               .append(" orig_wfc_mode=").append(prefs.getInt(Config.keyOrigWfcMode(subId), -1))
               .append(" restore_disp_b64=").append(restoreDispB64)
               .append(" qti_cell_pref=").append(initQtiCell)
               .append(" force_wifi_pref=").append(forceWifiPref)
               .append(" cross_sim=").append(crossMode)
               .append(" orig_auto_sw=").append(origAutoSw)
               .append(" nr_mode=").append(nrMode)
               .append(" orig_net_carrier=").append(prefs.getLong(Config.keyOrigNetCarrier(subId), -1L))
               .append(" orig_net_user=").append(prefs.getLong(Config.keyOrigNetUser(subId), -1L))
               .append(" orig_endc_off=").append(prefs.getBoolean(Config.keyOrigEndcOff(subId), false))
               .append(" shannon_ca=").append(shannonCa)
               .append(" orig_ril_ca_off=").append(prefs.getBoolean(Config.keyOrigRilCaOff(subId), false))
               .append(" last_reset=").append(lastReset)
               .append(" skip_reset=").append(deferApnViaCertPrivs)
               .append(" wait_mode=").append(waitMode)
               .append(" expect_ims=").append(wantIms)
               .append(" prefer_wifi=").append(preferWifi);

            Adb.Out out = Adb.exec(ctx, cmd.toString());
            Log.d(VolteInstrumentation.TAG, "ShellApplier:\n" + out.text);

            String err = pick(out.text, "ERR:");
            if (err != null) {
                return new Result(false, err, null);
            }
            if (pick(out.text, "DONE:") == null) {
                return new Result(false, out.text.trim().isEmpty()
                        ? L.s(ctx, R.string.err_no_result) : out.text.trim(), null);
            }

            SharedPreferences.Editor ed = prefs.edit();
            String mmtelPre = pick(out.text, "MMTEL_PRE:");
            if (samsungOneUi && mmtelPre != null && subId > 0) {
                String[] mp = mmtelPre.split(":");
                if (mp.length == 2) {
                    int mv = Integer.parseInt(mp[0]);
                    int mw = Integer.parseInt(mp[1]);
                    if (mv >= 0 && !prefs.contains(Config.keyOrigMmtelVolte(subId))) {
                        ed.putInt(Config.keyOrigMmtelVolte(subId), mv);
                    }
                    if (mw >= 0 && !prefs.contains(Config.keyOrigMmtelVowifi(subId))) {
                        ed.putInt(Config.keyOrigMmtelVowifi(subId), mw);
                    }
                }
            }

            String rstAt = pick(out.text, "RESET_AT:");
            if (rstAt != null && resolvedSlot >= 0) {
                try { ed.putLong(Config.keyLastImsResetElapsed(resolvedSlot), Long.parseLong(rstAt)); }
                catch (Throwable ignored) {}
            }
            if ("true".equals(pick(out.text, "QTI_CELL_PREF_SET:"))) {
                ed.putBoolean(Config.keyQtiWfcCellPref(subId), true);
            }
            String wfcModeOrig = pick(out.text, "WFC_MODE_ORIG:");
            if (wfcModeOrig != null && !prefs.contains(Config.keyOrigWfcMode(subId))) {
                try { ed.putInt(Config.keyOrigWfcMode(subId), Integer.parseInt(wfcModeOrig)); }
                catch (Throwable ignored) {}
            } else if ("true".equals(pick(out.text, "WFC_MODE_RESTORED:"))) {
                ed.remove(Config.keyOrigWfcMode(subId));
            }
            String autoSwOrig = pick(out.text, "AUTO_SW_ORIG:");
            if (autoSwOrig != null && !prefs.contains(Config.keyOrigAutoDataSw(subId))) {
                try { ed.putInt(Config.keyOrigAutoDataSw(subId), Integer.parseInt(autoSwOrig)); }
                catch (Throwable ignored) {}
            } else if (!"on".equals(crossMode) && origAutoSw != -1 && (!want || origAutoSw == 0)) {
                ed.remove(Config.keyOrigAutoDataSw(subId));
            }

            String nrOrig = pick(out.text, "NR_ORIG:");
            if (nrOrig != null) {
                String[] np = nrOrig.split(":");
                if (np.length == 3) {
                    if ("true".equals(np[0]) && !prefs.contains(Config.keyOrigEndcOff(subId))) {
                        ed.putBoolean(Config.keyOrigEndcOff(subId), true);
                    }
                    long oc = Long.parseLong(np[1]);
                    if (oc > 0 && !prefs.contains(Config.keyOrigNetCarrier(subId))) {
                        ed.putLong(Config.keyOrigNetCarrier(subId), oc);
                    }
                    long ou = Long.parseLong(np[2]);
                    if (ou > 0 && !prefs.contains(Config.keyOrigNetUser(subId))) {
                        ed.putLong(Config.keyOrigNetUser(subId), ou);
                    }
                }
            } else if ("off".equals(nrMode)) {
                ed.remove(Config.keyOrigNetCarrier(subId))
                  .remove(Config.keyOrigNetUser(subId))
                  .remove(Config.keyOrigEndcOff(subId));
            }

            if ("true".equals(pick(out.text, "RIL_CA_ORIG:"))
                    && !prefs.contains(Config.keyOrigRilCaOff(subId))) {
                ed.putBoolean(Config.keyOrigRilCaOff(subId), true);
            } else if ("off".equals(shannonCa)) {
                ed.remove(Config.keyOrigRilCaOff(subId));
            }

            String gsmaSnapOut = pick(out.text, "GSMA_SNAP:");
            if (gsmaSnapOut != null && subId > 0 && !prefs.contains(Config.keyOrigGsmaImsApn(subId))) {
                try {
                    String decoded = new String(android.util.Base64.decode(gsmaSnapOut, android.util.Base64.DEFAULT),
                            java.nio.charset.StandardCharsets.UTF_8);
                    ed.putString(Config.keyOrigGsmaImsApn(subId), decoded);
                } catch (Throwable ignored) {}
            } else if ("true".equals(pick(out.text, "GSMA_SNAP_CLEARED:"))) {
                ed.remove(Config.keyOrigGsmaImsApn(subId));
            }

            if ("true".equals(pick(out.text, "DISP_RESTORED:"))) {
                ed.remove(Config.keyOrigDisplayName(subId));
            }
            if (want && subId > 0) {
                ed.putBoolean(Config.keyOn(subId), activeOverride)
                  .putBoolean(Config.keyVolte(subId), volte)
                  .putBoolean(Config.keyVowifi(subId), vowifi)
                  .putBoolean(Config.keyVonr(subId), vonr)
                  .putBoolean(Config.keySa(subId), sa)
                  .putBoolean(Config.keyS26Ua(subId), useS26Ua)
                  .putBoolean(Config.keyEvs(subId), useEvs)
                  .putBoolean(Config.keyVt(subId), vt)
                  .putBoolean(Config.keyUt(subId), ut)
                  .putBoolean(Config.keyUssdIms(subId), useUssdIms)
                  .putBoolean(Config.keyLtePlus(subId), ltePlus)
                  .putBoolean(Config.keyShow4g(subId), extra.show4g)
                  .putBoolean(Config.keyAllowApn(subId), allowApn);
                if (vowifi) {
                    ed.putBoolean(Config.keyWfcRoaming(subId), wfcRoaming)
                      .putBoolean(Config.keyCrossSim(subId), crossSim);
                } else {
                    ed.remove(Config.keyWfcRoaming(subId))
                      .remove(Config.keyCrossSim(subId));
                }
                if (sa || vonr) {
                    ed.putBoolean(Config.keyNrPlus(subId), nrPlus);
                } else {
                    ed.remove(Config.keyNrPlus(subId));
                }
                if (inGoogle) {
                    ed.remove(Config.keyApn(subId));
                } else if (!bootReapply) {
                    ed.putBoolean(Config.keyApn(subId), apn);
                    Config.markOsBuildHandled(ctx);
                }
            }
            ed.apply();

            String apnSummary = pick(out.text, "APN_SUMMARY:");
            if (apnSummary == null) apnSummary = "";
            String imsLine = pick(out.text, "IMS:");
            String imsTech = pick(out.text, "TECH:");

            // On Android 12 / restricted OEM ROMs (`!canShellApn`), CarrierConfig just granted this
            // app CarrierPrivileges via `carrier_certificate_string_array`; provision APNs directly
            // from our own UID now and perform a single coalesced IMS reset + registration check.
            if (deferApnViaCertPrivs) {
                if (Config.awaitSelfCarrierPrivileges(ctx, subId, 3_500L)) {
                    try {
                        if (entry != null) {
                            ApnProvisioner.Result r = ApnProvisioner.provision(ctx, subId, entry);
                            if (r.provisioned) {
                                apnSummary = " · APN " + entry.mnoName + " (" + r.totalCount + " APNs, " + entry.ratMode + ")";
                            }
                        } else {
                            ApnProvisioner.Result r = ApnProvisioner.provisionGsmaImsApn(ctx, prefs, subId, plmn, vowifi);
                            if (r.provisioned) {
                                apnSummary = " · APN " + r.summary;
                            }
                        }
                    } catch (Throwable t) {
                        Log.w(VolteInstrumentation.TAG, "APN provisioning via CarrierPrivileges failed", t);
                    }
                } else {
                    Log.w(VolteInstrumentation.TAG, "Timed out waiting for self CarrierPrivileges on subId=" + subId);
                }
                if (resolvedSlot >= 0) {
                    long prevRst = prefs.getLong(Config.keyLastImsResetElapsed(resolvedSlot), -1L);
                    String rstCmd = "CLASSPATH='" + apk.replace("'", "'\\''")
                            + "' app_process /system/bin " + ShellApplier.class.getName()
                            + " mode=reset_ims sub=" + subId + " slot=" + resolvedSlot
                            + " last_reset=" + prevRst
                            + " wait_mode=" + (waitIms ? "on" : "none")
                            + " expect_ims=" + wantIms
                            + " prefer_wifi=" + preferWifi;
                    Adb.Out rstOut = Adb.exec(ctx, rstCmd);
                    String rstAt2 = pick(rstOut.text, "RESET_AT:");
                    if (rstAt2 != null) {
                        try {
                            prefs.edit().putLong(Config.keyLastImsResetElapsed(resolvedSlot),
                                    Long.parseLong(rstAt2)).apply();
                        } catch (Throwable ignored) {}
                    }
                    String rstIms = pick(rstOut.text, "IMS:");
                    String rstTech = pick(rstOut.text, "TECH:");
                    if (rstIms != null) imsLine = rstIms;
                    if (rstTech != null) imsTech = rstTech;
                }
            }

            if (!want && subId > 0) {
                Config.clearSimPrefs(ctx, subId);
            }

            boolean persistent = "true".equals(pick(out.text, "PERSISTENT:"));
            boolean optInOk = "true".equals(pick(out.text, "OPTIN_OK:"));
            Boolean ims = imsLine != null ? Boolean.valueOf("true".equals(imsLine)) : null;

            String stateLabel = L.s(ctx, activeOverride
                    ? R.string.st_on
                    : (want && inGoogle ? R.string.detached_done_reset : R.string.st_off));
            String base;
            if (ims != null) {
                String imsLabel = L.s(ctx, ims.booleanValue() ? R.string.ims_reg : R.string.ims_unreg);
                if (ims.booleanValue() && imsTech != null && !imsTech.isEmpty()) {
                    imsLabel = imsLabel + " (" + imsTech + ")";
                }
                base = L.s(ctx, R.string.result_fmt, stateLabel, imsLabel);
            } else {
                base = stateLabel;
            }
            StringBuilder details = new StringBuilder(base);
            if (activeOverride) {
                details.append(persistent ? " [persistent]" : (optInOk ? " [VoLTE opt-in]" : ""));
                details.append(apnSummary);
            }
            return new Result(true, details.toString(), ims, imsTech != null ? imsTech : "", false);
        } catch (Throwable t) {
            String m = t.getMessage();
            return new Result(false, (m == null || m.isEmpty()) ? t.getClass().getSimpleName() : m, null);
        } finally {
            Config.markApplyInFlight(ctx, 2_000L);
        }
    }

    private static Config.Baseline waitForLoadedBaseline(Context ctx, SharedPreferences prefs,
                                                         int subId, int maxAttempts, long delayMs) {
        Config.Baseline bl = Config.readBaseline(ctx, subId);
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            if (Config.isBaselineReady(ctx, bl) || Config.hasValidBaseSnapshot(prefs, subId)) {
                return bl;
            }
            try { Thread.sleep(delayMs); } catch (InterruptedException ignored) { break; }
            bl = Config.readBaseline(ctx, subId);
        }
        return bl;
    }

    private static Result cleanStaleViaShellApplier(Context ctx, int subId, int resolvedSlot) {
        try {
            String apk = ctx.getApplicationInfo().sourceDir;
            if (apk == null || apk.isEmpty()) {
                return new Result(false, L.s(ctx, R.string.err_no_result), null);
            }
            Config.markApplyInFlight(ctx, 20_000L);
            SharedPreferences prefs = Config.prefs(ctx);
            long lastReset = resolvedSlot >= 0
                    ? prefs.getLong(Config.keyLastImsResetElapsed(resolvedSlot), -1L) : -1L;

            String scrubB64 = "none";
            if (Config.hasShannonIms(ctx)) {
                String plmn = "";
                try {
                    android.telephony.SubscriptionManager sm =
                            ctx.getSystemService(android.telephony.SubscriptionManager.class);
                    SubscriptionInfo si = sm != null ? sm.getActiveSubscriptionInfo(subId) : null;
                    plmn = si != null ? CarrierDb.resolvePlmn(ctx, si) : CarrierDb.resolvePlmn(ctx, subId, "", "");
                } catch (Throwable ignored) {
                    plmn = CarrierDb.resolvePlmn(ctx, subId, "", "");
                }
                CarrierDb.Entry entry = CarrierDb.lookup(ctx, subId, plmn);
                Config.Baseline bl = Config.readBaseline(ctx, subId);
                boolean inGoogle = Config.isGoogleCertifiedSim(ctx, entry, bl);
                android.os.PersistableBundle scrub = inGoogle
                        ? Config.buildForeignSlotScrub(plmn)
                        : Config.buildEvsCleanup(plmn, false, entry);
                scrubB64 = ShellApplier.encodeBundle(scrub);
            }

            String cmd = "CLASSPATH='" + apk.replace("'", "'\\''")
                    + "' app_process /system/bin " + ShellApplier.class.getName()
                    + " mode=clean_stale"
                    + " sub=" + subId
                    + " slot=" + resolvedSlot
                    + " scrub=" + scrubB64
                    + " last_reset=" + lastReset;
            Adb.Out out = Adb.exec(ctx, cmd);
            String rstAt = pick(out.text, "RESET_AT:");
            if (rstAt != null && resolvedSlot >= 0) {
                try { prefs.edit().putLong(Config.keyLastImsResetElapsed(resolvedSlot), Long.parseLong(rstAt)).apply(); }
                catch (Throwable ignored) {}
            }
            if (pick(out.text, "DONE:") != null) {
                waitForLoadedBaseline(ctx, prefs, subId, 25, 200L);
                return new Result(true, L.s(ctx, R.string.detached_done_reset), null, false);
            }
            String err = pick(out.text, "ERR:");
            return new Result(false, err != null ? err : out.text.trim(), null, false);
        } catch (Throwable t) {
            String m = t.getMessage();
            return new Result(false, (m == null || m.isEmpty()) ? t.getClass().getSimpleName() : m, null);
        } finally {
            Config.markApplyInFlight(ctx, 2_000L);
        }
    }

    /**
     * Clears a previous SIM's stale slot-indexed `mOverrideConfigs[phoneId]` after a SIM hot-swap
     * or eSIM switch, snapshots the new SIM's clean stock Google baseline, and resets IMS.
     */
    public static Result cleanStaleOverride(Context ctx, int subId, int slot) {
        synchronized (EXEC_LOCK) {
            return cleanStaleOverrideLocked(ctx, subId, slot);
        }
    }

    private static Result cleanStaleOverrideLocked(Context ctx, int subId, int slot) {
        int resolvedSlot = ImsQueryTool.resolveSlot(ctx, subId, slot);
        if (Build.VERSION.SDK_INT < 34) {
            return cleanStaleViaShellApplier(ctx, subId, resolvedSlot);
        }
        StringBuilder args = new StringBuilder("am instrument -w --no-hidden-api-checks --no-restart");
        args.append(" -e action clean_stale")
            .append(" -e sub ").append(subId)
            .append(" -e slot ").append(resolvedSlot)
            .append(" -e notify false ")
            .append(TARGET);
        try {
            Config.markApplyInFlight(ctx, 20_000L);
            Adb.Out out = Adb.exec(ctx, args.toString());
            if (Build.VERSION.SDK_INT >= 34 && out.text.contains("setActiveInstrumentation")) {
                out = Adb.exec(ctx, args.toString().replace(" --no-restart", ""));
            }
            String line = pick(out.text, "INSTRUMENTATION_RESULT: result=");
            if (line != null && line.startsWith("ok:")) {
                return new Result(true, line.substring(3), null, false);
            }
            return new Result(false, line != null ? line : out.text.trim(), null, false);
        } catch (Throwable t) {
            String m = t.getMessage();
            return new Result(false, (m == null || m.isEmpty()) ? t.getClass().getSimpleName() : m, null);
        } finally {
            Config.markApplyInFlight(ctx, 2_000L);
        }
    }

    /**
     * Dispatches multi-SIM apply in a single detached VolteInstrumentation session on Android 12–13
     * so applying multiple SIMs cannot kill the caller mid-loop.
     */
    public static Result applyDetachedBatch(Context ctx, boolean bootOnly) {
        synchronized (EXEC_LOCK) {
            return applyDetachedBatchLocked(ctx, bootOnly);
        }
    }

    private static Result applyDetachedBatchLocked(Context ctx, boolean bootOnly) {
        try {
            Config.markApplyInFlight(ctx, 30_000L);
            if (!bootOnly) {
                BootReceiver.notifyStatus(ctx,
                        L.s(ctx, R.string.detached_applying_title),
                        L.s(ctx, R.string.detached_applying_body),
                        true);
            }
            String action = bootOnly ? "boot_all" : "apply_all";
            String cmd = "nohup am instrument -w --no-hidden-api-checks"
                    + " -e action " + action
                    + " -e notify true "
                    + TARGET + " >/dev/null 2>&1 &";
            Adb.Out out = Adb.exec(ctx, cmd);
            if (out.code != 0) {
                return new Result(false, out.text.trim(), null, true);
            }
            return new Result(true, L.s(ctx, R.string.detached_applying_title), null, true);
        } catch (Throwable t) {
            String m = t.getMessage();
            return new Result(false, (m == null || m.isEmpty()) ? t.getClass().getSimpleName() : m, null, true);
        }
    }

    /**
     * Queries live IMS registration status and unfiltered effective CarrierConfig flags for active
     * SIMs via lightweight `app_process` without launching `am instrument`.
     */
    public static Map<Integer, ImsQueryTool.SlotStatus> querySlotStatus(Context ctx, List<SubscriptionInfo> subs) {
        Map<Integer, ImsQueryTool.SlotStatus> res = new HashMap<>();
        try {
            String apk = ctx.getApplicationInfo().sourceDir;
            if (apk == null || apk.isEmpty()) return res;
            StringBuilder cmd = new StringBuilder();
            cmd.append("CLASSPATH='").append(apk.replace("'", "'\\''"))
               .append("' app_process /system/bin ").append(ImsQueryTool.class.getName());
            if (subs != null) {
                for (SubscriptionInfo si : subs) {
                    int subId = si.getSubscriptionId();
                    int slot = ImsQueryTool.resolveSlot(ctx, subId, si.getSimSlotIndex());
                    cmd.append(' ').append(subId).append(':').append(slot);
                }
            }
            Adb.Out out = Adb.exec(ctx, cmd.toString());
            Map<Integer, Boolean> imsMap = new HashMap<>();
            Map<Integer, String> techMap = new HashMap<>();
            Map<Integer, String> cfgMap = new HashMap<>();
            for (String line : out.text.split("\n")) {
                String s = line.trim();
                if (s.startsWith("IMS:")) {
                    String[] parts = s.split(":", 3);
                    if (parts.length == 3) {
                        try {
                            imsMap.put(Integer.parseInt(parts[1]), "true".equals(parts[2]));
                        } catch (NumberFormatException ignored) {}
                    }
                } else if (s.startsWith("TECH:")) {
                    String[] parts = s.split(":", 3);
                    if (parts.length == 3) {
                        try {
                            techMap.put(Integer.parseInt(parts[1]), parts[2].trim());
                        } catch (NumberFormatException ignored) {}
                    }
                } else if (s.startsWith("CFG:")) {
                    String[] parts = s.split(":", 3);
                    if (parts.length == 3) {
                        try {
                            cfgMap.put(Integer.parseInt(parts[1]), parts[2]);
                        } catch (NumberFormatException ignored) {}
                    }
                }
            }
            for (Map.Entry<Integer, Boolean> e : imsMap.entrySet()) {
                int subId = e.getKey();
                res.put(subId, ImsQueryTool.SlotStatus.parse(
                        e.getValue(), techMap.get(subId), cfgMap.get(subId)));
            }
        } catch (Throwable t) {
            Log.w(VolteInstrumentation.TAG, "querySlotStatus failed: " + t.getMessage());
        }
        return res;
    }

    /**
     * Self-grants READ_PHONE_STATE and WRITE_SECURE_SETTINGS (for Wireless Debugging auto-recovery
     * after reboot) when missing.
     */
    public static void grantSelfPermissions(Context ctx) {
        String pkg = ctx.getPackageName();
        String[] perms = new String[] {
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.WRITE_SECURE_SETTINGS
        };
        for (String perm : perms) {
            try {
                if (ctx.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
                    Adb.exec(ctx, "pm grant " + pkg + " " + perm);
                }
            } catch (Throwable ignored) {}
        }
        if (Config.needsLocalNetworkPermission(ctx)) {
            try {
                Adb.exec(ctx, "pm grant " + pkg + " " + Config.PERM_LOCAL_NETWORK);
            } catch (Throwable ignored) {}
        }
        Adb.probeDirectAdbWifiWriteIfConnected(ctx);
    }

    public static void grantPhonePermission(Context ctx) {
        grantSelfPermissions(ctx);
    }

    private static String pick(String out, String prefix) {
        for (String l : out.split("\n")) {
            String s = l.trim();
            if (s.startsWith(prefix)) return s.substring(prefix.length()).trim();
        }
        return null;
    }

    private Broker() {}
}
