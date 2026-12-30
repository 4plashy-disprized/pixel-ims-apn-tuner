# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [**Filipino**](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Nagko-configure ng mga permanenteng carrier APN at nag-e-enable ng VoLTE, VoWiFi, VoNR, at 5G NSA/SA sa Google Pixel 6–11 at mga compatible na Android 12–17+ device (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS, at LineageOS). Hindi kailangan ng Root, PC, o external na Shizuku app.**

📦 I-download: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Mga Screenshot

<p align="center">
  <img src="./screenshots/fil.png" alt="Pixel IMS &amp; APN Tuner — IMS: Nakarehistro (VoWiFi)" width="320">
</p>

---

### Pangkalahatang-ideya ng Problema

Sa mga Google Pixel device, naka-enable lang bilang default ang VoLTE, Wi-Fi Calling (VoWiFi), at 5G para sa mga carrier sa listahan ng sertipikasyon ng Google. Kapag gumamit ng SIM card mula sa hindi sertipikadong carrier (tulad ng Smart, Globe, DITO, GOMO, TNT, TM sa Pilipinas o iba pang rehiyon), lumilitaw ang mga limitasyong ito:

- **Lumilipat sa 3G o 2G ang mga tawag**, o nabibigo sa mga lugar na wala nang 3G. Napuputol ang mobile data habang tumatawag.
- **Hindi lumalabas ang mga switch para sa VoLTE, Wi-Fi Calling (VoWiFi), at 5G** sa settings ng SIM.
- **Nagla-lock nang 30 minuto ang VoLTE matapos panandaliang lumipat sa 3G** (elevator o basement) dahil sa `invalid P-CSCF` error sa default APN. Kapag walang `ims`, `xcap`, at `mms` APN, hindi gumagana ang MMS, call forwarding, at VoWiFi.
- **Tinatanggihan ng ilang carrier ang SIP `User-Agent` header** ng hindi sertipikadong Google Pixel, kahit sumusunod sa 3GPP IMS standard ang modem ng Pixel 6–10 (Samsung Shannon) at Pixel 11 (MediaTek M90 / AOSP `ImsStack`).

Inaayos ng **Pixel IMS & APN Tuner** ang mga limitasyong ito sa isang standalone na app (~800 KB):
- **Built-in na database ng carrier (`1,902` profile: `964` MNO + `938` MVNO; `877` sa Pixel ayon sa `SPN`, `GID1`, o `IMSI`):** Kinuha mula sa firmware ng **Samsung Galaxy S26** at GSMA TS.32 (`ts32profileupdate.json`) updates. Nagsusulat ng permanenteng **Internet, IMS, MMS, at XCAP APN** na may radio bitmask laban sa 3G lockout.
- **Kumpletong IMS signaling parameters:** Nagse-set ng carrier `XCAP` at `BSF` (GBA) servers at ports, `ISIM`/`USIM` fallback, 3-way VoLTE conference URIs, SMS at USSD sa IMS, `RTP`/`RTCP` call-hold protection, `SIP`/`IPsec`/`GRUU`/`5G NR` emergency/`single-SA ePDG` (Pixel 11), at SIP `reg_expires` timers.
- **Pag-activate ng IMS at 5G features:** Binubuksan ang VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE, at Cross-SIM Backup Calling. Maaaring ilapat ang **Samsung S26 IMS User-Agent** (`75` MNO at `57` MVNO templates).
- **Buong integridad ng system:** Gumagana nang lokal nang walang Root, walang bootloader unlock, walang PC, at walang Shizuku. Normal na gumagana ang GCash, Maya, banking apps, Google Wallet, at Android OTA updates.

---

### Mabilis na Pagsisimula

#### Paraan 1. Paunang Pag-setup (Isang Beses)

1. Ikonekta ang device sa isang Wi-Fi network (bahay, opisina, o mobile hotspot).
   > **Paalala:** Kailangan lang ang Wi-Fi para buksan ang Wireless debugging. Pagkatapos mailapat ang settings, gumagana ang VoLTE at 5G sa mobile data nang walang Wi-Fi.
2. Buksan ang **Settings → About phone** at i-tap ang **Build number** nang 7 beses para buksan ang **Developer options**.
3. Buksan ang **Settings → System → Developer options → Wireless debugging** at i-enable ito.
4. Piliin ang **«Always allow on this network»** sa system prompt at i-tap ang **Allow**.
   > **Paalala sa OEM:** Sa **Xiaomi MIUI / HyperOS**, i-enable din ang **«USB debugging (Security settings)»**. Sa **ColorOS / OxygenOS / Realme UI**, i-enable ang **«Disable permission monitoring»**.
5. Buksan ang **Pixel IMS & APN Tuner** at ibigay ang hinihinging pahintulot (Phone, Notifications, at Local network / Nearby devices sa Android 17+).
6. I-tap ang **«Simulan ang pag-pair»** sa card na **Lokal na ADB Channel**. Magpapakita ito ng notification at bubuksan ang **Wireless debugging**.
7. I-tap ang **«Pair device with pairing code»**. Panatilihing bukas ang dialog ng 6-digit code.
8. Buksan ang notification panel, i-tap ang **«Ilagay ang code»**, ilagay ang 6-digit code, at i-tap ang Send.
9. Bumalik sa app at tiyaking ipinapakita ng **Lokal na ADB Channel** ang **«Nakakonekta — handa nang maglapat ng mga setting»**.

#### Paraan 2. Karaniwang Paggamit

1. Suriin ang panel ng SIM card. Awtomatikong nakapili ang mga inirerekomendang feature para sa iyong carrier.
2. I-tap ang **«Ilapat»** (o **«Ilapat sa lahat ng SIM»** sa Dual-SIM device).
3. Maghintay nang 3–5 segundo at tiyaking lumalabas ang **«IMS: Nakarehistro»** at **«Mga aktibong feature: VoLTE, …»**.
4. Kung nag-enable ng **VoWiFi**, i-tap ang **«Setting ng SIM»** → **Wi-Fi calling**, i-enable ang switch, at piliin ang gustong calling mode.

---

### Sanggunian ng mga Indicator, Opsyon, at Button

#### Mga Indicator sa SIM Card

- **`Profile ng carrier: <Pangalan> (<MCCMNC>) · <Mode> / <Flags>`** — Tumugma ang SIM card sa database ng 1,902 profile (`964` MNO + `938` MVNO; `877` sa Pixel):
  - `LTE_WIFI`: Suportado ang VoLTE at VoWiFi.
  - `LTE_ONLY`: VoLTE lang ang suportado.
  - `EVS`: Suportado ang 3GPP EVS (HD+ Voice).
  - `USSI`: Suportado ang USSD code sa IMS.
  - `ePDG`: May kasamang Samsung S26 `Iwlan` / `ePDG` IKEv2 parameters.
  - `MVNO`: Virtual operator ayon sa `SPN`, `GID1`, o `IMSI`.
- **`Carrier na sertipikado ng Google (factory Pixel profile)`** — May opisyal nang Google `CarrierSettings` profile ang carrier sa Pixel. Naka-lock sa `(profile ng system)` ang mga factory feature. Naka-disable ang Samsung S26 User-Agent at pagsusulat ng APN. Ang mga kulang na feature (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) ay maaaring piliin sa pamamagitan ng tiyak na delta override nang hindi binabago ang factory ePDG, XCAP, codec, o MTU settings.
- **`Karaniwang GSMA Profile #4 / #6 (pinananatili ang factory Internet APN)`** — Wala ang carrier sa database at hindi sertipikado ng Google. Inilalapat ang **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4 (VoLTE) / #6 (VoWiFi)** ([sanggunian](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, `ISIM`/`USIM` fallback, 18h `Iwlan` rekey, at NAT-T/DPD timers), pinananatili ang kasalukuyang Internet/MMS APN, at binubuksan ang opsyong **Karaniwang 3GPP "ims" APN**.
- **`IMS: Nakarehistro (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: Hindi nakarehistro`** — Ipinapakita nang live ang estado ng koneksyon sa voice server ng carrier at ang aktibong radio technology.
- **`Mga aktibong feature: ...`** — Binabasa nang direkta ang mga aktibong flag mula sa `CarrierConfigLoader` (hal. `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Mga naka-lock na checkbox na may `(profile ng system)`** — Pinoprotektahan ang mga factory feature laban sa hindi sinasadyang pag-disable.

#### Mga Pangunahing Opsyon sa SIM

| Opsyon | Gamit |
| :--- | :--- |
| **VoLTE (4G na tawag)** | Nagbibigay ng HD voice calls sa 4G LTE nang hindi lumilipat sa 3G/2G at pinananatiling bukas ang mobile data habang tumatawag. Inirerekomenda sa lahat ng LTE network. |
| **VoWiFi (tawag sa Wi-Fi at icon)** | Nagbibigay-daan sa tawag at SMS sa Wi-Fi kapag mahina o walang cellular signal. Nagtatakda ng **Call over Wi-Fi** bilang default habang pinananatili ang manu-manong pinili sa SIM settings, at naglalapat ng **`Iwlan` / `ePDG` IKEv2 parameters** (`214` profile mula sa `epdg_apns_conf.xml` ng Samsung S26: custom ePDG FQDN/IP, `DEVICE_IDENTITY` IMEI, `MODP 3072/4096` DH groups, Child SA PFS, at IKE/ESP rekey timers) kapag hindi sertipikado ng Google ang VoWiFi. |
| **VoNR (5G na tawag)** | Pinananatili ang tawag direkta sa 5G NR nang hindi bumabalik sa 4G LTE. |
| **5G NSA/SA at mga bar ng NR signal** | Nag-e-enable ng **5G NSA at 5G SA** (`[1, 2]`), nagbubukas ng NR network bitmasks (`USER` / `CARRIER`) at `EN-DC`, pumipigil sa IMS stack na patayin ang 5G SA kapag walang VoNR (`ims.sa_disable_policy_int = 0`), at nagtutugma ng **5G NR signal bars (`SS-RSRP`)** sa karaniwang 4G LTE scale (`[-128, -118, -108, -98]` dBm). |
| **Mga APN ng carrier (Internet, IMS, MMS, XCAP · 1902)** | Nagsusulat ng beripikadong Samsung S26 APN (`Internet`, `MMS`, `IMS` na may 4G/5G/IWLAN masks, at `XCAP`), kasama ang naka-sync na L3 **`MTU` (`mtu`, `mtu_v4`, `mtu_v6`)** sa Android 13–17. **Permanenteng naka-save kahit mag-restart.** |
| **Karaniwang 3GPP "ims" APN (IPv4v6, 4G/5G/Wi-Fi)** | Lumalabas lang para sa hindi kilalang carrier sa GSMA profile. Gumagawa ng standard `ims` APN nang hindi ginagalaw ang Internet o MMS APN. |

#### Mga Advanced na Opsyon (`Advanced ▸`)

| Opsyon | Gamit |
| :--- | :--- |
| **Samsung S26 IMS User-Agent** | Nagtatakda ng SIP `User-Agent` header ng sertipikadong **Samsung Galaxy S26** (`75` MNO at `57` MVNO templates kasama ang default S26 profile). Inaayos ang pagtanggi ng network sa hindi sertipikadong Pixel. Awtomatikong nakapili lang kung may partikular na `User-Agent` ang carrier sa database. |
| **EVS audio codec (HD+ Voice)** | Kino-configure ang **3GPP EVS (`nb-swb` hanggang 32 kHz, `5.9–24.4 kbps`)** mula sa `imsprofile.json` + `ts32profileupdate.json` ng Samsung S26 sa **Pixel 6–10 (`ShannonImsService`)** at **Pixel 11 (`com.android.imsstack` / MediaTek M90)** na may `AMR-WB` / `AMR-NB` fallback, **SIP `UDP → TCP` MTU (`mss_size`, hanggang `1200` bytes sa VoWiFi)**, **`RTP`/`RTCP` at Call-Hold protection**, **`SIP`/`IPsec`/ciphers/`GRUU`** (Pixel 11), at **SIP timers (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Awtomatikong nakapili sa `417` EVS profile (`302` MNO + `115` MVNO). |
| **ViLTE (4G/5G video call)** | Nagbubukas ng built-in na video call sa Phone app gamit ang mobile network. Nagtatakda ng 3GPP CVO video orientation (`urn:3gpp:video-orientation`) at regular na H.264 keyframe sa Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi sa roaming** | Pinapayagang gumana ang Wi-Fi Calling sa international roaming at binubuksan ang roaming mode selector. |
| **Mga setting ng tawag sa IMS (UT / XCAP)** | Para ma-configure ang Call Forwarding, Call Waiting, at Call Barring sa 4G, 5G, at Wi-Fi (`XCAP`) nang hindi lumilipat sa 2G/3G (carrier `XCAP`/`BSF` servers at ports, 3-way VoLTE conference URI, at SMS sa IMS). |
| **Mga USSD code sa IMS (3G fallback)** | Nagpapadala ng USSD code sa 4G, 5G, at VoWiFi (`USSD_OVER_IMS_PREFERRED`) na may awtomatikong 3G/2G fallback kapag walang IMS. |
| **Backup na tawag gamit ang pangalawang SIM (Cross-SIM)** | Sa Dual-SIM device, ipinapadaan ang tawag at SMS ng walang signal na SIM sa mobile data ng pangalawang SIM. |
| **LTE+ / 4G+ carrier aggregation at icon** | Tinatanggal ang nakatagong bandwidth threshold ng Pixel para lumabas ang `LTE+` / `4G+` kapag may Carrier Aggregation at binubuksan ang `LTE_CA_ENABLEMENT` (`12300`) node sa Tensor Pixels (Pixel 6–10). |
| **4G / 4G+ icon (sa halip na LTE)** | Nagpapakita ng `4G` / `4G+` sa halip na `LTE` sa status bar (`show_4g_for_lte_data_icon_bool = true`). |
| **5G+ icon (Sub-6 NR Advanced)** | Kino-configure ang AOSP `NetworkTypeController` (`5g_icon_configuration_string`, mga Sub-6 `NgranBands`, `>= 40 MHz` NR bandwidth threshold, 5G SA icon support, `PCO` bypass, at `RRC_IDLE` ratcheting) para lumabas ang `5G+` sa wideband Sub-6 (`n41`/`n77`/`n78`/`n79`) at 5G NR-CA. |
| **Mode ng Wi-Fi Calling** | Direktang itinatakda ang `ImsMmTelManager` preference (**Default**, **Unahin ang Wi-Fi**, **Unahin ang mobile network**, o **Wi-Fi lang**). |
| **Pangalan ng carrier sa screen** | Nagtatakda ng custom na pangalan ng network (`carrier_name_string`) sa status bar at lock screen (kapaki-pakinabang sa MVNO at travel eSIM). |
| **I-unlock ang manu-manong pag-edit ng APN** | Binubuksan ang manu-manong pagdagdag at pag-edit ng APN sa Android settings. |

#### Mga Action Button at Card na «Mga Opsyon»

- **«Ilapat»** — Isinusulat ang napiling configuration sa SIM at nire-restart ang IMS registration.
- **«I-reset»** — Binubura ang mga override ng SIM at ibinabalik ang factory APN at default profile.
- **«Setting ng SIM»** — Direktang binubuksan ang Android settings screen ng SIM.
- **«Ilapat sa lahat ng SIM»** *(kapag dalawang SIM ang aktibo)* — Sine-setup nang sunod-sunod ang lahat ng aktibong SIM.
- **«Awtomatikong ilapat pagkabukas»** *(sa **Mga Opsyon**)* — Inirerekomenda sa Android 16 QPR2+ at Android 17+. Nananatili sa `telephony.db` ang **mga APN** (at **basic VoLTE sa Pixel 6–10**), habang nare-reset pagka-off ang mga session value ng `CarrierConfig` (**VoLTE sa Pixel 11+**, **VoWiFi**, **5G / VoNR**, **S26 User-Agent**, **Cross-SIM**). Kapag napili, ibinabalik ng app ang configuration sa Wi-Fi pagkatapos mag-restart, mag-update ng system OTA o app, magpalit ng SIM / eSIM, o kapag na-reset mula sa labas ang `CarrierConfig` (tulad ng paglabas sa `*#*#4636#*#*`). Kusang sinisimulan nito ang Wireless debugging kung nakahinto, at nililinis ang override ng slot kapag naglagay ng ibang SIM.
- **«I-disable ang Wireless debugging kapag idle»** *(sa **Mga Opsyon**, naka-off bilang default)* — Nagtatakda ng `adb_wifi_enabled = 0` paglabas sa app, pagkalipas ng 60 s na idle, at pagkatapos ng background apply para makatipid ng baterya at maalis ang persistent na notification. Kailangan ang **«Always allow on this network»**. Sa Android 12–17, kusang nagsisimula ang debugging kapag na-tap mo ang **«Ilapat»** (**«Standby — Nakahinto ang Wireless debugging (kusang magsisimula sa Ilapat)»**). Sa Android 18+, pinipigilan ng Android ang kusang pagsisimula (`MANAGE_DEBUGGING`). Ihihinto pa rin ng app ang debugging sa pamamagitan ng ADB shell paglabas at pagkatapos ng background apply. Buksan nang mano-mano ang Wireless debugging bago ang susunod na Ilapat o pagkatapos mag-restart.
- **«Pagsusuri ng Internet (Captive Portal)»** *(napapalawak na card)* — Nagko-configure ng mga global na `captive_portal_http_url` at `captive_portal_https_url` (`generate_204`) server sa `Settings.Global` na may Global preset (**Google**, **Cloudflare**, **GrapheneOS**), China / OEM preset (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), average na latency check sa maraming request na **«Subukan (204)»**, at pagtukoy ng `NetworkStack` overlay. Nananatili pagkatapos mag-restart.
- **«Diagnostics»** *(button sa **«Log»** card)* — Gumagawa ng lokal na ulat sa pag-troubleshoot na may awtomatikong health check (mga salungat na IMS app, naka-disable na system package, paghahambing ng UI laban sa aktibong `CarrierConfig`, `siminfo` / MMTel switch, 5G NR / EN-DC gating at aktibong band, aktibong PDN link, listahan ng APN, at nalinis na IMS/IWLAN/radio event) para i-preview, kopyahin, ibahagi bilang `.txt`, o buksan ang form ng GitHub Issues sa browser (sumusunod sa GDPR: walang awtomatikong upload; lokal na itinatago ang numero ng telepono, IMSI, ICCID, IMEI/EID, pribadong domain, IP, at cell ID).
- **«Maghanap ng update»** *(button sa ibaba)* — Sinusuri ang GitHub Releases sa pamamagitan ng HTTPS kapag na-tap lang (walang background na network traffic) at binubuksan ang pahina ng download kapag may bagong bersyon.

---

### Pag-troubleshoot (FAQ)

<details>
<summary><b>1. Pagkatapos i-tap ang «Ilapat», «IMS: Hindi nakarehistro» pa rin ang nakalagay. Ano ang susuriin?</b></summary>

1. Tiyaking **naka-activate ang VoLTE sa iyong account/SIM sa carrier**.
2. Tiyaking nakakonekta sa **4G (LTE) o 5G** ang telepono.
3. Kung walang VoWiFi ang carrier, alisin ang check sa **VoWiFi (tawag sa Wi-Fi at icon)** at i-tap muli ang **«Ilapat»**.
4. I-on ang **Airplane mode** nang 5–10 segundo at i-off muli.
</details>

<details>
<summary><b>2. Nananatili ba ang settings pagka-restart ng telepono nang walang Wi-Fi?</b></summary>

- **Nananatili ang lahat ng APN (`Internet`, `IMS`, `MMS`, `XCAP`) at basic VoLTE sa Pixel 6–10 (`ShannonImsService`) pagka-restart** kahit walang Wi-Fi (`telephony.db`).
- **Sa Android 12–15 at Android 16 bago ang QPR2:** Permanente ang buong configuration (`[persistent]`).
- **Sa Android 16 QPR2+ at Android 17+:** Nare-reset pagka-off ang mga session feature ng `CarrierConfig` (**VoLTE sa Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **S26 User-Agent**, **Cross-SIM**, **ViLTE**, **LTE+ / 5G+ icon**). Panatilihing naka-install ang app at naka-check ang **«Awtomatikong ilapat pagkabukas»** para maibalik ang mga ito sa pinagkakatiwalaang Wi-Fi.
</details>

<details>
<summary><b>3. «Hindi nakakonekta» ang nakalagay sa «Lokal na ADB Channel» kahit nag-pair na dati. Kailangan bang mag-pair muli?</b></summary>

**Hindi.** Kumonekta lang sa pinagkakatiwalaang Wi-Fi at i-tap ang **«Suriin»** — kusang sisimulan ng app ang Wireless debugging kung huminto ito pagka-restart.
</details>

<details>
<summary><b>4. «IMS: Nakarehistro» na, pero ayaw gumana ng Wi-Fi Calling (VoWiFi).</b></summary>

I-tap ang **«Setting ng SIM»** → **Wi-Fi calling**, i-ON ang switch, at piliin ang **«Call over Wi-Fi»**. Para subukan, i-on ang Airplane mode, buksan ang Wi-Fi, at tumawag.
</details>

<details>
<summary><b>5. Nakakaapekto ba ito sa GCash, Maya, banking apps, Google Wallet, o OTA updates?</b></summary>

**Hindi.** Walang Root, walang bootloader unlock, walang binabago sa `/system`, at walang background na koneksyon sa internet (lokal sa `127.0.0.1` ang ADB; tumatakbo lang ang external na request kapag na-tap ang **«Subukan (204)»** o **«Maghanap ng update»**). Normal na gagana ang lahat ng bangko, e-wallet, at OTA updates.
</details>

<details>
<summary><b>6. Paano ibabalik ang default na factory settings?</b></summary>

I-tap ang **«I-reset»** sa panel ng SIM habang nakakonekta (o nasa standby) ang ADB channel, o i-uninstall ang app, i-restart ang device, at piliin ang **Reset to default** sa APN settings ng Android.
</details>

---

### Arkitekturang Teknikal: Pagpigil sa 30-Minutong Lockout sa 3G Gamit ang `ims` APN Bitmasks

Kung walang nakalaang `ims` APN (o manu-manong ginawa na may bitmask `0` = lahat ng network kasama ang 2G/3G), kapag panandaliang lumipat sa **3G** (elevator, basement), humihingi ang Android ng `IMS PDN` sa 3G, nakakatanggap ng bakanteng `P-CSCF = []`, at pinapagana ng `ShannonImsService` ang `BLOCK_PDN_BY_INVALID_PCSCF = 1` na nagla-lock sa VoLTE at VoWiFi nang **30–90 minuto**. Isinusulat ng `ApnProvisioner` ang `ims` APN na may bitmask na nag-aalis ng 2G/3G (`network_type_bitmask` at `lingering_network_type_bitmask` = `659456` para sa `LTE|IWLAN|NR` o `528384` para sa `LTE|NR`, `bearer_bitmask` = `663552` o `532480`), kaya maayos itong nadidiskonekta sa 3G at agad nagrerehistro muli sa loob ng 1–2 segundo pagbalik ng 4G/5G. Kung magbago ang signal mula 4G tungong 3G habang humihingi ng koneksyong LTE `ims`, maaaring magbalik ng `P-CSCF = []` ang 3G gateway na may wildcard-APN bago idiskonekta ang sesyong 3G (`RAT_NOT_ALLOWED`). Para sa mga SIM na hindi sertipikado ng Google sa Pixel 6–10 (`ImsStack.SHANNON`), itinatakda ng `Config` ang `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. Itinatakda rin nito ang block timer sa halagang `reg_retry_base_time` ng Samsung S26 (`30,000 ms` default, hindi `1,800,000 ms`).

---

### Pag-build mula sa Source Code

```sh
./build.sh    # gagawa ng pixel-ims-apn-tuner.apk
```

#### Pag-update ng Carrier Database (`generate-carrier-db.py`)

Kasama na ang `res/raw/carrier_db.json` sa repository. Para muling buuin gamit ang [`generate-carrier-db.py`](./generate-carrier-db.py) (standard Python 3):

<details>
<summary><b>Mga Kailangang File at Paano Kunin</b></summary>

1. **Google Pixel** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb`, at `*.pb` — kunin via ADB nang walang Root mula sa Pixel (`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`) o i-extract ang `product.img` mula sa opisyal na Pixel Factory Image ([developers.google.com/android/images](https://developers.google.com/android/images)).
2. **Samsung One UI na may Exynos/Shannon modem** (`./firmware/samsung/`): `apns-conf.xml`, `ts32profileupdate.json`, `epdg_apns_conf.xml` at `build.prop` (opsyonal), at `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` (mula sa `res/raw/` ng `/system/priv-app/imsservice/imsservice.apk`) — via `adb pull` nang walang Root mula sa Exynos Galaxy (S24/S25/S26 `B` model) o mula sa opisyal na Samsung firmware (`SM-S942B` gamit ang `Bifrost` / `samloader`).
3. **Patakbuhin:** `./generate-carrier-db.py --update && ./build.sh` *(nakabukod sa `.gitignore` ang `./firmware/` — panatilihing lokal lang ang firmware files).*
</details>

---

### Pasasalamat at mga Sangguniang Proyekto

**Orihinal na disenyo ng proyektong ito:** Ang awtomatikong paglalagay ng permanenteng **IMS carrier APNs** (`Internet`, `IMS` na may proteksyon laban sa `invalid P-CSCF` 3G lockout, `MMS`, `XCAP`) at ang pagbuo ng `CARRIER_DB` sa pamamagitan ng pag-cross-reference ng database ng Google Pixel at ng Samsung Galaxy S26 firmware (parehong Shannon modem family) ay orihinal na disenyo at implementasyon ng proyektong ito.

Para sa local ADB channel at `CarrierConfig` mechanics, nakabatay rin ang proyektong ito sa mga open-source na gawa mula sa:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Standalone loopback Wireless debugging + `UiAutomation` architecture at `build.sh` nang walang Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Pixel `CarrierConfig` patching, `ims.ims_user_agent_string` override, ligtas na `UiAutomation` Accessibility flags, at Dual-SIM support.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — Privileged `Instrumentation` (`--no-restart`), Android 14–17 MMTEL/Entitlement bypass keys, at auto-grant ng permissions.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Awtomatikong pagsisimula ng Wireless debugging (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), Wi-Fi-bound `JobScheduler` sa startup, detached execution sa Android 12–13, at `ICarrierConfigLoader` inspection.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — `--no-hidden-api-checks` flag, ViLTE option, shortcut sa SIM settings, at pag-apply sa lahat ng SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Built-in ADB-over-TLS / SPAKE2 client at hidden Android API access.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) & **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Opisyal na ispesipikasyon ng **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) at sanggunian sa pandaigdigang VoLTE fallback.

---

## Lisensya

[MIT](./LICENSE) — hango sa [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
