package com.bp.pixel_ims_apn_tuner;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Provisions persistent APN profiles (Internet, IMS, MMS, XCAP, DUN, etc.) from CARRIER_DB
 * or optional standard 3GPP `ims` APN (GSMA Profile #4 / #6 fallback) in content://telephony/carriers
 * using the delegated shell identity (WRITE_APN_SETTINGS) inside VolteInstrumentation.
 */
public final class ApnProvisioner {

    private static final Uri CARRIERS_URI = Uri.parse("content://telephony/carriers");
    private static final String NOT_SOFT_DELETED =
            " AND (edited IS NULL OR edited NOT IN (2, 3, 5, 6))";
    public static final String GSMA_IMS_APN_NAME = "IMS (GSMA)";

    public static final class Result {
        public final boolean provisioned;
        public final long inetId;
        public final long imsId;
        public final int totalCount;
        public final String summary;

        Result(boolean provisioned, long inetId, long imsId, int totalCount, String summary) {
            this.provisioned = provisioned;
            this.inetId = inetId;
            this.imsId = imsId;
            this.totalCount = totalCount;
            this.summary = summary;
        }
    }

    public static Result provision(Context ctx, int subId, CarrierDb.Entry e) {
        if (e == null) {
            return new Result(false, -1, -1, 0, "no CARRIER_DB entry");
        }
        ContentResolver cr = ctx.getContentResolver();
        SchemaFlags flags = probeSchema(cr);
        int slot = ImsQueryTool.resolveSlot(ctx, subId, -1);

        if (e.isMvno()) {
            flags.effMvnoType = e.mvnoType;
            flags.effMvnoMatch = e.mvnoMatchData;
        } else if (flags.hasMvnoColumns && subId > 0) {
            // Many stock `apns-conf.xml` tables tag even the primary MNO with an explicit MVNO
            // filter (e.g. Orange PL 26003 tagged as `mvno_type=spn, mvno_match_data=Orange` to
            // separate it from sub-brand `nju`). Inherit that rule when present so AOSP/Samsung
            // MVNO-precedence filtering selects our provisioned APNs instead of shadowing them.
            String[] inherited = detectSimMvnoRule(cr, subId, slot, e.numeric, flags);
            if (inherited != null) {
                flags.effMvnoType = inherited[0];
                flags.effMvnoMatch = inherited[1];
                cleanupOrphanMnoEditedApns(cr, slot, e.numeric, flags);
            }
        }

        long inetId = -1L;
        long imsId = -1L;
        int count = 0;
        boolean primaryDefaultDone = false;

        for (CarrierDb.ApnSpec spec : e.apns) {
            if (spec.isIms()) {
                imsId = upsertImsApn(cr, subId, slot, e, spec, flags);
                if (imsId > 0) count++;
            } else if (spec.isDefault() && !primaryDefaultDone) {
                primaryDefaultDone = true;
                inetId = upsertInternetApn(cr, subId, slot, e, spec, flags);
                if (inetId > 0) count++;
            } else {
                long extraId = upsertExtraApn(cr, subId, slot, e, spec, flags);
                if (extraId > 0) count++;
            }
        }

        markCurrentCarrier(cr, subId, slot, e.numeric, flags);
        if (inetId > 0 && subId > 0) {
            setPreferredApn(cr, subId, inetId);
        }

        String summary = e.mnoName + " (" + e.ratMode + ", " + count + " APNs)";
        Log.i(VolteInstrumentation.TAG, "APN provisioned: " + summary);
        return new Result(count > 0, inetId, imsId, count, summary);
    }

    /**
     * Restores factory APN settings for subId via TelephonyProvider's restore URI.
     */
    public static void restoreDefaultApns(Context ctx, int subId) {
        ContentResolver cr = ctx.getContentResolver();
        try {
            Uri uri = subId > 0
                    ? Uri.parse("content://telephony/carriers/restore/subId/" + subId)
                    : Uri.parse("content://telephony/carriers/restore");
            cr.delete(uri, null, null);
            SchemaFlags flags = probeSchema(cr);
            int slot = ImsQueryTool.resolveSlot(ctx, subId, -1);
            String plmn = CarrierDb.resolvePlmn(ctx, subId, "", "");
            markCurrentCarrier(cr, subId, slot, plmn, flags);
            Log.i(VolteInstrumentation.TAG, "Restored default APNs for subId=" + subId);
        } catch (Throwable t) {
            Log.w(VolteInstrumentation.TAG, "restoreDefaultApns failed (non-fatal)", t);
        }
    }

    /**
     * Provisions a standard 3GPP well-known `ims` APN (`IPV4V6`, 4G/5G + optional IWLAN bitmasks
     * per GSMA PRD TS.32 Profile #4 / #6) for unknown uncertified SIMs (`entry == null`),
     * inheriting any active MVNO match rule from the SIM's existing Internet APN without touching
     * Internet / MMS / XCAP APNs or preferred-APN selection.
     */
    public static Result provisionGsmaImsApn(Context ctx, SharedPreferences prefs,
                                             int subId, String plmn, boolean vowifi) {
        String digits = plmn == null ? "" : plmn.trim();
        if (digits.length() < 5 || digits.length() > 6) {
            return new Result(false, -1, -1, 0, "invalid PLMN");
        }
        for (int i = 0; i < digits.length(); i++) {
            if (!Character.isDigit(digits.charAt(i))) {
                return new Result(false, -1, -1, 0, "invalid PLMN");
            }
        }
        String mcc = digits.substring(0, 3);
        String mnc = digits.substring(3);

        ContentResolver cr = ctx.getContentResolver();
        SchemaFlags flags = probeSchema(cr);
        int slot = ImsQueryTool.resolveSlot(ctx, subId, -1);
        int imsNetmask = vowifi ? CarrierDb.IMS_LTE_WIFI_NETMASK : CarrierDb.IMS_LTE_ONLY_NETMASK;
        int imsBearermask = vowifi ? CarrierDb.IMS_LTE_WIFI_BEARERMASK : CarrierDb.IMS_LTE_ONLY_BEARERMASK;
        String modeLabel = vowifi ? "LTE_WIFI" : "LTE_ONLY";

        long gsmaRowId = -1L;
        JSONObject existingStockIms = null;
        String mvnoType = "";
        String mvnoMatchData = "";

        // 1. Inspect SIM-filtered APNs first (Android 12–17+) so MVNO matching matches DataProfileManager
        boolean scannedFiltered = false;
        if (subId > 0) {
            markCurrentCarrier(cr, subId, slot, digits, flags);
            String curSel = (flags.hasCurrent1 && slot >= 0)
                    ? (slot == 1 ? "current1=1" : "current=1") : null;
            Uri[] candUris = new Uri[] {
                    Uri.parse("content://telephony/carriers/sim_apn_list/filtered/subId/" + subId),
                    Uri.withAppendedPath(android.provider.Telephony.Carriers.SIM_APN_URI, String.valueOf(subId))
            };
            for (Uri u : candUris) {
                if (scannedFiltered) break;
                try (Cursor c = cr.query(u, null, curSel, null, "_id ASC")) {
                    if (c != null && c.getCount() > 0) {
                        scannedFiltered = true;
                        while (c.moveToNext()) {
                            long rowId = getLongCol(c, "_id", -1L);
                            String rowName = getStrCol(c, "name");
                            String rowType = getStrCol(c, "type");
                            boolean hasIms = hasApnTypeToken(rowType, "ims");
                            boolean hasDefault = hasApnTypeToken(rowType, "default");
                            if (!hasIms && flags.hasMvnoColumns && mvnoType.isEmpty()) {
                                String mt = getStrCol(c, "mvno_type").trim();
                                String md = getStrCol(c, "mvno_match_data").trim();
                                if (!mt.isEmpty() && !md.isEmpty()) {
                                    mvnoType = mt;
                                    mvnoMatchData = md;
                                }
                            }
                            if (hasIms && !hasDefault && rowId > 0) {
                                if (GSMA_IMS_APN_NAME.equals(rowName)) {
                                    if (gsmaRowId < 0) gsmaRowId = rowId;
                                } else if (existingStockIms == null) {
                                    existingStockIms = snapshotImsRow(c, flags);
                                }
                            }
                        }
                    }
                } catch (Throwable t) {
                    Log.w(VolteInstrumentation.TAG, "sim_apn_list query failed on " + u, t);
                }
            }
        }

        // 2. Fallback to direct numeric query when subId <= 0 or sim_apn_list returned empty
        if (!scannedFiltered) {
            String where = (flags.hasMvnoColumns
                    ? "numeric=? AND (mvno_type IS NULL OR mvno_type='')"
                    : "numeric=?") + slotWhereSuffix(slot, flags) + NOT_SOFT_DELETED;
            try (Cursor c = cr.query(CARRIERS_URI, null, where, new String[] { digits }, "_id ASC")) {
                if (c != null) {
                    while (c.moveToNext()) {
                        long rowId = getLongCol(c, "_id", -1L);
                        String rowName = getStrCol(c, "name");
                        String rowType = getStrCol(c, "type");
                        if (hasApnTypeToken(rowType, "ims") && !hasApnTypeToken(rowType, "default") && rowId > 0) {
                            if (GSMA_IMS_APN_NAME.equals(rowName)) {
                                if (gsmaRowId < 0) gsmaRowId = rowId;
                            } else if (existingStockIms == null) {
                                existingStockIms = snapshotImsRow(c, flags);
                            }
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(VolteInstrumentation.TAG, "Direct GSMA IMS APN scan failed", t);
            }
        }

        // 3a. Upgrade existing dedicated carrier IMS row in-place (with snapshot for clean Reset)
        if (existingStockIms != null) {
            long stockId = existingStockIms.optLong("_id", -1L);
            if (stockId > 0) {
                if (prefs != null && subId > 0 && !prefs.contains(Config.keyOrigGsmaImsApn(subId))) {
                    prefs.edit().putString(Config.keyOrigGsmaImsApn(subId), existingStockIms.toString()).apply();
                }
                ContentValues cv = new ContentValues();
                cv.put("protocol", "IPV4V6");
                cv.put("roaming_protocol", "IPV4V6");
                cv.put("carrier_enabled", 1);
                cv.put("bearer", 0);
                cv.put("bearer_bitmask", imsBearermask);
                cv.put("network_type_bitmask", imsNetmask);
                if (flags.hasLingeringBitmask) {
                    cv.put("lingering_network_type_bitmask", imsNetmask);
                }
                if (flags.hasInfrastructureBitmask) {
                    cv.put("infrastructure_bitmask", 3);
                }
                putCurrentFlags(cv, slot, flags);
                int updated = cr.update(CARRIERS_URI, cv, "_id=?", new String[] { String.valueOf(stockId) });
                if (updated > 0) {
                    if (gsmaRowId > 0 && gsmaRowId != stockId) {
                        cr.delete(CARRIERS_URI, "_id=?", new String[] { String.valueOf(gsmaRowId) });
                    }
                    markCurrentCarrier(cr, subId, slot, digits, flags);
                    String summary = "GSMA (" + modeLabel + ", updated ims id=" + stockId + ")";
                    Log.i(VolteInstrumentation.TAG, "GSMA IMS APN updated: " + summary);
                    return new Result(true, -1L, stockId, 1, summary);
                }
            }
        }

        // 3b. Insert or update standalone GSMA 3GPP `ims` APN row without touching Internet/MMS APNs
        ContentValues cv = new ContentValues();
        cv.put("name", GSMA_IMS_APN_NAME);
        cv.put("numeric", digits);
        cv.put("mcc", mcc);
        cv.put("mnc", mnc);
        cv.put("apn", "ims");
        cv.put("user", "");
        cv.put("server", "");
        cv.put("password", "");
        cv.put("proxy", "");
        cv.put("port", "");
        cv.put("mmsc", "");
        cv.put("mmsproxy", "");
        cv.put("mmsport", "");
        cv.put("mtu", 0);
        if (flags.hasMtuV4) cv.put("mtu_v4", 0);
        if (flags.hasMtuV6) cv.put("mtu_v6", 0);
        if (flags.hasMvnoColumns) {
            cv.put("mvno_type", mvnoType);
            cv.put("mvno_match_data", mvnoMatchData);
        }
        cv.put("type", "ims");
        cv.put("protocol", "IPV4V6");
        cv.put("roaming_protocol", "IPV4V6");
        cv.put("authtype", -1);
        cv.put("carrier_enabled", 1);
        putCurrentFlags(cv, slot, flags);
        cv.put("bearer", 0);
        cv.put("bearer_bitmask", imsBearermask);
        cv.put("network_type_bitmask", imsNetmask);
        cv.put("sub_id", subId);
        cv.put("edited", 1);
        cv.put("user_visible", 1);
        cv.put("user_editable", 1);
        cv.put("owned_by", 1);
        if (flags.hasLingeringBitmask) {
            cv.put("lingering_network_type_bitmask", imsNetmask);
        }
        if (flags.hasInfrastructureBitmask) {
            cv.put("infrastructure_bitmask", 3);
        }

        long finalId = -1L;
        if (gsmaRowId > 0) {
            int updated = cr.update(CARRIERS_URI, cv, "_id=?", new String[] { String.valueOf(gsmaRowId) });
            if (updated > 0) finalId = gsmaRowId;
        }
        if (finalId <= 0) {
            Uri inserted = cr.insert(CARRIERS_URI, cv);
            if (inserted != null) {
                try {
                    finalId = Long.parseLong(inserted.getLastPathSegment());
                } catch (Throwable ignored) {}
            }
            if (finalId <= 0) {
                List<Long> check = queryIds(
                        cr,
                        "numeric=? AND name=? AND LOWER(type)='ims'" + slotWhereSuffix(slot, flags),
                        new String[] { digits, GSMA_IMS_APN_NAME });
                if (!check.isEmpty()) finalId = check.get(0);
            }
        }
        markCurrentCarrier(cr, subId, slot, digits, flags);
        String summary = "GSMA (" + modeLabel + ", ims)";
        Log.i(VolteInstrumentation.TAG, "GSMA IMS APN provisioned: " + summary + " id=" + finalId);
        return new Result(finalId > 0, -1L, finalId, finalId > 0 ? 1 : 0, summary);
    }

    /**
     * Surgically removes the synthesized `IMS (GSMA)` row or restores a pre-existing dedicated
     * `ims` row from its saved snapshot, never calling `carriers/restore` so any custom Internet
     * or MMS APNs created by the user on unknown carriers remain intact.
     */
    public static void removeGsmaImsApn(Context ctx, SharedPreferences prefs, int subId, String plmn) {
        ContentResolver cr = ctx.getContentResolver();
        SchemaFlags flags = probeSchema(cr);
        if (prefs != null && subId > 0) {
            String snap = prefs.getString(Config.keyOrigGsmaImsApn(subId), null);
            if (snap != null && !snap.isEmpty()) {
                try {
                    JSONObject obj = new JSONObject(snap);
                    long origId = obj.optLong("_id", -1L);
                    if (origId > 0) {
                        ContentValues cv = new ContentValues();
                        if (obj.has("protocol")) cv.put("protocol", obj.optString("protocol", "IPV4V6"));
                        if (obj.has("roaming_protocol")) cv.put("roaming_protocol", obj.optString("roaming_protocol", "IPV4V6"));
                        if (obj.has("carrier_enabled")) cv.put("carrier_enabled", obj.optInt("carrier_enabled", 1));
                        if (obj.has("bearer")) cv.put("bearer", obj.optInt("bearer", 0));
                        if (obj.has("bearer_bitmask")) cv.put("bearer_bitmask", obj.optInt("bearer_bitmask", 0));
                        if (obj.has("network_type_bitmask")) cv.put("network_type_bitmask", obj.optInt("network_type_bitmask", 0));
                        if (flags.hasLingeringBitmask && obj.has("lingering_network_type_bitmask")) {
                            cv.put("lingering_network_type_bitmask", obj.optInt("lingering_network_type_bitmask", 0));
                        }
                        if (obj.has("edited")) cv.put("edited", obj.optInt("edited", 0));
                        cr.update(CARRIERS_URI, cv,
                                "_id=? AND LOWER(type) LIKE '%ims%' AND LOWER(type) NOT LIKE '%default%'",
                                new String[] { String.valueOf(origId) });
                    }
                } catch (Throwable t) {
                    Log.w(VolteInstrumentation.TAG, "Failed to restore snapshotted IMS APN", t);
                } finally {
                    prefs.edit().remove(Config.keyOrigGsmaImsApn(subId)).apply();
                }
            }
        }
        int slot = ImsQueryTool.resolveSlot(ctx, subId, -1);
        try {
            String digits = plmn == null ? "" : plmn.trim();
            if (!digits.isEmpty()) {
                cr.delete(CARRIERS_URI,
                        "numeric=? AND name=? AND LOWER(type)='ims'" + slotWhereSuffix(slot, flags),
                        new String[] { digits, GSMA_IMS_APN_NAME });
                markCurrentCarrier(cr, subId, slot, digits, flags);
            } else if (subId > 0) {
                cr.delete(CARRIERS_URI,
                        "sub_id=? AND name=? AND LOWER(type)='ims'" + slotWhereSuffix(slot, flags),
                        new String[] { String.valueOf(subId), GSMA_IMS_APN_NAME });
            }
        } catch (Throwable t) {
            Log.w(VolteInstrumentation.TAG, "removeGsmaImsApn failed (non-fatal)", t);
        }
    }

    private static boolean hasApnTypeToken(String typeList, String targetToken) {
        if (typeList == null || typeList.isEmpty()) return false;
        int start = 0;
        int len = typeList.length();
        while (start <= len) {
            int comma = typeList.indexOf(',', start);
            String tok = (comma < 0 ? typeList.substring(start) : typeList.substring(start, comma)).trim();
            if (tok.equalsIgnoreCase(targetToken)) return true;
            if (comma < 0) break;
            start = comma + 1;
        }
        return false;
    }

    private static String getStrCol(Cursor c, String col) {
        int idx = c.getColumnIndex(col);
        if (idx < 0 || c.isNull(idx)) return "";
        String v = c.getString(idx);
        return v == null ? "" : v;
    }

    private static long getLongCol(Cursor c, String col, long def) {
        int idx = c.getColumnIndex(col);
        if (idx < 0 || c.isNull(idx)) return def;
        try { return c.getLong(idx); } catch (Throwable ignored) { return def; }
    }

    private static int getIntCol(Cursor c, String col, int def) {
        int idx = c.getColumnIndex(col);
        if (idx < 0 || c.isNull(idx)) return def;
        try { return c.getInt(idx); } catch (Throwable ignored) { return def; }
    }

    private static JSONObject snapshotImsRow(Cursor c, SchemaFlags flags) {
        JSONObject obj = new JSONObject();
        try {
            obj.put("_id", getLongCol(c, "_id", -1L));
            obj.put("protocol", getStrCol(c, "protocol"));
            obj.put("roaming_protocol", getStrCol(c, "roaming_protocol"));
            obj.put("carrier_enabled", getIntCol(c, "carrier_enabled", 1));
            obj.put("bearer", getIntCol(c, "bearer", 0));
            obj.put("bearer_bitmask", getIntCol(c, "bearer_bitmask", 0));
            obj.put("network_type_bitmask", getIntCol(c, "network_type_bitmask", 0));
            if (flags.hasLingeringBitmask) {
                obj.put("lingering_network_type_bitmask", getIntCol(c, "lingering_network_type_bitmask", 0));
            }
            obj.put("edited", getIntCol(c, "edited", 0));
        } catch (Throwable ignored) {}
        return obj;
    }

    private static final class SchemaFlags {
        boolean hasLingeringBitmask;
        boolean hasInfrastructureBitmask;
        boolean hasMtuV4;
        boolean hasMtuV6;
        boolean hasMvnoColumns;
        boolean hasCurrent1;
        boolean hasSimSlot;
        String effMvnoType = "";
        String effMvnoMatch = "";

        boolean hasEffectiveMvno() {
            return !effMvnoType.isEmpty() && !effMvnoMatch.isEmpty();
        }
    }

    private static SchemaFlags probeSchema(ContentResolver cr) {
        SchemaFlags flags = new SchemaFlags();
        try (Cursor c = cr.query(CARRIERS_URI, null, "_id < 100", null, null)) {
            if (c != null) {
                for (String col : c.getColumnNames()) {
                    if ("lingering_network_type_bitmask".equals(col)) flags.hasLingeringBitmask = true;
                    if ("infrastructure_bitmask".equals(col)) flags.hasInfrastructureBitmask = true;
                    if ("mtu_v4".equals(col)) flags.hasMtuV4 = true;
                    if ("mtu_v6".equals(col)) flags.hasMtuV6 = true;
                    if ("mvno_type".equals(col)) flags.hasMvnoColumns = true;
                    if ("current1".equals(col)) flags.hasCurrent1 = true;
                    if ("sim_slot".equals(col)) flags.hasSimSlot = true;
                }
            }
        } catch (Throwable t) {
            Log.w(VolteInstrumentation.TAG, "Schema probe failed", t);
        }
        return flags;
    }

    private static String slotWhereSuffix(int slot, SchemaFlags flags) {
        return (flags != null && flags.hasSimSlot && slot >= 0)
                ? (" AND (sim_slot=" + slot + " OR sim_slot=-1)") : "";
    }

    private static void putCurrentFlags(ContentValues cv, int slot, SchemaFlags flags) {
        if (flags != null && flags.hasSimSlot && slot >= 0) {
            cv.put("sim_slot", slot);
        }
        if (flags != null && flags.hasCurrent1 && slot == 1) {
            cv.put("current1", 1);
        } else {
            cv.put("current", 1);
        }
    }

    /**
     * Re-marks `current = 1` (or `current1 = 1` on Dual-SIM Samsung slot 1) for `numeric`,
     * matching `Phone.updateCurrentCarrierInProvider()` after `carriers/restore` resets `current`.
     */
    private static void markCurrentCarrier(ContentResolver cr, int subId, int slot,
                                           String numeric, SchemaFlags flags) {
        if (numeric == null || numeric.trim().isEmpty()) return;
        ContentValues cv = new ContentValues();
        cv.put("numeric", numeric.trim());
        try {
            if (flags != null && flags.hasCurrent1 && slot == 1) {
                cr.insert(Uri.parse("content://telephony/carriers/current1"), cv);
            } else if (subId > 0) {
                cr.insert(Uri.parse("content://telephony/carriers/current/subId/" + subId), cv);
            } else {
                cr.insert(Uri.parse("content://telephony/carriers/current"), cv);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Queries `sim_apn_list` for `subId` to detect whether the OS's stock `apns-conf.xml` matches
     * this MNO SIM via an explicit MVNO rule (e.g. `mvno_type=spn, mvno_match_data=Orange`).
     */
    private static String[] detectSimMvnoRule(ContentResolver cr, int subId, int slot,
                                              String numeric, SchemaFlags flags) {
        if (subId <= 0 || flags == null || !flags.hasMvnoColumns) return null;
        markCurrentCarrier(cr, subId, slot, numeric, flags);
        String curSel = (flags.hasCurrent1 && slot >= 0)
                ? (slot == 1 ? "current1=1" : "current=1") : null;
        Uri[] uris = new Uri[] {
                Uri.parse("content://telephony/carriers/sim_apn_list/filtered/subId/" + subId),
                Uri.withAppendedPath(android.provider.Telephony.Carriers.SIM_APN_URI, String.valueOf(subId))
        };
        String fallbackMt = "";
        String fallbackMd = "";
        for (Uri u : uris) {
            try (Cursor c = cr.query(u, null, curSel, null, "_id ASC")) {
                if (c != null && c.getCount() > 0) {
                    while (c.moveToNext()) {
                        String mt = getStrCol(c, "mvno_type").trim();
                        String md = getStrCol(c, "mvno_match_data").trim();
                        if (mt.isEmpty() || md.isEmpty()) continue;
                        String rowType = getStrCol(c, "type");
                        if (hasApnTypeToken(rowType, "default")) {
                            return new String[] { mt, md };
                        }
                        if (fallbackMt.isEmpty()) {
                            fallbackMt = mt;
                            fallbackMd = md;
                        }
                    }
                    if (!fallbackMt.isEmpty()) {
                        return new String[] { fallbackMt, fallbackMd };
                    }
                    break;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static void cleanupOrphanMnoEditedApns(ContentResolver cr, int slot,
                                                   String numeric, SchemaFlags flags) {
        if (numeric == null || numeric.isEmpty()) return;
        try {
            String where = "numeric=? AND (mvno_type IS NULL OR mvno_type='') AND edited!=0"
                    + slotWhereSuffix(slot, flags) + NOT_SOFT_DELETED;
            cr.delete(CARRIERS_URI, where, new String[] { numeric });
        } catch (Throwable ignored) {}
    }

    private static String mvnoWhereSuffix(CarrierDb.Entry e, SchemaFlags flags) {
        if (!flags.hasMvnoColumns) return "";
        if (flags.hasEffectiveMvno()) {
            return " AND LOWER(mvno_type)=LOWER(?) AND LOWER(mvno_match_data)=LOWER(?)";
        }
        return " AND (mvno_type IS NULL OR mvno_type='')";
    }

    private static String[] withMvnoArgs(CarrierDb.Entry e, SchemaFlags flags, String... baseArgs) {
        if (!flags.hasMvnoColumns || !flags.hasEffectiveMvno()) return baseArgs;
        String[] out = new String[baseArgs.length + 2];
        System.arraycopy(baseArgs, 0, out, 0, baseArgs.length);
        out[baseArgs.length] = flags.effMvnoType;
        out[baseArgs.length + 1] = flags.effMvnoMatch;
        return out;
    }

    private static void putMvnoFields(ContentValues cv, CarrierDb.Entry e, SchemaFlags flags) {
        if (!flags.hasMvnoColumns) return;
        cv.put("mvno_type", flags.hasEffectiveMvno() ? flags.effMvnoType : "");
        cv.put("mvno_match_data", flags.hasEffectiveMvno() ? flags.effMvnoMatch : "");
    }

    private static List<Long> queryIds(ContentResolver cr, String where, String[] args) {
        List<Long> ids = new ArrayList<>();
        String fullWhere = (where == null || where.isEmpty())
                ? "(edited IS NULL OR edited NOT IN (2, 3, 5, 6))"
                : "(" + where + ")" + NOT_SOFT_DELETED;
        try (Cursor c = cr.query(CARRIERS_URI, new String[] { "_id" }, fullWhere, args, "_id ASC")) {
            if (c != null) {
                while (c.moveToNext()) {
                    ids.add(c.getLong(0));
                }
            }
        }
        return ids;
    }

    private static void putOptionalFields(ContentValues cv, CarrierDb.ApnSpec spec, SchemaFlags flags) {
        cv.put("user", spec.user);
        cv.put("server", "");
        cv.put("password", spec.password);
        cv.put("proxy", spec.proxy);
        cv.put("port", spec.port);
        cv.put("mmsc", spec.mmsc);
        cv.put("mmsproxy", spec.mmsproxy);
        cv.put("mmsport", spec.mmsport);
        int mtu = spec.mtu > 0 ? spec.mtu : 0;
        cv.put("mtu", mtu);
        if (flags.hasMtuV4) {
            boolean hasV4 = !"IPV6".equalsIgnoreCase(spec.protocol)
                    || !"IPV6".equalsIgnoreCase(spec.roamingProtocol);
            cv.put("mtu_v4", (mtu > 0 && hasV4) ? mtu : 0);
        }
        if (flags.hasMtuV6) {
            boolean hasV6 = containsIpv6(spec.protocol) || containsIpv6(spec.roamingProtocol);
            cv.put("mtu_v6", (mtu > 0 && hasV6) ? mtu : 0);
        }
    }

    private static boolean containsIpv6(String proto) {
        if (proto == null) return false;
        String u = proto.toUpperCase(java.util.Locale.ROOT);
        return u.contains("V6");
    }

    private static long upsertInternetApn(ContentResolver cr, int subId, int slot, CarrierDb.Entry e,
                                          CarrierDb.ApnSpec spec, SchemaFlags flags) {
        String mvnoSql = mvnoWhereSuffix(e, flags) + slotWhereSuffix(slot, flags);
        List<Long> ids = queryIds(
                cr,
                "numeric=? AND LOWER(type) LIKE '%default%' AND LOWER(apn)!='ims'" + mvnoSql,
                withMvnoArgs(e, flags, e.numeric));

        long keepId = ids.isEmpty() ? -1L : ids.get(0);
        for (int i = 1; i < ids.size(); i++) {
            cr.delete(CARRIERS_URI, "_id=?", new String[] { String.valueOf(ids.get(i)) });
        }

        ContentValues cv = new ContentValues();
        cv.put("name", spec.name);
        cv.put("numeric", e.numeric);
        cv.put("mcc", e.mcc);
        cv.put("mnc", e.mnc);
        cv.put("apn", spec.apn);
        putOptionalFields(cv, spec, flags);
        putMvnoFields(cv, e, flags);
        cv.put("authtype", spec.authtype);
        cv.put("type", spec.type);
        cv.put("protocol", spec.protocol);
        cv.put("roaming_protocol", spec.roamingProtocol);
        cv.put("carrier_enabled", 1);
        putCurrentFlags(cv, slot, flags);
        cv.put("bearer", 0);
        cv.put("bearer_bitmask", CarrierDb.INET_BEARER_BITMASK);
        cv.put("network_type_bitmask", CarrierDb.INET_NETTYPE_BITMASK);
        cv.put("sub_id", subId);
        cv.put("edited", 1);
        cv.put("user_visible", 1);
        cv.put("user_editable", 1);
        cv.put("owned_by", 1);
        if (flags.hasLingeringBitmask) {
            cv.put("lingering_network_type_bitmask", CarrierDb.INET_NETTYPE_BITMASK);
        }
        if (flags.hasInfrastructureBitmask) {
            cv.put("infrastructure_bitmask", 3);
        }

        if (keepId > 0) {
            int updated = cr.update(CARRIERS_URI, cv, "_id=?", new String[] { String.valueOf(keepId) });
            if (updated > 0) return keepId;
        }
        Uri inserted = cr.insert(CARRIERS_URI, cv);
        if (inserted != null) {
            try {
                return Long.parseLong(inserted.getLastPathSegment());
            } catch (Throwable ignored) {}
        }
        List<Long> check = queryIds(
                cr,
                "numeric=? AND LOWER(apn)=LOWER(?) AND LOWER(type) LIKE '%default%' AND owned_by!=0" + mvnoSql,
                withMvnoArgs(e, flags, e.numeric, spec.apn));
        if (!check.isEmpty()) return check.get(0);
        check = queryIds(
                cr,
                "numeric=? AND LOWER(apn)=LOWER(?) AND LOWER(type) LIKE '%default%'" + mvnoSql,
                withMvnoArgs(e, flags, e.numeric, spec.apn));
        return check.isEmpty() ? -1L : check.get(0);
    }

    private static long upsertImsApn(ContentResolver cr, int subId, int slot, CarrierDb.Entry e,
                                     CarrierDb.ApnSpec spec, SchemaFlags flags) {
        String mvnoSql = mvnoWhereSuffix(e, flags) + slotWhereSuffix(slot, flags);
        List<Long> ids = queryIds(
                cr,
                "numeric=? AND (LOWER(apn)=LOWER(?) OR LOWER(type) LIKE '%ims%')" + mvnoSql,
                withMvnoArgs(e, flags, e.numeric, spec.apn));

        long keepId = ids.isEmpty() ? -1L : ids.get(0);
        for (int i = 1; i < ids.size(); i++) {
            cr.delete(CARRIERS_URI, "_id=?", new String[] { String.valueOf(ids.get(i)) });
        }

        int imsNetmask = e.imsNetmask();
        int imsBearermask = e.imsBearermask();

        ContentValues cv = new ContentValues();
        cv.put("name", spec.name);
        cv.put("numeric", e.numeric);
        cv.put("mcc", e.mcc);
        cv.put("mnc", e.mnc);
        cv.put("apn", spec.apn);
        putOptionalFields(cv, spec, flags);
        putMvnoFields(cv, e, flags);
        cv.put("type", "ims");
        cv.put("protocol", spec.protocol);
        cv.put("roaming_protocol", spec.roamingProtocol);
        cv.put("authtype", spec.authtype);
        cv.put("carrier_enabled", 1);
        putCurrentFlags(cv, slot, flags);
        cv.put("bearer", 0);
        cv.put("bearer_bitmask", imsBearermask);
        cv.put("network_type_bitmask", imsNetmask);
        cv.put("sub_id", subId);
        cv.put("edited", 1);
        cv.put("user_visible", 1);
        cv.put("user_editable", 1);
        cv.put("owned_by", 1);
        if (flags.hasLingeringBitmask) {
            cv.put("lingering_network_type_bitmask", imsNetmask);
        }
        if (flags.hasInfrastructureBitmask) {
            cv.put("infrastructure_bitmask", 3);
        }

        if (keepId > 0) {
            int updated = cr.update(CARRIERS_URI, cv, "_id=?", new String[] { String.valueOf(keepId) });
            if (updated > 0) return keepId;
        }
        Uri inserted = cr.insert(CARRIERS_URI, cv);
        if (inserted != null) {
            try {
                return Long.parseLong(inserted.getLastPathSegment());
            } catch (Throwable ignored) {}
        }
        List<Long> check = queryIds(
                cr,
                "numeric=? AND (LOWER(apn)=LOWER(?) OR LOWER(type) LIKE '%ims%')" + mvnoSql,
                withMvnoArgs(e, flags, e.numeric, spec.apn));
        return check.isEmpty() ? -1L : check.get(0);
    }

    private static long upsertExtraApn(ContentResolver cr, int subId, int slot, CarrierDb.Entry e,
                                       CarrierDb.ApnSpec spec, SchemaFlags flags) {
        String mvnoSql = mvnoWhereSuffix(e, flags) + slotWhereSuffix(slot, flags);
        List<Long> ids = queryIds(
                cr,
                "numeric=? AND (LOWER(type)=LOWER(?) OR (LOWER(apn)=LOWER(?) AND LOWER(type)=LOWER(?)))" + mvnoSql,
                withMvnoArgs(e, flags, e.numeric, spec.type, spec.apn, spec.type));

        long keepId = ids.isEmpty() ? -1L : ids.get(0);
        for (int i = 1; i < ids.size(); i++) {
            cr.delete(CARRIERS_URI, "_id=?", new String[] { String.valueOf(ids.get(i)) });
        }

        ContentValues cv = new ContentValues();
        cv.put("name", spec.name);
        cv.put("numeric", e.numeric);
        cv.put("mcc", e.mcc);
        cv.put("mnc", e.mnc);
        cv.put("apn", spec.apn);
        putOptionalFields(cv, spec, flags);
        putMvnoFields(cv, e, flags);
        cv.put("authtype", spec.authtype);
        cv.put("type", spec.type);
        cv.put("protocol", spec.protocol);
        cv.put("roaming_protocol", spec.roamingProtocol);
        cv.put("carrier_enabled", 1);
        putCurrentFlags(cv, slot, flags);
        cv.put("bearer", 0);
        cv.put("bearer_bitmask", CarrierDb.INET_BEARER_BITMASK);
        cv.put("network_type_bitmask", CarrierDb.INET_NETTYPE_BITMASK);
        cv.put("sub_id", subId);
        cv.put("edited", 1);
        cv.put("user_visible", 1);
        cv.put("user_editable", 1);
        cv.put("owned_by", 1);
        if (flags.hasLingeringBitmask) {
            cv.put("lingering_network_type_bitmask", CarrierDb.INET_NETTYPE_BITMASK);
        }
        if (flags.hasInfrastructureBitmask) {
            cv.put("infrastructure_bitmask", 3);
        }

        if (keepId > 0) {
            int updated = cr.update(CARRIERS_URI, cv, "_id=?", new String[] { String.valueOf(keepId) });
            if (updated > 0) return keepId;
        }
        Uri inserted = cr.insert(CARRIERS_URI, cv);
        if (inserted != null) {
            try {
                return Long.parseLong(inserted.getLastPathSegment());
            } catch (Throwable ignored) {}
        }
        List<Long> check = queryIds(
                cr,
                "numeric=? AND LOWER(apn)=LOWER(?) AND LOWER(type)=LOWER(?)" + mvnoSql,
                withMvnoArgs(e, flags, e.numeric, spec.apn, spec.type));
        return check.isEmpty() ? -1L : check.get(0);
    }

    private static void setPreferredApn(ContentResolver cr, int subId, long inetId) {
        try {
            Uri uri = Uri.parse("content://telephony/carriers/preferapn/subId/" + subId);
            ContentValues cv = new ContentValues();
            cv.put("apn_id", inetId);
            cr.update(uri, cv, null, null);
        } catch (Throwable t) {
            Log.w(VolteInstrumentation.TAG, "setPreferredApn failed (non-fatal)", t);
        }
    }

    private ApnProvisioner() {}
}
