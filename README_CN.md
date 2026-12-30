# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [**简体中文**](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**在 Google Pixel 6–11 与兼容 Android 12–17+ 设备（Samsung One UI、小米 HyperOS/MIUI、一加/OPPO、高通骁龙、联发科、紫光展锐及 PixelOS / LineageOS 等系统）上配置持久化运营商 APN，并启用 VoLTE、VoWiFi、VoNR 与 5G NSA/SA。无需 Root、无需电脑，也无需安装外部 Shizuku 应用。**

📦 下载：**[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### 应用截图

<p align="center">
  <img src="./screenshots/zh-CN.png" alt="Pixel IMS &amp; APN Tuner — IMS：已注册 (VoWiFi)" width="320">
</p>

---

### 问题概述

Google Pixel 设备出厂默认仅为 Google 认证名录内的运营商启用 VoLTE、Wi-Fi 通话（VoWiFi）与 5G。使用未认证地区运营商（例如中国移动、中国联通、中国电信、中国广电，以及港澳或海外运营商）的 SIM 卡时，会出现以下限制：

- **语音通话切换至 3G 或 2G**（在已关闭 3G/2G 的地区则无法拨打或接听电话），且通话期间移动数据中断。
- 系统 SIM 卡设置中**不显示 VoLTE、Wi-Fi 通话（VoWiFi）和 5G 开关**。
- **进入电梯、地铁或地库短暂切换至 3G 后，VoLTE 会锁定 30 分钟**（默认 APN 触发 `invalid P-CSCF` 错误）。缺少专用 `ims`、`xcap` 与 `mms` APN 还会导致彩信、呼叫转移和 VoWiFi 无法运行。
- **部分运营商会检查 SIP `User-Agent` 标头并拒绝未认证的 Google Pixel**，尽管 Pixel 6–10（Samsung Shannon 基带）与 Pixel 11（联发科 M90 / AOSP `ImsStack`）完全符合 3GPP IMS 标准。

**Pixel IMS & APN Tuner** 通过单一独立应用（约 800 KB）解决上述限制：
- **内置运营商数据库（`1,902` 个配置：`964` 家 MNO + `938` 家 MVNO；Pixel 上按 `SPN` / `GID1` / `IMSI` 匹配 `877` 个未认证配置）：** 提取自 **Samsung Galaxy S26** 固件与 GSMA TS.32（`ts32profileupdate.json`）增量更新。自动写入带防 3G 锁定位掩码的持久化 **Internet、IMS、MMS 和 XCAP APN**。
- **完整 IMS 信令参数：** 配置运营商 `XCAP` 与 `BSF`（GBA）服务器和端口、`ISIM`/`USIM` 兼容回退、三方 VoLTE 会议通话 URI、IMS 短信与 USSD、通话保持 `RTP`/`RTCP` 防断线、`SIP`/`IPsec`/`GRUU`/`5G NR` 紧急呼叫/`single-SA ePDG`（适配 Pixel 11）以及 SIP `reg_expires` 定时器。
- **启用 IMS 与 5G 功能：** 开启 VoLTE、VoWiFi、VoNR、5G NSA/SA、ViLTE 视频通话与副卡数据备份通话（Cross-SIM），并支持启用 **Samsung S26 IMS User-Agent**（含 `75` 家 MNO 与 `57` 家 MVNO 专属模板）。
- **保持系统完整性：** 完全在本机运行，免 Root、免解锁 Bootloader、免电脑、免 Shizuku。手机银行、微信/支付宝支付、Google Wallet 以及系统 OTA 更新均正常运行。

---

### 快速开始

#### 步骤 1：初始设置（仅一次）

1. 将设备连接至 Wi-Fi 网络（家庭、办公或手机热点均可）。
   > **说明：** 仅在启动无线调试时需要 Wi-Fi。设置应用后，仅使用移动数据即可正常运行 VoLTE 和 5G。
2. 打开 **设置 → 关于手机**，连续点击 7 次 **“版本号”** 以开启 **开发者选项**。
3. 打开 **设置 → 系统 → 开发者选项 → 无线调试**，开启开关。
4. 在系统提示中勾选 **“始终允许在此网络上进行调试”** 并点击 **允许**。
   > **OEM 系统说明：** 在 **Xiaomi MIUI / HyperOS** 上，请同时开启 **“USB 调试（安全设置）”**。在 **ColorOS / OxygenOS / Realme UI** 上，请开启 **“禁止权限监控”**。
5. 打开 **Pixel IMS & APN Tuner**，授予系统提示的权限（电话、通知，以及 Android 17+ 上的本地网络 / 附近设备权限）。
6. 点击 **本地 ADB 通道** 卡片中的 **“开始配对”**。应用将显示配对通知并打开 **无线调试**。
7. 点击 **“使用配对码配对设备”**，保持 6 位配对码窗口开启。
8. 打开通知面板，点击 **“输入配对码”**，输入 6 位数字并发送。
9. 返回应用，确认 **本地 ADB 通道** 显示 **“已连接 — 可应用设置”**。

#### 步骤 2：标准操作

1. 检查 SIM 卡面板。应用已根据运营商自动勾选推荐功能。
2. 点击 **“应用”**（双卡设备可点击 **“应用到所有 SIM 卡”**）。
3. 等待 3–5 秒，确认状态显示 **“IMS：已注册”** 与 **“生效功能：VoLTE, …”**。
4. 若启用了 **VoWiFi**，请点击 **“SIM 设置”** → **WLAN 通话 / Wi-Fi 通话**，打开开关并选择通话偏好模式。

---

### 状态指示、功能选项与按钮参考

#### SIM 卡面板状态指示

- **`运营商配置：<名称>（<MCCMNC>）· <模式> / <标志>`** —— 已匹配内置 1,902 个配置数据库（`964` 家 MNO + `938` 家 MVNO；Pixel 上为 `877` 个）：
  - `LTE_WIFI`：支持 VoLTE 与 VoWiFi。
  - `LTE_ONLY`：仅支持 VoLTE。
  - `EVS`：支持 3GPP EVS（HD+ Voice）。
  - `USSI`：支持 IMS 通道 USSD 代码。
  - `ePDG`：包含 Samsung S26 `Iwlan` / `ePDG` IKEv2 参数。
  - `MVNO`：按 `SPN`、`GID1` 或 `IMSI` 匹配虚拟运营商规则。
- **`Google 认证运营商（Pixel 原厂配置）`** —— 该运营商已内置 Google 官方 `CarrierSettings` 原厂配置。原厂已启用的功能以 `(系统配置)` 锁定，Samsung S26 User-Agent 与 APN 写入自动停用；仅未开启的功能（`5G NSA/SA`、`VoNR`、`ViLTE`、`LTE+`）通过增量方式按需启用，不修改原厂 ePDG、XCAP、编解码器或 MTU 参数。
- **`标准 GSMA 配置 #4 / #6（保留原厂上网 APN）`** —— 既不在数据库中也未获 Google 认证。应用 **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4（VoLTE）/ Profile #6（VoWiFi）** 标准配置（[参考说明](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)；`SIP QoS Preconditions`、`ISIM`/`USIM` 回退、18 小时 `Iwlan` 重协商及 NAT-T/DPD 定时器），保留现有上网/彩信 APN，并提供可选的 **标准 3GPP "ims" APN** 开关。
- **`IMS：已注册 (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS：未注册`** —— 实时显示运营商语音服务器注册状态及当前无线接入技术。
- **`生效功能：...`** —— 直接从 Android `CarrierConfigLoader` 读取当前生效标志（如 `VoLTE · VoWiFi · 5G NSA/SA · EVS`）。
- **带 `(系统配置)` 的锁定复选框** —— 保护原厂已启用的功能不被误关。

#### 主要功能选项

| 选项 | 功能说明 |
| :--- | :--- |
| **VoLTE（4G 通话）** | 通过 4G LTE 进行高清语音通话，不切换至 3G/2G，通话期间保持移动数据不断网。建议所有 LTE 网络开启。 |
| **VoWiFi（Wi-Fi 通话与图标）** | 在蜂窝信号弱或无信号区域通过 Wi-Fi 拨接电话与收发短信。默认设为 **WLAN 网络优先** 并保留 SIM 设置中的手动选择；对非 Google 认证网络应用源自 Samsung S26 `epdg_apns_conf.xml` 的 **`Iwlan` / `ePDG` IKEv2 参数**（`214` 组：专属 ePDG FQDN/IP、`DEVICE_IDENTITY` IMEI、`MODP 3072/4096` DH 组、Child SA PFS 及 IKE/ESP 重协商定时器）。 |
| **VoNR（5G 通话）** | 通话时直接驻留在 5G NR 网络，不回退至 4G LTE。 |
| **5G NSA/SA 与 NR 信号格校准** | 启用 **5G NSA 与 5G SA**（`[1, 2]`），开放 `USER` / `CARRIER` NR 网络位掩码与 `EN-DC`，防止未开启 VoNR 时自动关闭 5G SA（`ims.sa_disable_policy_int = 0`），并将状态栏 **5G NR 信号格（`SS-RSRP`）** 对齐到标准 4G LTE 刻度（`[-128, -118, -108, -98]` dBm）。 |
| **运营商 APN（Internet, IMS, MMS, XCAP · 1902 个）** | 写入经验证的 Samsung S26 APN（`Internet`、`MMS`、带 4G/5G/IWLAN 掩码的 `IMS`、`XCAP`，以及 Android 13–17 同步 L3 `MTU`：`mtu` / `mtu_v4` / `mtu_v6`）。**重启后永久保留。** |
| **标准 3GPP "ims" APN（IPv4v6, 4G/5G/Wi-Fi）** | 仅在 GSMA 配置下显示。在不修改现有上网或彩信 APN 的前提下创建标准 `ims` APN。 |

#### 高级功能选项（`高级 ▸`）

| 高级选项 | 功能说明 |
| :--- | :--- |
| **Samsung S26 IMS User-Agent** | 将 SIP `User-Agent` 标头设为认证 **Samsung Galaxy S26**（含 `75` 家 MNO 与 `57` 家 MVNO 专属模板及默认模板）。解决运营商拦截未认证 Pixel 注册的问题。仅当数据库定义了该运营商专属 `User-Agent` 时自动勾选。 |
| **EVS 音频编解码器（HD+ Voice）** | 在 **Pixel 6–10（`ShannonImsService`）** 与 **Pixel 11（`com.android.imsstack` / 联发科 M90）** 上按 Samsung S26 `imsprofile.json` + `ts32profileupdate.json` 配置 **3GPP EVS（最高 32 kHz `nb-swb`，`5.9–24.4 kbps`）**、`AMR-WB` / `AMR-NB` 回退、**SIP `UDP → TCP` MTU（`mss_size`，VoWiFi 下限制 `≤ 1200` 字节）**、**`RTP`/`RTCP` 与通话保持防断线**、**`SIP`/`IPsec`/加密算法/`GRUU`**（Pixel 11）以及 **SIP 定时器（`T1`/`T2`/`T4`/`B`…`J`，`reg_expires`）**。对支持 EVS 的 `417` 个配置（`302` MNO + `115` MVNO）自动勾选。 |
| **ViLTE（4G/5G 视频通话）** | 开启系统“电话”应用的运营商原生视频通话功能。在 Pixel 11+（`com.android.imsstack`）上配置 3GPP CVO 视频方向（`urn:3gpp:video-orientation`）和周期性 H.264 关键帧。 |
| **漫游 VoWiFi** | 允许在境外漫游时使用 Wi-Fi 通话，并解锁漫游偏好模式设置。 |
| **IMS 呼叫设置（UT / XCAP）** | 直接通过 4G、5G 和 Wi-Fi（`XCAP`）设置呼叫转移、呼叫等待与呼叫限制，无需切换至 2G/3G（自动配置 `XCAP`/`BSF` 服务器与端口、三方 VoLTE 会议通话 URI 及 IMS 短信）。 |
| **IMS 通道 USSD 代码（3G 回退）** | 通过 4G、5G 和 VoWiFi 发送 USSD 代码（`USSD_OVER_IMS_PREFERRED`），无 IMS 时自动回退至 3G/2G。 |
| **副卡数据备份通话（Cross-SIM）** | 双卡设备上，当主卡无信号时借用副卡的移动数据收发语音通话与短信。 |
| **LTE+ / 4G+ 载波聚合与图标** | 移除 Pixel 隐藏带宽门限以如实显示 `LTE+` / `4G+` 图标，并在 Tensor 机型（Pixel 6–10）上启用 Samsung Shannon RIL 的 `LTE_CA_ENABLEMENT`（`12300`）节点。 |
| **显示 4G / 4G+ 图标（替代 LTE）** | 将状态栏 `LTE` 替换为 `4G` / `4G+`（`show_4g_for_lte_data_icon_bool = true`）。 |
| **5G+ 图标（Sub-6 NR Advanced）** | 配置 AOSP `NetworkTypeController`（`5g_icon_configuration_string`、全球 Sub-6 `NgranBands`、纯 NR 带宽门限 `>= 40 MHz`、5G SA 图标支持、解除 `PCO` 限制及 `RRC_IDLE` 状态保持），在宽频 Sub-6 TDD（`n41`/`n77`/`n78`/`n79`）与 5G NR 载波聚合（5GA）下显示 `5G+`。 |
| **WLAN 通话偏好模式** | 直接设置 `ImsMmTelManager` 偏好（**默认**、**优先使用 WLAN**、**优先使用移动网络**或**仅使用 WLAN**）。 |
| **自定义运营商名称** | 自定义状态栏与锁屏显示的运营商文字（`carrier_name_string`，适合广电/虚拟运营商及漫游 eSIM）。 |
| **解锁设置中的手动 APN 编辑** | 解除运营商配置对手动添加和编辑 APN 的锁定。 |

#### 操作按钮与底部「选项」

- **“应用”** —— 将所选设置写入该 SIM 卡并重新注册 IMS。
- **“重置”** —— 清除该 SIM 卡的所有覆盖项，恢复出厂 APN 与系统默认配置。
- **“SIM 设置”** —— 直接打开该 SIM 卡的 Android 系统设置页面。
- **“应用到所有 SIM 卡”** *(双卡激活时显示)* —— 依次为所有激活的 SIM 卡应用配置。
- **“启动后自动应用”** *(位于 **选项** 中)* —— 推荐在 Android 16 QPR2+ 与 Android 17+ 上开启。**APN**（以及 **Pixel 6–10 上的基础 VoLTE**）持久保存在 `telephony.db` 中，而 `CarrierConfig` 会话值（**Pixel 11+ 上的 VoLTE、VoWiFi、5G / VoNR、S26 User-Agent、Cross-SIM**）会在关机时重置。勾选后，应用会在开机、系统 OTA 或应用更新、更换 SIM / eSIM 或外部重置 `CarrierConfig`（例如退出 `*#*#4636#*#*`）后通过 Wi-Fi 自动恢复配置。若无线调试已停止则自动启动，并在插入其他 SIM 卡时清理旧卡槽覆盖项。
- **“空闲时自动停用无线调试”** *(位于 **选项** 中，默认停用)* —— 在退出应用、空闲 60 秒及后台应用完成后自动将 `adb_wifi_enabled` 设为 `0`，节省电量并关闭常驻通知。需勾选 **“始终允许在此网络上进行调试”**。在 Android 12–17 上点击 **“应用”** 时会自动启动（**“待机 — 无线调试已停止（点击应用时自动启动）”**）。在 Android 18+ 上，Android 禁止自动启动（`MANAGE_DEBUGGING`）。应用仍会在退出及后台应用后通过 ADB shell 停止无线调试。请在下次应用前或重启后手动开启无线调试。
- **“联网检测 (Captive Portal)”** *(可展开卡片)* —— 配置 `Settings.Global` 全局 `captive_portal_http_url` 与 `captive_portal_https_url`（`generate_204`）探测地址，内置全球节点预设（**Google**、**Cloudflare**、**GrapheneOS**）与中国大陆 / OEM 预设（**Samsung** `connectivity.samsung.com.cn`、**小米**、**华为**、**vivo**、**OPPO / 一加**、**V2EX**），支持多次请求平均延迟检测 **“测试 (204)”** 及 `NetworkStack` 系统覆盖项识别，重启后持久保留。
- **右上角“语言”按钮** —— 在 15 种界面语言之间切换。
- **“诊断”** *(位于 **日志** 卡片中)* —— 在本地生成排障报告并执行自动体检（冲突的 IMS 工具、被精简禁用的系统组件、界面开关与实际生效 `CarrierConfig` 对比、`siminfo` / MMTel 状态、5G NR / EN-DC 准入链路与当前频段、活动 PDN 会话、APN 列表及 IMS/IWLAN/基带事件摘要），支持预览、复制、导出 `.txt` 或在浏览器打开 GitHub Issue 表单（符合 GDPR：无任何自动上传，手机号、IMSI、ICCID、IMEI/EID、私人域名、IP 与基站 ID 均在本机脱敏）。
- **底部“检查更新”按钮** —— 仅在手动点击时通过 HTTPS 查询 GitHub Releases（无任何后台联网），发现新版本时可一键打开下载页面。

---

### 故障排查（FAQ）

<details>
<summary><b>1. 点击“应用”后仍显示“IMS：未注册”，应检查什么？</b></summary>

1. 确认手机号码已在运营商侧**开通 VoLTE 高清通话业务**。
2. 确认手机当前连接至 **4G（LTE）或 5G** 网络。
3. 若运营商不支持 VoWiFi（例如中国大陆多数地区仅提供 VoLTE），请取消勾选 **VoWiFi（Wi-Fi 通话与图标）** 后再次点击 **“应用”**。
4. 开启 **飞行模式** 5–10 秒后再关闭。
</details>

<details>
<summary><b>2. 在户外没有 Wi-Fi 的情况下重启手机，设置会失效吗？</b></summary>

- **所有 APN（`Internet`、`IMS`、`MMS`、`XCAP`）与 Pixel 6–10（`ShannonImsService`）的基础 VoLTE 在重启后不会失效**（无需 Wi-Fi，永久保存在 `telephony.db` 中）。
- **在 Android 12–15 及 Android 16（QPR2 之前）上：** 所有配置均永久保存（`[persistent]`）。
- **在 Android 16 QPR2+ 与 Android 17+ 上：** `CarrierConfig` 会话功能（**Pixel 11+（`com.android.imsstack`）上的 VoLTE、VoWiFi、5G / VoNR、S26 User-Agent、Cross-SIM、ViLTE、LTE+ / 5G+ 图标**）在关机时重置；请保留本应用并勾选 **“启动后自动应用”**，连接受信 Wi-Fi 后即可自动恢复。
</details>

<details>
<summary><b>3. 之前已配对，但“本地 ADB 通道”显示“未连接”，需要重新配对吗？</b></summary>

**不需要。** 连接已授权的 Wi-Fi 网络并点击 **“检查”** —— 若重启后系统关闭了无线调试，应用会自动重新启动并连接。
</details>

<details>
<summary><b>4. 显示“IMS：已注册”，但 Wi-Fi 通话（VoWiFi）未生效？</b></summary>

点击 **“SIM 设置”** → **WLAN 通话 / Wi-Fi 通话**，开启开关并选择 **“优先使用 WLAN 网络通话”**。测试时可开启飞行模式，再单独打开 Wi-Fi 拨打电话。
</details>

<details>
<summary><b>5. 会影响银行 App、微信/支付宝、Google Wallet 或 OTA 更新吗？</b></summary>

**不会。** 无需解锁 Bootloader、无需 Root、不修改 `/system` 分区，且无任何后台外部联网（ADB 仅使用本机 `127.0.0.1` 回环通信；外部请求仅在手动点击 **“测试 (204)”** 或 **“检查更新”** 时发起）。银行 App、移动支付、Google Wallet 和官方 OTA 更新均正常使用。
</details>

<details>
<summary><b>6. 如何恢复到出厂默认设置？</b></summary>

在 ADB 通道已连接（或待机）状态下点击 SIM 卡面板上的 **“重置”**，或者卸载应用并重启设备，然后在系统 APN 菜单中选择 **重置为默认设置**。
</details>

---

### 技术架构：通过 `ims` APN 位掩码防止切换至 3G 后的 30 分钟锁定

在未认证运营商下，Pixel 原厂缺少专用 `ims` APN（或手动新建 APN 时位掩码保持为 `0` = 允许包含 2G/3G 的所有网络）。短暂切换至 **3G**（电梯、地铁、地库）时，Android 会在 3G 上请求 `IMS PDN` 并收到空地址 `P-CSCF = []`，触发 `ShannonImsService` 的 `BLOCK_PDN_BY_INVALID_PCSCF = 1` 保护，导致 **VoLTE 与 VoWiFi 锁定 30–90 分钟**。`ApnProvisioner` 在写入 `ims` APN 时同步设置排除 2G/3G 的位掩码（`LTE_WIFI`：`network_type_bitmask` 与 `lingering_network_type_bitmask = 659456`、`bearer_bitmask = 663552`；`LTE_ONLY`：`528384`、`532480`），使 3G 下正常断开 IMS，返回 4G/5G 后 1–2 秒内重新注册。若在发起 LTE `ims` 连接请求期间信号从 4G 变为 3G，通配符 APN 3G 网关可能在 Android 断开 3G 会话（`RAT_NOT_ALLOWED`）前返回 `P-CSCF = []`。对于 Pixel 6–10（`ImsStack.SHANNON`）上的非 Google 认证 SIM 卡，`Config` 会设置 `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`。它还会将锁定计时器设为三星 S26 的 `reg_retry_base_time` 值（默认 `30,000 ms`，而非 `1,800,000 ms`）。

---

### 从源码构建

```sh
./build.sh    # 生成 pixel-ims-apn-tuner.apk
```

#### 更新运营商数据库（`generate-carrier-db.py`）

仓库已内置 `res/raw/carrier_db.json`，普通构建无需固件文件。如需使用 [`generate-carrier-db.py`](./generate-carrier-db.py)（标准 Python 3）重新生成数据库：

<details>
<summary><b>所需输入文件与获取方式</b></summary>

1. **Google Pixel 文件**（`./firmware/pixel/CarrierSettings/`）：`carrier_list.pb`、`others.pb` 及所有 `*.pb` —— 免 Root 通过 USB ADB 从 Pixel 提取（`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`），或从官方镜像（[developers.google.com/android/images](https://developers.google.com/android/images)）解包 `product.img` 获取。
2. **Samsung One UI（Exynos / Shannon 基带机型）文件**（`./firmware/samsung/`）：`/system/etc/apns-conf.xml`、可选的 `ts32profileupdate.json`、`/system/etc/epdg_apns_conf.xml` 与 `/system/build.prop`，以及 `/system/priv-app/imsservice/imsservice.apk` 内 `res/raw/` 下的 `mnomap.json`、`imsswitch.json`、`imsprofile.json`、`globalsettings.json` —— 免 Root 从 Exynos 版 Galaxy（S24/S25/S26 `B` 版）`adb pull` 提取，或从官方固件（`SM-S942B` 等）解包 `system.img` 提取。
3. **执行生成并重新构建：** `./generate-carrier-db.py --update && ./build.sh` *（`./firmware/` 已列入 `.gitignore`，请仅在本地保存固件文件）。*
</details>

---

### 致谢与参考开源项目

**本项目原创设计与实现：** 自动配置面向 IMS 的持久化 **运营商 APN**（`Internet`、带 3G `invalid P-CSCF` 防锁定保护的 `IMS`、`MMS`、`XCAP`），以及将 Google Pixel 原厂数据库与同属 Shannon 基带家族的 Samsung Galaxy S26 固件交叉比对构建 `CARRIER_DB`，均为本项目的原创设计与独立实现。

本地 ADB 通道与 `CarrierConfig` 覆盖机制基于以下开源项目构建：

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** —— 本机回环无线调试 + `UiAutomation` 独立架构与免 Gradle 的 `build.sh` 构建流程。
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** —— Pixel `CarrierConfig` 补丁、`ims.ims_user_agent_string` 覆盖、保留无障碍服务的 `UiAutomation` 标志以及双卡支持。
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** —— 特权 `Instrumentation`（`--no-restart`）、Android 14–17 MMTEL/Entitlement 绕过键值与权限自动授予。
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** —— 无线调试自动启动（`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`）、绑定 Wi-Fi 的 `JobScheduler` 启动后应用、Android 12–13 分离执行及 `ICarrierConfigLoader` 读取。
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** —— `--no-hidden-api-checks` 参数、ViLTE 选项、SIM 系统设置快捷入口及多卡批量应用。
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** 与 **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** —— 内置 ADB over TLS / SPAKE2 客户端与 Android 隐藏 API 访问。
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)**（[NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)）与 **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** —— 公开市场 **GSMA Profile #4（VoLTE）/ Profile #6（VoWiFi）** 官方规范（`Table 6a Test Profiles`）及全球 VoLTE 回退技术参考。

---

## 开源许可

[MIT](./LICENSE) —— 基于 [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing) 构建。
