# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [**English**](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Configure persistent carrier APNs and enable VoLTE, VoWiFi, VoNR, and 5G NSA/SA on Google Pixel 6–11 and compatible Android 12–17+ devices (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS, and LineageOS). Root access, a computer, and external Shizuku apps are not required.**

📦 Download: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Screenshots

<p align="center">
  <img src="./screenshots/en.png" alt="Pixel IMS &amp; APN Tuner — IMS: Registered (VoWiFi)" width="320">
</p>

---

### Problem Overview

Google Pixel devices enable VoLTE, VoWiFi, and 5G by default only for carriers on the Google certification list. When you install a SIM card from an uncertified carrier, these issues occur:

- **Voice calls switch to 3G or 2G**, or fail in regions without 3G coverage. Mobile data stops during voice calls.
- **SIM settings hide the VoLTE, Wi-Fi Calling (VoWiFi), and 5G switches.**
- **VoLTE locks for 30 minutes after a brief 3G connection** (for example, in an elevator or subway) due to an `invalid P-CSCF` error on default APNs. MMS, call forwarding, and VoWiFi also fail when dedicated `ims`, `xcap`, and `mms` APNs are absent.
- **Carrier servers reject the SIP `User-Agent` header** of uncertified Pixel devices, although Pixel 6–10 (Samsung Shannon) and Pixel 11 (MediaTek M90 / AOSP `ImsStack`) modems comply with 3GPP IMS standards.

**Pixel IMS & APN Tuner** resolves these issues in one standalone application (~800 KB):
- **Built-in carrier database (`1,902` profiles: `964` MNOs + `938` MVNOs; `877` uncertified Pixel subset matched by `SPN`, `GID1`, or `IMSI`):** Extracted from **Samsung Galaxy S26** firmware and GSMA TS.32 (`ts32profileupdate.json`) updates. Writes persistent **Internet, IMS, MMS, and XCAP APNs** with radio bitmasks that prevent 3G P-CSCF lockouts.
- **Complete IMS signaling parameters:** Configures carrier `XCAP` and `BSF` (GBA) servers and ports, `ISIM`/`USIM` fallback, 3-way VoLTE conference URIs, SMS and USSD over IMS, `RTP`/`RTCP` call-hold protection, `SIP`/`IPsec`/`GRUU`/`5G NR` emergency/`single-SA ePDG` rules (for Pixel 11), and SIP `reg_expires` timers.
- **IMS and 5G feature activation:** Enables VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE, and Cross-SIM Backup Calling. Optionally applies the **Samsung S26 IMS User-Agent** (including `75` MNO and `57` MVNO custom templates).
- **Standard system integrity:** Operates locally without Root, bootloader unlock, PC connection, or Shizuku. Google Wallet, banking apps, and Android OTA updates operate normally.

---

### Quick Start

#### Procedure 1. Initial Setup (One-Time Pairing)

1. Connect the device to a Wi-Fi network (home, office, or mobile hotspot).
   > **Note:** Android requires an active Wi-Fi connection to start Wireless debugging. After you apply the settings, VoLTE and 5G operate on mobile data without Wi-Fi.
2. Open **Settings → About phone** and tap **Build number** 7 times to enable **Developer options**.
3. Open **Settings → System → Developer options → Wireless debugging** and set the switch to **ON**.
4. Select **Always allow on this network** in the system dialog and tap **Allow**.
   > **OEM Note:** On **Xiaomi MIUI / HyperOS**, also enable **USB debugging (Security settings)** in Developer options. On **ColorOS / OxygenOS / Realme UI**, enable **Disable permission monitoring**.
5. Open **Pixel IMS & APN Tuner** and grant the required permissions (Phone, Notifications, and Nearby devices / Local network on Android 17+).
6. Tap **Start Pairing** in the **Local ADB Channel** card. The app displays a notification and opens **Wireless debugging**.
7. Tap **Pair device with pairing code**. Keep the 6-digit code dialog open.
8. Open the notification panel, tap **Enter Code** on the app notification, enter the 6-digit code, and tap **Send**.
9. Return to the app. Verify that **Local ADB Channel** displays **Connected — ready to apply settings**.

#### Procedure 2. Standard Operation

1. Check the SIM card panel. The app automatically selects the recommended features for your carrier.
2. Tap **Apply** (or tap **Apply to All SIMs** on Dual-SIM devices).
3. Wait 3 to 5 seconds. Verify that the status displays **IMS: Registered** and **Active features: VoLTE, …**.
4. If you enabled **VoWiFi**, tap **SIM Settings** → **Wi-Fi calling**, set the switch to **ON**, and select your preferred calling mode.

---

### Reference: Status Indicators, Options, and Controls

#### SIM Card Status Indicators

- **`Carrier profile: <Name> (<MCCMNC>) · <RAT> / <Flags>`** — The SIM card matched the built-in 1,902-profile database (`964` MNOs + `938` MVNOs; `877` on Pixel). Flags indicate supported capabilities:
  - `LTE_WIFI`: Supports VoLTE and VoWiFi.
  - `LTE_ONLY`: Supports VoLTE only.
  - `EVS`: Supports 3GPP EVS (HD+ Voice).
  - `USSI`: Supports USSD codes over IMS.
  - `ePDG`: Includes Samsung S26 `Iwlan` / `ePDG` IKEv2 parameters.
  - `MVNO`: Matched a virtual operator rule via `SPN`, `GID1`, or `IMSI`.
- **`Google-certified carrier (factory Pixel profile)`** — The carrier has an official Google `CarrierSettings` profile on Pixel. Factory-enabled features are locked with `(system profile)`. Samsung S26 User-Agent replacement and APN writing are disabled. You can enable missing features (such as `5G NSA/SA`, `VoNR`, `ViLTE`, or `LTE+`) via a targeted delta override that preserves factory ePDG, XCAP, codec, and MTU values.
- **`Standard GSMA Profile #4 / #6 (keeps factory Internet APN)`** — The carrier is not in the database or certified by Google. The app applies the open-market **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4 (VoLTE) / Profile #6 (VoWiFi)** configuration ([reference](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, `ISIM`/`USIM` fallback, 18-hour `Iwlan` rekey, and NAT-T/DPD timers). Existing Internet and MMS APNs remain unchanged. An optional **Standard 3GPP `"ims"` APN** checkbox becomes available.
- **`IMS: Registered (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: Not registered`** — Shows real-time IMS registration state and active transport technology from `RegistrationCallback`.
- **`Active features: ...`** — Reads effective configuration flags directly from Android `CarrierConfigLoader` (for example, `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Locked checkboxes marked `(system profile)`** — Indicate features already enabled in the factory profile. Locking these items prevents accidental deactivation while allowing activation of missing features.

#### Main SIM Options

| Option | Function and Usage |
| :--- | :--- |
| **VoLTE (4G calls)** | Enables HD voice calls over 4G LTE without switching to 3G or 2G. Keeps mobile data active during calls. Recommended for all LTE carriers. |
| **VoWiFi (Wi-Fi calls and icon)** | Enables voice calls and SMS over Wi-Fi networks when cellular signal is weak or absent. Sets **Call over Wi-Fi** by default while preserving manual SIM settings. Applies carrier **`Iwlan` / `ePDG` IKEv2 parameters** (`214` profiles from Samsung S26 `epdg_apns_conf.xml`: dedicated ePDG FQDNs/IPs, `DEVICE_IDENTITY` IMEI notify, `MODP 3072/4096` DH groups, Child SA PFS, and IKE/ESP rekey timers) when Google does not certify VoWiFi for that SIM. |
| **VoNR (5G calls)** | Routes voice calls directly over 5G NR without switching to 4G LTE. |
| **5G NSA/SA and NR signal bars** | Enables **5G NSA and 5G SA** (`carrier_nr_availabilities_int_array = [1, 2]`), opens `USER` and `CARRIER` NR network bitmasks plus `EN-DC`, and prevents the IMS stack from disabling 5G SA when VoNR is inactive (`ims.sa_disable_policy_int = 0`). Aligns **5G NR signal bars (`SS-RSRP`)** to standard 4G LTE thresholds (`[-128, -118, -108, -98]` dBm instead of `[-110, -90, -80, -65]` dBm). Does not modify modem firmware `cfg.db`. |
| **Carrier APNs (Internet, IMS, MMS, XCAP · 1902)** | Writes verified Samsung S26 carrier APNs (`Internet`, `MMS`, `IMS` with 4G/5G/IWLAN bitmasks, and `XCAP`). Sets synchronized L3 **`MTU` values (`mtu`, `mtu_v4`, `mtu_v6`)** for IPv4/IPv6 PDNs on Android 13–17. **Persists across restarts.** |
| **Standard 3GPP "ims" APN (IPv4v6, 4G/5G/Wi-Fi)** | Shown only for unknown carriers on the GSMA fallback profile. Writes a standard 3GPP `ims` APN without modifying existing Internet or MMS APNs. |

#### Advanced SIM Options (`Advanced ▸`)

| Advanced Option | Function |
| :--- | :--- |
| **Samsung S26 IMS User-Agent** | Sets the SIP `User-Agent` header to match a certified **Samsung Galaxy S26** (`75` MNO and `57` MVNO carrier templates, plus the S26 default template). Resolves registration rejections on networks that block uncertified Pixel models. Selected automatically only when the database defines a carrier-specific Samsung `User-Agent`. |
| **EVS audio codec (HD+ Voice)** | Configures per-carrier **3GPP EVS (`nb-swb` up to 32 kHz, `5.9–24.4 kbps`)** from Samsung S26 `imsprofile.json` and `ts32profileupdate.json` on **Pixel 6–10 (`ShannonImsService`)** and **Pixel 11 (`com.android.imsstack` / MediaTek M90)** with `AMR-WB` / `AMR-NB` fallback. Sets **SIP `UDP → TCP` MTU thresholds (`mss_size`, capped at `1200` bytes on VoWiFi)**, **RTP/RTCP and Call-Hold protection**, **SIP transport / IPsec / ciphers / GRUU** (Pixel 11), and **SIP timers (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Selected automatically for all `417` EVS profiles (`302` MNOs + `115` MVNOs). |
| **ViLTE (4G/5G video calls)** | Enables native carrier video calls in the default Phone app when supported by the carrier. Configures 3GPP CVO video orientation (`urn:3gpp:video-orientation`) and periodic H.264 keyframes on Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi in roaming** | Enables Wi-Fi Calling on international roaming networks and unlocks roaming mode preferences in SIM settings. |
| **Wi-Fi Calling mode** | Directly sets the active `ImsMmTelManager` Wi-Fi Calling preference (**Default**, **Prefer Wi-Fi**, **Prefer mobile network**, or **Wi-Fi only**) even when Android SIM settings hide the mode menu, and restores the previous mode on **Reset**. |
| **Call settings over IMS (UT / XCAP)** | Enables Call Forwarding, Call Waiting, and Call Barring management over 4G, 5G, and Wi-Fi (`XCAP`) without switching to 2G or 3G. Configures carrier `XCAP` and `BSF` (GBA) servers, custom ports (`81`, `8080`, `443` TLS), 3-way conference URIs, and SMS over IMS. |
| **USSD codes over IMS (3G fallback)** | Sets `carrier_ussd_method_int = USSD_OVER_IMS_PREFERRED (1)`. Sends USSD codes (`*100#`, etc.) over 4G, 5G, or VoWiFi (`3GPP USSI`), and switches automatically to 3G/2G CS when IMS is unavailable or returns `SIP 380`. Selected automatically based on carrier capability. |
| **Backup calling over second SIM (Cross-SIM)** | Routes voice calls and SMS of a no-signal SIM card over the mobile data connection of the second SIM card on Dual-SIM devices. |
| **LTE+ / 4G+ carrier aggregation and icon** | Removes the hidden Pixel bandwidth threshold so the status bar displays `LTE+` or `4G+` during Carrier Aggregation. Enables the Samsung Shannon RIL `LTE_CA_ENABLEMENT` (`12300`) node on Tensor Pixels (Pixel 6–10) if disabled. |
| **4G / 4G+ icon (instead of LTE)** | Sets `show_4g_for_lte_data_icon_bool = true` so the status bar displays `4G` / `4G+` instead of `LTE` / `LTE+`. |
| **5G+ (Sub-6 NR Advanced) icon** | Configures AOSP `NetworkTypeController` (`5g_icon_configuration_string`, Sub-6 `NgranBands`, `>= 40 MHz` pure NR bandwidth threshold, 5G SA icon support, PCO bypass, and `RRC_IDLE` ratcheting) so wideband Sub-6 TDD (`n41`/`n77`/`n78`/`n79`) and 5G NR Carrier Aggregation display `5G+` in both 5G NSA and 5G SA. |
| **Unlock manual APN editing in Settings** | Enables manual APN creation and editing in Android SIM settings when locked by the carrier profile. |
| **Carrier display name** | Sets a custom operator label (`carrier_name_override_bool` + `carrier_name_string`) in the status bar and lock screen—useful for MVNOs and travel eSIMs that display raw numeric PLMN codes. |

#### Action Buttons and Global Options

- **Apply** — Writes the selected configuration to the SIM card and restarts IMS registration.
- **Reset** — Clears all custom overrides for the SIM card and restores factory APNs and the default system profile.
- **SIM Settings** — Opens the Android system settings screen for the selected SIM card.
- **Apply to All SIMs** *(visible when two SIMs are active)* — Applies configurations to all active SIM cards sequentially.
- **Apply automatically after startup** *(in **Options**)* — Recommended on Android 16 QPR2+ and Android 17+. Carrier **APNs** (and basic **VoLTE on Pixel 6–10**) persist in `telephony.db`, while session `CarrierConfig` values (**VoLTE on Pixel 11+**, **VoWiFi**, **5G / VoNR**, **Samsung S26 IMS User-Agent**, **Cross-SIM**) reset at power-off. When selected, the app restores configuration over Wi-Fi after startup, system OTA or app updates, SIM/eSIM swaps, or external `CarrierConfig` resets (such as exiting `*#*#4636#*#*`). It starts Wireless debugging automatically if stopped, and clears previous slot overrides when you insert another SIM.
- **Disable Wireless debugging when idle** *(in **Options**, disabled by default)* — Sets `adb_wifi_enabled = 0` when you exit the app, after 60 seconds of inactivity, and after background auto-apply completes. Reduces battery usage and removes the persistent debugging notification. Requires **Always allow on this network** in Wireless debugging. On Android 12–17, Wireless debugging starts automatically when you tap **Apply** (`Standby — Wireless debugging stopped (starts automatically on Apply)`). On Android 18+, Android prevents automatic startup (`MANAGE_DEBUGGING`). The app still stops Wireless debugging through the ADB shell on exit and after background apply. Enable Wireless debugging manually before the next apply or after a restart.
- **Internet Check (Captive Portal)** *(collapsible card)* — Configures global `captive_portal_http_url` and `captive_portal_https_url` (`generate_204`) endpoints in `Settings.Global` with Global presets (**Google**, **Cloudflare**, **GrapheneOS**), Mainland China / OEM presets (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), averaged multi-request **Test (204)** latency check, and `NetworkStack` overlay detection. Persists across restarts.
- **Language** *(top-right button)* — Changes the application interface language among 15 supported locales.
- **Diagnostics** *(button in the **Log** card)* — Collects an on-device troubleshooting report with automated health checks (competing IMS tools, disabled system packages, UI vs. effective `CarrierConfig` diff, `siminfo` / MMTel switches, 5G NR / EN-DC gating & live carrier bands/bandwidths, active PDN links, provisioned APNs, and sanitized IMS/IWLAN/radio events) for preview, clipboard copy, `.txt` export, or opening the GitHub Issue form in your browser (GDPR-compliant: zero automatic upload or URL telemetry; phone numbers, IMSI, ICCID, IMEI/EID, custom domains, IP, and cell IDs are redacted locally).
- **Check for updates** *(footer button)* — Queries GitHub Releases over HTTPS strictly on tap (zero background network traffic) and opens the release page when a newer version is available.

---

### Troubleshooting (FAQ)

<details>
<summary><b>1. Status displays "IMS: Not registered" after tapping Apply. What should I check?</b></summary>

1. Verify with your carrier that **VoLTE is active on your subscriber account**. Many carriers require one-time activation in their app, via USSD, or through customer support.
2. Verify that the device connects to **4G (LTE) or 5G**. Tap **SIM Settings → Preferred network type** and ensure 4G or 5G is allowed.
3. If your carrier does not support Wi-Fi Calling, clear **VoWiFi (Wi-Fi calls and icon)** and tap **Apply** again.
4. Set **Airplane mode** to **ON** for 5–10 seconds, then set it to **OFF** to force network re-attachment.
5. Replace legacy SIM cards (older than 7–10 years without USIM/ISIM support) at your carrier store.
</details>

<details>
<summary><b>2. Do settings persist after a device restart without Wi-Fi?</b></summary>

- **All carrier APNs (`Internet`, `IMS`, `MMS`, `XCAP`) and basic VoLTE on Pixel 6–10 (`ShannonImsService`) persist across restarts** without Wi-Fi (`telephony.db`).
- **On Android 12–15 and Android 16 (before QPR2):** All settings persist permanently (`[persistent]` in the log).
- **On Android 16 QPR2+ and Android 17+:** Session `CarrierConfig` features (**VoLTE on Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **Samsung S26 IMS User-Agent**, **Cross-SIM**, **ViLTE**, and **LTE+ / 5G+ icons**) reset at power-off. Keep the app installed with **Apply automatically after startup** selected so it restores these features over trusted Wi-Fi.
</details>

<details>
<summary><b>3. Local ADB Channel displays "Not connected" after previous pairing. Do I need to pair again?</b></summary>

**No.** The pairing key remains saved on the device. Perform these checks:
1. Connect the device to a Wi-Fi network where **Always allow on this network** was approved, then tap **Check**.
2. If Android disabled Wireless debugging after a restart, tapping **Check** on a trusted Wi-Fi network starts Wireless debugging automatically.
3. Repeat 6-digit pairing only if you tapped **Forget all devices** in Wireless debugging or reinstalled the app.
</details>

<details>
<summary><b>4. Status displays "IMS: Registered" and VoLTE works, but Wi-Fi Calling does not start.</b></summary>

1. Tap **SIM Settings** → **Wi-Fi calling**.
2. Set **Use Wi-Fi calling** to **ON** and select **Call over Wi-Fi** as the calling preference.
3. To test VoWiFi immediately, enable **Airplane mode**, enable **Wi-Fi**, and place a call.
</details>

<details>
<summary><b>5. Does this app affect Google Wallet, banking apps, or Android OTA updates?</b></summary>

**No.** The app does not require Root or bootloader unlock, does not modify the `/system` partition, and makes zero background external network connections (ADB communication uses local loopback `127.0.0.1`; external requests run only when you tap **Test (204)** or **Check for updates**). Google Play Integrity, Google Wallet, banking apps, and OTA system updates operate normally. After a system OTA update, **Apply automatically after startup** restores settings over Wi-Fi automatically (or open the app and tap **Apply**).
</details>

<details>
<summary><b>6. How do I restore factory default settings?</b></summary>

1. Open the app while **Local ADB Channel** displays **Connected** (or **Standby**) and tap **Reset** on the SIM card panel.
2. Alternatively, uninstall the app, restart the device, and select **Reset to default** in **Settings → Network & internet → SIMs → Access Point Names**.
</details>

---

### Technical Architecture: Preventing 30-Minute 3G Lockouts with `ims` APN Bitmasks

1. **Cause of 30-minute VoLTE lockouts after 3G fallback:**
   - Default Pixel `CarrierSettings` (`others.pb`) omit a `type="ims"` APN for uncertified carriers. Manually created APNs in Android Settings keep radio bitmasks at `0` (all networks allowed, including 2G and 3G).
   - When `CarrierConfig` enables VoLTE without a restricted `ims` APN, Android `DataProfileManager` creates a `DEFAULT IMS` profile with bitmask `0`, permitting **2G (`GPRS/EDGE`) and 3G (`UMTS/HSPA+`)**.
   - When the device enters **3G** coverage (elevator, subway, underground garage), Android requests an `IMS PDN` over 3G. Because 3G nodes do not route IMS voice, the network returns an empty proxy list: **`P-CSCF = []` (`invalid P-CSCF address`)**.
   - On Tensor Pixels, `ShannonImsService` enforces **`BLOCK_PDN_BY_INVALID_PCSCF = 1`** for **`1,800,000 ms` (30 minutes of active CPU uptime, or 30–90 minutes with the screen off)**. Both VoLTE and VoWiFi remain blocked even after 4G/5G or Wi-Fi returns.

2. **Prevention via `ApnProvisioner` radio bitmasks:**
   When writing the persistent `ims` APN to `content://telephony/carriers`, `ApnProvisioner` sets three synchronized bitmask columns (`network_type_bitmask`, `lingering_network_type_bitmask`, and legacy RIL `bearer_bitmask`) that **exclude all 2G and 3G radio types**:
   - **`LTE_WIFI`** (VoLTE and VoWiFi):
     - `network_type_bitmask = 659456` (`LTE 4096 | IWLAN 131072 | NR 524288`)
     - `bearer_bitmask = 663552` (`RIL_LTE 8192 | IWLAN 131072 | NR 524288`)
   - **`LTE_ONLY`** (VoLTE only, without VoWiFi `ePDG`):
     - `network_type_bitmask = 528384` (`LTE 4096 | NR 524288` — excludes `IWLAN` to prevent failed `ePDG` IKEv2 retries)
     - `bearer_bitmask = 532480` (`RIL_LTE 8192 | NR 524288`)
   - **`WIFI_ONLY`**:
     - `network_type_bitmask = 131072` / `bearer_bitmask = 131072` (`IWLAN` only)

   When the device enters 3G or 2G, Android disconnects the `ims` PDN cleanly without requesting a 3G `P-CSCF` and re-registers VoLTE within 1–2 seconds after returning to 4G or 5G.

3. **Protection during `4G → 3G` network changes on wildcard-APN carriers (`ShannonImsService`):**
   If the signal changes from 4G to 3G during an LTE `ims` connection request, a wildcard-APN 3G gateway can return `P-CSCF = []`. This empty response can reach `ShannonImsService` before Android disconnects the 3G session (`RAT_NOT_ALLOWED`). For uncertified SIMs on Pixel 6–10 (`ImsStack.SHANNON`), `Config` sets `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. It also sets `vendor.ims.carrier_timer_timeout_for_blocking_pdn_by_invalid_pcscf_msec_int` to the Samsung S26 `reg_retry_base_time` value (`30,000 ms` default, not `1,800,000 ms`).

---

### Implementation Overview and Building from Source

- Embeds a Java/Kotlin ADB-over-TLS + SPAKE2 client (`kadb` + `BouncyCastle`) that connects to `127.0.0.1` Wireless debugging. Executes `ShellApplier` (`app_process` on Android 12–13, with temporary `CarrierPrivileges` APN elevation on Android 12) or `VolteInstrumentation` (`--no-hidden-api-checks --no-restart` on Android 14–17+).
- Acquires shell permissions via `UiAutomation` with `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES | FLAG_DONT_USE_ACCESSIBILITY` (preserving active Accessibility services). Grants `WRITE_SECURE_SETTINGS` for automatic `adb_wifi_enabled` control, updates `content://telephony/carriers` and `siminfo` opt-in columns, overrides `CarrierConfigManager`, and queries live state via `ImsQueryTool` (`ICarrierConfigLoader` + `ImsMmTelManager`).
- Builds without Gradle via `./build.sh` (`aapt2 → javac → r8 → zipalign → apksigner`) and `.github/workflows/build.yml`:

```sh
./build.sh    # generates pixel-ims-apn-tuner.apk
```

#### Updating the Carrier Database (`generate-carrier-db.py`)

`res/raw/carrier_db.json` is pre-built in the repository. Firmware files are not required to build the APK. To regenerate `carrier_db.json` from newer firmware releases with [`generate-carrier-db.py`](./generate-carrier-db.py) (standard Python 3, zero external packages):

<details>
<summary><b>Required Input Files and Extraction Steps</b></summary>

1. **Google Pixel files** (`./firmware/pixel/CarrierSettings/`):
   - Required files: `carrier_list.pb`, `others.pb`, and all `*.pb` carrier protobufs.
   - **Method A — Pull from a Google Pixel via USB ADB (no Root required):**
     ```sh
     mkdir -p firmware/pixel
     adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings
     ```
   - **Method B — Extract from a Google Pixel Factory or OTA image:**
     Download a Pixel image from [developers.google.com/android/images](https://developers.google.com/android/images), unpack `product.img` (`payload-dumper-go` + `fsck.erofs --extract=...` or `7z`), and copy `etc/CarrierSettings/` to `firmware/pixel/CarrierSettings/`.

2. **Samsung One UI (Exynos / Shannon modem) files** (`./firmware/samsung/`):
   - Required files: `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json`, and `apns-conf.xml` (plus optional `ts32profileupdate.json`, `epdg_apns_conf.xml`, and `build.prop`).
   - **Method A — Pull from an Exynos/Shannon Samsung Galaxy device (S24 / S25 / S26 `B` model, no Root required):**
     ```sh
     mkdir -p firmware/samsung
     adb pull /system/etc/apns-conf.xml firmware/samsung/
     adb pull /system/etc/epdg_apns_conf.xml firmware/samsung/
     adb pull /system/build.prop firmware/samsung/
     adb pull /system/priv-app/imsservice/imsservice.apk /tmp/imsservice.apk
     unzip -j /tmp/imsservice.apk "res/raw/mnomap.json" "res/raw/imsswitch.json" "res/raw/imsprofile.json" "res/raw/globalsettings.json" -d firmware/samsung/
     ```
   - **Method B — Extract from an official Samsung firmware archive:**
     Download an Exynos/Shannon firmware archive (for example, `SM-S942B` `EUX`) via `Bifrost` or `samloader`. Unpack `AP_*.tar.md5` → `lz4 -d super.img.lz4 super.img` → `lpunpack` `system.img`, and extract `system/etc/apns-conf.xml`, `system/etc/epdg_apns_conf.xml`, `system/build.prop`, and `res/raw/{mnomap,imsswitch,imsprofile,globalsettings}.json` from `system/priv-app/imsservice/imsservice.apk`.

3. **Generate the database and rebuild the APK:**
   ```sh
   ./generate-carrier-db.py --update   # writes res/raw/carrier_db.json
   ./build.sh                          # builds pixel-ims-apn-tuner.apk
   ```
   > **Warning:** Raw firmware files in `./firmware/` are proprietary to Google and Samsung. Keep them local only (`./firmware/` is excluded via `.gitignore`).
</details>

---

### Acknowledgments and Credits

**Original engineering in this project:** Automatic provisioning of persistent **IMS carrier APNs** (`Internet`, `IMS` with 3G `invalid P-CSCF` lockout prevention, `MMS`, `XCAP`) and construction of `CARRIER_DB` by cross-referencing Google Pixel `CarrierSettings` against Samsung Galaxy S26 Shannon firmware are original designs and implementations of this project.

For the local ADB channel and `CarrierConfig` override mechanisms, this project builds on open-source work from:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Standalone loopback Wireless debugging + `UiAutomation` architecture and Gradle-free `build.sh` pipeline.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Pixel VoLTE `CarrierConfig` patching, `ims.ims_user_agent_string` override concept, non-disruptive `UiAutomation` Accessibility flags, and Dual-SIM IMS support.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — Privileged `Instrumentation` (`--no-restart`), Android 14–17 MMTEL/Entitlement bypass keys, and runtime permission self-granting.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Automatic Wireless debugging activation (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), Wi-Fi-bound `JobScheduler` startup re-apply, Android 12–13 detached execution, and live `ICarrierConfigLoader` inspection.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — `--no-hidden-api-checks` flag, ViLTE option, per-SIM system settings shortcut, and multi-SIM apply workflow.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Embedded ADB-over-TLS / SPAKE2 client and hidden Android API access.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) & **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Open-market **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** specification (`Table 6a Test Profiles`) and global VoLTE fallback reference.

---

## License

[MIT](./LICENSE) — based on [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
