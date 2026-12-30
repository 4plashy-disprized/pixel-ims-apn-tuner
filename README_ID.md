# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [**Bahasa Indonesia**](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Mengonfigurasi APN operator permanen dan mengaktifkan VoLTE, VoWiFi, VoNR, serta 5G NSA/SA pada Google Pixel 6–11 dan perangkat Android 12–17+ yang kompatibel (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS, dan LineageOS). Tidak memerlukan akses Root, komputer, maupun aplikasi tambahan (Shizuku).**

📦 Unduh: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Tangkapan Layar

<p align="center">
  <img src="./screenshots/id.png" alt="Pixel IMS &amp; APN Tuner — IMS: Terdaftar (VoWiFi)" width="320">
</p>

---

### Gambaran Masalah

Ponsel Google Pixel secara bawaan hanya mengaktifkan VoLTE, Panggilan Wi-Fi (VoWiFi), dan 5G untuk operator yang tercantum dalam daftar sertifikasi Google. Saat menggunakan kartu SIM operator yang belum tersertifikasi (seperti Telkomsel, Indosat, XL, Tri, Smartfren, by.U, atau operator negara lain), kendala berikut terjadi:

- **Panggilan suara beralih ke 3G atau 2G**, atau gagal di wilayah tanpa jaringan 3G. Data seluler terhenti selama panggilan berlangsung.
- **Tombol VoLTE, Panggilan Wi-Fi (VoWiFi), dan 5G tidak ditampilkan** di setelan SIM.
- **VoLTE terkunci selama 30 menit setelah sempat berpindah ke 3G** (di lift atau basement) akibat galat `invalid P-CSCF` pada APN bawaan. Tanpa APN `ims`, `xcap`, dan `mms`, layanan MMS, pengalihan panggilan, dan VoWiFi gagal berfungsi.
- **Sebagian operator menolak header SIP `User-Agent`** pada Google Pixel yang belum tersertifikasi, meskipun modem Pixel 6–10 (Samsung Shannon) dan Pixel 11 (MediaTek M90 / AOSP `ImsStack`) memenuhi standar 3GPP IMS.

**Pixel IMS & APN Tuner** mengatasi kendala tersebut dalam satu aplikasi mandiri (~800 KB):
- **Basis data operator bawaan (`1.902` profil: `964` MNO + `938` MVNO; `877` pada Pixel berdasarkan `SPN`, `GID1`, atau `IMSI`):** Diekstrak dari firmware **Samsung Galaxy S26** beserta pembaruan GSMA TS.32 (`ts32profileupdate.json`). Menulis APN permanen **Internet, IMS, MMS, dan XCAP** dengan bitmask radio yang mencegah penguncian di 3G.
- **Parameter pensinyalan IMS lengkap:** Mengonfigurasi server dan port `XCAP` serta `BSF` (GBA), fallback `ISIM`/`USIM`, URI konferensi VoLTE 3-arah, SMS dan USSD melalui IMS, perlindungan panggilan ditahan `RTP`/`RTCP`, `SIP`/`IPsec`/`GRUU`/darurat `5G NR`/`single-SA ePDG` (Pixel 11), serta timer SIP `reg_expires`.
- **Aktivasi fitur IMS dan 5G:** Mengaktifkan VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE, dan panggilan cadangan Cross-SIM. Mendukung penerapan **IMS User-Agent Samsung S26** (`75` templat MNO dan `57` MVNO khusus).
- **Integritas sistem tetap terjaga:** Berjalan secara lokal tanpa Root, tanpa unlock bootloader, tanpa PC, dan tanpa Shizuku. Aplikasi perbankan, QRIS/Google Wallet, dan pembaruan OTA Android berfungsi normal.

---

### Panduan Cepat

#### Prosedur 1. Penyiapan Awal (Satu Kali)

1. Hubungkan perangkat ke jaringan Wi-Fi (rumah, kantor, atau hotspot ponsel lain).
   > **Catatan:** Wi-Fi hanya diperlukan untuk memulai Proses debug nirkabel. Setelah setelan diterapkan, VoLTE dan 5G berfungsi pada data seluler tanpa Wi-Fi.
2. Buka **Setelan → Tentang ponsel** dan ketuk **Nomor versi** 7 kali untuk mengaktifkan **Opsi developer**.
3. Buka **Setelan → Sistem → Opsi developer → Proses debug nirkabel** dan aktifkan sakelarnya.
4. Pilih **«Selalu izinkan di jaringan ini»** pada dialog sistem lalu ketuk **Izinkan**.
   > **Catatan OEM:** Pada **Xiaomi MIUI / HyperOS**, aktifkan juga **«Debugging USB (Setelan keamanan)»**. Pada **ColorOS / OxygenOS / Realme UI**, aktifkan **«Nonaktifkan pemantauan izin»**.
5. Buka **Pixel IMS & APN Tuner** dan berikan izin yang diminta (Telepon, Notifikasi, serta Jaringan lokal / Perangkat di sekitar pada Android 17+).
6. Ketuk **«Mulai penyandingan»** pada kartu **Saluran ADB Lokal**. Aplikasi menampilkan notifikasi dan membuka **Proses debug nirkabel**.
7. Ketuk **«Hubungkan perangkat dengan kode penyandingan»**. Biarkan dialog kode 6 digit tetap terbuka.
8. Buka panel notifikasi, ketuk **«Masukkan kode»**, ketik 6 digit kode tersebut, lalu ketuk Kirim.
9. Kembali ke aplikasi dan pastikan **Saluran ADB Lokal** menampilkan **«Terhubung — siap menerapkan setelan»**.

#### Prosedur 2. Pengoperasian Standar

1. Periksa panel kartu SIM. Fitur yang disarankan untuk operator Anda telah dipilih secara otomatis.
2. Ketuk **«Terapkan»** (atau **«Terapkan ke semua SIM»** pada perangkat Dual-SIM).
3. Tunggu 3–5 detik dan pastikan status menampilkan **«IMS: Terdaftar»** serta **«Fitur aktif: VoLTE, …»**.
4. Jika mengaktifkan **VoWiFi**, ketuk **«Setelan SIM»** → **Panggilan Wi-Fi**, aktifkan sakelarnya, dan pilih mode panggilan yang diinginkan.

---

### Referensi Indikator, Opsi, dan Kontrol

#### Indikator Kartu SIM

- **`Profil operator: <Nama> (<MCCMNC>) · <Mode> / <Penanda>`** — Kartu SIM cocok dengan basis data 1.902 profil (`964` MNO + `938` MVNO; `877` di Pixel):
  - `LTE_WIFI`: Mendukung VoLTE dan VoWiFi.
  - `LTE_ONLY`: Mendukung VoLTE saja.
  - `EVS`: Mendukung codec 3GPP EVS (HD+ Voice).
  - `USSI`: Mendukung kode USSD melalui IMS.
  - `ePDG`: Menyertakan parameter `Iwlan` / `ePDG` IKEv2 Samsung S26.
  - `MVNO`: Operator virtual terdeteksi melalui `SPN`, `GID1`, atau `IMSI`.
- **`Operator tersertifikasi Google (profil bawaan Pixel)`** — Operator telah memiliki profil resmi `CarrierSettings` Google di Pixel. Fitur bawaan dikunci dengan `(profil sistem)`. User-Agent Samsung S26 dan penulisan APN dinonaktifkan. Fitur yang belum tersedia (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) diterapkan melalui override delta tanpa mengubah setelan bawaan ePDG, XCAP, codec, atau MTU.
- **`Profil standar GSMA #4 / #6 (mempertahankan APN Internet bawaan)`** — Operator tidak ada di basis data maupun daftar sertifikasi Google. Menerapkan profil **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) #4 (VoLTE) / #6 (VoWiFi)** ([referensi](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, fallback `ISIM`/`USIM`, rekey `Iwlan` 18 jam, dan timer NAT-T/DPD), mempertahankan APN Internet/MMS yang ada, serta menyediakan opsi **APN 3GPP standar "ims"**.
- **`IMS: Terdaftar (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: Tidak terdaftar`** — Menampilkan status pendaftaran pada server suara operator beserta teknologi radio aktif secara langsung.
- **`Fitur aktif: ...`** — Menampilkan fitur efektif yang dibaca langsung dari `CarrierConfigLoader` (misalnya `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Kotak centang terkunci bertanda `(profil sistem)`** — Melindungi fitur bawaan agar tidak dinonaktifkan secara tidak sengaja.

#### Opsi Utama SIM

| Opsi | Fungsi |
| :--- | :--- |
| **VoLTE (panggilan 4G)** | Mengaktifkan panggilan suara HD melalui 4G LTE tanpa beralih ke 3G/2G dan menjaga data seluler tetap aktif selama panggilan. Disarankan untuk semua jaringan LTE. |
| **VoWiFi (panggilan Wi-Fi dan ikon)** | Memungkinkan panggilan dan SMS melalui jaringan Wi-Fi saat sinyal seluler lemah atau hilang. Menetapkan **Panggil melalui Wi-Fi** secara bawaan sambil mempertahankan pilihan manual di setelan SIM, serta menerapkan parameter **`Iwlan` / `ePDG` IKEv2** (`214` profil dari `epdg_apns_conf.xml` Samsung S26: FQDN/IP ePDG khusus, `DEVICE_IDENTITY` IMEI, grup DH `MODP 3072/4096`, Child SA PFS, dan timer rekey IKE/ESP) untuk jaringan di luar sertifikasi Google. |
| **VoNR (panggilan 5G)** | Menjaga panggilan suara langsung di jaringan 5G NR tanpa beralih ke 4G LTE. |
| **5G NSA/SA dan bar sinyal NR** | Mengaktifkan **5G NSA dan 5G SA** (`[1, 2]`), membuka bitmask NR (`USER` / `CARRIER`) serta `EN-DC`, mencegah stack IMS mematikan 5G SA tanpa VoNR (`ims.sa_disable_policy_int = 0`), dan menyelaraskan **bar sinyal 5G NR (`SS-RSRP`)** ke skala standar 4G LTE (`[-128, -118, -108, -98]` dBm). |
| **APN operator (Internet, IMS, MMS, XCAP · 1902)** | Menulis APN terverifikasi dari Samsung S26 (`Internet`, `MMS`, `IMS` dengan mask 4G/5G/IWLAN, dan `XCAP`), termasuk L3 **`MTU` tersinkronisasi (`mtu`, `mtu_v4`, `mtu_v6`)** di Android 13–17. **Tersimpan permanen setelah mulai ulang.** |
| **APN 3GPP standar "ims" (IPv4v6, 4G/5G/Wi-Fi)** | Ditampilkan hanya untuk operator tak dikenal pada profil GSMA. Membuat APN `ims` standar tanpa mengubah APN Internet atau MMS yang ada. |

#### Opsi Lanjutan (`Lanjutan ▸`)

| Opsi Lanjutan | Fungsi |
| :--- | :--- |
| **IMS User-Agent Samsung S26** | Mengatur header SIP `User-Agent` menyerupai **Samsung Galaxy S26** resmi (`75` MNO dan `57` MVNO khusus beserta profil bawaan). Mengatasi penolakan pendaftaran pada jaringan yang memblokir Pixel. Dicentang otomatis hanya bila basis data memiliki `User-Agent` khusus operator. |
| **Codec audio EVS (HD+ Voice)** | Mengonfigurasi **3GPP EVS (`nb-swb` hingga 32 kHz, `5.9–24.4 kbps`)** dari `imsprofile.json` + `ts32profileupdate.json` Samsung S26 pada **Pixel 6–10 (`ShannonImsService`)** dan **Pixel 11 (`com.android.imsstack` / MediaTek M90)** dengan fallback `AMR-WB` / `AMR-NB`, batas **SIP `UDP → TCP` MTU (`mss_size`, maks `1200` byte pada VoWiFi)**, perlindungan **`RTP`/`RTCP` & panggilan ditahan**, **`SIP`/`IPsec`/cipher/`GRUU`** (Pixel 11), serta timer **SIP (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Dicentang otomatis untuk `417` profil EVS (`302` MNO + `115` MVNO). |
| **ViLTE (panggilan video 4G/5G)** | Mengaktifkan panggilan video bawaan langsung dari aplikasi Telepon melalui jaringan seluler. Mengonfigurasi orientasi video 3GPP CVO (`urn:3gpp:video-orientation`) dan keyframe H.264 berkala pada Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi saat roaming** | Mengizinkan Panggilan Wi-Fi saat roaming internasional dan membuka pilihan mode roaming. |
| **Setelan panggilan melalui IMS (UT / XCAP)** | Mengatur pengalihan panggilan, panggilan tunggu, dan pembatasan panggilan melalui 4G, 5G, dan Wi-Fi (`XCAP`) tanpa beralih ke 2G/3G (server & port `XCAP`/`BSF`, URI konferensi VoLTE, dan SMS melalui IMS). |
| **Kode USSD melalui IMS (cadangan 3G)** | Mengirim kode USSD melalui 4G, 5G, dan VoWiFi (`USSD_OVER_IMS_PREFERRED`) dengan cadangan otomatis ke 3G/2G saat IMS tidak tersedia. |
| **Panggilan cadangan via SIM kedua (Cross-SIM)** | Pada perangkat Dual-SIM, meneruskan panggilan dan SMS dari SIM tanpa sinyal menggunakan data seluler SIM kedua. |
| **Agregasi frekuensi dan ikon LTE+ / 4G+** | Menghapus batas lebar pita tersembunyi Pixel agar ikon `LTE+` / `4G+` tampil saat Carrier Aggregation aktif dan mengaktifkan node `LTE_CA_ENABLEMENT` (`12300`) pada Pixel Tensor (Pixel 6–10). |
| **Ikon 4G / 4G+ (ganti LTE)** | Menampilkan `4G` / `4G+` alih-alih `LTE` di bilah status (`show_4g_for_lte_data_icon_bool = true`). |
| **Ikon 5G+ (Sub-6 NR Advanced)** | Mengonfigurasi AOSP `NetworkTypeController` (`5g_icon_configuration_string`, pita Sub-6 `NgranBands`, ambang pita NR `>= 40 MHz`, dukungan 5G SA, lewati `PCO`, dan penahanan `RRC_IDLE`) agar pita lebar Sub-6 (`n41`/`n77`/`n78`/`n79`) dan agregasi 5G NR-CA menampilkan `5G+`. |
| **Mode Panggilan Wi-Fi** | Mengatur preferensi `ImsMmTelManager` secara langsung (**Bawaan**, **Utamakan Wi-Fi**, **Utamakan jaringan seluler**, atau **Hanya Wi-Fi**). |
| **Nama tampilan operator** | Menetapkan nama jaringan khusus (`carrier_name_string`) di bilah status dan layar kunci (berguna untuk MVNO dan eSIM perjalanan). |
| **Buka kunci pengeditan APN manual** | Membuka kunci penambahan dan pengeditan APN manual di setelan Android. |

#### Tombol Aksi dan Kartu «Opsi»

- **«Terapkan»** — Menulis konfigurasi terpilih ke SIM dan memulai ulang pendaftaran IMS.
- **«Reset»** — Menghapus perubahan SIM dan memulihkan APN bawaan serta profil sistem.
- **«Setelan SIM»** — Membuka halaman setelan sistem Android untuk SIM tersebut.
- **«Terapkan ke semua SIM»** *(saat dua SIM aktif)* — Mengonfigurasi semua kartu SIM aktif secara berurutan.
- **«Terapkan otomatis saat mulai»** *(di **Opsi**)* — Disarankan pada Android 16 QPR2+ dan Android 17+. Semua **APN** (dan **VoLTE dasar pada Pixel 6–10**) tersimpan permanen di `telephony.db`, sedangkan nilai sesi `CarrierConfig` (**VoLTE pada Pixel 11+**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**) direset saat perangkat mati. Saat dipilih, aplikasi memulihkan konfigurasi melalui Wi-Fi setelah mulai ulang, pembaruan sistem OTA atau aplikasi, ganti SIM / eSIM, atau reset `CarrierConfig` eksternal (seperti keluar dari `*#*#4636#*#*`). Aplikasi memulai Proses debug nirkabel secara otomatis bila terhenti dan membersihkan profil slot saat SIM lain dimasukkan.
- **«Nonaktifkan Proses debug nirkabel saat diam»** *(di **Opsi**, nonaktif secara bawaan)* — Menetapkan `adb_wifi_enabled = 0` saat keluar aplikasi, setelah 60 dtk diam, dan setelah penerapan latar belakang untuk menghemat baterai dan menutup notifikasi sistem. Memerlukan **«Selalu izinkan di jaringan ini»**. Pada Android 12–17, proses debug dimulai otomatis saat Anda mengetuk **«Terapkan»** (**«Siaga — Proses debug nirkabel dihentikan (mulai otomatis saat Terapkan)»**). Pada Android 18+, Android mencegah mulai otomatis (`MANAGE_DEBUGGING`). Aplikasi tetap menghentikan proses debug melalui shell ADB saat keluar dan setelah penerapan latar belakang. Aktifkan Proses debug nirkabel secara manual sebelum penerapan berikutnya atau setelah mulai ulang.
- **«Pemeriksaan Internet (Captive Portal)»** *(kartu dapat diluaskan)* — Mengonfigurasi server pemeriksaan koneksi global `captive_portal_http_url` dan `captive_portal_https_url` (`generate_204`) di `Settings.Global` dengan preset Global (**Google**, **Cloudflare**, **GrapheneOS**), preset Tiongkok / OEM (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), uji latensi rata-rata multi-permintaan **«Uji (204)»**, serta deteksi overlay `NetworkStack`. Tetap tersimpan setelah mulai ulang.
- **«Diagnostik»** *(tombol di kartu **«Log»**)* — Membuat laporan pemecahan masalah lokal dengan pemeriksaan otomatis (aplikasi IMS yang bentrok, paket sistem yang dinonaktifkan, perbandingan UI vs `CarrierConfig` aktif, sakelar `siminfo` / MMTel, jalur izin 5G NR / EN-DC beserta pita aktif, sesi PDN aktif, daftar APN, dan ringkasan log IMS/IWLAN/radio) untuk pratinjau, salin, bagikan sebagai `.txt`, atau membuka formulir GitHub Issues di peramban (sesuai GDPR: tanpa unggahan otomatis; nomor telepon, IMSI, ICCID, IMEI/EID, domain pribadi, IP, dan ID sel disensor secara lokal).
- **«Periksa pembaruan»** *(tombol bawah)* — Memeriksa rilis terbaru di GitHub melalui HTTPS hanya saat diketuk (tanpa lalu lintas jaringan latar belakang) dan membuka halaman unduhan bila tersedia versi baru.

---

### Pemecahan Masalah (FAQ)

<details>
<summary><b>1. Setelah mengetuk «Terapkan», status tetap «IMS: Tidak terdaftar». Apa yang harus diperiksa?</b></summary>

1. Pastikan **layanan VoLTE sudah aktif pada nomor Anda di pihak operator**.
2. Pastikan perangkat terhubung ke jaringan **4G (LTE) atau 5G**.
3. Jika operator tidak menyediakan VoWiFi, hapus centang **VoWiFi (panggilan Wi-Fi dan ikon)** lalu ketuk **«Terapkan»** kembali.
4. Aktifkan **Mode pesawat** selama 5–10 detik lalu matikan kembali.
</details>

<details>
<summary><b>2. Apakah setelan tetap tersimpan setelah perangkat dimulai ulang tanpa Wi-Fi?</b></summary>

- **Semua APN (`Internet`, `IMS`, `MMS`, `XCAP`) dan VoLTE dasar pada Pixel 6–10 (`ShannonImsService`) tetap tersimpan setelah mulai ulang** tanpa Wi-Fi (`telephony.db`).
- **Di Android 12–15 dan Android 16 sebelum QPR2:** Seluruh konfigurasi tersimpan permanen (`[persistent]`).
- **Di Android 16 QPR2+ dan Android 17+:** Fitur sesi `CarrierConfig` (**VoLTE pada Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**, **ViLTE**, **ikon LTE+ / 5G+**) direset saat perangkat mati. Biarkan aplikasi tetap terpasang dengan **«Terapkan otomatis saat mulai»** dipilih agar dipulihkan melalui Wi-Fi terpercaya.
</details>

<details>
<summary><b>3. «Saluran ADB Lokal» menampilkan «Tidak terhubung» padahal sudah pernah disandingkan. Perlu menyandingkan ulang?</b></summary>

**Tidak.** Hubungkan ke jaringan Wi-Fi yang telah diizinkan lalu ketuk **«Periksa»** — aplikasi akan memulai Proses debug nirkabel secara otomatis bila dihentikan setelah mulai ulang.
</details>

<details>
<summary><b>4. Menampilkan «IMS: Terdaftar», tetapi Panggilan Wi-Fi (VoWiFi) belum aktif.</b></summary>

Ketuk **«Setelan SIM»** → **Panggilan Wi-Fi**, aktifkan sakelarnya, dan pilih **«Panggil melalui Wi-Fi»**. Untuk menguji, aktifkan Mode pesawat, nyalakan Wi-Fi, dan lakukan panggilan.
</details>

<details>
<summary><b>5. Apakah memengaruhi m-Banking, Google Wallet, atau pembaruan OTA?</b></summary>

**Tidak.** Tanpa Root, tanpa unlock bootloader, tanpa modifikasi `/system`, dan tanpa koneksi jaringan latar belakang keluar (ADB berjalan lokal di `127.0.0.1`; permintaan eksternal hanya dikirim saat mengetuk **«Uji (204)»** atau **«Periksa pembaruan»**). Aplikasi perbankan, dompet digital, dan pembaruan OTA tetap berfungsi normal.
</details>

<details>
<summary><b>6. Bagaimana cara memulihkan setelan bawaan pabrik?</b></summary>

Ketuk **«Reset»** pada kartu SIM saat saluran ADB terhubung (atau siaga), atau hapus instalasi aplikasi, mulai ulang perangkat, dan pilih **Setel ulang ke default** pada menu APN Android.
</details>

---

### Arsitektur Teknis: Pencegahan Penguncian 30 Menit di 3G melalui Bitmask APN `ims`

Tanpa APN `ims` khusus (atau APN manual dengan bitmask `0` = semua jaringan termasuk 2G/3G), saat sinyal sempat beralih ke **3G** (lift, basement), Android meminta `IMS PDN` di 3G, menerima `P-CSCF = []` kosong, lalu `ShannonImsService` memicu `BLOCK_PDN_BY_INVALID_PCSCF = 1` yang mengunci VoLTE dan VoWiFi selama **30–90 menit**. `ApnProvisioner` menulis APN `ims` dengan bitmask yang mengecualikan 2G/3G (`network_type_bitmask` & `lingering_network_type_bitmask` = `659456` untuk `LTE|IWLAN|NR` atau `528384` untuk `LTE|NR`, `bearer_bitmask` = `663552` atau `532480`), sehingga IMS terputus rapi di 3G dan mendaftar kembali dalam 1–2 detik saat kembali ke 4G/5G. Jika sinyal berubah dari 4G ke 3G selama permintaan koneksi LTE `ims`, gerbang 3G wildcard-APN dapat mengembalikan `P-CSCF = []` sebelum sesi 3G diputus (`RAT_NOT_ALLOWED`). Untuk SIM tanpa sertifikasi Google pada Pixel 6–10 (`ImsStack.SHANNON`), `Config` menetapkan `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. `Config` juga menetapkan pewaktu blokir ke nilai `reg_retry_base_time` Samsung S26 (`30.000 ms` bawaan, bukan `1.800.000 ms`).

---

### Membangun dari Kode Sumber

```sh
./build.sh    # menghasilkan pixel-ims-apn-tuner.apk
```

#### Memperbarui Basis Data Operator (`generate-carrier-db.py`)

`res/raw/carrier_db.json` sudah tersedia di repositori. Untuk membuatnya ulang menggunakan [`generate-carrier-db.py`](./generate-carrier-db.py) (Python 3 standar):

<details>
<summary><b>Berkas yang Diperlukan dan Cara Memperolehnya</b></summary>

1. **Google Pixel** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb`, dan `*.pb` — melalui ADB tanpa Root dari Pixel (`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`) atau ekstrak `product.img` dari Factory Image resmi Pixel ([developers.google.com/android/images](https://developers.google.com/android/images)).
2. **Samsung One UI bermodem Exynos/Shannon** (`./firmware/samsung/`): `apns-conf.xml`, `ts32profileupdate.json`, `epdg_apns_conf.xml` & `build.prop` (opsional), serta `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` (di dalam `res/raw/` dari `/system/priv-app/imsservice/imsservice.apk`) — melalui `adb pull` tanpa Root dari Galaxy Exynos (S24/S25/S26 seri `B`) atau dari arsip firmware resmi (`SM-S942B` menggunakan `Bifrost` / `samloader`).
3. **Jalankan:** `./generate-carrier-db.py --update && ./build.sh` *(folder `./firmware/` dikecualikan oleh `.gitignore` — simpan berkas firmware secara lokal saja).*
</details>

---

### Ucapan Terima Kasih dan Proyek Rujukan

**Pengembangan orisinal proyek ini:** Penyediaan otomatis **APN permanen khusus IMS** (`Internet`, `IMS` dengan perlindungan anti-kunci `invalid P-CSCF` di 3G, `MMS`, `XCAP`) serta pembangunan `CARRIER_DB` melalui pencocokan silang basis data Google Pixel dengan firmware Samsung Galaxy S26 (keluarga modem Shannon yang sama) merupakan rancangan dan implementasi orisinal proyek ini.

Untuk saluran ADB lokal dan mekanisme `CarrierConfig`, proyek ini merujuk pada karya open-source berikut:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Arsitektur mandiri loopback Proses debug nirkabel + `UiAutomation` dan skrip `build.sh` tanpa Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Patch `CarrierConfig` Pixel, penggantian `ims.ims_user_agent_string`, flag `UiAutomation` yang menjaga layanan Aksesibilitas, dan dukungan Dual-SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — `Instrumentation` berhak istimewa (`--no-restart`), kunci bypass MMTEL/Entitlement Android 14–17, dan pemberian izin otomatis.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Aktivasi otomatis Proses debug nirkabel (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), penerapan saat mulai via Wi-Fi (`JobScheduler`), mode terpisah Android 12–13, dan pembacaan `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — Flag `--no-hidden-api-checks`, opsi ViLTE, pintasan setelan SIM, dan penerapan ke semua SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Klien ADB over TLS / SPAKE2 tertanam dan akses API tersembunyi Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) & **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Spesifikasi resmi **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) dan referensi fallback VoLTE global.

---

## Lisensi

[MIT](./LICENSE) — berbasis [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
