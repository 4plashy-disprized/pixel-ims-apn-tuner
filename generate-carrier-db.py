#!/usr/bin/env python3
"""
generate-carrier-db.py
======================
Cross-references Samsung One UI (Exynos / Shannon modem) IMS & APN configuration
files against Google Pixel CarrierSettings protobufs to generate
`res/raw/carrier_db.json` for Pixel IMS & APN Tuner (APNs + L3 MTU, `rat_mode`,
custom SIP `User-Agent`, 3GPP EVS availability & SDP parameters, and SIP `mss_size` MTU).

Required input files
--------------------
1. Samsung directory (`--samsung-dir`, default: `./firmware/samsung`):
   - `mnomap.json`      (from `/system/priv-app/imsservice/imsservice.apk` -> `res/raw/mnomap.json`)
   - `imsswitch.json`   (from `/system/priv-app/imsservice/imsservice.apk` -> `res/raw/imsswitch.json`)
   - `imsprofile.json`  (from `/system/priv-app/imsservice/imsservice.apk` -> `res/raw/imsprofile.json`)
   - `globalsettings.json` (optional, from `/system/priv-app/imsservice/imsservice.apk` -> `res/raw/globalsettings.json`)
   - `ts32profileupdate.json` (optional, from `/system/priv-app/imsservice/imsservice.apk` -> `res/raw/ts32profileupdate.json`)
   - `epdg_apns_conf.xml` (optional, from `/system/etc/epdg_apns_conf.xml` — per-carrier VoWiFi ePDG / IKEv2 profiles)
   - `apns-conf.xml`    (from `/system/etc/apns-conf.xml`)
   - `build.prop`       (optional, from `/system/build.prop` — reads model, 4-char PDA build,
                         and Android release version for Samsung IMS User-Agent templates;
                         defaults to `SM-S948B` / `ZZLF` / `17` when absent)

2. Google Pixel directory (`--pixel-dir`, default: `./firmware/pixel/CarrierSettings`):
   - `carrier_list.pb`  (from `/product/etc/CarrierSettings/carrier_list.pb`)
   - `others.pb`        (from `/product/etc/CarrierSettings/others.pb`)
   - `*.pb`             (from `/product/etc/CarrierSettings/*.pb`)

Note: Never commit proprietary firmware dumps (`./firmware/`) to Git.

Usage examples
--------------
  ./generate-carrier-db.py                                   # Print audit table
  ./generate-carrier-db.py --update                          # Write res/raw/carrier_db.json
  ./generate-carrier-db.py --mccs 250,255,257 --update       # Restrict to specific 3-digit MCCs
  ./generate-carrier-db.py --samsung-dir /path/to/samsung \\
                           --pixel-dir /path/to/CarrierSettings --update
"""

from collections import Counter
import argparse
import json
import os
import re
import sys
import xml.etree.ElementTree as ET

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DEFAULT_SAMSUNG_DIR = os.path.join(BASE_DIR, "firmware", "samsung")
DEFAULT_PIXEL_DIR = os.path.join(BASE_DIR, "firmware", "pixel", "CarrierSettings")
DEFAULT_OUTPUT_PATH = os.path.join(BASE_DIR, "res", "raw", "carrier_db.json")

# Non-geographic, lab, or invalid test MCC prefixes excluded from global scans
EXCLUDED_TEST_MCCS = ("001", "258", "777", "901", "966", "999")

# Default Samsung OMC sales codes used when expanding `[OMCCODE]` in `imsprofile.json`
SAMSUNG_OMC_CODES = {
    "TMobile_AT": "MAX",
    "SKT_KR": "SKC",
    "LGU+_KR": "LUC",
    "KT_KR": "KTC",
    "Orange_MA": "MWD",
}

# Mapping of Samsung `evs_bandwidth_send` / `evs_limited_codec` to AOSP
# `CarrierConfigManager.ImsVoice.EVS_ENCODED_BW_TYPE_*`
EVS_BW_MAP = {
    "nb": 0,
    "wb": 1,
    "swb": 2,
    "fb": 3,
    "nb-wb": 4,
    "nb-swb": 5,
    "nb-fb": 6,
    "wb-swb": 7,
    "wb-fb": 8,
}

# Mapping of Samsung `evs_bit_rate_send` endpoints to AOSP
# `CarrierConfigManager.ImsVoice.EVS_PRIMARY_MODE_BITRATE_*`
EVS_BR_MAP = {
    "5.9": 0,
    "7.2": 1,
    "8": 2,
    "8.0": 2,
    "9.6": 3,
    "13.2": 4,
    "16.4": 5,
    "24.4": 6,
    "32": 7,
    "32.0": 7,
    "48": 8,
    "48.0": 8,
    "64": 9,
    "64.0": 9,
    "96": 10,
    "96.0": 10,
    "128": 11,
    "128.0": 11,
}

# Google Pixel `CarrierSettings` ApnType & Protocol enum values
PIXEL_APN_TYPE_MAP = {
    1: "default",
    2: "mms",
    3: "supl",
    4: "dun",
    5: "hipri",
    6: "fota",
    7: "ims",
    8: "cbs",
    9: "ia",
    10: "emergency",
    11: "xcap",
}
PIXEL_APN_PROTO_MAP = {0: "IP", 1: "IPV6", 2: "IPV4V6"}

# Samsung `imsprofile.json` transport & IPsec mappings to `CarrierConfigManager.Ims`
IMS_TRANSPORT_MAP = {
    "udp": 0,            # PREFERRED_TRANSPORT_UDP
    "tcp": 1,            # PREFERRED_TRANSPORT_TCP
    "udp-preferred": 2,  # PREFERRED_TRANSPORT_DYNAMIC_UDP_TCP (AOSP default)
    "tls": 3,            # PREFERRED_TRANSPORT_TLS
}
IMS_IPSEC_ENC_MAP = {
    "null": 0,           # IPSEC_ENCRYPTION_ALGORITHM_NULL
    "des-ede3-cbc": 1,   # IPSEC_ENCRYPTION_ALGORITHM_DES_EDE3_CBC
    "aes-cbc": 2,        # IPSEC_ENCRYPTION_ALGORITHM_AES_CBC
}
IMS_IPSEC_AUTH_MAP = {
    "hmac-md5-96": 0,    # IPSEC_AUTHENTICATION_ALGORITHM_HMAC_MD5
    "hmac-sha-1-96": 1,  # IPSEC_AUTHENTICATION_ALGORITHM_HMAC_SHA1
}
IMS_SIP_TIMER_DEFAULTS = {
    "1": ("t1", 2000, 250, 10000),
    "2": ("t2", 16000, 2000, 64000),
    "4": ("t4", 17000, 2000, 64000),
    "B": ("b", 128000, 4000, 300000),
    "C": ("c", 180000, 30000, 600000),
    "D": ("d", 32000, 4000, 300000),
    "F": ("f", 128000, 4000, 300000),
    "H": ("h", 128000, 4000, 300000),
    "J": ("j", 128000, 4000, 300000),
}

# Samsung `epdg_apns_conf.xml` DH group names supported by Android `EpdgTunnelManager.VALID_DH_GROUPS`
# (RFC 8247 bans MODP_768=1; EpdgTunnelManager allows {2, 5, 14, 15, 16})
IWLAN_DH_MAP = {
    "MODP_1024": 2,
    "MODP_1536": 5,
    "MODP_2048": 14,
    "MODP_3072": 15,
    "MODP_4096": 16,
}

# PLMNs where Samsung `epdg_apns_conf.xml` contains verified MCC/MNC typos or dead hosts
# while the SIM's own standard 3GPP `.pub.3gppnetwork.org` FQDN resolves to the live ePDG
EPDG_TYPO_PLMNS = {
    "23450",   # JT_GB: S26 wrote 2-digit `mnc50` (127.0.0.1); standard `mnc050` is live
    "29370",   # Telemach_SI: S26 wrote `mcc637` (Somalia) instead of `mcc293` (Slovenia)
    "310240",  # TMobile_US: S26 `mnc210` returns 127.0.0.1; own PLMN resolves live
    "310260",  # TMobile_US: S26 `mnc210` returns 127.0.0.1; own PLMN resolves live
    "310310",  # TMobile_US: S26 `mnc210` returns 127.0.0.1; own PLMN resolves live
    "311370",  # GCI_US: S26 `mnc000` returns 127.0.0.1; own PLMN resolves live
    "45205",   # Vietnamobile_VN: S26 wrote `mcc425` (Israel) instead of `mcc452` (Vietnam)
}

# Live-network verified overrides where an operator's production core or brand differs
# from Samsung's legacy template (bypass with --pure-samsung):
LIVE_OVERRIDES = {
    "25701": {
        # Velcom rebranded to A1 Belarus; verified PAP/CHAP (3) + IPv4 internet APN on live network
        "mno": "A1_BY",
        "inet_auth": "3",
        "inet_ip": "IP",
    },
    "25702": {
        # Verified on live MTS BY (25702): MTS BY has VoLTE only (no production VoWiFi ePDG)
        "rat_mode": "LTE_ONLY",
    },
}


def load_samsung_json(path: str) -> dict:
    """Load Samsung lenient JSON (strips /* */ and // comments and fixes trailing/missing commas)."""
    with open(path, "r", encoding="utf-8") as f:
        s = f.read()
    s = re.sub(r"/\*.*?\*/", "", s, flags=re.S)
    s = re.sub(r"(?m)(?<!:)//.*$", "", s)
    s = re.sub(r'(true|false|"[^"]*"|\d+)\s*\n(\s*"[^"]+"\s*:)', r"\1,\n\2", s)
    s = re.sub(r",\s*([}\]])", r"\1", s)
    return json.loads(s)


def load_samsung_build_meta(samsung_dir: str) -> tuple:
    """Read (model, 4-char build version, Android release) from Samsung build.prop if present."""
    model = "SM-S948B"
    build_ver = "ZZLF"
    os_ver = "17"
    prop_path = os.path.join(samsung_dir, "build.prop")
    if os.path.isfile(prop_path):
        with open(prop_path, "r", encoding="utf-8", errors="ignore") as f:
            for line in f:
                line = line.strip()
                if line.startswith("ro.product.system.model="):
                    val = line.split("=", 1)[1].strip()
                    if val:
                        model = val
                elif line.startswith(("ro.build.PDA=", "ro.system.build.version.incremental=")):
                    val = line.split("=", 1)[1].strip()
                    if len(val) >= 4:
                        build_ver = val[-4:]
                elif line.startswith(("ro.build.version.release=", "ro.system.build.version.release=")):
                    val = line.split("=", 1)[1].strip()
                    if val:
                        os_ver = val
    return model, build_ver, os_ver


def parse_proto(data: bytes) -> list:
    """Minimal pure-Python Protobuf wire-format parser (no external protobuf package required)."""
    pos = 0
    fields = []
    n = len(data)
    while pos < n:
        tag = 0
        shift = 0
        while True:
            b = data[pos]
            pos += 1
            tag |= (b & 0x7F) << shift
            if not (b & 0x80):
                break
            shift += 7
        fnum = tag >> 3
        wtype = tag & 7
        if wtype == 0:  # varint
            val = 0
            shift = 0
            while True:
                b = data[pos]
                pos += 1
                val |= (b & 0x7F) << shift
                if not (b & 0x80):
                    break
                shift += 7
            fields.append((fnum, wtype, val))
        elif wtype == 2:  # length-delimited
            ln = 0
            shift = 0
            while True:
                b = data[pos]
                pos += 1
                ln |= (b & 0x7F) << shift
                if not (b & 0x80):
                    break
                shift += 7
            fields.append((fnum, wtype, data[pos : pos + ln]))
            pos += ln
        elif wtype == 1:  # 64-bit
            fields.append((fnum, wtype, data[pos : pos + 8]))
            pos += 8
        elif wtype == 5:  # 32-bit
            fields.append((fnum, wtype, data[pos : pos + 4]))
            pos += 4
        else:
            break
    return fields


def parse_pixel_carrier_pb(raw_bytes: bytes) -> dict:
    """Extract IMS APN presence, bearer bitmask, VoLTE/VoWiFi flags, APNs, and stock `iwlan.*`/`ims*` keys from a Pixel CarrierSettings protobuf."""
    info = {
        "volte": False,
        "wfc": False,
        "ims_apn": False,
        "ims_iwlan": False,
        "ims_bearers": "",
        "iwlan_keys": set(),
        "ims_keys": set(),
        "ut_csfb_off": False,
        "pb_apns": [],
    }
    for fn, wt, val in parse_proto(raw_bytes):
        if fn == 3 and wt == 2:  # Apns message
            for afn, awt, aval in parse_proto(val):
                if afn == 2 and awt == 2:  # ApnItem
                    apn_name = ""
                    apn_val = ""
                    types = []
                    bearer_mask = ""
                    mmsc = ""
                    proto = 0
                    roam_proto = 0
                    for ifn, iwt, ival in parse_proto(aval):
                        if ifn == 1 and iwt == 2:
                            apn_name = ival.decode("utf-8", errors="ignore").strip()
                        elif ifn == 2 and iwt == 2:
                            apn_val = ival.decode("utf-8", errors="ignore").strip()
                        elif ifn == 3 and iwt == 0:
                            types.append(ival)
                        elif ifn == 4 and iwt == 2:
                            bearer_mask = ival.decode("utf-8", errors="ignore")
                        elif ifn == 11 and iwt == 2:
                            mmsc = ival.decode("utf-8", errors="ignore").strip()
                        elif ifn == 14 and iwt == 0:
                            proto = int(ival)
                        elif ifn == 15 and iwt == 0:
                            roam_proto = int(ival)
                    if 7 in types or apn_val.lower() == "ims":
                        info["ims_apn"] = True
                        info["ims_bearers"] = bearer_mask
                        if "18" in bearer_mask.split("|") or bearer_mask in ("", "0"):
                            info["ims_iwlan"] = True
                    type_names = [PIXEL_APN_TYPE_MAP[t] for t in types if t in PIXEL_APN_TYPE_MAP]
                    if apn_val and type_names:
                        info["pb_apns"].append(
                            {
                                "carrier": apn_name,
                                "apn": apn_val,
                                "type": ",".join(type_names),
                                "protocol": PIXEL_APN_PROTO_MAP.get(proto, "IP"),
                                "roaming_protocol": PIXEL_APN_PROTO_MAP.get(roam_proto, "IP"),
                                "mmsc": mmsc,
                            }
                        )
        elif fn == 4 and wt == 2:  # Configs message
            for cfn, cwt, cval in parse_proto(val):
                if cfn == 2 and cwt == 2:
                    key = ""
                    bval = False
                    for kfn, kwt, kval in parse_proto(cval):
                        if kfn == 1 and kwt == 2:
                            key = kval.decode("utf-8", errors="ignore")
                        elif kfn == 5 and kwt == 0:
                            bval = bool(kval)
                    if key == "carrier_volte_available_bool":
                        info["volte"] = bval
                    elif key == "carrier_wfc_ims_available_bool":
                        info["wfc"] = bval
                    elif key.startswith("iwlan."):
                        info["iwlan_keys"].add(key)
                    elif key.startswith(("ims.", "imsvoice.", "imsss.", "imsemergency.", "bsf.")) or key in (
                        "support_ims_conference_event_package_bool",
                    ):
                        info["ims_keys"].add(key)
                        if key == "imsss.use_csfb_on_xcap_over_ut_failure_bool" and not bval:
                            info["ut_csfb_off"] = True
    return info


def load_pixel_database(pixel_dir: str):
    """Load Pixel carrier_list.pb, others.pb, and individual <carrier>.pb files (MNO + MVNO)."""
    with open(os.path.join(pixel_dir, "carrier_list.pb"), "rb") as f:
        cl_data = f.read()

    mccmnc_to_cname = {}
    mvno_to_cname = {}
    qual_counts = {}
    for fnum, wtype, val in parse_proto(cl_data):
        if fnum == 1 and wtype == 2:
            cname = ""
            cids = []
            qual_cids = []
            for sf, sw, sv in parse_proto(val):
                if sf == 1 and sw == 2:
                    cname = sv.decode("utf-8", errors="ignore")
                elif sf == 2 and sw == 2:
                    mccmnc = ""
                    extra_pairs = []
                    for cf, cw, cv in parse_proto(sv):
                        if cf == 1 and cw == 2:
                            mccmnc = cv.decode("utf-8", errors="ignore")
                        elif cw == 2:
                            extra_pairs.append((cf, cv.decode("utf-8", errors="ignore").strip()))
                        else:
                            extra_pairs.append((cf, str(cv)))
                    if mccmnc:
                        if not extra_pairs:
                            cids.append(mccmnc)
                        else:
                            qual_cids.append(mccmnc)
                            if len(extra_pairs) == 1:
                                cf, ctext = extra_pairs[0]
                                if cf == 2 and ctext:
                                    mvno_to_cname[(mccmnc, "spn", ctext.upper())] = cname
                                elif cf == 3 and ctext:
                                    mvno_to_cname[(mccmnc, "imsi", ctext.upper())] = cname
                                elif cf == 4 and ctext:
                                    gnorm = ctext.upper().rstrip("F") or ctext.upper()
                                    mvno_to_cname[(mccmnc, "gid", gnorm)] = cname
            for m in cids:
                mccmnc_to_cname[m] = cname
            if cname and os.path.exists(os.path.join(pixel_dir, f"{cname}.pb")):
                for m in qual_cids:
                    qual_counts.setdefault(m, Counter())[cname] += 1

    for m, cnt in qual_counts.items():
        if m not in mccmnc_to_cname:
            mccmnc_to_cname[m] = cnt.most_common(1)[0][0]

    others_map = {}
    with open(os.path.join(pixel_dir, "others.pb"), "rb") as f:
        for fn, wt, val in parse_proto(f.read()):
            if fn == 2 and wt == 2:
                cname = ""
                for sfn, swt, sval in parse_proto(val):
                    if sfn == 1 and swt == 2:
                        cname = sval.decode("utf-8", errors="ignore")
                if cname:
                    others_map[cname] = parse_pixel_carrier_pb(val)

    pb_cache = {}

    def status_for_cname(cname: str) -> dict:
        if not cname:
            return {
                "source": "unlisted",
                "volte": False,
                "wfc": False,
                "ims_apn": False,
                "ims_iwlan": False,
                "ims_bearers": "",
                "iwlan_keys": set(),
                "ims_keys": set(),
                "pb_apns": [],
            }
        pb_path = os.path.join(pixel_dir, f"{cname}.pb")
        if os.path.exists(pb_path):
            if cname not in pb_cache:
                with open(pb_path, "rb") as f:
                    pb_cache[cname] = parse_pixel_carrier_pb(f.read())
            res = dict(pb_cache[cname])
            res["iwlan_keys"] = set(res.get("iwlan_keys", set()))
            res["ims_keys"] = set(res.get("ims_keys", set()))
            res["pb_apns"] = list(res.get("pb_apns", []))
            res["source"] = f"{cname}.pb"
            return res
        res = dict(
            others_map.get(
                cname,
                {
                    "volte": False,
                    "wfc": False,
                    "ims_apn": False,
                    "ims_iwlan": False,
                    "ims_bearers": "",
                    "iwlan_keys": set(),
                    "ims_keys": set(),
                    "pb_apns": [],
                },
            )
        )
        res["iwlan_keys"] = set(res.get("iwlan_keys", set()))
        res["ims_keys"] = set(res.get("ims_keys", set()))
        res["pb_apns"] = list(res.get("pb_apns", []))
        res["source"] = f"others.pb[{cname}]"
        return res

    def get_status(mccmnc: str, mvno_type: str = "", mvno_data: str = "") -> dict:
        if mvno_type and mvno_data:
            key_val = mvno_data.strip().upper()
            if mvno_type == "gid":
                key_val = key_val.rstrip("F") or key_val
            cname = mvno_to_cname.get((mccmnc, mvno_type, key_val), "")
            return status_for_cname(cname)
        return status_for_cname(mccmnc_to_cname.get(mccmnc, ""))

    return get_status


def resolve_operator_ims_ua(
    mccmnc: str,
    base_mno: str,
    exact_ims_profiles: list,
    model: str,
    build_ver: str,
    os_ver: str,
) -> str:
    """
    Resolve an operator-specific Samsung VoLTE SIP User-Agent from `imsprofile.json` if one
    is customized and differs from the default `[PRODUCT_MODEL]-[BUILD_VERSION] Samsung IMS 6.0`.
    """
    default_ua = f"{model}-{build_ver} Samsung IMS 6.0"
    omc = SAMSUNG_OMC_CODES.get(base_mno, "")
    for p in exact_ims_profiles:
        has_mmtel = any(
            "mmtel" in net.get("services", [])
            for net in p.get("network", [])
            if net.get("enabled") is not False
        )
        if not has_mmtel and p.get("network"):
            continue
        ua = (p.get("useragent") or "").strip()
        if (
            not ua
            or "IM-client/OMA" in ua
            or "[IMEISV]" in ua
            or "[RCS_PROFILE]" in ua
        ):
            continue
        prof_omc = omc
        for m in p.get("mnoname", "").split(","):
            m = m.strip()
            if m.split(":")[0].strip() == base_mno and ":" in m:
                prof_omc = m.split(":")[1].split("@")[0].strip()
                break
        resolved = (
            ua.replace("[IMS_PROFILE_VOICE]", "PRD-IR92/15")
            .replace("[PRODUCT_MODEL]", model)
            .replace("[BUILD_VERSION]", build_ver)
            .replace("[OS_VERSION]", os_ver)
            .replace("[PRODUCT_TYPE]", "Phone")
            .replace("[SUPPORT]", "VoLTE")
            .replace("[UICC_VERSION]", "3.0")
            .replace("[MCCMNC]", mccmnc)
            .replace("[MNO_CUSTOM]", f"mno-custom/{mccmnc[:3]}_{mccmnc[3:]}")
            .replace("[OMCCODE]", prof_omc)
            .strip()
        )
        if resolved and resolved != default_ua and "[" not in resolved:
            return resolved
    return ""


def resolve_operator_evs(exact_ims_profiles: list, all_ims_profiles: list, default_prof: dict):
    """
    Resolve per-carrier 3GPP EVS (HD+ Voice) availability and SDP parameters from Samsung
    `imsprofile.json`, mapped to AOSP `CarrierConfigManager.ImsVoice` constants.
    Returns `(False, None)` when EVS is disabled for the carrier, or `(True, sparse_cfg_dict)`
    where `sparse_cfg_dict` omits values matching canonical S26/Pixel defaults:
      payload=112, bw=5 (nb-swb), br=[0, 6] (5.9-24.4 kbps), ch_aw_recv=255 (-1),
      cmr=0 (default), hf_only=-1 (omit), mode_sw=-1 (omit), dtx=True, dtx_recv=True.
    """
    candidates = exact_ims_profiles if exact_ims_profiles else all_ims_profiles
    evs_prof = None
    for p in candidates:
        has_mmtel = (not p.get("network")) or any(
            "mmtel" in net.get("services", [])
            for net in p.get("network", [])
            if net.get("enabled") is not False
        )
        if not has_mmtel:
            continue
        if bool(p.get("enable_evs_codec", False)):
            evs_prof = p
            break

    if evs_prof is None:
        return False, None

    try:
        payload = int(evs_prof.get("evs_payload", default_prof.get("evs_payload", 112)))
    except (TypeError, ValueError):
        payload = 112
    if payload < 96 or payload > 127 or payload in (96, 97, 98, 100, 103, 105):
        payload = 112

    raw_bw = (
        str(
            evs_prof.get("evs_limited_codec")
            or evs_prof.get("evs_bandwidth_send")
            or default_prof.get("evs_bandwidth_send", "nb-swb")
        )
        .strip()
        .lower()
    )
    bw = EVS_BW_MAP.get(raw_bw, 5)

    raw_br = str(
        evs_prof.get("evs_bit_rate_send")
        or default_prof.get("evs_bit_rate_send", "5.9-24.4")
    ).strip()
    br_parts = [x.strip() for x in raw_br.split("-") if x.strip()]
    br_min = EVS_BR_MAP.get(br_parts[0], 0) if br_parts else 0
    br_max = EVS_BR_MAP.get(br_parts[-1], 6) if br_parts else 6
    if br_min > br_max:
        br_min, br_max = 0, 6

    raw_ch = str(
        evs_prof.get(
            "evs_channel_aware_receive",
            default_prof.get("evs_channel_aware_receive", "-1"),
        )
    ).strip()
    if raw_ch == "-1":
        ch_aw_recv = 255
    elif raw_ch in ("0", "1", "2", "3", "5", "7"):
        ch_aw_recv = int(raw_ch)
    else:
        ch_aw_recv = 255

    raw_cmr = str(
        evs_prof.get(
            "evs_codec_mode_request",
            default_prof.get("evs_codec_mode_request", "0"),
        )
    ).strip()
    if raw_cmr == "-1":
        cmr = 2
    elif raw_cmr == "1":
        cmr = 3
    else:
        cmr = 0

    raw_hf = str(
        evs_prof.get("evs_header_full", default_prof.get("evs_header_full", "0"))
    ).strip()
    hf_only = 1 if raw_hf == "1" else -1

    raw_ms = str(
        evs_prof.get("evs_mode_switch", default_prof.get("evs_mode_switch", "0"))
    ).strip()
    mode_sw = 1 if raw_ms == "1" else -1

    raw_dtx = str(
        evs_prof.get(
            "evs_discontinuous_transmission",
            default_prof.get("evs_discontinuous_transmission", "1"),
        )
    ).strip()
    raw_dtx_r = str(
        evs_prof.get("evs_dtx_recv", default_prof.get("evs_dtx_recv", "1"))
    ).strip()
    dtx = raw_dtx != "0"
    dtx_recv = raw_dtx_r != "0"

    cfg = {}
    if payload != 112:
        cfg["payload"] = payload
    if bw != 5:
        cfg["bw"] = bw
    if (br_min, br_max) != (0, 6):
        cfg["br"] = [br_min, br_max]
    if ch_aw_recv != 255:
        cfg["ch_aw_recv"] = ch_aw_recv
    if cmr != 0:
        cfg["cmr"] = cmr
    if hf_only == 1:
        cfg["hf_only"] = 1
    if mode_sw == 1:
        cfg["mode_sw"] = 1
    if not dtx:
        cfg["dtx"] = False
    if not dtx_recv:
        cfg["dtx_recv"] = False

    return True, cfg


def resolve_operator_sip_mtu(
    exact_ims_profiles: list,
    all_ims_profiles: list,
    default_prof: dict,
    ims_apn_mtu: str = "",
) -> int:
    """
    Resolve per-carrier SIP UDP->TCP switchover MTU / MSS threshold (`mss_size` in Samsung
    `imsprofile.json`, mapped to `ims.ipv4/ipv6_sip_mtu_size_cellular_int`, canonical default 1300).
    Outlier sentinel values (< 576 or > 1500, e.g. 6000/10000) normalize to 1300, and if the
    carrier's IMS APN defines an explicit L3 `mtu` in [576..1500], caps `sip_mtu` to `min(mss, mtu)`.
    """
    candidates = exact_ims_profiles if exact_ims_profiles else all_ims_profiles
    sip_mtu = 1300
    for p in candidates:
        has_mmtel = (not p.get("network")) or any(
            "mmtel" in net.get("services", [])
            for net in p.get("network", [])
            if net.get("enabled") is not False
        )
        if not has_mmtel:
            continue
        try:
            val = int(p.get("mss_size", default_prof.get("mss_size", 1300)))
            if 576 <= val <= 1500:
                sip_mtu = val
        except (TypeError, ValueError):
            pass
        break

    if ims_apn_mtu and str(ims_apn_mtu).strip().isdigit():
        apn_mtu_int = int(str(ims_apn_mtu).strip())
        if 576 <= apn_mtu_int <= 1500 and apn_mtu_int < sip_mtu:
            sip_mtu = apn_mtu_int

    return sip_mtu


def expand_3gpp_fqdn(raw: str, mccmnc: str, strip_sip: bool = False) -> str:
    """Expand Samsung `mncXXX.mccXXX` placeholders for `mccmnc` and optionally strip `sip:`."""
    val = (raw or "").strip()
    if not val:
        return ""
    if strip_sip:
        val = re.sub(r"^sips?:", "", val, flags=re.I).strip()
        if ";" in val:
            val = val.split(";", 1)[0].strip()
    if len(mccmnc) >= 5 and mccmnc.isdigit():
        mcc = mccmnc[:3]
        mnc3 = mccmnc[3:].zfill(3)
        val = re.sub(r"mncXXX", f"mnc{mnc3}", val, flags=re.I)
        val = re.sub(r"mccXXX", f"mcc{mcc}", val, flags=re.I)
    if (
        not val
        or " " in val
        or "[" in val
        or "XXX" in val.upper()
        or "mnc001.mcc001" in val.lower()
        or val == "0.0.0.0"
    ):
        return ""
    return val


def resolve_operator_ut_cfg(mccmnc: str, gs_entry: dict, default_gs: dict, px_status: dict = None) -> dict:
    """
    Extract Supplementary Services (UT / XCAP & BSF / GBA) parameters from Samsung
    `globalsettings.json`, mapped to AOSP `CarrierConfigManager.ImsSs` and `Bsf`.
    """
    if not gs_entry:
        return {}
    px_status = px_status or {}
    px_ims_keys = px_status.get("ims_keys") or set()
    cfg = {}
    fqdn = expand_3gpp_fqdn(str(gs_entry.get("auth_proxy_ip") or ""), mccmnc)
    tls = bool(gs_entry.get("ss_support_tls", False))

    raw_port = gs_entry.get("auth_proxy_port")
    port = 0
    if raw_port is not None and str(raw_port).strip().isdigit():
        p_int = int(str(raw_port).strip())
        if 1 <= p_int <= 65535:
            port = p_int
    if port == 0:
        port = 443 if tls else 80
    if port == 443:
        tls = True

    bsf_fqdn = expand_3gpp_fqdn(str(gs_entry.get("bsf_ip") or ""), mccmnc)
    raw_bsf_port = gs_entry.get("bsf_port")
    bsf_port = 80
    if raw_bsf_port is not None and str(raw_bsf_port).strip().isdigit():
        bp_int = int(str(raw_bsf_port).strip())
        if 1 <= bp_int <= 65535:
            bsf_port = bp_int

    enable_gba = gs_entry.get("enable_gba", default_gs.get("enable_gba", 1))
    cw_net = bool(gs_entry.get("ss_callwaiting_by_network", False))
    roam = gs_entry.get("ss_enable_in_roaming", True)

    if fqdn:
        cfg["fqdn"] = fqdn
    if port != 80:
        cfg["port"] = port
    if tls:
        cfg["tls"] = True
    if bsf_fqdn:
        cfg["bsf_fqdn"] = bsf_fqdn
    if bsf_port != 80:
        cfg["bsf_port"] = bsf_port
    if enable_gba == 0:
        cfg["gba"] = False
    elif enable_gba == 1 and (bsf_fqdn or bsf_port != 80):
        cfg["gba"] = True
    if cw_net:
        cfg["cw_net"] = True
    if roam is False:
        cfg["roam"] = False
    ss_dom = str(gs_entry.get("ss_domain_setting") or "").strip().upper()
    if (
        ss_dom == "PS_ONLY_VOLTEREGIED"
        and "imsss.ut_requires_ims_registration_bool" not in px_ims_keys
        and not px_status.get("ut_csfb_off")
    ):
        cfg["req_reg"] = True
    return cfg


def resolve_operator_ut_enabled(gs_entry: dict, ut_cfg: dict, apns_list: list) -> bool:
    """
    Determine whether an operator supports Supplementary Services over UT / XCAP (`opt_ut`):
    - Samsung `globalsettings.json` defaults `ss_domain_setting` to `"CS"`.
    - Explicit `"CS"` / `"CS_ALWAYS"` forces CS-only (`False`).
    - Explicit `"PS"` / `"UT"` in `ss_domain_setting` enables UT (`True`).
    - Otherwise falls back to presence of an `xcap`/`hos` APN or positive XCAP/BSF fields in `ut_cfg`.
    """
    ss_dom = str((gs_entry or {}).get("ss_domain_setting") or "").strip().upper()
    if ss_dom in ("CS", "CS_ALWAYS"):
        return False
    if "PS" in ss_dom or "UT" in ss_dom:
        return True
    for a in apns_list or []:
        t = str(a.get("type") or "").lower()
        apn_name = str(a.get("apn") or "").strip().lower()
        if "xcap" in t or apn_name in ("xcap", "hos"):
            return True
    uc = ut_cfg or {}
    return bool(
        uc.get("fqdn")
        or uc.get("bsf_fqdn")
        or uc.get("req_reg")
        or uc.get("cw_net")
        or uc.get("tls")
        or uc.get("port", 80) != 80
        or uc.get("bsf_port", 80) != 80
        or uc.get("gba") is True
    )


def parse_mode_list(raw: str, max_mode: int) -> list:
    if not raw:
        return []
    modes = sorted(
        {
            int(x.strip())
            for x in str(raw).split(",")
            if x.strip().isdigit() and 0 <= int(x.strip()) <= max_mode
        }
    )
    return modes


def resolve_operator_voice_extras(
    mccmnc: str,
    exact_ims_profiles: list,
    all_ims_profiles: list,
    default_prof: dict,
    gs_entry: dict,
    evs_payload: int,
) -> dict:
    """
    Extract per-carrier Conference URI, Explicit Call Transfer (ECT), SMS over IMS,
    USSD over IMS (USSI), RFC 3312 QoS Preconditions (`qos_lte` / `qos_wifi`),
    Caller-ID OIP header preference, SIP ringing/ringback/session timers, and
    AMR/DTMF codec attributes from Samsung `imsprofile.json` + `globalsettings.json`.
    """
    extras = {}
    candidates = exact_ims_profiles if exact_ims_profiles else all_ims_profiles
    prof = None
    for p in candidates:
        has_mmtel = (not p.get("network")) or any(
            "mmtel" in net.get("services", [])
            for net in p.get("network", [])
            if net.get("enabled") is not False
        )
        if has_mmtel:
            prof = p
            break

    has_smsip = bool(gs_entry.get("sms_over_ip_indication", False)) if gs_entry else False
    for p in all_ims_profiles:
        for net in p.get("network", []):
            if net.get("enabled") is not False and "smsip" in net.get("services", []):
                has_smsip = True
                break
    if not has_smsip and all_ims_profiles:
        extras["sms_ims"] = False

    ussi = False
    if gs_entry and "PS" in str(gs_entry.get("ussd_domain_setting", "CS")).upper():
        ussi = True
    if prof and bool(prof.get("support_3gpp_ussi", False)):
        ussi = True
    if ussi:
        extras["ussi"] = True

    if prof is None:
        return extras

    qos_lte = bool(prof.get("use_precondition", default_prof.get("use_precondition", False)))
    qos_wifi = bool(
        prof.get(
            "wifi_precondition_enabled",
            default_prof.get("wifi_precondition_enabled", False),
        )
    )
    if qos_lte:
        extras["qos_lte"] = True
    if qos_wifi:
        extras["qos_wifi"] = True

    mcc = mccmnc[:3]
    mnc3 = mccmnc[3:].zfill(3)
    std_conf = f"mmtel@conf-factory.ims.mnc{mnc3}.mcc{mcc}.3gppnetwork.org"
    conf_uri = expand_3gpp_fqdn(str(prof.get("conference_uri") or ""), mccmnc, strip_sip=True)
    if conf_uri and conf_uri.lower() != std_conf.lower():
        extras["conf_uri"] = conf_uri

    if bool(prof.get("support_ect", False)):
        extras["ect"] = True

    oip = str(prof.get("oip_from_preferred") or "").strip()
    if oip and oip != "Default":
        extras["oip_from"] = True

    def_ring = default_prof.get("ringing_timer", 30)
    raw_ring = prof.get("ringing_timer")
    if isinstance(raw_ring, int) and 15 <= raw_ring <= 240 and raw_ring not in (90, def_ring):
        extras["ring_sec"] = raw_ring

    def_rb = default_prof.get("ringback_timer", 32)
    raw_rb = prof.get("ringback_timer")
    if isinstance(raw_rb, int) and 15 <= raw_rb <= 240 and raw_rb not in (90, def_rb):
        extras["ringback_sec"] = raw_rb

    raw_se = prof.get("session_expires")
    sess_exp = 0
    if isinstance(raw_se, int) and 180 <= raw_se <= 7200 and raw_se != 1800:
        sess_exp = raw_se
        extras["sess_exp"] = sess_exp

    raw_min_se = prof.get("min_se")
    if isinstance(raw_min_se, int) and 90 <= raw_min_se <= 3600 and raw_min_se != 90:
        if sess_exp == 0 or raw_min_se <= sess_exp:
            extras["min_se"] = raw_min_se

    amr_cfg = {}
    wb_modes = parse_mode_list(prof.get("amrwb_mode", ""), 8)
    nb_modes = parse_mode_list(prof.get("amrnb_mode", ""), 7)
    if wb_modes:
        amr_cfg["wb_modes"] = wb_modes
    if nb_modes:
        amr_cfg["nb_modes"] = nb_modes

    if prof in exact_ims_profiles:
        reserved = {evs_payload, 98, 100, 103, 105}
        def_dtmf_wb = default_prof.get("dtmf_wb_payload", 111)
        def_dtmf_nb = default_prof.get("dtmf_nb_payload", 110)
        d_wb = prof.get("dtmf_wb_payload")
        d_nb = prof.get("dtmf_nb_payload")
        if (
            isinstance(d_wb, int)
            and 96 <= d_wb <= 127
            and d_wb != def_dtmf_wb
            and d_wb != 96
            and d_wb not in reserved
        ):
            amr_cfg["dtmf_wb"] = d_wb
            reserved.add(d_wb)
        else:
            reserved.add(96)
        if (
            isinstance(d_nb, int)
            and 96 <= d_nb <= 127
            and d_nb != def_dtmf_nb
            and d_nb != 97
            and d_nb not in reserved
        ):
            amr_cfg["dtmf_nb"] = d_nb

    if amr_cfg:
        extras["amr_cfg"] = amr_cfg

    return extras


def load_samsung_epdg_conf(samsung_dir: str) -> tuple:
    """Load `<epdgsettings>` and IMS `<iwlansettings>` from Samsung `epdg_apns_conf.xml` if present."""
    epdg_path = os.path.join(samsung_dir, "epdg_apns_conf.xml")
    if not os.path.isfile(epdg_path):
        return {}, {}
    root = ET.parse(epdg_path).getroot()
    epdg_settings = {}
    for el in root.findall("./epdgsettings/settings"):
        m = el.attrib.get("mnoname", "").strip()
        if m and m != "default":
            epdg_settings.setdefault(m, dict(el.attrib))
            epdg_settings.setdefault(m.split(":")[0].strip(), dict(el.attrib))
    iwlan_ims = {}
    for el in root.findall("./iwlansettings/apn"):
        m = el.attrib.get("mnoname", "").strip()
        if not m or m == "default":
            continue
        apn_name = el.attrib.get("apnname", "").strip().lower()
        conn_name = el.attrib.get("connname", "").strip().lower()
        if apn_name == "ims" or "ims" in conn_name:
            iwlan_ims.setdefault(m, dict(el.attrib))
            iwlan_ims.setdefault(m.split(":")[0].strip(), dict(el.attrib))
    return epdg_settings, iwlan_ims


def _parse_iwlan_dh_groups(raw_ike: str, raw_esp: str) -> list:
    """
    Extract extra valid Android IKEv2 DH groups (15=MODP_3072, 16=MODP_4096) from Samsung S26
    `ikegroup` / `ipsecgroup` while keeping standard `[14, 5, 2]` fallback transforms in the
    proposal and excluding RFC 8247 banned `MODP_768` (`1`) and unsupported `> 16` groups.
    """
    combined = f"{raw_ike or ''},{raw_esp or ''}".upper()
    if "GROUP_ANY" in combined and "ANY_OR_NONE" not in combined:
        return [14, 5, 2, 15, 16]
    ordered = []
    for tok in combined.split(","):
        tok = tok.strip()
        for suffix, gid in IWLAN_DH_MAP.items():
            if tok.endswith(suffix) and gid not in ordered:
                ordered.append(gid)
    if 15 not in ordered and 16 not in ordered:
        return []
    for fb in (14, 5, 2):
        if fb not in ordered:
            ordered.append(fb)
    return ordered


def resolve_operator_iwlan_cfg(
    mccmnc: str,
    base_mno: str,
    rat_mode: str,
    epdg_settings: dict,
    iwlan_ims: dict,
    px_status: dict,
) -> dict:
    """
    Extract verified per-carrier VoWiFi `iwlan.*` parameters from Samsung S26 `epdg_apns_conf.xml`
    across Pixel 6–11 (`com.google.android.iwlan`), strictly deferring to Google Pixel's certified
    `CarrierSettings` whenever Google already enables VoWiFi or defines a given `iwlan.*` key:
      1. `epdg`: non-own-PLMN / custom ePDG FQDN or static IP (`epdg_static_address_string` + `[0, 1]`)
      2. `dev_id`: 3GPP TS 24.302 `DEVICE_IDENTITY` IMEI notify (`ike_device_identity_supported_bool`)
      3. `dh` & `rekey_ke`: MODP 3072/4096 DH groups (`15`/`16`) & Child SA PFS (`add_ke_to_child_session_rekey_bool`)
      4. `ike_rekey`, `esp_rekey`, & `fast_reauth`: short SA lifetimes bounded to `IkeSessionParams` /
         `ChildSessionParams` limits (`[300..86400]` IKE, `[300..14400]` Child, `hard - soft >= 60`)
         and EAP-AKA fast reauthentication (`supports_eap_aka_fast_reauth_bool`).
    """
    if not epdg_settings and not iwlan_ims:
        return {}
    # Priority rule: if Google Pixel CarrierSettings already certifies VoWiFi (`wfc` + `ims_iwlan`),
    # keep Google's stock VoWiFi / Iwlan profile completely untouched.
    if px_status.get("wfc") and px_status.get("ims_iwlan"):
        return {}

    px_keys = px_status.get("iwlan_keys") or set()
    st = epdg_settings.get(base_mno, {})
    ap = iwlan_ims.get(base_mno, {})
    if not st and not ap:
        return {}

    cfg = {}

    # 1. Non-standard / host-MNO ePDG address (excluding private `.3gppnetwork.org` without `.pub` and S26 typos)
    if (
        "iwlan.epdg_static_address_string" not in px_keys
        and "iwlan.epdg_address_priority_int_array" not in px_keys
        and mccmnc not in EPDG_TYPO_PLMNS
    ):
        raw_srv = st.get("epdgserverip", "").strip()
        srv = expand_3gpp_fqdn(raw_srv, mccmnc)
        if srv and srv.lower() not in ("none", "127.0.0.1", "::1"):
            mcc = mccmnc[:3]
            mnc3 = mccmnc[3:].zfill(3)
            std_fqdn = f"epdg.epc.mnc{mnc3}.mcc{mcc}.pub.3gppnetwork.org"
            is_priv_3gpp = bool(re.search(r"\.mcc\d{3}\.3gppnetwork\.org$", srv, re.I))
            is_unpadded_mnc = bool(re.search(r"\bmnc\d{2}\.mcc\d{3}\.pub\.3gppnetwork\.org$", srv, re.I))
            if not is_priv_3gpp and not is_unpadded_mnc and srv.lower() != std_fqdn.lower():
                cfg["epdg"] = srv

    # 2. 3GPP TS 24.302 DEVICE_IDENTITY (IMEI) in IKE_AUTH
    if "iwlan.ike_device_identity_supported_bool" not in px_keys:
        if (
            ap.get("imei", "").strip().upper() == "DEVICEIMEI"
            or ap.get("deviceidentity", "").strip().lower() == "true"
        ):
            cfg["dev_id"] = True

    # 3. MODP_3072 (15) / MODP_4096 (16) DH groups & Child SA PFS (`KE` payload on rekey)
    if "iwlan.diffie_hellman_groups_int_array" not in px_keys:
        dh = _parse_iwlan_dh_groups(ap.get("ikegroup", ""), ap.get("ipsecgroup", ""))
        if dh:
            cfg["dh"] = dh

    if "iwlan.add_ke_to_child_session_rekey_bool" not in px_keys:
        if ap.get("pfs", "").strip().lower() == "true":
            cfg["rekey_ke"] = True

    # 4. Short IKE / Child SA rekey lifetimes & EAP-AKA fast re-auth
    if "iwlan.supports_eap_aka_fast_reauth_bool" not in px_keys:
        if ap.get("fastreauth", "").strip().lower() == "true":
            cfg["fast_reauth"] = True

    if (
        "iwlan.ike_rekey_hard_timer_in_sec" not in px_keys
        and "iwlan.ike_rekey_soft_timer_sec_int" not in px_keys
    ):
        raw_ike_life = str(ap.get("ikelife", "")).strip()
        if raw_ike_life.isdigit():
            ike_val = int(raw_ike_life)
            # Pixel default is soft=7200, hard=14400; align when S26 enforces <= 7200s
            if 0 < ike_val <= 7200:
                ike_hard = max(300, min(86400, ike_val))
                ike_soft = max(120, min(ike_hard - 60, int(ike_hard * 0.8)))
                cfg["ike_rekey"] = [ike_soft, ike_hard]

    if (
        "iwlan.child_sa_rekey_hard_timer_sec_int" not in px_keys
        and "iwlan.child_sa_rekey_soft_timer_sec_int" not in px_keys
    ):
        raw_esp_life = str(ap.get("ipseclifevalue", "")).strip()
        if raw_esp_life.isdigit():
            esp_val = int(raw_esp_life)
            # Pixel default is soft=3600, hard=7200 (ChildSessionParams max=14400); align when <= 4500s
            if 0 < esp_val <= 4500:
                esp_hard = max(300, min(14400, esp_val))
                esp_soft = max(120, min(esp_hard - 60, int(esp_hard * 0.8)))
                cfg["esp_rekey"] = [esp_soft, esp_hard]

    # 5. Single SA proposal for strict CBC-only ePDGs on Pixel 11+ (avoiding unrequested AEAD bloat)
    if (
        "iwlan.supports_ike_session_multiple_sa_proposals_bool" not in px_keys
        and "iwlan.supports_child_session_multiple_sa_proposals_bool" not in px_keys
    ):
        ie = ap.get("ikeencryption", "").strip().upper()
        ce = ap.get("ipsecencryption", "").strip().upper()
        if (
            (ie or ce)
            and "GCM" not in ie
            and "GCM" not in ce
            and ie not in ("", "ANY", "BASIC")
            and ce not in ("ANY", "BASIC")
        ):
            cfg["single_sa"] = True

    return cfg


def _parse_sip_timers(raw_timer: str, px_ims_keys: set) -> dict:
    """
    Parse Samsung `timer` string (e.g. `1:2000,2:16000,4:17000,...,B:20000,...`) into sparse
    AOSP `CarrierConfigManager.Ims` timer overrides (ms), bounded to RFC 3261 limits and
    skipping keys already defined in Google's `.pb` profile or matching S26 defaults.
    """
    if not raw_timer:
        return {}
    out = {}
    for part in str(raw_timer).split(","):
        if ":" not in part:
            continue
        k, v = part.split(":", 1)
        k = k.strip().upper()
        v = v.strip()
        if k not in IMS_SIP_TIMER_DEFAULTS or not v.isdigit():
            continue
        out_key, def_ms, min_ms, max_ms = IMS_SIP_TIMER_DEFAULTS[k]
        if f"ims.sip_timer_{out_key}_millis_int" in px_ims_keys:
            continue
        ms = int(v)
        if min_ms <= ms <= max_ms and ms != def_ms:
            out[out_key] = ms
    return out


def resolve_operator_ims_cfg(
    mccmnc: str,
    exact_ims_profiles: list,
    all_ims_profiles: list,
    default_prof: dict,
    px_status: dict,
    gs_entry: dict = None,
    all_mno_profiles: list = None,
) -> dict:
    """
    Extract per-carrier IMS transport/IPsec/GRUU, RTP/RTCP inactivity + Call Hold handling,
    and SIP transaction/registration/session-refresh parameters from Samsung `imsprofile.json`
    (including `ts32profileupdate.json` deltas), while preserving any key already present in
    Google Pixel `CarrierSettings` (`px_status['ims_keys']`):
      1. `rtp_sec`, `rtcp_sec`, `hold_no_rtcp`: media inactivity timers & Call Hold protection
      2. `sip_tx`, `sip_port`, `ipsec`, `ipsec_enc`, `ipsec_auth`, `gruu`: SIP transport & IPsec/GRUU
      3. `sip_timers`, `reg_exp`, `reg_retry`, `reg_sub`, `sess_ref_method`, `sess_refresher`
    """
    candidates = exact_ims_profiles if exact_ims_profiles else all_ims_profiles
    prof = None
    for p in candidates:
        has_mmtel = (not p.get("network")) or any(
            "mmtel" in net.get("services", [])
            for net in p.get("network", [])
            if net.get("enabled") is not False
        )
        if has_mmtel:
            prof = p
            break
    if prof is None:
        return {}

    px_keys = px_status.get("ims_keys") or set()
    cfg = {}

    # 1. RTP / RTCP inactivity timers & Call Hold protection
    def_rtp = default_prof.get("rtp_timeout", 20)
    raw_rtp = prof.get("rtp_timeout", def_rtp)
    if isinstance(raw_rtp, int) and "imsvoice.audio_rtp_inactivity_timer_millis_int" not in px_keys:
        if raw_rtp == 0 or raw_rtp >= 3600:
            cfg["rtp_sec"] = 0
        elif 5 <= raw_rtp <= 180 and raw_rtp != 20:
            cfg["rtp_sec"] = raw_rtp

    def_rtcp = default_prof.get("rtcp_timeout", 20)
    raw_rtcp = prof.get("rtcp_timeout", def_rtcp)
    if isinstance(raw_rtcp, int) and "imsvoice.audio_rtcp_inactivity_timer_millis_int" not in px_keys:
        if raw_rtcp == 0 or raw_rtcp >= 3600:
            cfg["rtcp_sec"] = 0
        elif 5 <= raw_rtcp <= 180 and raw_rtcp != 20:
            cfg["rtcp_sec"] = raw_rtcp

    ignore_hold_rtcp = bool(
        prof.get(
            "ignore_rtcp_timeout_on_hold_call",
            default_prof.get("ignore_rtcp_timeout_on_hold_call", False),
        )
    )
    if (
        (ignore_hold_rtcp or (isinstance(raw_rtcp, int) and (raw_rtcp == 0 or raw_rtcp >= 3600)))
        and "imsvoice.audio_inactivity_call_end_reasons_int_array" not in px_keys
    ):
        cfg["hold_no_rtcp"] = True

    # 2. SIP transport, server port, IPsec SA & ciphers, and GRUU
    raw_tx = str(prof.get("transport", default_prof.get("transport", "udp-preferred"))).strip().lower()
    if raw_tx in IMS_TRANSPORT_MAP and "ims.sip_preferred_transport_int" not in px_keys:
        tx_int = IMS_TRANSPORT_MAP[raw_tx]
        if tx_int != 2:  # 2 = PREFERRED_TRANSPORT_DYNAMIC_UDP_TCP (AOSP default)
            cfg["sip_tx"] = tx_int

    raw_port = prof.get("port", default_prof.get("port", 5060))
    if (
        isinstance(raw_port, int)
        and 1 <= raw_port <= 65535
        and raw_port != 5060
        and "ims.sip_server_port_number_int" not in px_keys
    ):
        cfg["sip_port"] = raw_port

    sup_ipsec = bool(prof.get("support_ipsec", default_prof.get("support_ipsec", False)))
    if not sup_ipsec:
        if "ims.sip_over_ipsec_enabled_bool" not in px_keys:
            cfg["ipsec"] = False
    else:
        if "ims.ipsec_encryption_algorithms_int_array" not in px_keys and "enc_algo" in prof:
            enc_list = []
            for tok in str(prof.get("enc_algo") or "").split(","):
                t = tok.strip().lower()
                if t in IMS_IPSEC_ENC_MAP and IMS_IPSEC_ENC_MAP[t] not in enc_list:
                    enc_list.append(IMS_IPSEC_ENC_MAP[t])
            if enc_list and enc_list != [0, 1, 2]:
                cfg["ipsec_enc"] = enc_list

        if "ims.ipsec_authentication_algorithms_int_array" not in px_keys and "auth_algo" in prof:
            auth_list = []
            for tok in str(prof.get("auth_algo") or "").split(","):
                t = tok.strip().lower()
                if t in IMS_IPSEC_AUTH_MAP and IMS_IPSEC_AUTH_MAP[t] not in auth_list:
                    auth_list.append(IMS_IPSEC_AUTH_MAP[t])
            if auth_list and auth_list != [0, 1]:
                cfg["ipsec_auth"] = auth_list

    enable_gruu = bool(prof.get("enable_gruu", default_prof.get("enable_gruu", True)))
    if enable_gruu and "ims.gruu_enabled_bool" not in px_keys:
        cfg["gruu"] = True

    # 3. SIP transaction timers (`timer`), `reg_expires`, `reg_retry`, `subscribe_for_reg`, `session_refresh`
    if "timer" in prof:
        sip_timers = _parse_sip_timers(prof.get("timer", ""), px_keys)
        if sip_timers:
            cfg["sip_timers"] = sip_timers

    raw_reg_exp = prof.get("reg_expires", default_prof.get("reg_expires", 600000))
    if (
        isinstance(raw_reg_exp, int)
        and 300 <= raw_reg_exp <= 86400
        and "ims.registration_expiry_timer_sec_int" not in px_keys
    ):
        cfg["reg_exp"] = raw_reg_exp

    if (
        "ims.registration_retry_base_timer_millis_int" not in px_keys
        and "ims.registration_retry_max_timer_millis_int" not in px_keys
        and ("reg_retry_base_time" in prof or "reg_retry_max_time" in prof)
    ):
        rb = prof.get("reg_retry_base_time", default_prof.get("reg_retry_base_time", 30))
        rm = prof.get("reg_retry_max_time", default_prof.get("reg_retry_max_time", 1800))
        if isinstance(rb, int) and isinstance(rm, int) and (rb != 30 or rm != 1800):
            rb_c = max(5, min(600, rb))
            rm_c = max(max(60, rb_c), min(7200, rm))
            cfg["reg_retry"] = [rb_c, rm_c]

    sub_reg = prof.get("subscribe_for_reg", default_prof.get("subscribe_for_reg", True))
    if sub_reg is False and "ims.registration_event_package_supported_bool" not in px_keys:
        cfg["reg_sub"] = False

    srm = prof.get("session_refresh_method", default_prof.get("session_refresh_method", 1))
    if srm == 0 and "imsvoice.session_refresh_method_int" not in px_keys:
        cfg["sess_ref_method"] = 0

    sr_type = str(prof.get("session_refresher", default_prof.get("session_refresher", "none"))).strip().lower()
    if sr_type == "uas" and "imsvoice.session_refresher_type_int" not in px_keys:
        cfg["sess_refresher"] = 2

    # 4. Conference event package (`support_ims_conference_event_package_bool` & `conference_subscribe_type_int`)
    conf_sub = str(
        prof.get("conference_subscribe", default_prof.get("conference_subscribe", "both_subscribe_unsubscribe"))
    ).strip().lower()
    if conf_sub == "not_use":
        if "support_ims_conference_event_package_bool" not in px_keys:
            cfg["conf_pkg_off"] = True
    elif (
        "conference_dialog_type" in prof
        and str(prof.get("conference_dialog_type")).strip() == "0"
        and "imsvoice.conference_subscribe_type_int" not in px_keys
    ):
        cfg["conf_sub_type"] = 0

    # 5. Invalid ISIM domain fallback (`vendor.ims.carrier_skip_check_isim_domain_for_block_ims_regi_bool`)
    gs = gs_entry or {}
    if gs.get("block_regi_on_invalid_isim") is False or gs.get("use_usim_on_invalid_isim") is True:
        cfg["skip_isim"] = True

    # 6. PS Emergency over 5G NR (`imsemergency.emergency_over_ims_supported_rats_int_array` on Pixel 11+)
    emc_dom = str(gs.get("emergency_domain_setting") or "").strip().upper()
    if emc_dom in ("PS", "IMS") and "imsemergency.emergency_over_ims_supported_rats_int_array" not in px_keys:
        has_emc_nr = False
        for ep in (all_mno_profiles or []):
            if ep.get("emergency_support") or ep.get("pdn") == "emergency" or "emergency" in ep.get("name", "").lower():
                for net in ep.get("network", []):
                    if net.get("enabled") is not False and "nr" in [
                        t.strip().lower() for t in str(net.get("type") or "").split(",")
                    ]:
                        has_emc_nr = True
                        break
            if has_emc_nr:
                break
        if has_emc_nr:
            cfg["emc_nr"] = True

    return cfg


def _parse_ts32_xcap_uri(raw_uri: str) -> tuple:
    """Normalize `xcap_root_uri` from `ts32profileupdate.json` into `(fqdn, tls_bool)`."""
    u = (raw_uri or "").strip()
    if not u:
        return "", False
    tls = u.lower().startswith("https:")
    u = re.sub(r"^https?:/*", "", u, flags=re.I)
    u = u.split("/", 1)[0].strip()
    # Guard against concatenated path typo like `ims.iristel.netxcap`
    if not u or " " in u or "." not in u or u.lower().endswith(".netxcap"):
        return "", False
    return u, tls


def apply_ts32_profile_updates(
    samsung_dir: str,
    mnomap: list,
    mnomap_mvnos: dict,
    switches: dict,
    all_prof_list: list,
    profiles: dict,
    exact_profiles: dict,
    gs_by_mno: dict,
    s_apns: dict,
    s_mvno_apns: dict,
    get_pixel_status,
) -> set:
    """
    Apply Samsung S26 `ts32profileupdate.json` (GSMA TS.32 delta patches, supporting both
    One UI <= 9.0 `globalsettings` + nested `update` arrays and One UI 9.5+ `globalsetting`
    flat objects):
      1. Exclude IoT/data-only MVNOs explicitly marked `ims_enabled: False`
      2. Overlay `profile` and `globalsetting(s)` deltas onto existing MNO/MVNO entries
      3. Register newly launched GSMA TS.32 MNOs & MVNOs (`TS32_DEFAULT` + delta) missing from `mnomap.json`
    Returns a set of `(mccmnc, mvno_type, norm_match_data)` disabled MVNOs to skip.
    """
    disabled_mvnos = set()
    ts32_path = os.path.join(samsung_dir, "ts32profileupdate.json")
    if not os.path.isfile(ts32_path):
        return disabled_mvnos

    ts32 = load_samsung_json(ts32_path)
    known_plmns = {e.get("mccmnc", "") for e in mnomap if e.get("mccmnc", "").isdigit()} | set(s_apns.keys())

    def norm_plmn(p: str) -> str:
        p = (p or "").strip()
        if p in known_plmns or len(p) != 6:
            return p
        if p[3] == "0" and (p[:3] + p[4:]) in known_plmns:
            return p[:3] + p[4:]
        return p

    ts32_base_prof = next(
        (p for p in all_prof_list if p.get("mnoname") == "TS32_DEFAULT" and p.get("pdn") == "ims"),
        {},
    )
    ts32_base_gs = dict(gs_by_mno.get("TS32_DEFAULT", {}))

    merged_entries = {}
    for row in ts32.get("profile", []):
        plmn = norm_plmn(row.get("mvno", ""))
        if not plmn.isdigit():
            continue
        gid1 = (row.get("gid1") or "").strip()
        gnorm = (gid1.upper().rstrip("F") or gid1.upper()) if gid1 else ""
        key = (plmn, gnorm)
        rec = merged_entries.setdefault(key, {"plmn": plmn, "gid1": gid1, "gnorm": gnorm, "name": "", "prof": {}, "gs": {}})
        if row.get("mvno_name", "").strip() and not rec["name"]:
            rec["name"] = row["mvno_name"].strip()
        for k, v in row.items():
            if k not in ("mvno", "mvno_name", "gid1", "gid2", "imsi", "spn"):
                rec["prof"][k] = v

    gs_rows = ts32.get("globalsetting") if "globalsetting" in ts32 else ts32.get("globalsettings", [])
    for row in gs_rows:
        plmn = norm_plmn(row.get("mvno", ""))
        if not plmn.isdigit():
            continue
        gid1 = (row.get("gid1") or "").strip()
        gnorm = (gid1.upper().rstrip("F") or gid1.upper()) if gid1 else ""
        key = (plmn, gnorm)
        rec = merged_entries.setdefault(key, {"plmn": plmn, "gid1": gid1, "gnorm": gnorm, "name": "", "prof": {}, "gs": {}})
        if row.get("mvno_name", "").strip() and not rec["name"]:
            rec["name"] = row["mvno_name"].strip()
        if isinstance(row.get("update"), list):
            for upd in row["update"]:
                if isinstance(upd, dict):
                    rec["gs"].update(upd)
        else:
            for k, v in row.items():
                if k not in ("mvno", "mvno_name", "gid1", "gid2", "imsi", "spn"):
                    rec["gs"][k] = v

    host_mno_by_plmn = {}
    mcc_to_cc = {}
    for e in mnomap:
        mc = e.get("mccmnc", "")
        if not mc.isdigit():
            continue
        raw_m = e.get("mnoname", "")
        bm_cc = raw_m.split(":")[0].split("@")[0].strip()
        if "_" in bm_cc and len(bm_cc.rsplit("_", 1)[1]) == 2 and bm_cc.rsplit("_", 1)[1].isalpha():
            mcc_to_cc.setdefault(mc[:3], bm_cc.rsplit("_", 1)[1].upper())
        if e.get("subset") or e.get("gid1") or e.get("spname") or ":Inbound" in raw_m:
            continue
        if bm_cc and bm_cc not in ("DEFAULT", "GoogleGC_ALL", "LABSIM", "Samsung_OPEN"):
            host_mno_by_plmn.setdefault(mc, bm_cc)

    def _apply_gs_delta(target_gs: dict, gs_delta: dict) -> dict:
        out = dict(target_gs)
        out.update(gs_delta)
        if "xcap_root_uri" in gs_delta and not out.get("auth_proxy_ip"):
            fqdn, is_tls = _parse_ts32_xcap_uri(gs_delta.get("xcap_root_uri", ""))
            if fqdn:
                out["auth_proxy_ip"] = fqdn
                if is_tls:
                    out["ss_support_tls"] = True
        if gs_delta.get("ss_domain_setting") in ("CS", "CS_ALWAYS"):
            out.pop("auth_proxy_ip", None)
        return out

    def _clean_mno_label(raw_name: str, cand_apns: list, plmn: str) -> str:
        src = (raw_name or "").strip()
        if not src and cand_apns:
            c0 = (cand_apns[0].get("carrier") or "").strip()
            c0 = re.sub(r"\b(internet|data|gprs|lte|ims|mms|mvno)\b", "", c0, flags=re.I).strip()
            src = c0
        cleaned = re.sub(r"[^A-Za-z0-9]+", "_", src).strip("_")
        if not cleaned:
            return f"TS32_{plmn}"
        tokens = [t for t in cleaned.split("_") if t.lower() not in ("gmbh", "ltd", "llc", "inc", "ag", "pte")]
        base = "_".join(tokens[:2]) if tokens else cleaned[:20]
        if base.islower() or base.isupper():
            base = "_".join(t.upper() if len(t) <= 3 else t.capitalize() for t in base.split("_"))
        cc = mcc_to_cc.get(plmn[:3], "")
        if cc and not base.upper().endswith(f"_{cc}"):
            return f"{base}_{cc}"
        return base

    for (plmn, gnorm), rec in sorted(merged_entries.items()):
        gid1 = rec["gid1"]
        prof_delta = rec["prof"]
        gs_delta = rec["gs"]

        if gs_delta.get("ims_enabled") is False:
            if gnorm:
                disabled_mvnos.add((plmn, "gid", gnorm))
            continue

        # Determine whether TS.32 delta enables Wi-Fi Calling in `network`
        delta_wfc = any(
            net.get("enabled") is not False
            and "mmtel" in net.get("services", [])
            and "wifi" in net.get("type", "")
            for net in prof_delta.get("network", [])
        )

        # Case A: Existing MNO or MVNO in `mnomap.json` -> overlay TS.32 delta in-place
        existing_mno = ""
        if not gnorm and plmn in host_mno_by_plmn:
            existing_mno = host_mno_by_plmn[plmn]
        elif gnorm and (plmn, "gid", gnorm) in mnomap_mvnos:
            existing_mno = mnomap_mvnos[(plmn, "gid", gnorm)][0]

        if existing_mno:
            if prof_delta and existing_mno in profiles:
                profiles[existing_mno] = [
                    ({**p, **prof_delta} if (p.get("pdn") or "ims") == "ims" and "emergency" not in p.get("name", "").lower() else p)
                    for p in profiles[existing_mno]
                ]
            if prof_delta and existing_mno in exact_profiles:
                exact_profiles[existing_mno] = [
                    ({**p, **prof_delta} if (p.get("pdn") or "ims") == "ims" and "emergency" not in p.get("name", "").lower() else p)
                    for p in exact_profiles[existing_mno]
                ]
            if gs_delta:
                gs_by_mno[existing_mno] = _apply_gs_delta(gs_by_mno.get(existing_mno, {}), gs_delta)
            if delta_wfc and existing_mno in switches:
                switches[existing_mno] = {**switches[existing_mno], "enableServiceVowifi": True}
            continue

        # Case B: Newly launched GSMA TS.32 MNO or MVNO not present in `mnomap.json`
        px = get_pixel_status(plmn, "gid" if gnorm else "", gid1)
        if px["ims_apn"] and px["volte"] and (not delta_wfc or (px["wfc"] and px["ims_iwlan"])):
            continue

        # Ensure verified Internet APN exists (either in Samsung `apns-conf.xml` or Google Pixel `.pb`)
        cand_apns = []
        if gnorm:
            for (mt, md), mlist in s_mvno_apns.get(plmn, {}).items():
                if mt == "gid" and (md.upper().rstrip("F") or md.upper()) == gnorm:
                    cand_apns = list(mlist)
                    break
        if not cand_apns:
            cand_apns = [a for a in s_apns.get(plmn, []) if not a.get("mvno_type")] or list(s_apns.get(plmn, []))
        if not any("default" in a.get("type", "").lower() and a.get("apn", "").lower() != "ims" for a in cand_apns):
            if any("default" in a.get("type", "").lower() and a.get("apn", "").lower() != "ims" for a in px.get("pb_apns", [])):
                cand_apns = list(px["pb_apns"])
            else:
                # Skip stub/private PLMNs lacking any verified Internet APN so mobile data is never broken
                continue

        label = _clean_mno_label(rec["name"], cand_apns, plmn)
        syn_mno = f"{label}_{plmn}" if label != f"TS32_{plmn}" and not label.endswith(f"_{plmn}") else label
        merged_prof = dict(ts32_base_prof)
        merged_prof.update(prof_delta)
        merged_prof["mnoname"] = syn_mno
        merged_gs = _apply_gs_delta(ts32_base_gs, gs_delta)
        merged_gs["mnoname"] = syn_mno

        profiles[syn_mno] = [merged_prof]
        exact_profiles[syn_mno] = [merged_prof]
        gs_by_mno[syn_mno] = merged_gs
        switches[syn_mno] = {
            "mnoname": syn_mno,
            "enableIms": True,
            "enableServiceVolte": True,
            "enableServiceVowifi": delta_wfc,
        }

        if not gnorm:
            if plmn not in s_apns:
                s_apns[plmn] = cand_apns
            mnomap.append({"mccmnc": plmn, "subset": "", "gid1": "", "gid2": "", "spname": "", "mnoname": label})
            # Alias `label` to `syn_mno` if unique, or use `syn_mno` directly when label collides across countries
            if label not in profiles:
                profiles[label] = profiles[syn_mno]
                exact_profiles[label] = exact_profiles[syn_mno]
                gs_by_mno[label] = gs_by_mno[syn_mno]
                switches[label] = switches[syn_mno]
            else:
                mnomap[-1]["mnoname"] = syn_mno
            host_mno_by_plmn[plmn] = mnomap[-1]["mnoname"]
        else:
            use_mno = label if label not in profiles else syn_mno
            if use_mno == label:
                profiles[label] = profiles[syn_mno]
                exact_profiles[label] = exact_profiles[syn_mno]
                gs_by_mno[label] = gs_by_mno[syn_mno]
                switches[label] = switches[syn_mno]
            mnomap_mvnos[(plmn, "gid", gnorm)] = (use_mno, gid1.upper())
            mv_bucket = s_mvno_apns.setdefault(plmn, {})
            if not any(mt == "gid" and (md.upper().rstrip("F") or md.upper()) == gnorm for (mt, md) in mv_bucket):
                mv_bucket[("gid", gid1.upper())] = cand_apns
            if plmn not in host_mno_by_plmn and not any(e.get("mccmnc") == plmn and not e.get("gid1") and not e.get("spname") and not e.get("subset") for e in mnomap):
                mnomap.append({"mccmnc": plmn, "subset": "", "gid1": "", "gid2": "", "spname": "", "mnoname": "GoogleGC_ALL"})

    return disabled_mvnos


def validate_inputs(samsung_dir: str, pixel_dir: str):
    """Verify all required input files are present and print actionable guidance if missing."""
    missing = []
    for fname in ("mnomap.json", "imsswitch.json", "imsprofile.json", "apns-conf.xml"):
        fpath = os.path.join(samsung_dir, fname)
        if not os.path.isfile(fpath):
            missing.append(fpath)
    for fname in ("carrier_list.pb", "others.pb"):
        fpath = os.path.join(pixel_dir, fname)
        if not os.path.isfile(fpath):
            missing.append(fpath)
    if missing:
        sys.stderr.write("ERROR: Missing required firmware input files:\n")
        for m in missing:
            sys.stderr.write(f"  - {m}\n")
        sys.stderr.write(
            "\nRun `./generate-carrier-db.py --help` or see README.md ('Regenerating CARRIER_DB') "
            "for instructions on extracting these files via `adb pull` or firmware images.\n"
        )
        sys.exit(1)


def build_carrier_db(samsung_dir: str, pixel_dir: str, target_mccs, pure_samsung: bool = False):
    validate_inputs(samsung_dir, pixel_dir)
    get_pixel_status = load_pixel_database(pixel_dir)
    s_model, s_build, s_os = load_samsung_build_meta(samsung_dir)

    mnomap = load_samsung_json(os.path.join(samsung_dir, "mnomap.json"))["mnomap"]
    imsswitch_raw = load_samsung_json(os.path.join(samsung_dir, "imsswitch.json"))
    imsprofile_raw = load_samsung_json(os.path.join(samsung_dir, "imsprofile.json"))
    gs_path = os.path.join(samsung_dir, "globalsettings.json")
    gs_raw = load_samsung_json(gs_path) if os.path.isfile(gs_path) else {}
    default_gs = gs_raw.get("defaultsetting", {})
    gs_by_mno = {}
    for g in gs_raw.get("globalsetting", []):
        for m in g.get("mnoname", "").split(","):
            m_clean = m.strip()
            if m_clean:
                gs_by_mno.setdefault(m_clean.split(":")[0].strip(), g)
                gs_by_mno.setdefault(m_clean, g)

    apn_tree = ET.parse(os.path.join(samsung_dir, "apns-conf.xml"))
    epdg_settings_by_mno, iwlan_ims_by_mno = load_samsung_epdg_conf(samsung_dir)

    s_apns = {}
    s_mvno_apns = {}
    s_mvno_canonical_md = {}
    for apn in apn_tree.getroot().findall("apn"):
        key = f"{apn.attrib.get('mcc', '')}{apn.attrib.get('mnc', '')}"
        s_apns.setdefault(key, []).append(apn.attrib)
        mt = apn.attrib.get("mvno_type", "").strip().lower()
        md = apn.attrib.get("mvno_match_data", "").strip()
        if mt in ("spn", "gid", "imsi") and md:
            if mt == "imsi" and not md.startswith(key):
                continue
            md_key = md.upper() if mt == "gid" else md.lower()
            canon = s_mvno_canonical_md.setdefault((key, mt, md_key), md.upper() if mt == "gid" else md)
            s_mvno_apns.setdefault(key, {}).setdefault((mt, canon), []).append(apn.attrib)

    # Map (mccmnc, mvno_type, normalized_match_data) -> dedicated Samsung base_mno from mnomap.json
    mnomap_mvnos = {}
    for e in mnomap:
        mc = e.get("mccmnc", "")
        if not mc.isdigit():
            continue
        raw_m = e.get("mnoname", "")
        if ":Inbound" in raw_m:
            continue
        bm = raw_m.split(":")[0].split("@")[0].strip()
        if bm in ("", "DEFAULT", "GoogleGC_ALL", "LABSIM", "Samsung_OPEN"):
            continue
        spn = (e.get("spname") or "").strip()
        gid1 = (e.get("gid1") or "").strip()
        subset = (e.get("subset") or "").strip()
        if spn:
            mnomap_mvnos.setdefault((mc, "spn", spn.upper()), (bm, spn))
        elif gid1:
            gnorm = gid1.upper().rstrip("F") or gid1.upper()
            mnomap_mvnos.setdefault((mc, "gid", gnorm), (bm, gid1))
        elif subset:
            imsi_pref = mc + subset
            mnomap_mvnos.setdefault((mc, "imsi", imsi_pref.upper()), (bm, imsi_pref))

    switches = {}
    for item in imsswitch_raw.get("imsswitch", []):
        switches[item["mnoname"].split(":")[0]] = item
        switches[item["mnoname"]] = item

    all_prof_list = imsprofile_raw.get("profile", [])
    default_prof = next(
        (p for p in all_prof_list if p.get("mnoname") == "DEFAULT" or p.get("name") == "default"),
        all_prof_list[0] if all_prof_list else {},
    )
    profiles = {}
    exact_profiles = {}
    for p in all_prof_list:
        for m in p.get("mnoname", "").split(","):
            m_clean = m.strip()
            profiles.setdefault(m_clean.split(":")[0].strip(), []).append(p)
            exact_profiles.setdefault(m_clean, []).append(p)

    ts32_disabled_mvnos = apply_ts32_profile_updates(
        samsung_dir,
        mnomap,
        mnomap_mvnos,
        switches,
        all_prof_list,
        profiles,
        exact_profiles,
        gs_by_mno,
        s_apns,
        s_mvno_apns,
        get_pixel_status,
    )

    seen_plmns = set()
    audit_rows = []
    db_rows = []

    for entry in mnomap:
        mccmnc = entry.get("mccmnc", "")
        if not mccmnc.isdigit() or mccmnc in seen_plmns:
            continue
        if mccmnc[:3] in EXCLUDED_TEST_MCCS:
            continue
        if target_mccs and mccmnc[:3] not in target_mccs:
            continue
        if entry.get("subset") or entry.get("gid1") or entry.get("spname"):
            continue

        seen_plmns.add(mccmnc)
        raw_mno = entry.get("mnoname", "")
        if ":Inbound" in raw_mno:
            continue
        base_mno = raw_mno.split(":")[0].split("@")[0]
        has_ded_mvno = any(
            (mccmnc, mt, (md.upper().rstrip("F") or md.upper()) if mt == "gid" else md.upper()) in mnomap_mvnos
            for (mt, md) in s_mvno_apns.get(mccmnc, {})
        )
        if base_mno in ("DEFAULT", "GoogleGC_ALL", "LABSIM", "Samsung_OPEN"):
            if not has_ded_mvno:
                continue
            s_volte = False
            s_vowifi = False
        else:
            sw = switches.get(base_mno, {})
            s_volte = bool(sw.get("enableServiceVolte"))
            s_vowifi = bool(sw.get("enableServiceVowifi"))
            if not s_volte and not s_vowifi and not has_ded_mvno:
                continue

        ps = profiles.get(base_mno, [])
        ims_p = [
            p
            for p in ps
            if (p.get("pdn") or "ims") == "ims"
            and "emergency" not in p.get("name", "").lower()
            and "e911" not in p.get("name", "").lower()
        ]
        exact_ims_p = [
            p
            for p in (exact_profiles.get(base_mno) or ps)
            if (p.get("pdn") or "ims") == "ims"
            and "emergency" not in p.get("name", "").lower()
            and "e911" not in p.get("name", "").lower()
        ]

        ims_ip = "IPV4V6"
        nets = set()
        rep_plmn = ""
        prof_name = ""
        for p in ims_p:
            if not rep_plmn and p.get("representative_plmn"):
                rep_plmn = str(p.get("representative_plmn"))
            if not prof_name and p.get("name"):
                prof_name = str(p.get("name")).strip()
            if p.get("ipver") == "ipv4":
                ims_ip = "IP"
            elif p.get("ipver") == "ipv6":
                ims_ip = "IPV6"
            for net in p.get("network", []):
                if net.get("enabled") is not False and "mmtel" in net.get("services", []):
                    for nt in net.get("type", "").split(","):
                        nets.add(nt.strip())

        if s_volte and (s_vowifi and "wifi" in nets):
            rat_mode = "LTE_WIFI"
        elif not s_volte and s_vowifi:
            rat_mode = "WIFI_ONLY"
        else:
            rat_mode = "LTE_ONLY"
            s_vowifi = False

        raw_apn_list = s_apns.get(mccmnc, []) or (s_apns.get(rep_plmn, []) if rep_plmn else [])
        base_apn_list = [a for a in raw_apn_list if not a.get("mvno_type")]
        apn_list = base_apn_list if base_apn_list else raw_apn_list

        inet_apns = [
            a
            for a in apn_list
            if "default" in a.get("type", "").lower() and a.get("apn", "").lower() != "ims"
        ]
        ims_apns = [
            a
            for a in apn_list
            if "ims" in a.get("type", "").lower() or a.get("apn", "").lower() == "ims"
        ]
        if not ims_apns and rep_plmn:
            rep_raw = s_apns.get(rep_plmn, [])
            rep_apns = [a for a in rep_raw if not a.get("mvno_type")] or rep_raw
            ims_apns = [
                a
                for a in rep_apns
                if "ims" in a.get("type", "").lower() or a.get("apn", "").lower() == "ims"
            ]

        # Fallback to verified Pixel .pb Internet APNs when Samsung apns-conf.xml omits the host
        # default APN (e.g. secondary regional PLMNs), so mobile data is never guessed as "internet".
        px_for_apns = get_pixel_status(mccmnc)
        if not inet_apns and px_for_apns.get("pb_apns"):
            pb_inet = [
                a
                for a in px_for_apns["pb_apns"]
                if "default" in a.get("type", "").lower() and a.get("apn", "").lower() != "ims"
            ]
            if pb_inet:
                inet_apns = pb_inet
        has_verified_inet = bool(inet_apns) or bool(ovr.get("inet_apn"))
        ia = inet_apns[0] if inet_apns else {}
        ima = ims_apns[0] if ims_apns else {}

        mno = base_mno
        if not pure_samsung and mccmnc in LIVE_OVERRIDES:
            ovr = LIVE_OVERRIDES[mccmnc]
            mno = ovr.get("mno", mno)
            rat_mode = ovr.get("rat_mode", rat_mode)
        else:
            ovr = {}

        def clean_token(val: str) -> str:
            return (val or "").replace("|", "/").replace(";", ",").replace("~", "-").strip()

        ims_name = clean_token(ovr.get("ims_name") or ima.get("carrier", "") or prof_name or f"{mno} IMS")
        inet_name = clean_token(ovr.get("inet_name") or ia.get("carrier", "") or f"{mno} Internet")

        ims_apn = clean_token(ima.get("apn", "ims").lower() or "ims")
        inet_apn = clean_token(ia.get("apn", "internet") or "internet")
        inet_user = clean_token(ia.get("user", ""))
        inet_pass = clean_token(ia.get("password", ""))
        inet_auth = ia.get("authtype", "")
        if inet_auth not in ("0", "1", "2", "3"):
            inet_auth = "1" if (inet_user or inet_pass) else "0"
        inet_ip = clean_token(ia.get("protocol", "IP") or "IP")
        inet_roam_ip = clean_token(
            ia.get("roaming_protocol", "") or ("IPV4V6" if inet_ip == "IPV6" else inet_ip)
        )

        if ovr:
            inet_auth = ovr.get("inet_auth", inet_auth)
            if "inet_ip" in ovr:
                inet_ip = ovr["inet_ip"]
                inet_roam_ip = ovr.get("inet_roam_ip", inet_ip)

        raw_inet_type = clean_token(ia.get("type", "default,supl").lower() or "default,supl")
        inet_type_parts = [t.strip() for t in raw_inet_type.split(",") if t.strip()]
        if "default" not in inet_type_parts:
            inet_type_parts.insert(0, "default")
        if "supl" not in inet_type_parts:
            inet_type_parts.append("supl")
        inet_type = ",".join(inet_type_parts)

        def make_apn_obj(
            name,
            apn_str,
            apn_type,
            user,
            password,
            authtype,
            proto,
            roam_proto,
            mmsc="",
            mmsproxy="",
            mmsport="",
            proxy="",
            port="",
            mtu="",
        ):
            obj = {
                "name": (name or "").strip(),
                "apn": (apn_str or "").strip(),
                "type": (apn_type or "").strip(),
            }
            if user:
                obj["user"] = user.strip()
            if password:
                obj["password"] = password.strip()
            try:
                obj["authtype"] = int(str(authtype).strip())
            except ValueError:
                obj["authtype"] = -1 if apn_type == "ims" else 0
            def _norm_proto(val: str) -> str:
                s = (val or "IP").strip().upper()
                return "IP" if s in ("", "IPV4") else s

            obj["protocol"] = _norm_proto(proto or "IP")
            obj["roaming_protocol"] = _norm_proto(roam_proto or obj["protocol"])
            if mmsc:
                obj["mmsc"] = mmsc.strip()
            if mmsproxy:
                obj["mmsproxy"] = mmsproxy.strip()
            if mmsport:
                obj["mmsport"] = mmsport.strip()
            if proxy:
                obj["proxy"] = proxy.strip()
            if port:
                obj["port"] = port.strip()
            if mtu and str(mtu).strip().isdigit() and int(str(mtu).strip()) > 0:
                obj["mtu"] = int(str(mtu).strip())
            return obj

        apns_list_json = []
        seen_apn_keys = set()

        # 1. Primary Internet APN
        inet_mtu = ia.get("mtu") or ia.get("mtusize") or ""
        apns_list_json.append(
            make_apn_obj(
                inet_name,
                inet_apn,
                inet_type,
                inet_user,
                inet_pass,
                inet_auth,
                inet_ip,
                inet_roam_ip,
                ia.get("mmsc", ""),
                ia.get("mmsproxy", ""),
                ia.get("mmsport", ""),
                ia.get("proxy", ""),
                ia.get("port", ""),
                inet_mtu,
            )
        )
        seen_apn_keys.add((inet_apn.lower(), inet_type.lower()))
        if ia:
            seen_apn_keys.add((ia.get("apn", "").lower(), ia.get("type", "").lower()))

        # 2. IMS APN
        ims_mtu = ima.get("mtu") or ima.get("mtusize") or ""
        apns_list_json.append(
            make_apn_obj(
                ims_name,
                ims_apn,
                "ims",
                ima.get("user", ""),
                ima.get("password", ""),
                -1,
                ims_ip,
                ims_ip,
                "",
                "",
                "",
                "",
                "",
                ims_mtu,
            )
        )
        seen_apn_keys.add((ims_apn.lower(), "ims"))
        if ima:
            seen_apn_keys.add((ima.get("apn", "").lower(), ima.get("type", "").lower()))

        # 3. Additional operator APNs from Samsung apns-conf.xml (MMS, XCAP, DUN, etc.)
        for extra in apn_list:
            ex_apn = extra.get("apn", "").strip()
            ex_type = extra.get("type", "").strip().lower()
            if not ex_apn and ex_type != "ia":
                continue
            if "ims" in ex_type.split(",") or ex_apn.lower() == "ims":
                continue
            key = (ex_apn.lower(), ex_type)
            if key in seen_apn_keys:
                continue
            seen_apn_keys.add(key)

            ex_name = extra.get("carrier", "").strip() or f"{mno} {ex_type.upper()}"
            ex_user = extra.get("user", "")
            ex_pass = extra.get("password", "")
            ex_auth = extra.get("authtype", "")
            if ex_auth not in ("-1", "0", "1", "2", "3"):
                ex_auth = "1" if (ex_user or ex_pass) else "0"
            ex_proto = extra.get("protocol", "IP") or "IP"
            ex_roam = extra.get("roaming_protocol", "") or (
                "IPV4V6" if ex_proto == "IPV6" else ex_proto
            )
            ex_mtu = extra.get("mtu") or extra.get("mtusize") or ""

            apns_list_json.append(
                make_apn_obj(
                    ex_name,
                    ex_apn,
                    ex_type,
                    ex_user,
                    ex_pass,
                    ex_auth,
                    ex_proto,
                    ex_roam,
                    extra.get("mmsc", ""),
                    extra.get("mmsproxy", ""),
                    extra.get("mmsport", ""),
                    extra.get("proxy", ""),
                    extra.get("port", ""),
                    ex_mtu,
                )
            )

        px = get_pixel_status(mccmnc)
        reasons = []
        if s_volte or s_vowifi:
            if not px["ims_apn"]:
                reasons.append("NO_IMS_APN")
            if s_volte and not px["volte"]:
                reasons.append("VOLTE_OFF_IN_PIXEL")
            if s_vowifi and (not px["wfc"] or not px["ims_iwlan"]):
                reasons.append("VOWIFI_MISSING_IN_PIXEL")

        included = len(reasons) > 0
        # Also include verified Samsung S26 profiles (`pixel_ok = True`) for operators already
        # certified on Google Pixel so non-Pixel devices (which lack Google `CarrierSettings` and
        # miss ~80% of global `ims` APNs in AOSP `apns-conf.xml`) receive full carrier APN & IMS
        # support while Pixel devices continue to defer 100% to stock `.pb` profiles.
        pixel_ok_host = (not included) and (s_volte or s_vowifi) and has_verified_inet
        px_eff = px if included else {}
        ims_ua = resolve_operator_ims_ua(mccmnc, base_mno, exact_ims_p, s_model, s_build, s_os)
        s_evs, evs_cfg = resolve_operator_evs(exact_ims_p, ims_p, default_prof)
        sip_mtu = resolve_operator_sip_mtu(exact_ims_p, ims_p, default_prof, ims_mtu)
        gs_entry = gs_by_mno.get(base_mno, {})
        ut_cfg = resolve_operator_ut_cfg(mccmnc, gs_entry, default_gs, px_eff)
        s_ut = resolve_operator_ut_enabled(gs_entry, ut_cfg, apns_list_json)
        evs_pt = (evs_cfg or {}).get("payload", 112)
        voice_extras = resolve_operator_voice_extras(
            mccmnc, exact_ims_p, ims_p, default_prof, gs_entry, evs_pt
        )
        ims_cfg = resolve_operator_ims_cfg(
            mccmnc, exact_ims_p, ims_p, default_prof, px_eff, gs_entry, ps
        )
        iwlan_cfg = resolve_operator_iwlan_cfg(
            mccmnc, base_mno, rat_mode, epdg_settings_by_mno, iwlan_ims_by_mno, px_eff
        )
        if ovr:
            if "evs" in ovr:
                s_evs = bool(ovr["evs"])
                evs_cfg = ovr.get("evs_cfg", evs_cfg if s_evs else None)
            if "ut" in ovr:
                s_ut = bool(ovr["ut"])
            if "sip_mtu" in ovr:
                sip_mtu = int(ovr["sip_mtu"])
            if "qos_lte" in ovr:
                if ovr["qos_lte"]:
                    voice_extras["qos_lte"] = True
                else:
                    voice_extras.pop("qos_lte", None)
            if "qos_wifi" in ovr:
                if ovr["qos_wifi"]:
                    voice_extras["qos_wifi"] = True
                else:
                    voice_extras.pop("qos_wifi", None)
            if "ims_cfg" in ovr:
                ims_cfg = ovr["ims_cfg"] or {}
            if "iwlan_cfg" in ovr:
                iwlan_cfg = ovr["iwlan_cfg"] or {}

        def build_mvno_apn_list(mv_raw_apns: list, fallback_ims_obj: dict, mv_label: str) -> list:
            mv_inet = [
                a
                for a in mv_raw_apns
                if "default" in a.get("type", "").lower() and a.get("apn", "").lower() != "ims"
            ]
            mv_ims = [
                a
                for a in mv_raw_apns
                if "ims" in a.get("type", "").lower() or a.get("apn", "").lower() == "ims"
            ]
            out_apns = []
            seen_mv = set()
            if mv_inet:
                mia = mv_inet[0]
                m_apn = clean_token(mia.get("apn", "internet") or "internet")
                m_user = clean_token(mia.get("user", ""))
                m_pass = clean_token(mia.get("password", ""))
                m_auth = mia.get("authtype", "")
                if m_auth not in ("0", "1", "2", "3"):
                    m_auth = "1" if (m_user or m_pass) else "0"
                m_ip = clean_token(mia.get("protocol", "IP") or "IP")
                m_roam = clean_token(
                    mia.get("roaming_protocol", "") or ("IPV4V6" if m_ip == "IPV6" else m_ip)
                )
                raw_t = clean_token(mia.get("type", "default,supl").lower() or "default,supl")
                t_parts = [t.strip() for t in raw_t.split(",") if t.strip()]
                if "default" not in t_parts:
                    t_parts.insert(0, "default")
                if "supl" not in t_parts:
                    t_parts.append("supl")
                m_type = ",".join(t_parts)
                m_mtu = mia.get("mtu") or mia.get("mtusize") or ""
                out_apns.append(
                    make_apn_obj(
                        clean_token(mia.get("carrier", "") or f"{mv_label} Internet"),
                        m_apn,
                        m_type,
                        m_user,
                        m_pass,
                        m_auth,
                        m_ip,
                        m_roam,
                        mia.get("mmsc", ""),
                        mia.get("mmsproxy", ""),
                        mia.get("mmsport", ""),
                        mia.get("proxy", ""),
                        mia.get("port", ""),
                        m_mtu,
                    )
                )
                seen_mv.add((m_apn.lower(), m_type.lower()))
                seen_mv.add((mia.get("apn", "").lower(), mia.get("type", "").lower()))

            if mv_ims:
                mima = mv_ims[0]
                mi_apn = clean_token(mima.get("apn", "ims").lower() or "ims")
                mi_ip = clean_token(mima.get("protocol", ims_ip) or ims_ip)
                mi_mtu = mima.get("mtu") or mima.get("mtusize") or ""
                out_apns.append(
                    make_apn_obj(
                        clean_token(mima.get("carrier", "") or f"{mv_label} IMS"),
                        mi_apn,
                        "ims",
                        mima.get("user", ""),
                        mima.get("password", ""),
                        -1,
                        mi_ip,
                        mi_ip,
                        "",
                        "",
                        "",
                        "",
                        "",
                        mi_mtu,
                    )
                )
                seen_mv.add((mi_apn.lower(), "ims"))
            elif fallback_ims_obj:
                out_apns.append(dict(fallback_ims_obj))
                seen_mv.add((fallback_ims_obj["apn"].lower(), "ims"))

            for ex in mv_raw_apns:
                ex_a = ex.get("apn", "").strip()
                ex_t = ex.get("type", "").strip().lower()
                if not ex_a and ex_t != "ia":
                    continue
                if "ims" in ex_t.split(",") or ex_a.lower() == "ims":
                    continue
                k = (ex_a.lower(), ex_t)
                if k in seen_mv:
                    continue
                seen_mv.add(k)
                ex_u = ex.get("user", "")
                ex_p = ex.get("password", "")
                ex_au = ex.get("authtype", "")
                if ex_au not in ("-1", "0", "1", "2", "3"):
                    ex_au = "1" if (ex_u or ex_p) else "0"
                ex_pr = ex.get("protocol", "IP") or "IP"
                ex_rm = ex.get("roaming_protocol", "") or (
                    "IPV4V6" if ex_pr == "IPV6" else ex_pr
                )
                out_apns.append(
                    make_apn_obj(
                        ex.get("carrier", "").strip() or f"{mv_label} {ex_t.upper()}",
                        ex_a,
                        ex_t,
                        ex_u,
                        ex_p,
                        ex_au,
                        ex_pr,
                        ex_rm,
                        ex.get("mmsc", ""),
                        ex.get("mmsproxy", ""),
                        ex.get("mmsport", ""),
                        ex.get("proxy", ""),
                        ex.get("port", ""),
                        ex.get("mtu") or ex.get("mtusize") or "",
                    )
                )
            return out_apns

        # Build MVNO entries for this PLMN (when either the host PLMN is included OR an unlisted MVNO has APNs)
        mvnos_json = []
        base_ims_obj = next((a for a in apns_list_json if a.get("type") == "ims"), None)
        for (mt, md), mv_raw_list in sorted(s_mvno_apns.get(mccmnc, {}).items()):
            norm_md = (md.upper().rstrip("F") or md.upper()) if mt == "gid" else md.upper()
            if (mccmnc, mt, norm_md) in ts32_disabled_mvnos:
                continue
            ded_info = mnomap_mvnos.get((mccmnc, mt, norm_md))
            ded_mno = ded_info[0] if ded_info else ""

            mv_pixel_ok = False
            if not included:
                # Host MNO is already certified on Google Pixel: check whether this MVNO needs an
                # uncertified override on Pixel (`mv_pixel_ok = False`) or is only for non-Pixel
                # devices (`mv_pixel_ok = True`).
                mv_needs_pixel = False
                if ded_mno:
                    mv_sw_chk = switches.get(ded_mno, {})
                    mv_s_volte = bool(mv_sw_chk.get("enableServiceVolte"))
                    mv_s_vowifi = bool(mv_sw_chk.get("enableServiceVowifi"))
                    if mv_s_volte or mv_s_vowifi:
                        mv_px = get_pixel_status(mccmnc, mt, md)
                        if not (
                            mv_px["ims_apn"]
                            and (not mv_s_volte or mv_px["volte"])
                            and (not mv_s_vowifi or (mv_px["wfc"] and mv_px["ims_iwlan"]))
                        ):
                            mv_needs_pixel = True
                if not mv_needs_pixel:
                    if not pixel_ok_host:
                        continue
                    mv_pixel_ok = True

            mv_label = ded_mno or (md if mt == "spn" else mno)
            mv_apns_built = build_mvno_apn_list(mv_raw_list, base_ims_obj, mv_label)
            if not any("default" in a.get("type", "") or a.get("type") == "ims" for a in mv_apns_built):
                continue
            # Skip redundant MVNO entries on active hosts if APNs & MNO are identical to host
            if (included or (pixel_ok_host and mv_pixel_ok)) and not ded_mno and mv_apns_built == apns_list_json:
                continue

            mv_rec = {
                "mvno_type": mt,
                "mvno_match_data": md,
                "mno_name": ded_mno if ded_mno else f"{md} ({mno})" if mt == "spn" else mno,
            }
            if mv_pixel_ok:
                mv_rec["pixel_ok"] = True
            if ded_mno and ded_mno != base_mno:
                mv_rec["own_profile"] = True
                mv_sw = switches.get(ded_mno, {})
                mv_ps = profiles.get(ded_mno, [])
                mv_ims_p = [
                    p
                    for p in mv_ps
                    if (p.get("pdn") or "ims") == "ims"
                    and "emergency" not in p.get("name", "").lower()
                ]
                mv_exact_p = [
                    p
                    for p in (exact_profiles.get(ded_mno) or mv_ps)
                    if (p.get("pdn") or "ims") == "ims"
                    and "emergency" not in p.get("name", "").lower()
                ]
                mv_nets = set()
                for p in mv_ims_p:
                    for net in p.get("network", []):
                        if net.get("enabled") is not False and "mmtel" in net.get("services", []):
                            for nt in net.get("type", "").split(","):
                                mv_nets.add(nt.strip())
                mv_volte = bool(mv_sw.get("enableServiceVolte", s_volte))
                mv_vowifi = bool(mv_sw.get("enableServiceVowifi", s_vowifi))
                if mv_volte and (mv_vowifi and "wifi" in mv_nets):
                    mv_rec["rat_mode"] = "LTE_WIFI"
                elif not mv_volte and mv_vowifi:
                    mv_rec["rat_mode"] = "WIFI_ONLY"
                else:
                    mv_rec["rat_mode"] = "LTE_ONLY"
                mv_evs, mv_evs_cfg = resolve_operator_evs(mv_exact_p, mv_ims_p, default_prof)
                if mv_evs:
                    mv_rec["evs"] = True
                    if mv_evs_cfg:
                        mv_rec["evs_cfg"] = mv_evs_cfg
                mv_ims_mtu = next(
                    (str(a.get("mtu", "")) for a in mv_apns_built if a.get("type") == "ims"), ""
                )
                mv_sip_mtu = resolve_operator_sip_mtu(mv_exact_p, mv_ims_p, default_prof, mv_ims_mtu)
                if mv_sip_mtu != 1300:
                    mv_rec["sip_mtu"] = mv_sip_mtu
                mv_ua = resolve_operator_ims_ua(mccmnc, ded_mno, mv_exact_p, s_model, s_build, s_os)
                if mv_ua:
                    mv_rec["ims_ua"] = mv_ua
                mv_px_for_iwlan = {} if mv_pixel_ok else get_pixel_status(mccmnc, mt, md)
                mv_gs = gs_by_mno.get(ded_mno, {})
                mv_ut = resolve_operator_ut_cfg(mccmnc, mv_gs, default_gs, mv_px_for_iwlan)
                mv_rec["ut"] = resolve_operator_ut_enabled(mv_gs, mv_ut, mv_apns_built)
                if mv_ut:
                    mv_rec["ut_cfg"] = mv_ut
                mv_ve = resolve_operator_voice_extras(
                    mccmnc,
                    mv_exact_p,
                    mv_ims_p,
                    default_prof,
                    mv_gs,
                    (mv_evs_cfg or {}).get("payload", 112),
                )
                mv_rec.update(mv_ve)
                mv_ims_cfg = resolve_operator_ims_cfg(
                    mccmnc, mv_exact_p, mv_ims_p, default_prof, mv_px_for_iwlan, mv_gs, mv_ps or ps
                )
                if mv_ims_cfg:
                    mv_rec["ims_cfg"] = mv_ims_cfg
                mv_iwlan = resolve_operator_iwlan_cfg(
                    mccmnc,
                    ded_mno,
                    mv_rec["rat_mode"],
                    epdg_settings_by_mno,
                    iwlan_ims_by_mno,
                    mv_px_for_iwlan,
                )
                if mv_iwlan:
                    mv_rec["iwlan_cfg"] = mv_iwlan
            else:
                host_apn_sel = str(gs_entry.get("apn_selection") or "xcap").strip().lower()
                mv_has_xcap = any(
                    "xcap" in str(a.get("type") or "").lower()
                    or str(a.get("apn") or "").strip().lower() in ("xcap", "hos")
                    for a in mv_apns_built
                )
                mv_rec["ut"] = bool(s_ut and (mv_has_xcap or host_apn_sel != "xcap"))

            mv_rec["apns"] = mv_apns_built
            mvnos_json.append(mv_rec)

        audit_rows.append(
            {
                "mccmnc": mccmnc,
                "mno": mno,
                "s_volte": s_volte,
                "s_vowifi": s_vowifi,
                "s_evs": s_evs,
                "sip_mtu": sip_mtu,
                "rat_mode": rat_mode,
                "ims_ua": ims_ua,
                "px_source": px["source"],
                "px_ims": px["ims_apn"],
                "px_bearers": px["ims_bearers"],
                "included": included,
                "reasons": reasons,
            }
        )

        emit_host = included or pixel_ok_host
        if emit_host or mvnos_json:
            record = {
                "mno_name": mno,
                "rat_mode": rat_mode,
            }
            if not emit_host:
                record["mvno_only"] = True
            else:
                if pixel_ok_host:
                    record["pixel_ok"] = True
                if s_evs:
                    record["evs"] = True
                    if evs_cfg:
                        record["evs_cfg"] = evs_cfg
                if sip_mtu != 1300:
                    record["sip_mtu"] = sip_mtu
                if ims_ua:
                    record["ims_ua"] = ims_ua
                record["ut"] = s_ut
                if ut_cfg:
                    record["ut_cfg"] = ut_cfg
                if ims_cfg:
                    record["ims_cfg"] = ims_cfg
                if iwlan_cfg:
                    record["iwlan_cfg"] = iwlan_cfg
                record.update(voice_extras)
                record["apns"] = apns_list_json
            if mvnos_json:
                record["mvnos"] = mvnos_json
            db_rows.append((mccmnc, record))

    audit_rows.sort(key=lambda r: r["mccmnc"])
    db_rows.sort(key=lambda r: r[0])
    db_dict = {k: v for k, v in db_rows}
    return audit_rows, db_dict


def write_carrier_db(db_dict: dict, output_path: str):
    """Write generated JSON database to output_path."""
    os.makedirs(os.path.dirname(os.path.abspath(output_path)), exist_ok=True)
    with open(output_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(db_dict, f, ensure_ascii=False, indent=2)
        f.write("\n")
    base_count = sum(1 for v in db_dict.values() if not v.get("mvno_only"))
    pixel_base = sum(1 for v in db_dict.values() if not v.get("mvno_only") and not v.get("pixel_ok"))
    mvno_count = sum(len(v.get("mvnos", [])) for v in db_dict.values())
    pixel_mvno = sum(
        1 for v in db_dict.values() for mv in v.get("mvnos", []) if not mv.get("pixel_ok")
    )
    evs_count = sum(1 for v in db_dict.values() if v.get("evs"))
    ut_on_count = sum(1 for v in db_dict.values() if v.get("ut")) + sum(
        1 for v in db_dict.values() for mv in v.get("mvnos", []) if mv.get("ut")
    )
    ut_count = sum(1 for v in db_dict.values() if "ut_cfg" in v)
    conf_count = sum(1 for v in db_dict.values() if "conf_uri" in v)
    mtu_count = sum(1 for v in db_dict.values() if "sip_mtu" in v)
    ua_count = sum(1 for v in db_dict.values() if "ims_ua" in v)
    iwlan_count = sum(1 for v in db_dict.values() if "iwlan_cfg" in v) + sum(
        1 for v in db_dict.values() for mv in v.get("mvnos", []) if "iwlan_cfg" in mv
    )
    ims_cfg_count = sum(1 for v in db_dict.values() if "ims_cfg" in v) + sum(
        1 for v in db_dict.values() for mv in v.get("mvnos", []) if "ims_cfg" in mv
    )
    print(
        f"Updated {output_path} ({base_count} MNOs + {mvno_count} MVNOs = {base_count + mvno_count} total "
        f"[Pixel uncertified subset: {pixel_base} MNOs + {pixel_mvno} MVNOs = {pixel_base + pixel_mvno}]; "
        f"{evs_count} EVS, {ut_on_count} UT-enabled [{ut_count} custom UT/BSF], {conf_count} Conf-URI, "
        f"{mtu_count} custom SIP MTUs, {ua_count} custom IMS User-Agents, "
        f"{ims_cfg_count} SIP/IPsec/RTCP/Timer profiles, {iwlan_count} Iwlan/ePDG profiles)"
    )


def main():
    ap = argparse.ArgumentParser(
        description="Generate res/raw/carrier_db.json by cross-referencing Samsung One UI and Google Pixel CarrierSettings.",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=__doc__,
    )
    ap.add_argument(
        "--samsung-dir",
        default=DEFAULT_SAMSUNG_DIR,
        help="Directory containing mnomap.json, imsswitch.json, imsprofile.json, apns-conf.xml, and optional build.prop (default: ./firmware/samsung)",
    )
    ap.add_argument(
        "--pixel-dir",
        default=DEFAULT_PIXEL_DIR,
        help="Directory containing Google Pixel CarrierSettings carrier_list.pb, others.pb, and *.pb (default: ./firmware/pixel/CarrierSettings)",
    )
    ap.add_argument(
        "--output",
        default=DEFAULT_OUTPUT_PATH,
        help="Output JSON path when --update is passed (default: ./res/raw/carrier_db.json)",
    )
    ap.add_argument(
        "--mccs",
        type=str,
        default="",
        help="Optional comma-separated list of 3-digit MCCs to scan (default: all global MCCs)",
    )
    ap.add_argument(
        "--pure-samsung",
        action="store_true",
        help="Do not apply live-network verified overrides",
    )
    ap.add_argument(
        "--db-only",
        action="store_true",
        help="Print only the generated JSON to stdout",
    )
    ap.add_argument(
        "--update",
        action="store_true",
        help="Write generated database to --output (default: ./res/raw/carrier_db.json)",
    )
    args = ap.parse_args()

    target_mccs = tuple(x.strip() for x in args.mccs.split(",") if x.strip()) if args.mccs else None
    audit_rows, db_dict = build_carrier_db(
        args.samsung_dir,
        args.pixel_dir,
        target_mccs,
        pure_samsung=args.pure_samsung,
    )

    if args.db_only:
        print(json.dumps(db_dict, ensure_ascii=False, indent=2))
        return

    print("=" * 124)
    print(
        f"{'MCCMNC':6s} | {'Samsung MNO':16s} | {'Samsung IMS':24s} | {'Pixel CarrierSettings':28s} | {'Decision & Reason'}"
    )
    print("-" * 124)
    for r in audit_rows:
        s_str = f"VoLTE={'Y' if r['s_volte'] else 'N'} VoWiFi={'Y' if r['s_vowifi'] else 'N'} EVS={'Y' if r['s_evs'] else 'N'}"
        p_str = f"{r['px_source']} (ims={'Y' if r['px_ims'] else 'N'},{r['px_bearers'] or '-'})"
        dec = f"INCLUDE {r['reasons']}" if r["included"] else "SKIP (Already complete in Pixel)"
        print(f"{r['mccmnc']:6s} | {r['mno']:16s} | {s_str:24s} | {p_str:28s} | {dec}")
    print("=" * 124)
    print(
        f"Total audited: {len(audit_rows)} | Included (problematic in Pixel): {len(db_dict)} | "
        f"Skipped (already complete in Pixel): {len(audit_rows) - len(db_dict)}\n"
    )

    if args.update:
        write_carrier_db(db_dict, args.output)


if __name__ == "__main__":
    main()
