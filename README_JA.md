# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [**日本語**](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Google Pixel 6–11 および Android 12–17+ 対応端末（Samsung One UI、Xiaomi HyperOS/MIUI、OnePlus/OPPO、Qualcomm Snapdragon、MediaTek、Unisoc、PixelOS / LineageOS 等）で永続的な通信事業者 APN を構成し、VoLTE・VoWiFi・VoNR・5G NSA/SA を有効化します。Root 権限、PC、外部アプリ（Shizuku）は不要です。**

📦 ダウンロード：**[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### スクリーンショット

<p align="center">
  <img src="./screenshots/ja.png" alt="Pixel IMS &amp; APN Tuner — IMS：登録済み (VoWiFi)" width="320">
</p>

---

### 課題の概要

Google Pixel 端末は、Google の認定リストに含まれる通信事業者の SIM に対してのみ標準で VoLTE・Wi-Fi 通話（VoWiFi）・5G を有効化します。未認定キャリアや海外キャリアの SIM カードを使用すると、以下の制約が発生します：

- **音声通話時に 3G / 2G へ切り替わる**（3G 停波エリアでは発着信不可）、または通話中にモバイルデータ通信が切断されます。
- SIM 設定画面に **VoLTE・Wi-Fi 通話（VoWiFi）・5G のスイッチが表示されません**。
- **エレベーターや地下で一時的に 3G へ移行した後、30 分間 VoLTE がロックされます**（標準 APN での `invalid P-CSCF` エラー）。また `ims`・`xcap`・`mms` APN が存在しないため、MMS・着信転送・VoWiFi が動作しません。
- **一部の通信事業者は SIP `User-Agent` ヘッダーを検査し、未認定の Google Pixel を拒否します**（Pixel 6–10 の Samsung Shannon モデムおよび Pixel 11 の MediaTek M90 / AOSP `ImsStack` は 3GPP IMS 標準に準拠しています）。

**Pixel IMS & APN Tuner** は、単体の軽量アプリケーション（約 800 KB）でこれらを解決します：
- **内蔵キャリア データベース（`1,902` 件：`964` MNO + `938` MVNO；Pixel では `SPN` / `GID1` / `IMSI` 判定による未認定 `877` 件）：** **Samsung Galaxy S26** ファームウェアおよび GSMA TS.32（`ts32profileupdate.json`）差分より抽出。3G ロックを防止する無線ビットマスク付きの永続 APN（**Internet・IMS・MMS・XCAP**）を書き込みます。
- **完全な IMS シグナリング設定：** キャリア別 `XCAP` / `BSF`（GBA）サーバーとポート、`ISIM`/`USIM` フォールバック、VoLTE 三者通話 URI、IMS 経由の SMS/USSD、保留通話の `RTP`/`RTCP` 切断保護、`SIP`/`IPsec`/`GRUU`/`5G NR` 緊急通報/`single-SA ePDG`（Pixel 11 向け）、および SIP `reg_expires` タイマーを構成します。
- **IMS および 5G 機能の有効化：** VoLTE・VoWiFi・VoNR・5G NSA/SA・ViLTE・Cross-SIM バックアップ通話を有効化し、必要に応じて **Samsung S26 IMS User-Agent**（`75` MNO / `57` MVNO の専用テンプレートを含む）を適用します。
- **システム整合性の維持：** Root・ブートローダー解錠・PC・Shizuku なしで端末内部のみで動作します。Google ウォレット（タッチ決済）、銀行アプリ、Android OTA アップデートは通常どおり動作します。

---

### クイックスタート

#### 手順 1：初回セットアップ（1 回のみ）

1. 端末を Wi-Fi ネットワーク（自宅・職場・テザリング等）に接続します。
   > **注記：** Wi-Fi が必要なのはワイヤレス デバッグの起動時のみです。設定適用後はモバイルデータ通信のみで VoLTE と 5G が動作します。
2. **設定 → デバイス情報** を開き、**「ビルド番号」**を 7 回タップして **開発者向けオプション** を有効にします。
3. **設定 → システム → 開発者向けオプション → ワイヤレス デバッグ** を開き、スイッチをオンにします。
4. 確認画面で **「このネットワークで常に許可する」** を選択し、**許可** をタップします。
   > **OEM 端末の注記：** **Xiaomi MIUI / HyperOS** では **「USB デバッグ（セキュリティ設定）」** を有効にしてください。**ColorOS / OxygenOS / Realme UI** では **「権限監視を無効化」** を有効にしてください。
5. **Pixel IMS & APN Tuner** を開き、要求される権限（電話、通知、および Android 17+ のローカルネットワーク / 付近のデバイス）を許可します。
6. **ローカル ADB チャネル** カードの **「ペア設定を開始」** をタップします。通知が表示され、**ワイヤレス デバッグ** が開きます。
7. **「ペア設定コードによるデバイスのペア設定」** をタップします。6 桁のコード ダイアログを開いたままにします。
8. 通知パネルを開き、通知の **「コード入力」** をタップして 6 桁のコードを入力し、送信します。
9. アプリに戻り、**ローカル ADB チャネル** が **「接続済み — 設定を適用できます」** と表示されることを確認します。

#### 手順 2：通常操作

1. SIM カード パネルを確認します。通信事業者に適した推奨機能が自動選択されています。
2. **「適用」**（デュアル SIM 環境では **「すべての SIM に適用」**）をタップします。
3. 3〜5 秒待ち、**「IMS：登録済み」** と **「有効な機能：VoLTE, …」** が表示されることを確認します。
4. **VoWiFi** を有効にした場合は、**「SIM 設定」** → **Wi-Fi 通話** を開き、スイッチをオンにして優先モードを選択します。

---

### ステータス表示・設定項目・ボタンのリファレンス

#### SIM カードのステータス表示

- **`通信事業者プロファイル：<名称>（<MCCMNC>）· <モード> / <フラグ>`** — 内蔵 1,902 件データベース（`964` MNO + `938` MVNO；Pixel では `877` 件）に一致したことを示します：
  - `LTE_WIFI`：VoLTE・VoWiFi 両対応。
  - `LTE_ONLY`：VoLTE のみ対応。
  - `EVS`：3GPP EVS（HD+ Voice）対応。
  - `USSI`：IMS 経由の USSD コード対応。
  - `ePDG`：Samsung S26 `Iwlan` / `ePDG` IKEv2 パラメータ収録。
  - `MVNO`：`SPN` / `GID1` / `IMSI` による MVNO ルール一致。
- **`Google 認定キャリア（Pixel 標準プロファイル）`** — Google 公式の `CarrierSettings` プロファイルが存在します。標準で有効な機能は `(システム標準)` としてロックされ、Samsung S26 User-Agent と APN 書き込みは無効化されます。未対応機能（`5G NSA/SA`、`VoNR`、`ViLTE`、`LTE+`）のみ、標準の ePDG・XCAP・コーデック・MTU に触れず差分で有効化できます。
- **`標準 GSMA プロファイル #4 / #6（標準 Internet APN を維持）`** — データベース未収録かつ Google 未認定のキャリアです。**[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4（VoLTE）/ Profile #6（VoWiFi）**（[解説](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)；`SIP QoS Preconditions`、`ISIM`/`USIM` フォールバック、18 時間 `Iwlan` rekey・NAT-T/DPD タイマー）を適用し、既存の Internet/MMS APN を維持したまま **標準 3GPP「ims」APN** オプションを表示します。
- **`IMS：登録済み (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS：未登録`** — IMS 音声サーバーへの登録状態と現在の無線方式をリアルタイム表示します。
- **`有効な機能：...`** — Android の `CarrierConfigLoader` から有効フラグ（例：`VoLTE · VoWiFi · 5G NSA/SA · EVS`）を直接読み取って表示します。
- **`(システム標準)` 付きロック項目** — 標準で有効な機能の誤解除を防止します。

#### メイン設定項目

| 項目 | 機能 |
| :--- | :--- |
| **VoLTE（4G 通話）** | 3G/2G へ切り替えずに 4G LTE で HD 音声通話を行い、通話中のデータ通信を維持します。すべての LTE キャリアで推奨されます。 |
| **VoWiFi（Wi-Fi 通話とアイコン）** | 携帯電波が弱い場所や圏外でも Wi-Fi 経由で通話・SMS を行います。SIM 設定の手動選択を維持しつつ標準で **Wi-Fi 経由で通話** を設定し、Google 未認定のキャリアに Samsung S26 `epdg_apns_conf.xml` 由来の **`Iwlan` / `ePDG` IKEv2 パラメータ**（`214` 件：専用 ePDG FQDN/IP、`DEVICE_IDENTITY` IMEI、`MODP 3072/4096` DH グループ、Child SA PFS、IKE/ESP 再鍵タイマー）を適用します。 |
| **VoNR（5G 通話）** | 4G LTE へ戻らず 5G NR 上で直接音声通話を行います。 |
| **5G NSA/SA と NR 電波表示補正** | **5G NSA と 5G SA**（`[1, 2]`）を有効化し、`USER` / `CARRIER` NR ビットマスクと `EN-DC` を開放し、VoNR 非利用時の 5G SA 自動無効化を防ぎ（`ims.sa_disable_policy_int = 0`）、**5G NR アンテナ表示（`SS-RSRP`）** を標準 4G LTE スケール（`[-128, -118, -108, -98]` dBm）に揃えます。 |
| **通信事業者 APN（Internet, IMS, MMS, XCAP · 1902 件）** | Samsung S26 由来の検証済み APN（`Internet`、`MMS`、4G/5G/IWLAN マスク付き `IMS`、`XCAP`、および Android 13–17 向け同期 L3 `MTU`：`mtu` / `mtu_v4` / `mtu_v6`）を書き込みます。**再起動後も永続保持されます。** |
| **標準 3GPP「ims」APN（IPv4v6, 4G/5G/Wi-Fi）** | GSMA プロファイル適用時のみ表示されます。既存の Internet/MMS APN を維持したまま標準 `ims` APN を作成します。 |

#### 詳細設定項目（`詳細 ▸`）

| 詳細項目 | 機能 |
| :--- | :--- |
| **Samsung S26 IMS User-Agent** | SIP `User-Agent` ヘッダーを認証済み **Samsung Galaxy S26** に設定します（`75` MNO / `57` MVNO の個別フォーマットと標準プロファイル）。未認定 Pixel を拒否するキャリアでの登録失敗を解消します。データベースにキャリア固有 `User-Agent` がある場合のみ自動選択されます。 |
| **EVS 音声コーデック（HD+ Voice）** | **Pixel 6–10（`ShannonImsService`）** と **Pixel 11（`com.android.imsstack` / MediaTek M90）** で Samsung S26 `imsprofile.json` + `ts32profileupdate.json` から **3GPP EVS（最大 32 kHz `nb-swb`、`5.9–24.4 kbps`）**、`AMR-WB` / `AMR-NB` フォールバック、**SIP `UDP → TCP` MTU（`mss_size`、VoWiFi 時 `≤ 1200` バイト）**、**`RTP`/`RTCP`・保留通話保護**、**`SIP`/`IPsec`/暗号/`GRUU`**（Pixel 11）、**SIP タイマー（`T1`/`T2`/`T4`/`B`…`J`、`reg_expires`）** を構成します。EVS 対応 `417` 件（`302` MNO + `115` MVNO）で自動選択されます。 |
| **ViLTE（4G/5G ビデオ通話）** | 標準「電話」アプリでのキャリア網ビデオ通話を有効化します。Pixel 11+（`com.android.imsstack`）では 3GPP CVO 映像回転（`urn:3gpp:video-orientation`）と定期 H.264 キーフレームを設定します。 |
| **ローミング時の VoWiFi** | 海外ローミング時の Wi-Fi 通話と優先モード選択を有効化します。 |
| **IMS 通話設定（UT / XCAP）** | 着信転送・キャッチホン・発着信規制を 2G/3G へ落とさず 4G・5G・Wi-Fi（`XCAP`）経由で設定します（キャリア別 `XCAP`/`BSF` サーバー・ポート、VoLTE 三者通話 URI、IMS SMS を適用）。 |
| **IMS 経由の USSD コード（3G フォールバック）** | USSD コードを 4G・5G・VoWiFi 経由で送信し（`USSD_OVER_IMS_PREFERRED`）、IMS 圏外時は 3G/2G へ自動フォールバックします。 |
| **第 2 SIM 経由のバックアップ通話（Cross-SIM）** | デュアル SIM 環境で、圏外の SIM の通話・SMS を第 2 SIM のモバイルデータ通信経由で処理します。 |
| **LTE+ / 4G+ キャリアアグリゲーションとアイコン** | Pixel の帯域幅しきい値を解除して `LTE+` / `4G+` を表示し、Tensor 機（Pixel 6–10）で Samsung Shannon RIL の `LTE_CA_ENABLEMENT`（`12300`）ノードを有効化します。 |
| **4G / 4G+ アイコン表示（LTE の代わり）** | ステータスバーに `LTE` の代わりとして `4G` / `4G+` を表示します（`show_4g_for_lte_data_icon_bool = true`）。 |
| **5G+ アイコン（Sub-6 NR Advanced）** | AOSP `NetworkTypeController`（`5g_icon_configuration_string`、Sub-6 `NgranBands`、純 NR 帯域幅しきい値 `>= 40 MHz`、5G SA 対応、`PCO` 制限解除、`RRC_IDLE` 保持）を構成し、広帯域 Sub-6（`n41`/`n77`/`n78`/`n79`）および 5G NR-CA 接続時に `5G+` を表示します。 |
| **Wi-Fi 通話の優先モード** | `ImsMmTelManager` の優先モード（**標準**・**Wi-Fi を優先**・**モバイルネットワークを優先**・**Wi-Fi のみ**）を直接設定します。 |
| **キャリア表示名** | ステータスバーとロック画面に任意のキャリア名（`carrier_name_string`）を表示します（MVNO や海外 eSIM に便利）。 |
| **設定画面での手動 APN 編集を許可** | Android 設定画面での手動 APN 追加・編集のロックを解除します。 |

#### 操作ボタンと「オプション」

- **「適用」** — 選択した設定を SIM に書き込み、IMS 再登録を実行します。
- **「リセット」** — 上書き設定を解除し、標準 APN とシステム標準プロファイルを復元します。
- **「SIM 設定」** — 対象 SIM の Android システム設定画面を開きます。
- **「すべての SIM に適用」** *(2 枚有効時)* — 有効なすべての SIM に順番に設定を適用します。
- **「起動後に自動適用」** *(**オプション** 内)* — Android 16 QPR2 以降および Android 17+ で推奨します。**APN**（および **Pixel 6–10 の基本 VoLTE**）は `telephony.db` に永続保存されますが、`CarrierConfig` のセッション値（**Pixel 11+ の VoLTE・VoWiFi・5G / VoNR・S26 User-Agent・Cross-SIM**）は電源オフ時にリセットされます。選択すると、起動後、システム OTA・アプリ更新後、SIM / eSIM 切り替え後、または外部からの `CarrierConfig` リセット後（`*#*#4636#*#*` 終了時など）に Wi-Fi 経由で設定を自動復元します。停止中のワイヤレス デバッグを自動開始し、別の SIM を挿入した際は前のスロット上書きを消去します。
- **「待機時にワイヤレス デバッグを自動停止」** *(**オプション** 内、標準オフ)* — アプリ終了時・60 秒無操作時・バックグラウンド適用完了後に `adb_wifi_enabled = 0` を設定し、省電力化と常駐通知の消去を行います。**「このネットワークで常に許可する」** が必要です。Android 12–17 では **「適用」** をタップすると自動で再開します（**「待機中 — ワイヤレス デバッグ停止中（適用時に自動開始）」**）。Android 18+ では Android が自動起動を防止します（`MANAGE_DEBUGGING`）。アプリは終了時およびバックグラウンド適用後に引き続き ADB シェルを通じてワイヤレス デバッグを停止します。次回の適用前または再起動後は手動でオンにしてください。
- **「インターネット接続判定 (Captive Portal)」** *(折りたたみカード)* — `Settings.Global` の `captive_portal_http_url` と `captive_portal_https_url`（`generate_204`）を設定します。グローバルプリセット（**Google**、**Cloudflare**、**GrapheneOS**）、中国・OEM プリセット（**Samsung** `connectivity.samsung.com.cn`、**Xiaomi**、**Huawei**、**vivo**、**OPPO / OnePlus**、**V2EX**）、複数リクエストの平均応答計測 **「テスト (204)」**、および `NetworkStack` オーバーレイ検出に対応し、再起動後も維持されます。
- **「診断」** *(**ログ** カード内のボタン)* — 競合する IMS ツール、無効化されたシステムパッケージ、UI と実効 `CarrierConfig` の差分、`siminfo` / MMTel 設定、5G NR / EN-DC の許可状況と接続バンド、有効な PDN セッション、APN 一覧、および IMS/IWLAN/無線イベントの自動点検を含む診断レポートを端末内で作成し、プレビュー・コピー・`.txt` 共有・ブラウザでの GitHub Issue フォーム起動に対応します（GDPR 準拠：自動送信なし、電話番号・IMSI・ICCID・IMEI/EID・個人ドメイン・IP・セルID を端末内で伏せ字化）。
- **「アップデートを確認」** *(画面下部のボタン)* — タップしたときのみ HTTPS で GitHub Releases を確認し（バックグラウンド通信なし）、新しいバージョンがある場合はダウンロードページを開きます。

---

### トラブルシューティング（FAQ）

<details>
<summary><b>1.「適用」をタップしても「IMS：未登録」のままです。何を確認すべきですか？</b></summary>

1. **通信事業者の契約で VoLTE オプションが有効か**確認してください。
2. 端末が **4G（LTE）または 5G** に接続されているか確認してください。
3. キャリアが VoWiFi 非対応の場合は、**VoWiFi（Wi-Fi 通話とアイコン）** のチェックを外して再度 **「適用」** をタップしてください。
4. **機内モード**を 5〜10 秒オンにしてからオフにしてください。
</details>

<details>
<summary><b>2. Wi-Fi のない場所で再起動しても設定は維持されますか？</b></summary>

- **すべての APN（`Internet` / `IMS` / `MMS` / `XCAP`）と Pixel 6–10（`ShannonImsService`）の基本 VoLTE は再起動後も維持されます**（Wi-Fi なしで `telephony.db` に永続保存）。
- **Android 12–15 および Android 16（QPR2 未満）：** 全項目が永続保存されます（`[persistent]`）。
- **Android 16 QPR2 以降・Android 17+：** `CarrierConfig` セッション機能（**Pixel 11+（`com.android.imsstack`）の VoLTE・VoWiFi・5G / VoNR・S26 User-Agent・Cross-SIM・ViLTE・LTE+ / 5G+ アイコン**）は電源オフ時にリセットされます。アプリをアンインストールせず **「起動後に自動適用」** を選択しておくと、許可済み Wi-Fi 接続後に自動復元されます。
</details>

<details>
<summary><b>3. 以前にペア設定したのに「ローカル ADB チャネル」が「未接続」と表示されます。再ペアリングが必要ですか？</b></summary>

**いいえ。** 許可済みの Wi-Fi に接続して **「確認」** をタップすれば、再起動後に停止したワイヤレス デバッグも自動で起動します。
</details>

<details>
<summary><b>4.「IMS：登録済み」ですが Wi-Fi 通話（VoWiFi）になりません。</b></summary>

**「SIM 設定」** → **Wi-Fi 通話** を開き、スイッチをオンにして **「Wi-Fi 経由で通話」** を選択してください。確認時は機内モードをオンにした状態で Wi-Fi をオンにし、発信テストを行ってください。
</details>

<details>
<summary><b>5. Google ウォレット、銀行アプリ、OTA アップデートに影響はありますか？</b></summary>

**いいえ。** Root やブートローダー解錠は不要で、`/system` の改変やバックグラウンドの外部通信も一切行いません（ADB は端末内 `127.0.0.1` のみ。外部リクエストは **「テスト (204)」** または **「アップデートを確認」** をタップしたときのみ実行されます）。タッチ決済、銀行アプリ、OTA アップデートは通常どおり利用できます。
</details>

<details>
<summary><b>6. 工場出荷時の設定に戻すには？</b></summary>

ADB チャネル接続済み（または待機中）の状態で SIM カードの **「リセット」** をタップするか、アプリをアンインストールして再起動し、Android の APN 設定で **初期設定にリセット** を選択してください。
</details>

---

### 技術アーキテクチャ：`ims` APN ビットマスクによる 3G 移行時の 30 分ロック防止

未認定キャリアでは標準の `ims` APN が無く（手動追加 APN もビットマスクが `0`＝2G/3G を含む全回線許可）、一時的に **3G** へ移行した際に Android が 3G 上で `IMS PDN` を要求して空の `P-CSCF = []` を受け取り、`ShannonImsService` の `BLOCK_PDN_BY_INVALID_PCSCF = 1` により **30〜90 分間 VoLTE / VoWiFi がロック**されます。`ApnProvisioner` は `ims` APN に 2G/3G を除外したビットマスク（`LTE|IWLAN|NR`：`network_type_bitmask` / `lingering_network_type_bitmask = 659456`・`bearer_bitmask = 663552`、`LTE|NR`：`528384`・`532480`）を設定し、3G では正常に切断して 4G/5G 復帰後 1〜2 秒で再登録します。LTE `ims` 接続要求中に信号が 4G から 3G へ変わると、ワイルドカード APN 3G ゲートウェイが 3G セッション切断（`RAT_NOT_ALLOWED`）前に `P-CSCF = []` を返す場合があります。Pixel 6–10（`ImsStack.SHANNON`）の Google 未認定 SIM では、`Config` が `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1` を設定します。さらにブロックタイマーを Samsung S26 の `reg_retry_base_time` 値（既定 `30,000 ms`、`1,800,000 ms` ではない）に設定します。

---

### ソースからのビルド

```sh
./build.sh    # pixel-ims-apn-tuner.apk を生成
```

#### キャリア データベースの更新（`generate-carrier-db.py`）

`res/raw/carrier_db.json` はリポジトリに含まれています。[`generate-carrier-db.py`](./generate-carrier-db.py)（標準 Python 3）で再生成する場合：

<details>
<summary><b>必要な入力ファイルと取得手順</b></summary>

1. **Google Pixel ファイル**（`./firmware/pixel/CarrierSettings/`）：`carrier_list.pb`、`others.pb`、`*.pb` — Root 不要で実機から `adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings` で取得するか、公式 Pixel イメージ（[developers.google.com/android/images](https://developers.google.com/android/images)）の `product.img` から展開します。
2. **Samsung One UI（Exynos / Shannon モデム機）ファイル**（`./firmware/samsung/`）：`/system/etc/apns-conf.xml`、`ts32profileupdate.json`・`/system/etc/epdg_apns_conf.xml`・`/system/build.prop`（任意）、および `/system/priv-app/imsservice/imsservice.apk` 内の `res/raw/{mnomap,imsswitch,imsprofile,globalsettings}.json` — Exynos 版 Galaxy（S24/S25/S26 の `B` 型番）から Root 不要で `adb pull` するか、公式ファームウェア（`SM-S942B` 等）の `system.img` から展開します。
3. **実行：** `./generate-carrier-db.py --update && ./build.sh`（`./firmware/` は `.gitignore` で除外されています。ファームウェアはローカルのみに保持してください）。
</details>

---

### 謝辞と参考オープンソース プロジェクト

**本プロジェクト独自の設計・実装：** IMS 用の永続 **通信事業者 APN**（3G `invalid P-CSCF` ロック防止付き `IMS`、`Internet`、`MMS`、`XCAP`）の自動構成と、Google Pixel 標準 DB と同じ Shannon モデム系統の Samsung Galaxy S26 ファームウェアを照合して `CARRIER_DB` を構築する手法は、本プロジェクト独自の設計および実装です。

ローカル ADB チャネルと `CarrierConfig` 制御は、以下のオープンソース プロジェクトの知見に基づいています：

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — ローカル ループバック ワイヤレス デバッグ + `UiAutomation` 構成および Gradle 不要の `build.sh` 基盤。
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Pixel `CarrierConfig` パッチ、`ims.ims_user_agent_string` 上書き、ユーザー補助サービスを維持する `UiAutomation` フラグ、デュアル SIM 対応。
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — 特権 `Instrumentation`（`--no-restart`）、Android 14–17 の MMTEL / Entitlement 回避キー、権限自動付与。
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — ワイヤレス デバッグの自動起動（`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`）、Wi-Fi 連動 `JobScheduler` 起動時適用、Android 12–13 デタッチ実行、`ICarrierConfigLoader` 状態取得。
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — `--no-hidden-api-checks` フラグ、ViLTE オプション、SIM 設定ショートカット、全 SIM 一括適用。
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — 内蔵 ADB over TLS / SPAKE2 クライアントおよび非公開 Android API アクセス。
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)**（[NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)）& **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — オープンマーケット向け **GSMA Profile #4（VoLTE）/ Profile #6（VoWiFi）** 仕様（`Table 6a Test Profiles`）および VoLTE フォールバック技術解説。

---

## ライセンス

[MIT](./LICENSE) — [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing) をベースに開発。
