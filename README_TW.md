# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [**繁體中文**](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**在 Google Pixel 6–11 與相容 Android 12–17+ 裝置（Samsung One UI、小米 HyperOS/MIUI、OnePlus/OPPO、高通驍龍、聯發科、紫光展銳及 PixelOS / LineageOS 等系統）上設定永久電信業者 APN，並啟用 VoLTE、VoWiFi、VoNR 與 5G NSA/SA。免 Root、免電腦，亦無需安裝外部 Shizuku 應用程式。**

📦 下載：**[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### 應用程式截圖

<p align="center">
  <img src="./screenshots/zh-TW.png" alt="Pixel IMS &amp; APN Tuner — IMS：已註冊 (VoWiFi)" width="320">
</p>

---

### 問題概述

Google Pixel 裝置出廠預設僅針對 Google 認證名單內的電信業者啟用 VoLTE、Wi-Fi 通話（VoWiFi）與 5G。使用未認證地區電信商（例如香港 CSL、1O1O、SmarTone、3HK、CMHK、Club SIM、SoSIM，以及澳門或海外未認證地區）的 SIM / eSIM 時，會發生以下限制：

- **語音通話切換至 3G 或 2G**（在已關閉 3G 網路的地區則無法撥打或接聽電話），且通話期間行動數據中斷。
- 系統 SIM 卡設定中**不顯示 VoLTE、Wi-Fi 通話（VoWiFi）與 5G 開關**。
- **進出電梯、地鐵或地下室短暫切換至 3G 後，VoLTE 會鎖定 30 分鐘**（預設 APN 觸發 `invalid P-CSCF` 錯誤）。缺少專用 `ims`、`xcap` 與 `mms` APN 亦會導致 MMS、來電轉接與 VoWiFi 無法運作。
- **部分電信業者會檢查 SIP `User-Agent` 標頭並拒絕未認證的 Google Pixel**，儘管 Pixel 6–10（Samsung Shannon 數據機）與 Pixel 11（聯發科 M90 / AOSP `ImsStack`）完全符合 3GPP IMS 標準。

**Pixel IMS & APN Tuner** 透過單一獨立應用程式（約 800 KB）解決上述限制：
- **內建電信業者資料庫（`1,902` 個設定檔：`964` 家 MNO + `938` 家 MVNO；Pixel 上依 `SPN` / `GID1` / `IMSI` 比對 `877` 個未認證設定檔）：** 擷取自 **Samsung Galaxy S26** 韌體與 GSMA TS.32（`ts32profileupdate.json`）增量更新。自動寫入含防 3G 鎖定位元遮罩的永久 **Internet、IMS、MMS 與 XCAP APN**。
- **完整 IMS 信令參數：** 設定電信商 `XCAP` 與 `BSF`（GBA）伺服器與連接埠、`ISIM`/`USIM` 相容回退、三方 VoLTE 會議通話 URI、IMS 簡訊與 USSD、通話保留 `RTP`/`RTCP` 防斷線、`SIP`/`IPsec`/`GRUU`/`5G NR` 緊急通話/`single-SA ePDG`（針對 Pixel 11）以及 SIP `reg_expires` 計時器。
- **啟用 IMS 與 5G 功能：** 開啟 VoLTE、VoWiFi、VoNR、5G NSA/SA、ViLTE 視訊通話與副卡數據備援通話（Cross-SIM），並支援套用 **Samsung S26 IMS User-Agent**（包含 CSL HK 等 `75` 家 MNO 與 `57` 家 MVNO 專屬格式）。
- **維持系統完整性：** 完全於本機運作，免 Root、免解鎖 Bootloader、免電腦、免 Shizuku。網銀 App、Google 錢包（NFC 感應支付）與系統 OTA 更新皆正常運作。

---

### 快速開始

#### 步驟 1：初始設定（僅一次）

1. 將裝置連線至 Wi-Fi 網路（住家、公司或行動熱點皆可）。
   > **說明：** 僅在啟動無線偵錯時需要 Wi-Fi。套用設定後，僅使用行動數據即可正常運作 VoLTE 與 5G。
2. 開啟 **設定 → 關於手機**，連續點擊 7 次 **「版本號碼」** 以開啟 **開發人員選項**。
3. 開啟 **設定 → 系統 → 開發人員選項 → 無線偵錯**，打開開關。
4. 在系統提示中勾選 **「一律允許透過這個網路進行偵錯」** 並點擊 **允許**。
   > **OEM 系統說明：** 在 **Xiaomi MIUI / HyperOS** 上，請同時開啟 **「USB 偵錯（安全設定）」**。在 **ColorOS / OxygenOS / Realme UI** 上，請開啟 **「停用權限監控」**。
5. 開啟 **Pixel IMS & APN Tuner**，授予系統提示的權限（電話、通知，以及 Android 17+ 上的區域網路 / 附近裝置權限）。
6. 點擊 **本機 ADB 通道** 卡片中的 **「開始配對」**。應用程式將顯示配對通知並開啟 **無線偵錯**。
7. 點擊 **「使用配對碼配對裝置」**，保持 6 位數配對碼視窗開啟。
8. 開啟通知面板，點擊 **「輸入配對碼」**，輸入 6 位數字並傳送。
9. 返回應用程式，確認 **本機 ADB 通道** 顯示 **「已連線 — 可套用設定」**。

#### 步驟 2：標準操作

1. 檢查 SIM 卡面板。應用程式已依據電信業者自動勾選建議功能。
2. 點擊 **「套用」**（雙卡裝置可點擊 **「套用到所有 SIM 卡」**）。
3. 等待 3–5 秒，確認狀態顯示 **「IMS：已註冊」** 與 **「生效功能：VoLTE, …」**。
4. 若啟用了 **VoWiFi**，請點擊 **「SIM 設定」** → **Wi-Fi 通話**，開啟開關並選擇偏好模式。

---

### 狀態指示、功能選項與按鈕參考

#### SIM 卡面板狀態指示

- **`電信業者設定檔：<名稱>（<MCCMNC>）· <模式> / <旗標>`** —— 已比對內建 1,902 個設定檔資料庫（`964` 家 MNO + `938` 家 MVNO；Pixel 上為 `877` 個）：
  - `LTE_WIFI`：支援 VoLTE 與 VoWiFi。
  - `LTE_ONLY`：僅支援 VoLTE。
  - `EVS`：支援 3GPP EVS（HD+ Voice）。
  - `USSI`：支援 IMS 通道 USSD 代碼。
  - `ePDG`：包含 Samsung S26 `Iwlan` / `ePDG` IKEv2 參數。
  - `MVNO`：依 `SPN`、`GID1` 或 `IMSI` 符合虛擬電信規則。
- **`Google 認證電信商（Pixel 原廠設定檔）`** —— 該電信商已內建 Google 官方 `CarrierSettings` 原廠設定檔。原廠已啟用的功能以 `(系統設定檔)` 鎖定，Samsung S26 User-Agent 與 APN 寫入自動停用；僅未開啟的功能（`5G NSA/SA`、`VoNR`、`ViLTE`、`LTE+`）透過差量方式按需啟用，不更動原廠 ePDG、XCAP、編解碼器或 MTU 參數。
- **`標準 GSMA 設定檔 #4 / #6（保留原廠上網 APN）`** —— 既不在資料庫中也未獲 Google 認證。套用 **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4（VoLTE）/ Profile #6（VoWiFi）** 標準設定（[參考說明](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)；`SIP QoS Preconditions`、`ISIM`/`USIM` 回退、18 小時 `Iwlan` 重協商與 NAT-T/DPD 計時器），保留既有上網/MMS APN，並提供選用的 **標準 3GPP "ims" APN** 開關。
- **`IMS：已註冊 (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS：未註冊`** —— 即時顯示電信商語音伺服器註冊狀態及目前無線接入技術。
- **`生效功能：...`** —— 直接從 Android `CarrierConfigLoader` 讀取目前生效旗標（如 `VoLTE · VoWiFi · 5G NSA/SA · EVS`）。
- **帶 `(系統設定檔)` 的鎖定核取方塊** —— 保護原廠已啟用的功能不被誤關。

#### 主要功能選項

| 選項 | 功能說明 |
| :--- | :--- |
| **VoLTE（4G 通話）** | 透過 4G LTE 進行高音質語音通話，不切換至 3G/2G，通話期間維持行動數據連線。建議所有 LTE 網路開啟。 |
| **VoWiFi（Wi-Fi 通話與圖示）** | 在行動訊號弱或無訊號區域透過 Wi-Fi 撥接電話與收發簡訊。預設為 **透過 Wi-Fi 通話** 並保留 SIM 設定中的手動選擇；對非 Google 認證網路套用源自 Samsung S26 `epdg_apns_conf.xml` 的 **`Iwlan` / `ePDG` IKEv2 參數**（`214` 組：專屬 ePDG FQDN/IP、`DEVICE_IDENTITY` IMEI、`MODP 3072/4096` DH 群組、Child SA PFS 與 IKE/ESP 重協商計時器）。 |
| **VoNR（5G 通話）** | 通話時直接維持在 5G NR 網路，不降回 4G LTE。 |
| **5G NSA/SA 與 NR 訊號格校準** | 啟用 **5G NSA 與 5G SA**（`[1, 2]`），開放 `USER` / `CARRIER` NR 網路位元遮罩與 `EN-DC`，防止未啟用 VoNR 時自動關閉 5G SA（`ims.sa_disable_policy_int = 0`），並將狀態列 **5G NR 訊號格（`SS-RSRP`）** 對齊至標準 4G LTE 刻度（`[-128, -118, -108, -98]` dBm）。 |
| **電信業者 APN（Internet, IMS, MMS, XCAP · 1902 個）** | 寫入經驗證的 Samsung S26 APN（`Internet`、`MMS`、含 4G/5G/IWLAN 遮罩的 `IMS`、`XCAP`，以及 Android 13–17 同步 L3 `MTU`：`mtu` / `mtu_v4` / `mtu_v6`）。**重新開機後永久保留。** |
| **標準 3GPP "ims" APN（IPv4v6, 4G/5G/Wi-Fi）** | 僅在 GSMA 設定檔下顯示。在不更動既有上網或 MMS APN 的前提下建立標準 `ims` APN。 |

#### 進階功能選項（`進階 ▸`）

| 進階選項 | 功能說明 |
| :--- | :--- |
| **Samsung S26 IMS User-Agent** | 將 SIP `User-Agent` 標頭設為認證 **Samsung Galaxy S26**（含 `75` 家 MNO 與 `57` 家 MVNO 專屬格式及預設格式）。解決電信業者阻擋未認證 Pixel 註冊的問題。僅當資料庫定義了該業者專屬 `User-Agent` 時自動勾選。 |
| **EVS 音訊編解碼器（HD+ Voice）** | 在 **Pixel 6–10（`ShannonImsService`）** 與 **Pixel 11（`com.android.imsstack` / 聯發科 M90）** 上依 Samsung S26 `imsprofile.json` + `ts32profileupdate.json` 設定 **3GPP EVS（最高 32 kHz `nb-swb`，`5.9–24.4 kbps`）**、`AMR-WB` / `AMR-NB` 回退、**SIP `UDP → TCP` MTU（`mss_size`，VoWiFi 下限制 `≤ 1200` 位元組）**、**`RTP`/`RTCP` 與通話保留防斷線**、**`SIP`/`IPsec`/加密演算法/`GRUU`**（Pixel 11）以及 **SIP 計時器（`T1`/`T2`/`T4`/`B`…`J`，`reg_expires`）**。對支援 EVS 的 `417` 個設定檔（`302` MNO + `115` MVNO）自動勾選。 |
| **ViLTE（4G/5G 視訊通話）** | 開啟內建「電話」應用程式的電信原生視訊通話功能。在 Pixel 11+（`com.android.imsstack`）上設定 3GPP CVO 視訊方向（`urn:3gpp:video-orientation`）與週期性 H.264 關鍵影格。 |
| **漫遊 VoWiFi** | 允許在國外漫遊時使用 Wi-Fi 通話，並開放漫遊偏好模式設定。 |
| **IMS 通話設定（UT / XCAP）** | 直接透過 4G、5G 與 Wi-Fi（`XCAP`）設定來電轉接、插播與通話限制，無需切換至 2G/3G（自動套用 `XCAP`/`BSF` 伺服器與連接埠、三方 VoLTE 會議通話 URI 及 IMS 簡訊）。 |
| **IMS 通道 USSD 代碼（3G 回退）** | 透過 4G、5G 與 VoWiFi 發送 USSD 代碼（`USSD_OVER_IMS_PREFERRED`），無 IMS 時自動回退至 3G/2G。 |
| **副卡數據備援通話（Cross-SIM）** | 雙卡裝置上，當主卡無訊號時借用副卡的行動數據收發語音通話與簡訊。 |
| **LTE+ / 4G+ 載波聚合與圖示** | 移除 Pixel 隱藏頻寬門檻以如實顯示 `LTE+` / `4G+` 圖示，並在 Tensor 機型（Pixel 6–10）上啟用 Samsung Shannon RIL 的 `LTE_CA_ENABLEMENT`（`12300`）節點。 |
| **顯示 4G / 4G+ 圖示（取代 LTE）** | 將狀態列 `LTE` 改為 `4G` / `4G+`（`show_4g_for_lte_data_icon_bool = true`）。 |
| **5G+ 圖示（Sub-6 NR Advanced）** | 設定 AOSP `NetworkTypeController`（`5g_icon_configuration_string`、全球 Sub-6 `NgranBands`、純 NR 頻寬門檻 `>= 40 MHz`、5G SA 圖示支援、解除 `PCO` 限制及 `RRC_IDLE` 狀態保持），於寬頻 Sub-6 TDD（`n41`/`n77`/`n78`/`n79`）與 5G NR 載波聚合下顯示 `5G+`。 |
| **Wi-Fi 通話偏好模式** | 直接設定 `ImsMmTelManager` 偏好（**預設**、**Wi-Fi 優先**、**行動網路優先**或**僅限 Wi-Fi**）。 |
| **自訂電信業者名稱** | 自訂狀態列與鎖定畫面的電信業者名稱（`carrier_name_string`，適合 MVNO 與漫遊 eSIM）。 |
| **解鎖設定中的手動 APN 編輯** | 解除電信業者對手動新增與編輯 APN 的鎖定。 |

#### 操作按鈕與底部「選項」

- **「套用」** —— 將所選設定寫入該 SIM 卡並重新註冊 IMS。
- **「重設」** —— 清除該 SIM 卡的所有覆寫，還原原廠 APN 與系統預設設定檔。
- **「SIM 設定」** —— 直接開啟該 SIM 卡的 Android 系統設定頁面。
- **「套用到所有 SIM 卡」** *(雙卡啟用時顯示)* —— 依序為所有啟用的 SIM 卡套用設定。
- **「啟動後自動套用」** *(位於 **選項** 中)* —— 建議於 Android 16 QPR2+ 與 Android 17+ 開啟。**APN**（以及 **Pixel 6–10 上的基礎 VoLTE**）永久保存在 `telephony.db` 中，而 `CarrierConfig` 工作階段值（**Pixel 11+ 上的 VoLTE、VoWiFi、5G / VoNR、S26 User-Agent、Cross-SIM**）會在關機時重設。勾選後，應用程式會在開機、系統 OTA 或應用程式更新、更換 SIM / eSIM 或外部重設 `CarrierConfig`（例如退出 `*#*#4636#*#*`）後透過 Wi-Fi 自動還原設定。若無線偵錯已停止則自動啟動，並於插入其他 SIM 卡時清除舊卡槽覆寫。
- **「閒置時自動停用無線偵錯」** *(位於 **選項** 中，預設停用)* —— 於離開應用程式、閒置 60 秒及背景套用完成後自動將 `adb_wifi_enabled` 設為 `0`，節省電量並關閉常駐通知。需勾選 **「一律允許透過這個網路進行偵錯」**。於 Android 12–17 點擊 **「套用」** 時會自動啟動（**「待機 — 無線偵錯已停止（點擊套用時自動啟動）」**）。於 Android 18+，Android 禁止自動啟動（`MANAGE_DEBUGGING`）。應用程式仍會在離開及背景套用後透過 ADB shell 停止無線偵錯。請於下次套用前或重新啟動後手動開啟無線偵錯。
- **「網路連線檢測 (Captive Portal)」** *(可展開卡片)* —— 設定 `Settings.Global` 全域 `captive_portal_http_url` 與 `captive_portal_https_url`（`generate_204`）檢測伺服器，內建全球預設（**Google**、**Cloudflare**、**GrapheneOS**）與中國大陸 / OEM 預設（**Samsung** `connectivity.samsung.com.cn`、**小米**、**華為**、**vivo**、**OPPO / OnePlus**、**V2EX**），支援多次請求平均延遲測試 **「測試 (204)」** 及 `NetworkStack` 系統覆蓋項偵測，重新啟動後持續生效。
- **右上角「語言」按鈕** —— 在 15 種介面語言之間切換。
- **「診斷」** *(位於 **日誌** 卡片中)* —— 於本機產生除錯報告並執行自動健檢（衝突的 IMS 工具、遭停用的系統套件、介面開關與實際生效 `CarrierConfig` 比對、`siminfo` / MMTel 狀態、5G NR / EN-DC 准入鏈路與目前頻段、作用中 PDN 連線、APN 清單及 IMS/IWLAN/基頻事件摘要），支援預覽、複製、匯出 `.txt` 或於瀏覽器開啟 GitHub Issue 表單（符合 GDPR：無任何自動上傳，門號、IMSI、ICCID、IMEI/EID、私人網域、IP 與基地台 ID 均於本機去識別化）。
- **底部「檢查更新」按鈕** —— 僅於手動點擊時透過 HTTPS 查詢 GitHub Releases（無任何背景連線），有新版本時可開啟下載頁面。

---

### 疑難排解（FAQ）

<details>
<summary><b>1. 點擊「套用」後仍顯示「IMS：未註冊」，該檢查什麼？</b></summary>

1. 確認門號已在電信業者端**開通 VoLTE 服務**。
2. 確認手機目前處於 **4G（LTE）或 5G** 訊號下。
3. 若電信業者不支援 VoWiFi，請取消勾選 **VoWiFi（Wi-Fi 通話與圖示）** 後再點一次 **「套用」**。
4. 開關一次 **飛航模式**（等待 5–10 秒再關閉）。
</details>

<details>
<summary><b>2. 在戶外沒有 Wi-Fi 的情況下重新開機，設定會消失嗎？</b></summary>

- **所有 APN（`Internet`、`IMS`、`MMS`、`XCAP`）與 Pixel 6–10（`ShannonImsService`）的基礎 VoLTE 在重新開機後不會消失**（無需 Wi-Fi，永久保存在 `telephony.db` 中）。
- **在 Android 12–15 及 Android 16（QPR2 之前）上：** 所有設定皆永久保存（`[persistent]`）。
- **在 Android 16 QPR2+ 與 Android 17+ 上：** `CarrierConfig` 工作階段功能（**Pixel 11+（`com.android.imsstack`）上的 VoLTE、VoWiFi、5G / VoNR、S26 User-Agent、Cross-SIM、ViLTE、LTE+ / 5G+ 圖示**）會在關機時重設；請保留本應用程式並勾選 **「啟動後自動套用」**，連上信任的 Wi-Fi 後即可自動還原。
</details>

<details>
<summary><b>3. 先前已配對過，但「本機 ADB 通道」顯示「未連線」，需要重新配對嗎？</b></summary>

**不需要。** 連上已授權的 Wi-Fi 網路並點擊 **「檢查」** —— 若重開機後系統關閉了無線偵錯，應用程式會自動重新啟動並連線。
</details>

<details>
<summary><b>4. 顯示「IMS：已註冊」，但 Wi-Fi 通話（VoWiFi）未運作？</b></summary>

點擊 **「SIM 設定」** → **Wi-Fi 通話**，開啟開關並選擇 **「透過 Wi-Fi 通話」**。測試時可開啟飛航模式，再單獨打開 Wi-Fi 撥打電話。
</details>

<details>
<summary><b>5. 會影響 Google 錢包（NFC 感應支付）、網銀 App 與 OTA 更新嗎？</b></summary>

**不會。** 不解鎖 Bootloader、不 Root、不修改 `/system` 磁區，且無任何背景外部連線（ADB 僅透過本機 `127.0.0.1` 迴路運作；外部請求僅在手動點擊 **「測試 (204)」** 或 **「檢查更新」** 時發起）。Google 錢包、銀行 App 與官方 OTA 更新皆正常運作。
</details>

<details>
<summary><b>6. 如何還原回原廠預設設定？</b></summary>

在 ADB 通道已連線（或待機）狀態下點擊 SIM 卡面板上的 **「重設」**，或解除安裝應用程式並重新開機，再到系統 APN 選單選擇 **重設為預設值**。
</details>

---

### 技術架構：透過 `ims` APN 位元遮罩防止切換至 3G 後的 30 分鐘鎖定

在未認證電信業者下，Pixel 原廠缺少專用 `ims` APN（或手動新增 APN 時位元遮罩維持為 `0` = 允許包含 2G/3G 的所有網路）。短暫切換至 **3G**（電梯、地鐵、地下室）時，Android 會在 3G 上請求 `IMS PDN` 並收到空位址 `P-CSCF = []`，觸發 `ShannonImsService` 的 `BLOCK_PDN_BY_INVALID_PCSCF = 1` 保護，導致 **VoLTE 與 VoWiFi 鎖定 30–90 分鐘**。`ApnProvisioner` 在寫入 `ims` APN 時同步設定排除 2G/3G 的位元遮罩（`LTE_WIFI`：`network_type_bitmask` 與 `lingering_network_type_bitmask = 659456`、`bearer_bitmask = 663552`；`LTE_ONLY`：`528384`、`532480`），使 3G 下正常中斷 IMS，返回 4G/5G 後 1–2 秒內重新註冊。若在發起 LTE `ims` 連線請求期間訊號由 4G 變為 3G，萬用字元 APN 3G 閘道器可能在 Android 中斷 3G 工作階段（`RAT_NOT_ALLOWED`）前回傳 `P-CSCF = []`。針對 Pixel 6–10（`ImsStack.SHANNON`）上的非 Google 認證 SIM 卡，`Config` 會設定 `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`。它亦會將鎖定計時器設為三星 S26 的 `reg_retry_base_time` 值（預設 `30,000 ms`，而非 `1,800,000 ms`）。

---

### 從原始碼建置

```sh
./build.sh    # 產生 pixel-ims-apn-tuner.apk
```

#### 更新電信業者資料庫（`generate-carrier-db.py`）

儲存庫已內建 `res/raw/carrier_db.json`，一般建置不需要韌體檔案。若需透過 [`generate-carrier-db.py`](./generate-carrier-db.py)（標準 Python 3）重新產生資料庫：

<details>
<summary><b>所需輸入檔案與取得方式</b></summary>

1. **Google Pixel 檔案**（`./firmware/pixel/CarrierSettings/`）：`carrier_list.pb`、`others.pb` 與所有 `*.pb` —— 免 Root 透過 ADB 從 Pixel 擷取（`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`），或從官方映像檔（[developers.google.com/android/images](https://developers.google.com/android/images)）解開 `product.img` 取得。
2. **Samsung One UI（Exynos / Shannon 數據機機型）檔案**（`./firmware/samsung/`）：`/system/etc/apns-conf.xml`、選用的 `ts32profileupdate.json`、`/system/etc/epdg_apns_conf.xml` 與 `/system/build.prop`，以及 `/system/priv-app/imsservice/imsservice.apk` 內 `res/raw/` 中的 `mnomap.json`、`imsswitch.json`、`imsprofile.json`、`globalsettings.json` —— 免 Root 從 Exynos 版 Galaxy（S24/S25/S26 `B` 型號）`adb pull` 擷取，或從官方韌體（`SM-S942B` 等）解開 `system.img` 取得。
3. **執行產生並重新建置：** `./generate-carrier-db.py --update && ./build.sh` *（`./firmware/` 已列入 `.gitignore`，請僅於本機保存韌體檔案）。*
</details>

---

### 致謝與參考開源專案

**本專案原創設計與實作：** 自動設定專為 IMS 最佳化的永久 **電信業者 APN**（`Internet`、防止 3G `invalid P-CSCF` 鎖定的 `IMS`、`MMS`、`XCAP`），以及將 Google Pixel 原廠資料庫與同屬 Shannon 數據機家族的 Samsung Galaxy S26 韌體交叉比對建構出 `CARRIER_DB`，皆為本專案的原創設計與獨立實作。

本機 ADB 通道與 `CarrierConfig` 覆寫機制基於以下開源專案建構：

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** —— 本機迴路無線偵錯 + `UiAutomation` 獨立架構與免 Gradle 的 `build.sh` 建置流程。
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** —— Pixel `CarrierConfig` 修補、`ims.ims_user_agent_string` 覆寫、保留無障礙服務的 `UiAutomation` 旗標以及雙卡 IMS 處理。
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** —— 特權 `Instrumentation`（`--no-restart`）、Android 14–17 MMTEL/Entitlement 繞過鍵值與權限自動授予。
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** —— 無線偵錯自動啟動（`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`）、綁定 Wi-Fi 的 `JobScheduler` 啟動後套用、Android 12–13 分離執行及 `ICarrierConfigLoader` 讀取。
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** —— `--no-hidden-api-checks` 參數、獨立 ViLTE 開關、SIM 卡系統設定捷徑與多卡批次套用。
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** 與 **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** —— 內建 ADB over TLS / SPAKE2 用戶端與 Android 隱藏 API 存取。
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)**（[NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)）與 **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** —— 公開市場 **GSMA Profile #4（VoLTE）/ Profile #6（VoWiFi）** 官方技術規範（`Table 6a Test Profiles`）及全球 VoLTE 回退技術參考。

---

## 授權條款

[MIT](./LICENSE) —— 基於 [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing) 開發。
