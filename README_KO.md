# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [**한국어**](./README_KO.md) | [Русский](./README_RU.md)

**Google Pixel 6–11 및 호환 Android 12–17+ 기기(Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS 및 LineageOS)에서 영구 통신사 APN을 구성하고 VoLTE, VoWiFi, VoNR 및 5G NSA/SA를 활성화합니다. 루팅, PC 및 외부 앱(Shizuku)이 필요하지 않습니다.**

📦 다운로드: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### 스크린샷

<p align="center">
  <img src="./screenshots/ko.png" alt="Pixel IMS &amp; APN Tuner — IMS: 등록됨 (VoWiFi)" width="320">
</p>

---

### 문제 개요

Google Pixel 기기는 Google 인증 목록에 포함된 국가 및 통신사에 대해서만 기본적으로 VoLTE, Wi-Fi 통화(VoWiFi) 및 5G를 활성화합니다. 한국 통신사(SKT, KT, LG U+, 알뜰폰)나 기타 미인증 국가의 SIM 카드를 장착하면 다음 제한이 발생합니다:

- **통화 시 3G 또는 2G로 전환되거나**(LG U+ 및 3G 종료 지역에서는 수발신 불가) 통화 중 모바일 데이터가 중단됩니다.
- SIM 설정 메뉴에 **VoLTE, Wi-Fi 통화(VoWiFi) 및 5G 스위치가 표시되지 않습니다**.
- **엘리베이터·지하철 등에서 잠깐 3G로 전환된 뒤 30분 동안 VoLTE가 잠깁니다**(기본 APN의 `invalid P-CSCF` 오류). 또한 `ims`, `xcap`, `mms` APN이 없어 착신전환, MMS 및 VoWiFi가 작동하지 않습니다.
- **일부 통신사(SKT/KT/LG U+ 등)는 SIP `User-Agent` 헤더를 검사하여 미인증 Google Pixel의 등록을 거부합니다**(Pixel 6–10의 Samsung Shannon 모뎀과 Pixel 11의 MediaTek M90 / AOSP `ImsStack`은 3GPP IMS 표준과 호환됩니다).

**Pixel IMS & APN Tuner**는 단독 애플리케이션(약 800KB)으로 이러한 제한을 해결합니다:
- **내장 통신사 데이터베이스(`1,902`개 프로필: `964`개 MNO + `938`개 MVNO; Pixel은 `SPN` / `GID1` / `IMSI` 기준 미인증 `877`개):** **Samsung Galaxy S26** 펌웨어 및 GSMA TS.32(`ts32profileupdate.json`) 업데이트에서 추출했습니다. 3G 차단을 방지하는 무선 비트마스크가 적용된 영구 APN(**Internet, IMS, MMS, XCAP**)을 기록합니다.
- **전체 IMS 시그널링 매개변수:** 통신사별 `XCAP` 및 `BSF`(GBA) 서버와 포트, `ISIM`/`USIM` 폴백, 3자 VoLTE 회의 통화 URI, IMS 기반 SMS/USSD, 통화 보류 `RTP`/`RTCP` 끊김 방지, `SIP`/`IPsec`/`GRUU`/`5G NR` 긴급 통화/`single-SA ePDG`(Pixel 11), SIP `reg_expires` 타이머를 구성합니다.
- **IMS 및 5G 기능 활성화:** VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE 및 Cross-SIM 백업 통화를 활성화하며, 선택 시 **Samsung S26 IMS User-Agent**(한국 3사 `TTA-VoLTE/3.0 SM-S942B/...` 포함 `75`개 MNO 및 `57`개 MVNO 규격)를 적용합니다.
- **시스템 무결성 유지:** 루팅, 부트로더 언락, PC, Shizuku 없이 기기 내부에서만 동작합니다. 금융/은행 앱, Google 월렛(NFC 결제) 및 Android OTA 업데이트가 정상 작동합니다.

---

### 빠른 시작

#### 절차 1. 초기 설정 (1회)

1. 기기를 Wi-Fi 네트워크(집, 사무실 또는 핫스팟)에 연결합니다.
   > **참고:** Wi-Fi는 무선 디버깅을 시작할 때만 필요합니다. 설정 적용 후에는 모바일 데이터만으로 VoLTE와 5G가 작동합니다.
2. **설정 → 휴대전화 정보**를 열고 **「빌드 번호」**를 7번 탭하여 **개발자 옵션**을 켭니다.
3. **설정 → 시스템 → 개발자 옵션 → 무선 디버깅**을 열고 스위치를 켭니다.
4. 안내 창에서 **「이 네트워크에서 항상 허용」**을 선택하고 **허용**을 탭합니다.
   > **OEM 참고:** **Xiaomi MIUI / HyperOS**에서는 **「USB 디버깅(보안 설정)」**을 켜세요. **ColorOS / OxygenOS / Realme UI**에서는 **「권한 모니터링 비활성화」**를 켜세요.
5. **Pixel IMS & APN Tuner**를 열고 요청되는 권한(전화, 알림 및 Android 17+의 로컬 네트워크 / 근처 기기)을 허용합니다.
6. **로컬 ADB 채널** 카드에서 **「페어링 시작」**을 탭합니다. 알림이 표시되고 **무선 디버깅**이 열립니다.
7. **「페어링 코드로 기기 페어링」**을 탭합니다. 6자리 코드 창을 열어 둡니다.
8. 알림 패널을 열고 **「코드 입력」**을 탭하여 6자리 코드를 입력한 뒤 전송합니다.
9. 앱으로 돌아와 **로컬 ADB 채널**에 **「연결됨 — 설정 적용 준비 완료」**가 표시되는지 확인합니다.

#### 절차 2. 기본 사용

1. SIM 카드 패널을 확인합니다. 해당 통신사에 권장되는 기능이 자동으로 선택되어 있습니다.
2. **「적용」**(듀얼 SIM 기기에서는 **「모든 SIM에 적용」**)을 탭합니다.
3. 3~5초 후 **「IMS: 등록됨」** 및 **「활성 기능: VoLTE, …」**이 표시되는지 확인합니다.
4. **VoWiFi**를 켠 경우 **「SIM 설정」** → **Wi-Fi 통화**를 열고 스위치를 켠 뒤 선호 모드를 선택합니다.

---

### 상태 표시, 옵션 및 버튼 안내

#### SIM 카드 상태 표시

- **`통신사 프로필: <이름> (<MCCMNC>) · <모드> / <플래그>`** — 내장 1,902개 프로필 데이터베이스(`964`개 MNO + `938`개 MVNO; Pixel은 `877`개)와 일치함을 나타냅니다:
  - `LTE_WIFI`: VoLTE 및 VoWiFi 지원.
  - `LTE_ONLY`: VoLTE만 지원.
  - `EVS`: 3GPP EVS(HD+ Voice) 지원.
  - `USSI`: IMS 기반 USSD 코드 지원.
  - `ePDG`: Samsung S26 `Iwlan` / `ePDG` IKEv2 매개변수 포함.
  - `MVNO`: `SPN`, `GID1` 또는 `IMSI` 기반 알뜰폰/MVNO 규칙 일치.
- **`Google 인증 통신사 (Pixel 기본 프로필)`** — Google 공식 `CarrierSettings` 프로필이 탑재된 통신사입니다. 기본 활성 기능은 `(시스템 프로필)`로 잠기며 Samsung S26 User-Agent 및 APN 기록이 비활성화됩니다. 누락된 기능(`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`)만 기본 ePDG, XCAP, 코덱, MTU 설정을 변경하지 않는 델타 방식으로 추가할 수 있습니다.
- **`표준 GSMA 프로필 #4 / #6 (기본 인터넷 APN 유지)`** — 데이터베이스에 없고 Google 인증도 없는 통신사입니다. **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) Profile #4(VoLTE) / Profile #6(VoWiFi)**([참고](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, `ISIM`/`USIM` 폴백, 18시간 `Iwlan` rekey 및 NAT-T/DPD 타이머)를 적용하고 기존 인터넷/MMS APN을 유지하며 **표준 3GPP "ims" APN** 옵션을 제공합니다.
- **`IMS: 등록됨 (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: 미등록`** — 통신사 음성 서버 연결 상태와 활성 무선 기술을 실시간으로 표시합니다.
- **`활성 기능: ...`** — Android `CarrierConfigLoader`에서 현재 적용된 항목(예: `VoLTE · VoWiFi · 5G NSA/SA · EVS`)을 직접 읽어 표시합니다.
- **`(시스템 프로필)`로 잠긴 항목** — 기본 프로필에서 이미 지원되는 기능이 실수로 해제되지 않도록 보호합니다.

#### 기본 SIM 옵션

| 옵션 | 기능 |
| :--- | :--- |
| **VoLTE (4G 통화)** | 3G/2G 전환 없이 4G LTE에서 HD 음성 통화를 제공하고 통화 중 모바일 데이터를 유지합니다. 모든 LTE 통신사에서 권장됩니다. |
| **VoWiFi (Wi-Fi 통화 및 아이콘)** | 셀룰러 신호가 약하거나 없는 곳에서 Wi-Fi로 통화 및 문자를 수발신합니다. SIM 설정의 수동 선택은 유지하면서 기본값을 **Wi-Fi로 통화**로 지정하며, Google 미인증 통신사에 갤럭시 S26 `epdg_apns_conf.xml` 기반 **`Iwlan` / `ePDG` IKEv2 매개변수**(`214`개 프로필: 전용 ePDG FQDN/IP, `DEVICE_IDENTITY` IMEI, `MODP 3072/4096` DH 그룹, Child SA PFS, IKE/ESP 키 갱신 타이머)를 적용합니다. |
| **VoNR (5G 통화)** | 통화 시 4G LTE로 전환하지 않고 5G NR에서 직접 음성 통화를 유지합니다. |
| **5G NSA/SA 및 NR 신호 표시 보정** | **5G NSA 및 5G SA**(`[1, 2]`)를 활성화하고, `USER` / `CARRIER` NR 비트마스크와 `EN-DC`를 개방하며, VoNR 비활성 시 5G SA 차단을 막고(`ims.sa_disable_policy_int = 0`), **5G NR 신호 막대(`SS-RSRP`)**를 표준 4G LTE 눈금(`[-128, -118, -108, -98]` dBm)에 맞춥니다. |
| **통신사 APN (Internet, IMS, MMS, XCAP · 1902개)** | 검증된 Samsung S26 APN(`Internet`, `MMS`, 4G/5G/IWLAN 마스크가 적용된 `IMS`, `XCAP` 및 Android 13–17 동기화 L3 `MTU`: `mtu` / `mtu_v4` / `mtu_v6`)을 기록합니다. **재시작 후에도 영구 유지됩니다.** |
| **표준 3GPP "ims" APN (IPv4v6, 4G/5G/Wi-Fi)** | GSMA 프로필이 적용된 미확인 통신사에서만 표시됩니다. 기존 인터넷/MMS APN을 유지한 채 표준 `ims` APN을 생성합니다. |

#### 고급 옵션 (`고급 ▸`)

| 고급 옵션 | 기능 |
| :--- | :--- |
| **Samsung S26 IMS User-Agent** | SIP `User-Agent` 헤더를 인증된 **Samsung Galaxy S26**으로 설정합니다(한국 3사 `TTA-VoLTE/3.0` 포함 `75`개 MNO 및 `57`개 MVNO 전용 문자열과 기본 프로필). 미인증 Pixel 차단을 우회할 때 사용합니다. 데이터베이스에 통신사 전용 `User-Agent`가 정의된 경우에만 자동 선택됩니다. |
| **EVS 오디오 코덱 (HD+ Voice)** | **Pixel 6–10(`ShannonImsService`)** 및 **Pixel 11(`com.android.imsstack` / MediaTek M90)**에서 Samsung S26 `imsprofile.json` + `ts32profileupdate.json`으로 **3GPP EVS(최대 32 kHz `nb-swb`, `5.9–24.4 kbps`)**, `AMR-WB` / `AMR-NB` 폴백, **SIP `UDP → TCP` MTU(`mss_size`, VoWiFi 시 최대 `1200` 바이트)**, **`RTP`/`RTCP` 및 통화 보류 보호**, **`SIP`/`IPsec`/암호화/`GRUU`**(Pixel 11), **SIP 타이머(`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**를 구성합니다. EVS 지원 `417`개 프로필(`302` MNO + `115` MVNO)에서 자동 선택됩니다. |
| **ViLTE (4G/5G 영상 통화)** | 기본 전화 앱을 통한 통신사 영상 통화를 활성화합니다. Pixel 11+(`com.android.imsstack`, 한국 450xx 제외)에서 3GPP CVO 영상 방향(`urn:3gpp:video-orientation`)과 주기적 H.264 키프레임을 설정합니다. |
| **로밍 시 VoWiFi** | 해외 로밍 중 Wi-Fi 통화 사용과 로밍 모드 선택을 활성화합니다. |
| **IMS 통화 부가 설정 (UT / XCAP)** | 착신전환, 통화중 대기 및 발착신 제한을 2G/3G 전환 없이 4G, 5G 및 Wi-Fi(`XCAP`)로 관리합니다(`XCAP`/`BSF` 서버·포트, 3자 VoLTE 회의 통화 URI 및 IMS SMS 적용). |
| **IMS 기반 USSD 코드 (3G 폴백)** | USSD 코드를 4G, 5G 및 VoWiFi로 전송하며(`USSD_OVER_IMS_PREFERRED`), IMS 불가 시 3G/2G로 자동 전환합니다. |
| **두 번째 SIM 백업 통화 (Cross-SIM)** | 듀얼 SIM 기기에서 신호가 없는 SIM의 통화 및 문자를 두 번째 SIM의 모바일 데이터를 통해 처리합니다. |
| **LTE+ / 4G+ 주파수 묶음 및 아이콘** | Pixel의 숨겨진 대역폭 기준을 해제하여 주파수 묶음(CA) 작동 시 `LTE+` / `4G+` 아이콘을 표시하고, Tensor 기기(Pixel 6–10)에서 `LTE_CA_ENABLEMENT`(`12300`) 노드를 활성화합니다. |
| **4G / 4G+ 아이콘 표시 (LTE 대신)** | 상태 표시줄에 `LTE` 대신 `4G` / `4G+`를 표시합니다(`show_4g_for_lte_data_icon_bool = true`). |
| **5G+ 아이콘 (Sub-6 NR Advanced)** | AOSP `NetworkTypeController`(`5g_icon_configuration_string`, Sub-6 `NgranBands`, 순수 NR 대역폭 `>= 40 MHz` 기준, 5G SA 아이콘 지원, `PCO` 제한 해제, `RRC_IDLE` 유지)를 구성하여 광대역 Sub-6(`n41`/`n77`/`n78`/`n79`) 및 5G NR-CA에서 `5G+`를 표시합니다. |
| **Wi-Fi 통화 우선 모드** | `ImsMmTelManager` 우선 모드(**기본값**, **Wi-Fi 우선**, **모바일 네트워크 우선**, **Wi-Fi 전용**)를 직접 설정합니다. |
| **통신사 표시 이름** | 상태 표시줄과 잠금 화면에 사용자 지정 통신사 이름(`carrier_name_string`)을 설정합니다(알뜰폰 및 로밍 eSIM에 유용). |
| **설정에서 수동 APN 편집 잠금 해제** | Android 설정에서 잠겨 있는 수동 APN 추가 및 편집을 허용합니다. |

#### 실행 버튼 및 「옵션」

- **「적용」** — 선택한 구성을 SIM에 기록하고 IMS 재등록을 수행합니다.
- **「재설정」** — 모든 오버라이드를 삭제하고 기본 APN 및 시스템 프로필을 복원합니다.
- **「SIM 설정」** — 해당 SIM의 Android 시스템 설정 화면을 엽니다.
- **「모든 SIM에 적용」** *(SIM 2개 활성 시)* — 활성화된 모든 SIM 카드에 순차적으로 구성을 적용합니다.
- **「시작 후 자동 적용」** *(**옵션** 내)* — Android 16 QPR2+ 및 Android 17+에서 권장합니다. **APN**(및 **Pixel 6–10의 기본 VoLTE**)은 `telephony.db`에 영구 유지되지만, `CarrierConfig` 세션 값(**Pixel 11+의 VoLTE, VoWiFi, 5G / VoNR, S26 User-Agent, Cross-SIM**)은 전원을 끄면 초기화됩니다. 선택하면 기기 시작, 시스템 OTA 또는 앱 업데이트, SIM / eSIM 전환, 또는 외부 `CarrierConfig` 초기화(`*#*#4636#*#*` 종료 등) 후 Wi-Fi 연결 시 구성을 자동으로 복원합니다. 중지된 무선 디버깅을 자동으로 시작하며, 다른 SIM을 장착하면 이전 슬롯 오버라이드를 정리합니다.
- **「유휴 시 무선 디버깅 끄기」** *(**옵션** 내, 기본 꺼짐)* — 앱 종료 시, 60초 유휴 후, 백그라운드 적용 후 `adb_wifi_enabled = 0`으로 중지하여 배터리를 절약하고 상단 알림을 닫습니다. **「이 네트워크에서 항상 허용」**이 필요합니다. Android 12–17에서는 **「적용」**을 탭하면 자동으로 시작됩니다(**「대기 — 무선 디버깅 중지됨 (적용 시 자동 시작)」**). Android 18+에서는 Android가 자동 시작을 방지합니다(`MANAGE_DEBUGGING`). 앱은 종료 및 백그라운드 적용 후 계속해서 ADB 셸을 통해 무선 디버깅을 중지합니다. 다음 적용 전이나 재시작 후에는 무선 디버깅을 직접 켜세요.
- **「인터넷 연결 확인 (Captive Portal)」** *(접이식 카드)* — `Settings.Global`의 전역 `captive_portal_http_url` 및 `captive_portal_https_url`(`generate_204`) 서버를 구성합니다. 글로벌 프리셋(**Google**, **Cloudflare**, **GrapheneOS**), 중국·OEM 프리셋(**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), 다중 요청 평균 지연 측정 **「테스트 (204)」** 및 `NetworkStack` 오버레이 감지를 지원하며 재시작 후에도 유지됩니다.
- **「진단」** *(**로그** 카드 내 버튼)* — 충돌하는 IMS 앱, 비활성화된 시스템 패키지, UI와 실제 `CarrierConfig` 비교, `siminfo` / MMTel 스위치, 5G NR / EN-DC 허용 단계 및 활성 대역, 활성 PDN 세션, APN 목록, IMS/IWLAN/무선 이벤트 자동 점검을 포함한 기기 내 진단 보고서를 생성하며 미리보기·복사·`.txt` 공유·브라우저 내 GitHub Issue 양식 열기를 지원합니다(GDPR 준수: 자동 전송 없음, 전화번호·IMSI·ICCID·IMEI/EID·개인 도메인·IP·기지국 ID 기기 내 마스킹).
- **「업데이트 확인」** *(하단 버튼)* — 탭할 때만 HTTPS로 GitHub Releases를 확인하며(백그라운드 네트워크 통신 없음) 새 버전이 있으면 다운로드 페이지를 엽니다.

---

### 문제 해결 (FAQ)

<details>
<summary><b>1. 「적용」을 탭했는데도 「IMS: 미등록」으로 표시됩니다. 무엇을 확인해야 하나요?</b></summary>

1. 통신사에 **VoLTE 부가서비스(HD 보이스) 및 자급제(OMD) 단말 등록**이 완료되었는지 확인하세요.
2. 기기가 현재 **4G(LTE) 또는 5G**에 연결되어 있는지 확인하세요.
3. 통신사가 VoWiFi를 지원하지 않는다면 **VoWiFi (Wi-Fi 통화 및 아이콘)** 선택을 해제한 뒤 다시 **「적용」**을 탭하세요.
4. **비행기 모드**를 5~10초간 켰다가 끄세요(한국 통신사처럼 `S26 User-Agent`가 필수인 경우 재시작 후 한 번 적용되어야 등록됩니다).
</details>

<details>
<summary><b>2. Wi-Fi가 없는 곳에서 기기를 재시작하면 설정이 초기화되나요?</b></summary>

- **모든 APN(`Internet`, `IMS`, `MMS`, `XCAP`)과 Pixel 6–10(`ShannonImsService`)의 기본 VoLTE는 재시작해도 유지됩니다**(`telephony.db`에 영구 저장됨). 단, **Pixel 11+(`com.android.imsstack`)** 또는 한국 통신사처럼 **전용 `S26 User-Agent`(`CarrierConfig`)가 필수인 통신사**는 재시작 후 Wi-Fi에 연결해 자동 적용이 실행되어야 등록됩니다.
- **Android 12~15 및 Android 16(QPR2 이전):** 모든 항목이 영구 유지됩니다(`[persistent]`).
- **Android 16 QPR2+ 및 Android 17+:** 앱을 삭제하지 않고 **「시작 후 자동 적용」**을 선택하면 허용된 Wi-Fi(또는 핫스팟)에 연결되는 즉시 모든 `CarrierConfig` 기능(**Pixel 11+ VoLTE, VoWiFi, 5G / VoNR, S26 User-Agent, Cross-SIM, ViLTE, LTE+ / 5G+ 아이콘**)이 자동 복원됩니다.
</details>

<details>
<summary><b>3. 이전에 페어링했는데 「로컬 ADB 채널」에 「연결되지 않음」이라고 표시됩니다. 다시 페어링해야 하나요?</b></summary>

**아니요.** 허용된 Wi-Fi에 연결한 뒤 **「확인」**만 탭하면 재시작 후 중지된 무선 디버깅도 앱이 자동으로 시작하여 연결합니다.
</details>

<details>
<summary><b>4. 「IMS: 등록됨」인데 Wi-Fi 통화(VoWiFi)가 작동하지 않습니다.</b></summary>

**「SIM 설정」** → **Wi-Fi 통화**로 들어가 스위치를 켜고 **「Wi-Fi로 통화」**로 변경하세요. 비행기 모드를 켠 뒤 Wi-Fi만 켜고 발신하면 바로 확인할 수 있습니다.
</details>

<details>
<summary><b>5. 은행/금융 앱, Google 월렛, OTA 업데이트에 영향이 있나요?</b></summary>

**아니요.** 루팅이나 부트로더 언락을 하지 않으며 `/system` 수정이나 백그라운드 외부 인터넷 통신도 없습니다(ADB는 기기 내부 `127.0.0.1`만 사용하며, 외부 요청은 **「테스트 (204)」** 또는 **「업데이트 확인」**을 탭할 때만 실행됩니다). 금융/은행 앱, 간편결제 및 OTA 업데이트가 정상 작동합니다.
</details>

<details>
<summary><b>6. 초기 순정 상태로 되돌리려면 어떻게 하나요?</b></summary>

ADB 채널이 연결됨(또는 대기)일 때 SIM 카드의 **「재설정」**을 탭하거나, 앱을 삭제하고 재시작한 뒤 Android APN 설정에서 **기본 설정으로 초기화**를 선택하세요.
</details>

---

### 기술 아키텍처: `ims` APN 비트마스크를 통한 3G 전환 시 30분 차단 방지

미인증 통신사에서는 기본 `ims` APN이 없거나(수동 추가 시 비트마스크가 `0` = 2G/3G 포함 전체 망 허용), 잠깐 **3G**로 전환될 때 Android가 3G에서 `IMS PDN`을 요청하다 빈 `P-CSCF = []` 응답을 받아 `ShannonImsService`의 `BLOCK_PDN_BY_INVALID_PCSCF = 1` 로직으로 **30~90분 동안 VoLTE/VoWiFi가 차단**됩니다. `ApnProvisioner`는 `ims` APN에 2G/3G를 제외한 비트마스크(`LTE|IWLAN|NR`: `network_type_bitmask` / `lingering_network_type_bitmask = 659456`, `bearer_bitmask = 663552` / `LTE|NR`: `528384`, `532480`)를 기록하여 3G에서는 정상 해제하고 4G/5G 복귀 후 1~2초 내에 재등록합니다. LTE `ims` 연결 요청 중 신호가 4G에서 3G로 바뀌면, 와일드카드 APN 3G 게이트웨이가 3G 세션 해제(`RAT_NOT_ALLOWED`) 전에 `P-CSCF = []`를 반환할 수 있습니다. Pixel 6–10(`ImsStack.SHANNON`)의 Google 미인증 SIM에서는 `Config`가 `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`을 설정합니다. 또한 차단 타이머를 Samsung S26 `reg_retry_base_time` 값(기본 `30,000 ms`, `1,800,000 ms` 아님)으로 설정합니다.

---

### 소스 코드에서 빌드하기

```sh
./build.sh    # pixel-ims-apn-tuner.apk 생성
```

#### 통신사 데이터베이스 갱신 (`generate-carrier-db.py`)

`res/raw/carrier_db.json`은 저장소에 포함되어 있습니다. [`generate-carrier-db.py`](./generate-carrier-db.py)(표준 Python 3)로 재생성하려면 다음 파일이 필요합니다:

<details>
<summary><b>필요한 입력 파일 및 추출 방법</b></summary>

1. **Google Pixel 파일** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb`, `*.pb` — 루팅 없이 Pixel 기기에서 `adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`로 가져오거나, 공식 Pixel 이미지([developers.google.com/android/images](https://developers.google.com/android/images))의 `product.img`에서 추출합니다.
2. **Samsung One UI (Exynos / Shannon 모뎀 기기) 파일** (`./firmware/samsung/`): `/system/etc/apns-conf.xml`, 선택 사항인 `ts32profileupdate.json`, `/system/etc/epdg_apns_conf.xml` 및 `/system/build.prop`, 그리고 `/system/priv-app/imsservice/imsservice.apk` 내 `res/raw/`의 `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` — 엑시노스 갤럭시(S24/S25/S26 `B` 모델)에서 루팅 없이 `adb pull`로 가져오거나, 공식 펌웨어(`SM-S942B` 등)의 `system.img`에서 추출합니다.
3. **실행:** `./generate-carrier-db.py --update && ./build.sh` *(펌웨어 파일이 담긴 `./firmware/` 폴더는 `.gitignore`에 제외되어 있으므로 로컬에만 보관하세요).*
</details>

---

### 감사의 글 및 참고 오픈소스 프로젝트

**이 프로젝트의 독자적 설계 및 구현:** 영구 **IMS 통신사 APN**(`Internet`, 3G `invalid P-CSCF` 차단을 방지하는 `IMS`, `MMS`, `XCAP`) 자동 구성과, Google Pixel 기본 DB를 동일한 Shannon 모뎀 계열의 Samsung Galaxy S26 펌웨어와 교차 대조해 `CARRIER_DB`를 구축한 방식은 이 프로젝트의 독자적인 설계 및 구현입니다.

로컬 ADB 채널 및 `CarrierConfig` 제어 구조는 다음 오픈소스 프로젝트를 기반으로 합니다:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — 로컬 루프백 무선 디버깅 + `UiAutomation` 아키텍처 및 Gradle 없는 `build.sh` 빌드 파이프라인.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Pixel `CarrierConfig` 패치, `ims.ims_user_agent_string` 오버라이드, 접근성 서비스를 보존하는 `UiAutomation` 플래그 및 듀얼 SIM 지원.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — 특권 `Instrumentation`(`--no-restart`), Android 14–17 MMTEL/Entitlement 우회 키 및 런타임 권한 자동 부여.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — 무선 디버깅 자동 시작(`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), Wi-Fi 연동 `JobScheduler` 시작 후 적용, Android 12–13 분리 실행 및 `ICarrierConfigLoader` 조회.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — `--no-hidden-api-checks` 플래그, ViLTE 옵션, SIM 설정 바로가기 및 전체 SIM 일괄 적용.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — 내장 ADB over TLS / SPAKE2 클라이언트 및 숨김 API 접근.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) & **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — 오픈마켓용 **GSMA Profile #4(VoLTE) / Profile #6(VoWiFi)** 공식 사양(`Table 6a Test Profiles`) 및 글로벌 VoLTE 폴백 기술 참고.

---

## 라이선스

[MIT](./LICENSE) — [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing) 기반.
