# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [**Bahasa Melayu**](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Mengkonfigurasi APN rangkaian kekal dan mendayakan VoLTE, VoWiFi, VoNR, serta 5G NSA/SA pada Google Pixel 6–11 dan peranti Android 12–17+ yang serasi (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS, dan LineageOS). Tiada akses Root, PC, atau aplikasi luaran (Shizuku) diperlukan.**

📦 Muat turun: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Tangkap Layar

<p align="center">
  <img src="./screenshots/ms.png" alt="Pixel IMS &amp; APN Tuner — IMS: Berdaftar (VoWiFi)" width="320">
</p>

---

### Gambaran Masalah

Telefon Google Pixel mendayakan VoLTE, Panggilan Wi-Fi (VoWiFi), dan 5G secara lalai hanya untuk pengendali dalam senarai perakuan Google. Apabila menggunakan kad SIM pengendali yang belum diperakui (contohnya di Malaysia, Brunei, atau rantau lain), kekangan berikut berlaku:

- **Panggilan suara bertukar kepada 3G atau 2G**, atau gagal di kawasan tanpa rangkaian 3G. Data mudah alih terhenti semasa panggilan.
- **Suis VoLTE, Panggilan Wi-Fi (VoWiFi), dan 5G tidak dipaparkan** dalam tetapan SIM.
- **VoLTE terkunci selama 30 minit selepas beralih seketika ke 3G** (lif atau parkir bawah tanah) akibat ralat `invalid P-CSCF` pada APN lalai. Tanpa APN `ims`, `xcap`, dan `mms`, MMS, pemajuan panggilan, dan VoWiFi gagal berfungsi.
- **Sesetengah pengendali menolak pengepala SIP `User-Agent`** pada peranti Pixel yang tidak diperakui, walaupun modem Pixel 6–10 (Samsung Shannon) dan Pixel 11 (MediaTek M90 / AOSP `ImsStack`) mematuhi piawaian 3GPP IMS.

**Pixel IMS & APN Tuner** menyelesaikan kekangan ini dalam satu aplikasi kendiri (~800 KB):
- **Pangkalan data pengendali terbina dalam (`1,902` profil: `964` MNO + `938` MVNO; `877` pada Pixel mengikut `SPN`, `GID1`, atau `IMSI`):** Diekstrak daripada perisian tegar **Samsung Galaxy S26** berserta kemas kini GSMA TS.32 (`ts32profileupdate.json`). Menulis APN kekal **Internet, IMS, MMS, dan XCAP** dengan bitmask radio yang mencegah sekatan 3G.
- **Parameter pengisyaratan IMS lengkap:** Mengkonfigurasi pelayan dan port `XCAP` serta `BSF` (GBA), sandaran `ISIM`/`USIM`, URI persidangan VoLTE 3-hala, SMS dan USSD melalui IMS, perlindungan panggilan ditahan `RTP`/`RTCP`, `SIP`/`IPsec`/`GRUU`/kecemasan `5G NR`/`single-SA ePDG` (Pixel 11), dan pemasa SIP `reg_expires`.
- **Pengaktifan ciri IMS dan 5G:** Mendayakan VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE, dan panggilan sandaran Cross-SIM. Menyokong penggunaan **IMS User-Agent Samsung S26** (`75` MNO dan `57` MVNO khusus).
- **Integriti sistem dikekalkan:** Beroperasi secara tempatan tanpa Root, tanpa nyahkunci bootloader, tanpa PC, dan tanpa Shizuku. Google Wallet, aplikasi perbankan, dan kemas kini OTA Android berfungsi seperti biasa.

---

### Mula Pantas

#### Prosedur 1. Persediaan Awal (Sekali Sahaja)

1. Sambungkan peranti ke rangkaian Wi-Fi (rumah, pejabat, atau hotspot mudah alih).
   > **Nota:** Wi-Fi hanya diperlukan untuk memulakan Penyahpepijatan wayarles. Selepas tetapan digunakan, VoLTE dan 5G berfungsi pada data mudah alih tanpa Wi-Fi.
2. Buka **Tetapan → Perihal telefon** dan ketik **Nombor binaan** 7 kali untuk mendayakan **Pilihan pembangun**.
3. Buka **Tetapan → Sistem → Pilihan pembangun → Penyahpepijatan wayarles** dan hidupkan suisnya.
4. Pilih **«Sentiasa benarkan pada rangkaian ini»** apabila diminta dan sahkan.
   > **Nota OEM:** Pada **Xiaomi MIUI / HyperOS**, dayakan juga **«Penyahpepijatan USB (Tetapan keselamatan)»**. Pada **ColorOS / OxygenOS / Realme UI**, dayakan **«Lumpuhkan pemantauan kebenaran»**.
5. Buka **Pixel IMS & APN Tuner** dan berikan kebenaran yang diminta (Telefon, Pemberitahuan, serta Rangkaian tempatan / Peranti berdekatan pada Android 17+).
6. Ketik **«Mulakan penggandingan»** pada kad **Saluran ADB Tempatan**. Aplikasi memaparkan pemberitahuan dan membuka **Penyahpepijatan wayarles**.
7. Ketik **«Gandakan peranti dengan kod penggandingan»**. Biarkan dialog kod 6 digit terbuka.
8. Buka panel pemberitahuan, ketik **«Masukkan kod»**, masukkan 6 digit kod tersebut, dan ketik Hantar.
9. Kembali ke aplikasi dan pastikan **Saluran ADB Tempatan** memaparkan **«Disambungkan — sedia untuk menggunakan tetapan»**.

#### Prosedur 2. Operasi Piawai

1. Semak panel kad SIM. Ciri yang disyorkan untuk pengendali anda dipilih secara automatik.
2. Ketik **«Gunakan»** (atau **«Gunakan pada semua SIM»** pada peranti Dwi-SIM).
3. Tunggu 3–5 saat dan pastikan status memaparkan **«IMS: Berdaftar»** serta **«Ciri aktif: VoLTE, …»**.
4. Jika mendayakan **VoWiFi**, ketik **«Tetapan SIM»** → **Panggilan Wi-Fi**, hidupkan suisnya, dan pilih mod panggilan pilihan.

---

### Rujukan Penunjuk, Pilihan, dan Kawalan

#### Penunjuk Kad SIM

- **`Profil pengendali: <Nama> (<MCCMNC>) · <Mod> / <Penanda>`** — Kad SIM sepadan dengan pangkalan data 1,902 profil (`964` MNO + `938` MVNO; `877` pada Pixel):
  - `LTE_WIFI`: Menyokong VoLTE dan VoWiFi.
  - `LTE_ONLY`: Menyokong VoLTE sahaja.
  - `EVS`: Menyokong kodek 3GPP EVS (HD+ Voice).
  - `USSI`: Menyokong kod USSD melalui IMS.
  - `ePDG`: Menyertakan parameter `Iwlan` / `ePDG` IKEv2 Samsung S26.
  - `MVNO`: Pengendali maya dikesan mengikut `SPN`, `GID1`, atau `IMSI`.
- **`Pengendali diperakui Google (profil asal Pixel)`** — Pengendali sudah mempunyai profil rasmi `CarrierSettings` Google pada Pixel. Ciri asal dikunci dengan `(profil sistem)`. User-Agent Samsung S26 dan penulisan APN dilumpuhkan. Ciri yang tiada (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) dipilih melalui delta khusus tanpa mengubah tetapan asal ePDG, XCAP, kodek, atau MTU.
- **`Profil piawai GSMA #4 / #6 (mengekalkan APN Internet asal)`** — Pengendali tiada dalam pangkalan data mahupun senarai perakuan Google. Menggunakan profil **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) #4 (VoLTE) / #6 (VoWiFi)** ([rujukan](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, sandaran `ISIM`/`USIM`, rekey `Iwlan` 18 jam, dan pemasa NAT-T/DPD), mengekalkan APN Internet/MMS sedia ada, serta menyediakan pilihan **APN 3GPP piawai "ims"**.
- **`IMS: Berdaftar (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: Tidak berdaftar`** — Memaparkan status pendaftaran pada pelayan suara pengendali berserta teknologi radio aktif secara langsung.
- **`Ciri aktif: ...`** — Memaparkan ciri berkesan yang dibaca terus daripada `CarrierConfigLoader` (cth. `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Kotak semak berkunci `(profil sistem)`** — Melindungi ciri asal daripada dilumpuhkan secara tidak sengaja.

#### Pilihan Utama SIM

| Pilihan | Fungsi |
| :--- | :--- |
| **VoLTE (panggilan 4G)** | Mendayakan panggilan suara HD melalui 4G LTE tanpa bertukar ke 3G/2G dan mengekalkan data mudah alih semasa panggilan. Disyorkan untuk semua rangkaian LTE. |
| **VoWiFi (panggilan Wi-Fi dan ikon)** | Membolehkan panggilan dan SMS melalui rangkaian Wi-Fi apabila liputan selular lemah atau tiada. Menetapkan **Buat panggilan melalui Wi-Fi** secara lalai sambil mengekalkan pilihan manual dalam tetapan SIM, serta menggunakan parameter **`Iwlan` / `ePDG` IKEv2** (`214` profil daripada `epdg_apns_conf.xml` Samsung S26: FQDN/IP ePDG khusus, `DEVICE_IDENTITY` IMEI, kumpulan DH `MODP 3072/4096`, Child SA PFS, dan pemasa rekey IKE/ESP) bagi rangkaian di luar perakuan Google. |
| **VoNR (panggilan 5G)** | Mengekalkan panggilan suara terus pada rangkaian 5G NR tanpa kembali ke 4G LTE. |
| **5G NSA/SA dan bar isyarat NR** | Mendayakan **5G NSA dan 5G SA** (`[1, 2]`), membuka bitmask NR (`USER` / `CARRIER`) serta `EN-DC`, menghalang tindanan IMS daripada mematikan 5G SA tanpa VoNR (`ims.sa_disable_policy_int = 0`), dan menjajarkan **bar isyarat 5G NR (`SS-RSRP`)** mengikut skala piawai 4G LTE (`[-128, -118, -108, -98]` dBm). |
| **APN pengendali (Internet, IMS, MMS, XCAP · 1902)** | Menulis APN Samsung S26 yang disahkan (`Internet`, `MMS`, `IMS` dengan mask 4G/5G/IWLAN, dan `XCAP`), termasuk L3 **`MTU` disegerakkan (`mtu`, `mtu_v4`, `mtu_v6`)** pada Android 13–17. **Kekal disimpan selepas mula semula.** |
| **APN 3GPP piawai "ims" (IPv4v6, 4G/5G/Wi-Fi)** | Dipaparkan hanya untuk pengendali tidak dikenali pada profil GSMA. Mencipta APN `ims` piawai tanpa mengubah APN Internet atau MMS sedia ada. |

#### Pilihan Lanjutan (`Lanjutan ▸`)

| Pilihan Lanjutan | Fungsi |
| :--- | :--- |
| **IMS User-Agent Samsung S26** | Menetapkan pengepala SIP `User-Agent` menyerupai **Samsung Galaxy S26** yang diperakui (`75` MNO dan `57` MVNO khusus berserta profil lalai). Menyelesaikan penolakan pendaftaran pada rangkaian yang menyekat Pixel. Ditanda secara automatik hanya apabila pangkalan data mempunyai `User-Agent` khusus pengendali. |
| **Kodek audio EVS (HD+ Voice)** | Mengkonfigurasi **3GPP EVS (`nb-swb` sehingga 32 kHz, `5.9–24.4 kbps`)** daripada `imsprofile.json` + `ts32profileupdate.json` Samsung S26 pada **Pixel 6–10 (`ShannonImsService`)** dan **Pixel 11 (`com.android.imsstack` / MediaTek M90)** dengan sandaran `AMR-WB` / `AMR-NB`, had **SIP `UDP → TCP` MTU (`mss_size`, maks `1200` bait pada VoWiFi)**, perlindungan **`RTP`/`RTCP` & panggilan pegang**, **`SIP`/`IPsec`/sifer/`GRUU`** (Pixel 11), serta pemasa **SIP (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Ditanda secara automatik untuk `417` profil EVS (`302` MNO + `115` MVNO). |
| **ViLTE (panggilan video 4G/5G)** | Mendayakan panggilan video asli dalam aplikasi Telefon melalui rangkaian mudah alih. Mengkonfigurasi orientasi video 3GPP CVO (`urn:3gpp:video-orientation`) dan bingkai utama H.264 berkala pada Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi semasa perayauan** | Membenarkan Panggilan Wi-Fi semasa perayauan antarabangsa dan membuka pilihan mod perayauan. |
| **Tetapan panggilan melalui IMS (UT / XCAP)** | Mengurus pemajuan panggilan, panggilan menunggu, dan sekatan panggilan melalui 4G, 5G, dan Wi-Fi (`XCAP`) tanpa bertukar ke 2G/3G (pelayan & port `XCAP`/`BSF`, URI persidangan VoLTE, dan SMS melalui IMS). |
| **Kod USSD melalui IMS (sandaran 3G)** | Menghantar kod USSD melalui 4G, 5G, dan VoWiFi (`USSD_OVER_IMS_PREFERRED`) dengan sandaran automatik ke 3G/2G apabila IMS tiada. |
| **Panggilan sandaran melalui SIM kedua (Cross-SIM)** | Pada peranti Dwi-SIM, menghalakan panggilan dan SMS daripada SIM tanpa liputan menggunakan data mudah alih SIM kedua. |
| **Pengagregatan pembawa dan ikon LTE+ / 4G+** | Membuang had lebar jalur tersembunyi Pixel supaya ikon `LTE+` / `4G+` dipaparkan semasa Carrier Aggregation aktif dan mendayakan nod `LTE_CA_ENABLEMENT` (`12300`) pada Pixel Tensor (Pixel 6–10). |
| **Ikon 4G / 4G+ (ganti LTE)** | Memaparkan `4G` / `4G+` menggantikan `LTE` pada bar status (`show_4g_for_lte_data_icon_bool = true`). |
| **Ikon 5G+ (Sub-6 NR Advanced)** | Mengkonfigurasi AOSP `NetworkTypeController` (`5g_icon_configuration_string`, jalur Sub-6 `NgranBands`, ambang lebar jalur NR `>= 40 MHz`, sokongan 5G SA, pintasan `PCO`, dan pegangan `RRC_IDLE`) supaya jalur lebar Sub-6 (`n41`/`n77`/`n78`/`n79`) dan pengagregatan 5G NR-CA memaparkan `5G+`. |
| **Mod Panggilan Wi-Fi** | Menetapkan keutamaan `ImsMmTelManager` secara terus (**Lalai**, **Utamakan Wi-Fi**, **Utamakan rangkaian mudah alih**, atau **Wi-Fi sahaja**). |
| **Nama paparan pengendali** | Menetapkan nama rangkaian tersuai (`carrier_name_string`) pada bar status dan skrin kunci (sesuai untuk MVNO dan eSIM perjalanan). |
| **Buka kunci penyuntingan APN manual** | Membuka kunci penambahan dan penyuntingan APN manual dalam tetapan Android. |

#### Butang Tindakan dan Kad «Pilihan»

- **«Gunakan»** — Menulis konfigurasi terpilih pada SIM dan memulakan semula pendaftaran IMS.
- **«Tetapkan semula»** — Memadam perubahan SIM dan memulihkan APN asal serta profil sistem.
- **«Tetapan SIM»** — Membuka skrin tetapan sistem Android bagi SIM tersebut.
- **«Gunakan pada semua SIM»** *(apabila dua SIM aktif)* — Mengkonfigurasi semua kad SIM aktif secara berurutan.
- **«Gunakan secara automatik semasa mula»** *(dalam **Pilihan**)* — Disyorkan pada Android 16 QPR2+ dan Android 17+. Semua **APN** (dan **VoLTE asas pada Pixel 6–10**) kekal dalam `telephony.db`, manakala nilai sesi `CarrierConfig` (**VoLTE pada Pixel 11+**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**) ditetapkan semula semasa peranti dimatikan. Apabila dipilih, aplikasi memulihkan konfigurasi melalui Wi-Fi selepas mula semula, kemas kini sistem OTA atau aplikasi, pertukaran SIM / eSIM, atau penetapan semula `CarrierConfig` luaran (seperti keluar daripada `*#*#4636#*#*`). Aplikasi memulakan Penyahpepijatan wayarles secara automatik jika terhenti dan membersihkan tetapan slot apabila SIM lain dimasukkan.
- **«Lumpuhkan Penyahpepijatan wayarles apabila melahu»** *(dalam **Pilihan**, dilumpuhkan secara lalai)* — Menetapkan `adb_wifi_enabled = 0` semasa keluar aplikasi, selepas 60 s melahu, dan selepas penggunaan latar belakang untuk menjimatkan bateri dan menutup pemberitahuan sistem. Memerlukan **«Sentiasa benarkan pada rangkaian ini»**. Pada Android 12–17, penyahpepijatan bermula secara automatik apabila anda mengetik **«Gunakan»** (**«Tunggu sedia — Penyahpepijatan wayarles dihentikan (bermula automatik semasa Gunakan)»**). Pada Android 18+, Android menghalang permulaan automatik (`MANAGE_DEBUGGING`). Aplikasi masih menghentikan penyahpepijatan melalui shell ADB semasa keluar dan selepas penggunaan latar belakang. Aktifkan Penyahpepijatan wayarles secara manual sebelum penggunaan seterusnya atau selepas mula semula.
- **«Semakan Internet (Captive Portal)»** *(kad boleh kembang)* — Mengkonfigurasi pelayan semakan sambungan global `captive_portal_http_url` dan `captive_portal_https_url` (`generate_204`) dalam `Settings.Global` dengan pratetap Global (**Google**, **Cloudflare**, **GrapheneOS**), pratetap China / OEM (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), ujian purata kependaman berbilang permintaan **«Uji (204)»**, serta pengesanan tindanan `NetworkStack`. Kekal selepas mula semula.
- **«Diagnostik»** *(butang dalam kad **«Log»**)* — Menjana laporan penyelesaian masalah tempatan dengan semakan kesihatan automatik (alat IMS yang bercanggah, pakej sistem yang dilumpuhkan, perbandingan UI lwn `CarrierConfig` berkesan, suis `siminfo` / MMTel, laluan kebenaran 5G NR / EN-DC serta jalur aktif, sesi PDN aktif, senarai APN, dan peristiwa IMS/IWLAN/radio yang ditapis) untuk pratonton, salin, kongsi sebagai `.txt`, atau membuka borang GitHub Issues dalam pelayar (patuh GDPR: tiada muat naik automatik; nombor telefon, IMSI, ICCID, IMEI/EID, domain peribadi, IP, dan ID sel disembunyikan secara tempatan).
- **«Semak kemas kini»** *(butang bawah)* — Menyemak keluaran terkini di GitHub melalui HTTPS hanya apabila diketik (tiada trafik rangkaian latar belakang) dan membuka halaman muat turun jika versi baharu tersedia.

---

### Penyelesaian Masalah (FAQ)

<details>
<summary><b>1. Selepas mengetik «Gunakan», status kekal «IMS: Tidak berdaftar». Apa perlu disemak?</b></summary>

1. Pastikan **perkhidmatan VoLTE telah diaktifkan pada pelan/nombor anda oleh pengendali**.
2. Pastikan peranti berada pada rangkaian **4G (LTE) atau 5G**.
3. Jika pengendali tidak menawarkan VoWiFi, nyahtanda **VoWiFi (panggilan Wi-Fi dan ikon)** dan ketik **«Gunakan»** semula.
4. Hidupkan **Mod pesawat** selama 5–10 saat kemudian matikan semula.
</details>

<details>
<summary><b>2. Adakah tetapan kekal selepas peranti dimulakan semula tanpa Wi-Fi?</b></summary>

- **Semua APN (`Internet`, `IMS`, `MMS`, `XCAP`) dan VoLTE asas pada Pixel 6–10 (`ShannonImsService`) kekal selepas mula semula** tanpa Wi-Fi (`telephony.db`).
- **Pada Android 12–15 dan Android 16 sebelum QPR2:** Keseluruhan konfigurasi kekal sepenuhnya (`[persistent]`).
- **Pada Android 16 QPR2+ dan Android 17+:** Ciri sesi `CarrierConfig` (**VoLTE pada Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**, **ViLTE**, **ikon LTE+ / 5G+**) ditetapkan semula semasa peranti dimatikan. Kekalkan aplikasi dipasang dengan **«Gunakan secara automatik semasa mula»** dipilih supaya ia dipulihkan melalui Wi-Fi dipercayai.
</details>

<details>
<summary><b>3. «Saluran ADB Tempatan» memaparkan «Tidak disambungkan» walaupun sudah digandakan dahulu. Perlu gandakan semula?</b></summary>

**Tidak.** Sambungkan ke rangkaian Wi-Fi yang dibenarkan dan ketik **«Semak»** — aplikasi akan memulakan Penyahpepijatan wayarles secara automatik jika ia dihentikan selepas mula semula.
</details>

<details>
<summary><b>4. Memaparkan «IMS: Berdaftar», tetapi Panggilan Wi-Fi (VoWiFi) tidak berfungsi.</b></summary>

Ketik **«Tetapan SIM»** → **Panggilan Wi-Fi**, hidupkan suis dan pilih keutamaan **«Buat panggilan melalui Wi-Fi»**. Untuk menguji, hidupkan Mod pesawat, hidupkan Wi-Fi, dan buat panggilan.
</details>

<details>
<summary><b>5. Adakah menjejaskan Google Wallet, aplikasi bank, atau kemas kini OTA?</b></summary>

**Tidak.** Tiada Root, tiada nyahkunci bootloader, tiada pengubahsuaian `/system`, dan tiada sambungan luar latar belakang (ADB berjalan secara tempatan pada `127.0.0.1`; permintaan luar hanya dijalankan apabila mengetik **«Uji (204)»** atau **«Semak kemas kini»**). Google Wallet, aplikasi perbankan, dan kemas kini OTA berfungsi seperti biasa.
</details>

<details>
<summary><b>6. Bagaimana cara memulihkan tetapan asal kilang?</b></summary>

Ketik **«Tetapkan semula»** pada kad SIM semasa saluran ADB disambungkan (atau tunggu sedia), atau nyahpasang aplikasi, mulakan semula peranti, dan pilih **Tetapkan semula kepada lalai** dalam menu APN Android.
</details>

---

### Seni Bina Teknikal: Pencegahan Sekatan 30 Minit dalam 3G Melalui Bitmask APN `ims`

Tanpa APN `ims` khusus (atau APN manual dengan bitmask `0` = semua rangkaian termasuk 2G/3G), apabila peranti beralih seketika ke **3G** (lif, parkir bawah tanah), Android meminta `IMS PDN` pada 3G, menerima `P-CSCF = []` kosong, dan `ShannonImsService` mengaktifkan `BLOCK_PDN_BY_INVALID_PCSCF = 1` yang menyekat VoLTE dan VoWiFi selama **30–90 minit**. `ApnProvisioner` menulis APN `ims` dengan bitmask yang mengecualikan 2G/3G (`network_type_bitmask` & `lingering_network_type_bitmask` = `659456` bagi `LTE|IWLAN|NR` atau `528384` bagi `LTE|NR`, `bearer_bitmask` = `663552` atau `532480`), supaya IMS diputuskan dengan kemas dalam 3G dan mendaftar semula dalam 1–2 saat sebaik kembali ke 4G/5G. Jika isyarat berubah daripada 4G kepada 3G semasa permintaan sambungan LTE `ims`, get laluan 3G wildcard-APN boleh memulangkan `P-CSCF = []` sebelum sesi 3G diputuskan (`RAT_NOT_ALLOWED`). Bagi SIM tidak diperakui Google pada Pixel 6–10 (`ImsStack.SHANNON`), `Config` menetapkan `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. `Config` turut menetapkan pemasa sekatan kepada nilai `reg_retry_base_time` Samsung S26 (`30,000 ms` lalai, bukan `1,800,000 ms`).

---

### Membina daripada Kod Sumber

```sh
./build.sh    # menghasilkan pixel-ims-apn-tuner.apk
```

#### Mengemas Kini Pangkalan Data Pengendali (`generate-carrier-db.py`)

`res/raw/carrier_db.json` telah disertakan dalam repositori. Untuk menjana semula menggunakan [`generate-carrier-db.py`](./generate-carrier-db.py) (Python 3 piawai):

<details>
<summary><b>Fail yang Diperlukan dan Cara Mendapatkannya</b></summary>

1. **Google Pixel** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb`, dan `*.pb` — melalui ADB tanpa Root daripada Pixel (`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`) atau ekstrak `product.img` daripada imej rasmi Pixel ([developers.google.com/android/images](https://developers.google.com/android/images)).
2. **Samsung One UI bermodem Exynos/Shannon** (`./firmware/samsung/`): `apns-conf.xml`, `ts32profileupdate.json`, `epdg_apns_conf.xml` & `build.prop` (pilihan), serta `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` (di dalam `res/raw/` bagi `/system/priv-app/imsservice/imsservice.apk`) — melalui `adb pull` tanpa Root daripada Galaxy Exynos (S24/S25/S26 siri `B`) atau daripada arkib perisian tegar rasmi (`SM-S942B` melalui `Bifrost` / `samloader`).
3. **Jalankan:** `./generate-carrier-db.py --update && ./build.sh` *(folder `./firmware/` dikecualikan oleh `.gitignore` — simpan fail perisian tegar secara tempatan sahaja).*
</details>

---

### Penghargaan dan Projek Rujukan

**Pembangunan asal projek ini:** Penyediaan automatik **APN kekal bagi IMS** (`Internet`, `IMS` dengan perlindungan sekatan `invalid P-CSCF` dalam 3G, `MMS`, `XCAP`) serta pembinaan `CARRIER_DB` melalui padanan silang pangkalan data Google Pixel dengan perisian tegar Samsung Galaxy S26 (keluarga modem Shannon yang sama) merupakan reka bentuk dan pelaksanaan asal projek ini.

Bagi saluran ADB tempatan dan mekanisme `CarrierConfig`, projek ini berasaskan karya sumber terbuka berikut:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Seni bina kendiri gelung balik Penyahpepijatan wayarles + `UiAutomation` dan binaan `build.sh` tanpa Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Tampalan `CarrierConfig` Pixel, penggantian `ims.ims_user_agent_string`, bendera `UiAutomation` yang mengekalkan Kebolehaksesan, dan sokongan Dwi-SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — `Instrumentation` berkeistimewaan (`--no-restart`), kunci pintasan MMTEL/Entitlement Android 14–17, dan pemberian kebenaran automatik.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Pengaktifan automatik Penyahpepijatan wayarles (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), penggunaan semasa mula terikat Wi-Fi (`JobScheduler`), mod terasing Android 12–13, dan semakan `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — Bendera `--no-hidden-api-checks`, pilihan ViLTE, pintasan tetapan SIM, dan penggunaan pada semua SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Klien ADB over TLS / SPAKE2 terbina dalam dan akses API tersembunyi Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) & **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Spesifikasi rasmi **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) dan rujukan sandaran VoLTE global.

---

## Lesen

[MIT](./LICENSE) — berasaskan [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
