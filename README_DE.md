# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [**Deutsch**](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Dauerhafte Mobilfunk-APNs konfigurieren sowie VoLTE, VoWiFi, VoNR und 5G NSA/SA auf Google Pixel 6–11 und kompatiblen Android-12–17+-Geräten (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS und LineageOS) aktivieren. Root-Zugriff, ein PC und externe Shizuku-Apps sind nicht erforderlich.**

📦 Download: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Screenshots

<p align="center">
  <img src="./screenshots/de.png" alt="Pixel IMS &amp; APN Tuner — IMS: Registriert (VoWiFi)" width="320">
</p>

---

### Problemübersicht

Google-Pixel-Geräte aktivieren VoLTE, WLAN-Anrufe (VoWiFi) und 5G ab Werk nur für Mobilfunkanbieter auf der Google-Zertifizierungsliste. Bei nicht zertifizierten Anbietern treten folgende Einschränkungen auf:

- **Sprachanrufe wechseln auf 3G oder 2G** oder schlagen in Regionen ohne 3G-Abdeckung fehl. Mobile Daten werden während des Gesprächs getrennt.
- **Die Schalter für VoLTE, WLAN-Anrufe (VoWiFi) und 5G fehlen** in den SIM-Einstellungen.
- **VoLTE wird nach einem kurzen 3G-Wechsel für 30 Minuten gesperrt** (z. B. im Aufzug oder in der U-Bahn), da Standard-APNs einen `invalid P-CSCF`-Fehler auslösen. Ohne dedizierte `ims`-, `xcap`- und `mms`-APNs schlagen auch MMS, Rufweiterleitung und VoWiFi fehl.
- **Anbieterserver lehnen den SIP-`User-Agent`-Header** nicht zertifizierter Pixel-Modelle ab, obwohl die Modems von Pixel 6–10 (Samsung Shannon) und Pixel 11 (MediaTek M90 / AOSP `ImsStack`) den 3GPP-IMS-Standards entsprechen.

**Pixel IMS & APN Tuner** behebt diese Einschränkungen in einer eigenständigen Anwendung (~800 KB):
- **Integrierte Anbieterdatenbank (`1.902` Profile: `964` MNOs + `938` MVNOs; `877` nicht zertifizierte Profile auf Pixel per `SPN`, `GID1` oder `IMSI`):** Extrahiert aus der Firmware des **Samsung Galaxy S26** inklusive GSMA-TS.32-Updates (`ts32profileupdate.json`). Schreibt dauerhafte **Internet-, IMS-, MMS- und XCAP-APNs** mit Funk-Bitmasken gegen 3G-P-CSCF-Sperren.
- **Vollständige IMS-Signalisierungsparameter:** Konfiguriert `XCAP`- und `BSF`-(GBA-)Server und Ports, `ISIM`/`USIM`-Fallback, VoLTE-Dreierkonferenz-URIs, SMS und USSD über IMS, `RTP`-/`RTCP`-Halteschutz, `SIP`/`IPsec`/`GRUU`/`5G-NR`-Notruf/`single-SA-ePDG` (Pixel 11) sowie SIP-`reg_expires`-Timer.
- **Aktivierung von IMS- und 5G-Funktionen:** Schaltet VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE und Cross-SIM-Backup-Anrufe frei. Setzt optional den **Samsung S26 IMS-User-Agent** (inklusive `75` MNO- und `57` MVNO-Profilen).
- **Unveränderte Systemintegrität:** Arbeitet lokal ohne Root, ohne Bootloader-Entsperrung, ohne PC und ohne Shizuku. Google Wallet, Banking-Apps und Android-OTA-Updates funktionieren uneingeschränkt.

---

### Schnellstart

#### Vorgang 1. Ersteinrichtung (einmalig)

1. Verbinden Sie das Gerät mit einem WLAN-Netzwerk (Zuhause, Büro oder Hotspot).
   > **Hinweis:** Android startet das kabellose Debugging nur bei aktiver WLAN-Verbindung. Nach dem Anwenden funktionieren VoLTE und 5G über mobile Daten ohne WLAN.
2. Öffnen Sie **Einstellungen → Über das Telefon** und tippen Sie 7-mal auf **Build-Nummer**, um die **Entwickleroptionen** freizuschalten.
3. Öffnen Sie **Einstellungen → System → Entwickleroptionen → Kabelloses Debugging** und schalten Sie die Option **EIN**.
4. Wählen Sie im Systemdialog **„In diesem Netzwerk immer zulassen“** und bestätigen Sie mit **Zulassen**.
   > **OEM-Hinweis:** Aktivieren Sie unter **Xiaomi MIUI / HyperOS** zusätzlich **„USB-Debugging (Sicherheitseinstellungen)“**. Aktivieren Sie unter **ColorOS / OxygenOS / Realme UI** die Option **„Berechtigungsüberwachung deaktivieren“**.
5. Öffnen Sie **Pixel IMS & APN Tuner** und erteilen Sie die angeforderten Berechtigungen (Telefon, Benachrichtigungen sowie unter Android 17+ Lokales Netzwerk / Geräte in der Nähe).
6. Tippen Sie in der Karte **Lokaler ADB-Kanal** auf **„Kopplung starten“**. Die App zeigt eine Benachrichtigung an und öffnet **Kabelloses Debugging**.
7. Tippen Sie auf **„Gerät über Kopplungscode koppeln“**. Lassen Sie den Dialog mit dem 6-stelligen Code geöffnet.
8. Öffnen Sie die Benachrichtigungsleiste, tippen Sie auf **„Code eingeben“**, geben Sie den 6-stelligen Code ein und senden Sie ihn ab.
9. Kehren Sie zur App zurück. Prüfen Sie, ob **Lokaler ADB-Kanal** den Status **„Verbunden — bereit zum Anwenden“** anzeigt.

#### Vorgang 2. Standardbetrieb

1. Prüfen Sie den SIM-Kartenbereich. Die empfohlenen Funktionen sind für Ihren Anbieter vorausgewählt.
2. Tippen Sie auf **„Anwenden“** (oder bei Dual-SIM auf **„Auf alle SIMs anwenden“**).
3. Warten Sie 3–5 Sekunden. Prüfen Sie, ob **„IMS: Registriert“** und **„Aktive Funktionen: VoLTE, …“** angezeigt werden.
4. Falls Sie **VoWiFi** aktiviert haben, tippen Sie auf **„SIM-Menü“** → **WLAN-Anrufe**, schalten Sie die Funktion ein und wählen Sie den bevorzugten Modus.

---

### Referenz: Statusanzeigen, Optionen und Schaltflächen

#### Statusanzeigen der SIM-Karte

- **`Anbieterprofil: <Name> (<MCCMNC>) · <Modus> / <Flags>`** — Die SIM-Karte wurde in der Datenbank mit 1.902 Profilen erkannt (`964` MNOs + `938` MVNOs; `877` auf Pixel):
  - `LTE_WIFI`: Unterstützt VoLTE und VoWiFi.
  - `LTE_ONLY`: Unterstützt nur VoLTE.
  - `EVS`: Unterstützt 3GPP EVS (HD+ Voice).
  - `USSI`: Unterstützt USSD über IMS.
  - `ePDG`: Enthält Samsung-S26-`Iwlan`-/`ePDG`-IKEv2-Parameter.
  - `MVNO`: Virtueller Anbieter erkannt über `SPN`, `GID1` oder `IMSI`.
- **`Google-zertifizierter Anbieter (Pixel-Werksprofil)`** — Der Anbieter besitzt ein offizielles Google-`CarrierSettings`-Profil auf dem Pixel. Werkseitig aktive Funktionen sind mit `(Systemprofil)` gesperrt. Samsung-S26-User-Agent und APN-Schreiben sind deaktiviert. Fehlende Funktionen (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) bleiben per gezieltem Delta-Override wählbar, ohne werkseitige ePDG-, XCAP-, Codec- oder MTU-Werte zu verändern.
- **`GSMA-Standardprofil #4 / #6 (Werks-Internet-APN bleibt erhalten)`** — Der Anbieter ist weder in der Datenbank noch von Google zertifiziert. Es greift das **[GSMA-PRD-TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)-Profil #4 (VoLTE) / #6 (VoWiFi)** ([Referenz](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, `ISIM`/`USIM`-Fallback, 18h-`Iwlan`-Rekey und NAT-T/DPD-Timer). Bestehende Internet-/MMS-APNs bleiben unverändert; optional steht **Standard-3GPP-APN „ims“** zur Verfügung.
- **`IMS: Registriert (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: Nicht registriert`** — Zeigt den aktuellen IMS-Registrierungsstatus samt Funktechnologie über `RegistrationCallback`.
- **`Aktive Funktionen: ...`** — Liest die aktiven System-Flags direkt aus Androids `CarrierConfigLoader` aus (z. B. `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Gesperrte Auswahlfelder mit `(Systemprofil)`** — Schützen werkseitig aktive Funktionen vor versehentlichem Deaktivieren.

#### Hauptoptionen

| Option | Funktion |
| :--- | :--- |
| **VoLTE (4G-Anrufe)** | Aktiviert HD-Sprachanrufe über 4G LTE ohne Rückfall auf 3G/2G und hält mobile Daten während des Gesprächs aktiv. Für alle LTE-Netze empfohlen. |
| **VoWiFi (WLAN-Anrufe und Symbol)** | Ermöglicht Anrufe und SMS über WLAN ohne Mobilfunkempfang. Setzt standardmäßig **Über WLAN anrufen** unter Beibehaltung manueller SIM-Einstellungen und konfiguriert **`Iwlan`-/`ePDG`-IKEv2-Parameter** (`214` Profile aus Samsung S26 `epdg_apns_conf.xml`: dedizierte ePDG-FQDNs/IPs, `DEVICE_IDENTITY`-IMEI, `MODP 3072/4096`-DH-Gruppen, Child-SA-PFS und IKE/ESP-Rekey-Timer) für nicht von Google zertifizierte VoWiFi-Netze. |
| **VoNR (5G-Anrufe)** | Führt Sprachanrufe direkt über 5G NR ohne Wechsel zu 4G LTE durch. |
| **5G NSA/SA und NR-Signalbalken** | Aktiviert **5G NSA und 5G SA** (`[1, 2]`), öffnet die `USER`-/ `CARRIER`-NR-Bitmasken und `EN-DC`, verhindert das Abschalten von 5G SA ohne VoNR (`ims.sa_disable_policy_int = 0`) und passt die **5G-NR-Signalbalken (`SS-RSRP`)** an die 4G-LTE-Skala an (`[-128, -118, -108, -98]` dBm statt `[-110, -90, -80, -65]` dBm). |
| **Anbieter-APNs (Internet, IMS, MMS, XCAP · 1902)** | Schreibt geprüfte Anbieter-APNs vom Samsung S26 (`Internet`, `MMS`, `IMS` mit 4G/5G/IWLAN-Masken sowie `XCAP`), inklusive synchronisierter L3-**`MTU` (`mtu`, `mtu_v4`, `mtu_v6`)** ab Android 13. **Dauerhaft über Neustarts hinweg gespeichert.** |
| **Standard-3GPP-APN „ims“ (IPv4v6, 4G/5G/WLAN)** | Nur für unbekannte Anbieter im GSMA-Profil sichtbar. Erstellt einen Standard-`ims`-APN ohne Änderung bestehender Internet-/MMS-APNs. |

#### Erweiterte Optionen (`Erweitert ▸`)

| Option | Funktion |
| :--- | :--- |
| **Samsung S26 IMS-User-Agent** | Setzt den SIP-`User-Agent` eines zertifizierten **Samsung Galaxy S26** (`75` MNO- und `57` MVNO-Profile sowie S26-Standardprofil). Behebt Ablehnungen bei Anbietern, die nicht zertifizierte Pixel-Geräte sperren. Automatisch ausgewählt nur bei anbieterspezifischem Eintrag in der Datenbank. |
| **EVS-Audiocodec (HD+ Voice)** | Konfiguriert **3GPP EVS (`nb-swb` bis 32 kHz, `5.9–24.4 kbit/s`)** aus Samsung S26 `imsprofile.json` + `ts32profileupdate.json` auf **Pixel 6–10 (`ShannonImsService`)** und **Pixel 11 (`com.android.imsstack` / MediaTek M90)** mit `AMR-WB`-/`AMR-NB`-Fallback, **SIP-`UDP → TCP`-MTU (`mss_size`, bei VoWiFi `≤ 1200` Byte)**, **`RTP`/`RTCP`- & Call-Hold-Schutz**, **`SIP`/`IPsec`/Chiffren/`GRUU`** (Pixel 11) sowie **SIP-Timern (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Automatisch ausgewählt für alle `417` EVS-Profile (`302` MNOs + `115` MVNOs). |
| **ViLTE (4G/5G-Videoanrufe)** | Aktiviert native Mobilfunk-Videoanrufe in der Telefon-App, sofern vom Anbieter unterstützt. Konfiguriert 3GPP-CVO-Videoausrichtung (`urn:3gpp:video-orientation`) und periodische H.264-Keyframes auf Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi im Roaming** | Aktiviert WLAN-Anrufe im Auslandsroaming und schaltet die Roaming-Moduswahl frei. |
| **Anrufeinstellungen über IMS (UT / XCAP)** | Ermöglicht Rufweiterleitung, Anklopfen und Anrufsperren über 4G, 5G und WLAN (`XCAP`) ohne Rückfall auf 2G/3G (inklusive `XCAP`-/`BSF`-Servern und Ports, VoLTE-Konferenz-URIs und SMS über IMS). |
| **USSD-Codes über IMS (3G-Fallback)** | Sendet USSD-Codes über 4G, 5G und VoWiFi (`USSD_OVER_IMS_PREFERRED`) mit automatischem 3G/2G-Fallback bei Nichtverfügbarkeit von IMS. |
| **Backup-Anrufe über zweite SIM (Cross-SIM)** | Ermöglicht bei Dual-SIM Anrufe und SMS der ersten SIM über die mobilen Daten der zweiten SIM, wenn die erste SIM kein Netz hat. |
| **LTE+ / 4G+ Kanalbündelung und Symbol** | Entfernt Pixels Bandbreitenschwelle für das `LTE+`-/`4G+`-Symbol und aktiviert auf Tensor-Pixels (Pixel 6–10) den Samsung-Shannon-RIL-Knoten `LTE_CA_ENABLEMENT` (`12300`). |
| **4G- / 4G+-Symbol (statt LTE)** | Zeigt `4G` / `4G+` statt `LTE` in der Statusleiste (`show_4g_for_lte_data_icon_bool = true`). |
| **5G+-Symbol (Sub-6 NR Advanced)** | Konfiguriert den AOSP `NetworkTypeController` (`5g_icon_configuration_string`, Sub-6-`NgranBands`, `>= 40 MHz` NR-Bandbreitenschwelle, 5G-SA-Unterstützung, PCO-Freigabe und `RRC_IDLE`-Haltung) für die `5G+`-Anzeige bei Sub-6-Breitband (`n41`/`n77`/`n78`/`n79`) und 5G-NR-CA. |
| **WLAN-Telefonie-Modus** | Setzt die aktive `ImsMmTelManager`-Präferenz direkt (**Standard**, **WLAN bevorzugen**, **Mobilfunknetz bevorzugen** oder **Nur WLAN**). |
| **Anzeigename des Anbieters** | Legt einen eigenen Netznamen (`carrier_name_string`) in Statusleiste und Sperrbildschirm fest (ideal für MVNOs und Reise-eSIMs). |
| **Manuelle APN-Bearbeitung entsperren** | Entsperrt das manuelle Anlegen und Bearbeiten von APNs in den Android-SIM-Einstellungen. |

#### Schaltflächen und Karte „Optionen“

- **„Anwenden“** — Schreibt die gewählte Konfiguration auf die SIM-Karte und startet die IMS-Registrierung neu.
- **„Zurücksetzen“** — Löscht alle Überschreibungen der SIM-Karte und stellt Werks-APNs sowie das Systemprofil wieder her.
- **„SIM-Menü“** — Öffnet direkt die Android-Systemeinstellungen der ausgewählten SIM-Karte.
- **„Auf alle SIMs anwenden“** *(bei zwei aktiven SIMs)* — Konfiguriert alle aktiven SIM-Karten nacheinander.
- **„Nach Systemstart automatisch anwenden“** *(in **Optionen**)* — Empfohlen ab Android 16 QPR2 und Android 17+. Anbieter-**APNs** (und Basis-**VoLTE auf Pixel 6–10**) bleiben in `telephony.db` dauerhaft gespeichert, während Sitzungswerte aus `CarrierConfig` (**VoLTE ab Pixel 11**, **VoWiFi**, **5G / VoNR**, **Samsung S26 User-Agent**, **Cross-SIM**) beim Ausschalten zurückgesetzt werden. Ist die Option aktiv, stellt die App die Konfiguration über WLAN nach Neustart, System-OTA- oder App-Update, SIM-/eSIM-Wechsel oder externem `CarrierConfig`-Reset (z. B. beim Schließen von `*#*#4636#*#*`) wieder her. Kabelloses Debugging startet bei Bedarf automatisch, und beim Einlegen einer anderen SIM wird das Slot-Override bereinigt.
- **„Kabelloses Debugging bei Inaktivität beenden“** *(in **Optionen**, standardmäßig aus)* — Setzt `adb_wifi_enabled = 0` beim Verlassen der App, nach 60 s Inaktivität sowie nach der Hintergrund-Anwendung, um Akku zu sparen und die Systembenachrichtigung auszublenden. Erfordert **„In diesem Netzwerk immer zulassen“**. Unter Android 12–17 startet das Debugging automatisch, wenn Sie auf **„Anwenden“** tippen (**„Standby — Kabelloses Debugging gestoppt (startet bei Anwenden)“**). Ab Android 18+ verhindert Android den automatischen Start (`MANAGE_DEBUGGING`). Die App beendet das Debugging weiterhin über die ADB-Shell beim Verlassen und nach der Hintergrund-Anwendung. Aktivieren Sie das kabellose Debugging vor dem nächsten Anwenden oder nach einem Neustart manuell.
- **„Internetprüfung (Captive Portal)“** *(aufklappbare Karte)* — Konfiguriert die globalen Prüfserver `captive_portal_http_url` und `captive_portal_https_url` (`generate_204`) in `Settings.Global` mit globalen Vorlagen (**Google**, **Cloudflare**, **GrapheneOS**), China-/OEM-Vorlagen (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), gemittelter Latenzprüfung **„Test (204)“** über mehrere Anfragen und `NetworkStack`-Overlay-Erkennung. Bleibt nach einem Neustart erhalten.
- **„Diagnose“** *(Schaltfläche in der Karte **„Protokoll“**)* — Erstellt lokal einen Diagnosebericht mit automatischer Fehlerprüfung (konkurrierende IMS-Apps, deaktivierte Systempakete, Abgleich zwischen UI und aktivem `CarrierConfig`, `siminfo`-/MMTel-Schalter, 5G-NR-/EN-DC-Freigabe samt aktiven Bändern, aktive PDN-Sitzungen, APN-Liste und bereinigte IMS-/IWLAN-/Funkereignisse) zum Anzeigen, Kopieren, Teilen als `.txt` oder Öffnen des GitHub-Issue-Formulars im Browser (DSGVO-konform: kein automatischer Upload; Rufnummern, IMSI, ICCID, IMEI/EID, eigene Domains, IP und Funkzellen-IDs werden lokal unkenntlich gemacht).
- **„Auf Updates prüfen“** *(Schaltfläche unten)* — Prüft GitHub Releases per HTTPS ausschließlich auf Antippen (kein Hintergrund-Netzwerkverkehr) und öffnet bei einer neuen Version die Download-Seite.

---

### Fehlerbehebung (FAQ)

<details>
<summary><b>1. Nach dem Tippen auf „Anwenden“ steht weiterhin „IMS: Nicht registriert“. Was prüfen?</b></summary>

1. Prüfen Sie, ob **VoLTE in Ihrem Mobilfunktarif freigeschaltet** ist.
2. Stellen Sie sicher, dass das Gerät mit **4G (LTE) oder 5G** verbunden ist.
3. Unterstützt Ihr Anbieter kein VoWiFi, deaktivieren Sie **VoWiFi (WLAN-Anrufe und Symbol)** und tippen Sie erneut auf **„Anwenden“**.
4. Schalten Sie den **Flugmodus** für 5–10 Sekunden ein und wieder aus.
</details>

<details>
<summary><b>2. Bleiben die Einstellungen nach einem Neustart ohne WLAN erhalten?</b></summary>

- **Alle APNs (`Internet`, `IMS`, `MMS`, `XCAP`) sowie Basis-VoLTE auf Pixel 6–10 (`ShannonImsService`) bleiben nach einem Neustart erhalten** — auch ohne WLAN (`telephony.db`).
- Unter **Android 12–15 und Android 16 (vor QPR2)** bleibt die gesamte Konfiguration dauerhaft gespeichert (`[persistent]`).
- Unter **Android 16 QPR2+ und Android 17+** werden Sitzungsfunktionen aus `CarrierConfig` (**VoLTE ab Pixel 11 (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **Samsung S26 User-Agent**, **Cross-SIM**, **ViLTE**, **LTE+- / 5G+-Symbole**) beim Ausschalten zurückgesetzt. Lassen Sie die App installiert und aktivieren Sie **„Nach Systemstart automatisch anwenden“**, damit sie über bekanntes WLAN wiederhergestellt werden.
</details>

<details>
<summary><b>3. „Lokaler ADB-Kanal“ meldet „Nicht verbunden“ trotz früherer Kopplung. Muss ich neu koppeln?</b></summary>

**Nein.** Verbinden Sie sich mit einem vertrauenswürdigen WLAN und tippen Sie auf **„Prüfen“** — die App startet das kabellose Debugging automatisch, falls Android es nach einem Neustart deaktiviert hat.
</details>

<details>
<summary><b>4. „IMS: Registriert“ wird angezeigt, aber WLAN-Anrufe (VoWiFi) starten nicht.</b></summary>

Tippen Sie auf **„SIM-Menü“** → **WLAN-Anrufe**, schalten Sie die Option ein und wählen Sie **„Über WLAN anrufen“** als Präferenz. Zum Testen Flugmodus aktivieren, WLAN einschalten und einen Anruf starten.
</details>

<details>
<summary><b>5. Beeinträchtigt die App Google Wallet, Banking-Apps oder Systemupdates?</b></summary>

**Nein.** Kein Root, kein entsperrter Bootloader, keine Systempartitionsänderung und keine Hintergrund-Internetverbindung (ADB nutzt lokales Loopback `127.0.0.1`; externe Anfragen erfolgen nur beim Tippen auf **„Test (204)“** oder **„Auf Updates prüfen“**). Google Wallet, Banking-Apps und OTA-Updates funktionieren uneingeschränkt.
</details>

<details>
<summary><b>6. Wie stelle ich die Werkseinstellungen wieder her?</b></summary>

Tippen Sie bei verbundenem ADB-Kanal (oder im Standby) auf **„Zurücksetzen“** auf der SIM-Karte, oder deinstallieren Sie die App, starten Sie das Gerät neu und wählen Sie in den Android-APN-Einstellungen **Auf Standard zurücksetzen**.
</details>

---

### Technische Architektur: Vermeidung der 30-Minuten-Sperre nach 3G-Wechsel über `ims`-APN-Bitmasken

Ohne dedizierten `ims`-APN (oder bei manuell angelegtem APN mit Bitmaske `0` = alle Netze inklusive 2G/3G) fordert Android bei kurzem Wechsel ins **3G-Netz** (Aufzug, U-Bahn, Tiefgarage) einen `IMS PDN` über 3G an. Da 3G ein leeres `P-CSCF = []` liefert, sperrt `ShannonImsService` (`BLOCK_PDN_BY_INVALID_PCSCF = 1`) VoLTE und VoWiFi für **30 Minuten aktiver CPU-Zeit (30–90 Min.)**. `ApnProvisioner` setzt für den `ims`-APN synchronisierte Bitmasken ohne 2G/3G (`network_type_bitmask` & `lingering_network_type_bitmask` = `659456` für `LTE|IWLAN|NR` bzw. `528384` für `LTE|NR`; `bearer_bitmask` = `663552` bzw. `532480`), sodass IMS im 3G-Netz sauber getrennt und nach Rückkehr zu 4G/5G innerhalb von 1–2 Sekunden neu registriert wird. Wechselt das Signal während einer LTE-`ims`-Anfrage von 4G zu 3G, kann ein Wildcard-APN-Gateway kurz `P-CSCF = []` senden, bevor Android die 3G-Sitzung trennt (`RAT_NOT_ALLOWED`). Für nicht von Google zertifizierte SIMs auf Pixel 6–10 (`ImsStack.SHANNON`) setzt `Config` daher `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. Zudem setzt `Config` den Sperrtimer auf den Samsung-S26-Wert `reg_retry_base_time` (`30 000 ms` Standard statt `1 800 000 ms`).

---

### Kompilierung aus dem Quellcode

```sh
./build.sh    # erzeugt pixel-ims-apn-tuner.apk
```

#### Aktualisierung der Anbieterdatenbank (`generate-carrier-db.py`)

`res/raw/carrier_db.json` ist im Repository vorab enthalten. Zum Neugenerieren mit [`generate-carrier-db.py`](./generate-carrier-db.py) (Standard-Python 3):

<details>
<summary><b>Erforderliche Eingabedateien und Bezugsquellen</b></summary>

1. **Google Pixel** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb`, `*.pb` — per ADB ohne Root vom Pixel (`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`) oder aus dem offiziellen Pixel-Factory-Image (`product.img` von [developers.google.com/android/images](https://developers.google.com/android/images)).
2. **Samsung One UI mit Exynos-/Shannon-Modem** (`./firmware/samsung/`): `apns-conf.xml`, optional `ts32profileupdate.json`, `epdg_apns_conf.xml` und `build.prop` sowie `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` (aus `res/raw/` von `/system/priv-app/imsservice/imsservice.apk`) — per `adb pull` ohne Root von einem Exynos-Galaxy (S24/S25/S26 `B`-Modell) oder entpackt aus einem offiziellen Firmware-Archiv (`SM-S942B` via `Bifrost` / `samloader`).
3. **Ausführen:** `./generate-carrier-db.py --update && ./build.sh` *(Roh-Firmware unter `./firmware/` ist in `.gitignore` ausgeschlossen und darf nicht committet werden).*
</details>

---

### Danksagung und verwendete Open-Source-Arbeiten

**Eigene Entwicklung dieses Projekts:** Die automatische Bereitstellung dauerhafter **IMS-Anbieter-APNs** (`Internet`, `IMS` mit Schutz vor `invalid P-CSCF`-Sperren im 3G-Netz, `MMS`, `XCAP`) und der Aufbau der `CARRIER_DB` durch Abgleich der Google-Pixel-Datenbank mit der Samsung-Galaxy-S26-Firmware (gleiche Shannon-Modemfamilie) sind eigenständige Entwicklungen dieses Projekts.

Für den lokalen ADB-Kanal und die `CarrierConfig`-Mechanismen baut dieses Projekt auf folgenden Projekten auf:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Eigenständige Loopback-Architektur über Kabelloses Debugging + `UiAutomation` sowie Gradle-freies `build.sh`-Skript.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Pixel-`CarrierConfig`-Patching, `ims.ims_user_agent_string`-Überschreibung, schonende `UiAutomation`-Bedienungshilfen-Flags und Dual-SIM-Unterstützung.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — Privilegierte `Instrumentation` (`--no-restart`), MMTEL-/Entitlement-Bypass-Schlüssel für Android 14–17 und automatische Berechtigungsvergabe.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Automatischer Start des kabellosen Debuggings (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), WLAN-gebundener `JobScheduler` beim Start, Detached-Ausführung für Android 12–13 und Auslesen über `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — `--no-hidden-api-checks`-Parameter, ViLTE-Option, Direktzugriff auf SIM-Einstellungen und Anwenden auf alle SIMs.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Integrierter ADB-over-TLS-/SPAKE2-Client und Zugriff auf versteckte Android-APIs.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) & **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Offizielle Spezifikation der Profile **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) und Referenz zum globalen VoLTE-Fallback.

---

## Lizenz

[MIT](./LICENSE) — basierend auf [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
