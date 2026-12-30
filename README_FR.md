# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [**Français**](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Configure des APN opérateur permanents et active VoLTE, VoWiFi, VoNR et 5G NSA/SA sur Google Pixel 6–11 et appareils Android 12–17+ compatibles (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS et LineageOS). Aucun accès Root, aucun PC et aucune application externe (Shizuku) ne sont requis.**

📦 Télécharger : **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Captures d'écran

<p align="center">
  <img src="./screenshots/fr.png" alt="Pixel IMS &amp; APN Tuner — IMS : Enregistré (VoWiFi)" width="320">
</p>

---

### Présentation du problème

Les smartphones Google Pixel activent par défaut la VoLTE, les appels Wi-Fi (VoWiFi) et la 5G uniquement pour les opérateurs inscrits sur la liste de certification de Google. Avec une carte SIM d'un opérateur non certifié, ces limitations apparaissent :

- **Les appels vocaux basculent en 3G ou 2G**, ou échouent dans les zones sans couverture 3G. Les données mobiles se coupent pendant l'appel.
- **Les interrupteurs VoLTE, Appels Wi-Fi (VoWiFi) et 5G sont absents** des paramètres SIM.
- **La VoLTE se verrouille pendant 30 minutes après un bref passage en 3G** (ascenseur, métro, parking) suite à une erreur `invalid P-CSCF` sur les APN par défaut. Sans les APN `ims`, `xcap` et `mms`, les MMS, le renvoi d'appel et la VoWiFi échouent.
- **Certains opérateurs rejettent l'en-tête SIP `User-Agent`** des Google Pixel non certifiés, bien que les modems des Pixel 6–10 (Samsung Shannon) et Pixel 11 (MediaTek M90 / AOSP `ImsStack`) respectent le standard 3GPP IMS.

**Pixel IMS & APN Tuner** corrige ces limitations dans une seule application autonome (~800 Ko) :
- **Base opérateurs intégrée (`1 902` profils : `964` MNO + `938` MVNO ; `877` sur Pixel via `SPN`, `GID1` ou `IMSI`) :** Extraite du firmware du **Samsung Galaxy S26** avec les mises à jour GSMA TS.32 (`ts32profileupdate.json`). Écrit des APN permanents **Internet, IMS, MMS et XCAP** avec masques radio empêchant les blocages 3G.
- **Paramètres complets de signalisation IMS :** Configure les serveurs et ports `XCAP` et `BSF` (GBA), le repli `ISIM`/`USIM`, les URI de conférence VoLTE à 3, les SMS et USSD sur IMS, la protection de mise en garde `RTP`/`RTCP`, `SIP`/`IPsec`/`GRUU`/urgences `5G NR`/`single-SA ePDG` (Pixel 11) et les temporisateurs SIP `reg_expires`.
- **Activation des fonctions IMS et 5G :** Active VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE et les appels de secours Cross-SIM. Permet d'appliquer le **User-Agent IMS Samsung S26** (`75` MNO et `57` MVNO dédiés).
- **Intégrité système préservée :** Fonctionne localement sans Root, sans déverrouillage du bootloader, sans PC et sans Shizuku. Google Wallet, les applications bancaires et les mises à jour OTA fonctionnent normalement.

---

### Démarrage rapide

#### Procédure 1. Configuration initiale (association unique)

1. Connectez l'appareil à un réseau Wi-Fi (domicile, bureau ou point d'accès mobile).
   > **Remarque :** Le Wi-Fi est requis uniquement pour démarrer le Débogage sans fil. Après l'application, la VoLTE et la 5G fonctionnent sur les données mobiles sans Wi-Fi.
2. Ouvrez **Paramètres → À propos du téléphone** et appuyez 7 fois sur **Numéro de build** pour activer les **Options pour les développeurs**.
3. Ouvrez **Paramètres → Système → Options pour les développeurs → Débogage sans fil** et activez l'interrupteur.
4. Cochez **« Toujours autoriser sur ce réseau »** dans la boîte de dialogue système et validez.
   > **Remarque OEM :** Sur **Xiaomi MIUI / HyperOS**, activez aussi **« Débogage USB (Paramètres de sécurité) »**. Sur **ColorOS / OxygenOS / Realme UI**, activez **« Désactiver la surveillance des autorisations »**.
5. Ouvrez **Pixel IMS & APN Tuner** et accordez les autorisations demandées (Téléphone, Notifications, ainsi que Réseau local / Appareils à proximité sous Android 17+).
6. Appuyez sur **« Démarrer l'association »** dans la carte **Canal ADB local**. L'application affiche une notification et ouvre **Débogage sans fil**.
7. Appuyez sur **« Associer l'appareil avec un code d'association »**. Gardez la fenêtre du code à 6 chiffres ouverte.
8. Ouvrez le panneau des notifications, appuyez sur **« Saisir le code »**, entrez les 6 chiffres et envoyez.
9. Revenez dans l'application et vérifiez que **Canal ADB local** indique **« Connecté — prêt à appliquer »**.

#### Procédure 2. Utilisation standard

1. Vérifiez le panneau de la carte SIM. Les fonctions recommandées pour votre opérateur sont sélectionnées automatiquement.
2. Appuyez sur **« Appliquer »** (ou **« Appliquer à toutes les SIM »** en double SIM).
3. Patientez 3 à 5 secondes et vérifiez l'affichage de **« IMS : Enregistré »** et **« Fonctions actives : VoLTE, … »**.
4. Si vous avez activé la **VoWiFi**, appuyez sur **« Paramètres SIM »** → **Appels Wi-Fi**, activez l'interrupteur et choisissez le mode préféré.

---

### Référence des indicateurs, options et commandes

#### Indicateurs de la carte SIM

- **`Profil opérateur : <Nom> (<MCCMNC>) · <Mode> / <Indicateurs>`** — La carte SIM correspond à la base intégrée de 1 902 profils (`964` MNO + `938` MVNO ; `877` sur Pixel) :
  - `LTE_WIFI` : Prend en charge VoLTE et VoWiFi.
  - `LTE_ONLY` : Prend en charge VoLTE uniquement.
  - `EVS` : Prend en charge le codec 3GPP EVS (HD+ Voice).
  - `USSI` : Prend en charge les codes USSD sur IMS.
  - `ePDG` : Inclut les paramètres `Iwlan` / `ePDG` IKEv2 du Samsung S26.
  - `MVNO` : Opérateur virtuel identifié par `SPN`, `GID1` ou `IMSI`.
- **`Opérateur certifié Google (profil Pixel d'origine)`** — L'opérateur dispose déjà d'un profil officiel Google `CarrierSettings` sur Pixel. Les fonctions activées d'origine sont verrouillées avec `(profil système)`. L'User-Agent Samsung S26 et l'écriture d'APN sont désactivés. Seules les fonctions manquantes (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) sont activables via un delta ciblé préservant les réglages ePDG, XCAP, codecs et MTU d'origine.
- **`Profil GSMA standard #4 / #6 (APN Internet d'origine conservé)`** — L'opérateur est absent de la base et non certifié par Google. Applique le profil **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) #4 (VoLTE) / #6 (VoWiFi)** ([référence](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/) ; `SIP QoS Preconditions`, repli `ISIM`/`USIM`, rekey `Iwlan` 18 h et temporisateurs NAT-T/DPD), conserve les APN Internet/MMS existants et propose l'option **APN 3GPP standard "ims"**.
- **`IMS : Enregistré (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS : Non enregistré`** — Indique en temps réel l'enregistrement sur le serveur vocal de l'opérateur et la technologie radio active.
- **`Fonctions actives : ...`** — Affiche les indicateurs effectifs lus depuis `CarrierConfigLoader` (ex. `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Cases verrouillées avec `(profil système)`** — Protègent les fonctions activées d'origine contre une désactivation accidentelle.

#### Options principales

| Option | Fonction |
| :--- | :--- |
| **VoLTE (appels 4G)** | Active les appels voix HD en 4G LTE sans basculer en 3G/2G et maintient les données mobiles actives pendant l'appel. Recommandé sur tous les réseaux LTE. |
| **VoWiFi (appels Wi-Fi et icône)** | Permet d'appeler et d'envoyer des SMS via Wi-Fi sans couverture mobile. Définit **Appeler via le Wi-Fi** par défaut en conservant le choix manuel des paramètres SIM et applique les paramètres **`Iwlan` / `ePDG` IKEv2** (`214` profils issus de `epdg_apns_conf.xml` du Samsung S26 : FQDN/IP ePDG dédiés, `DEVICE_IDENTITY` IMEI, groupes DH `MODP 3072/4096`, Child SA PFS et minuteries IKE/ESP rekey) hors profils certifiés Google. |
| **VoNR (appels 5G)** | Maintient les appels vocaux directement en 5G NR sans revenir en 4G LTE. |
| **5G NSA/SA et barres de signal NR** | Active **5G NSA et 5G SA** (`[1, 2]`), ouvre les masques NR (`USER` / `CARRIER`) et `EN-DC`, empêche la pile IMS de désactiver la 5G SA sans VoNR (`ims.sa_disable_policy_int = 0`) et aligne les **barres de signal 5G NR (`SS-RSRP`)** sur l'échelle 4G LTE (`[-128, -118, -108, -98]` dBm). |
| **APN opérateur (Internet, IMS, MMS, XCAP · 1902)** | Écrit les APN vérifiés du Samsung S26 (`Internet`, `MMS`, `IMS` avec masques 4G/5G/IWLAN et `XCAP`), y compris le **`MTU` L3 synchronisé (`mtu`, `mtu_v4`, `mtu_v6`)** sous Android 13–17. **Conservé de façon permanente après redémarrage.** |
| **APN 3GPP standard "ims" (IPv4v6, 4G/5G/Wi-Fi)** | Visible uniquement pour les opérateurs inconnus sous profil GSMA. Crée un APN `ims` standard sans modifier les APN Internet ou MMS existants. |

#### Options avancées (`Avancé ▸`)

| Option avancée | Fonction |
| :--- | :--- |
| **User-Agent IMS Samsung S26** | Configure l'en-tête SIP `User-Agent` d'un **Samsung Galaxy S26** certifié (`75` MNO et `57` MVNO spécifiques plus le profil par défaut). Résout les rejets d'enregistrement sur les réseaux filtrant les Pixel non certifiés. Coché automatiquement uniquement si la base définit un `User-Agent` dédié à l'opérateur. |
| **Codec audio EVS (HD+ Voice)** | Configure **3GPP EVS (`nb-swb` jusqu'à 32 kHz, `5.9–24.4 kbit/s`)** depuis `imsprofile.json` + `ts32profileupdate.json` du Samsung S26 sur **Pixel 6–10 (`ShannonImsService`)** et **Pixel 11 (`com.android.imsstack` / MediaTek M90)** avec repli `AMR-WB` / `AMR-NB`, seuil **MTU SIP `UDP → TCP` (`mss_size`, plafonné à `1200` octets en VoWiFi)**, protection **`RTP`/`RTCP` et mise en garde**, **`SIP`/`IPsec`/chiffrements/`GRUU`** (Pixel 11) et temporisateurs **SIP (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Coché automatiquement pour les `417` profils EVS (`302` MNO + `115` MVNO). |
| **ViLTE (appels vidéo 4G/5G)** | Active les appels vidéo natifs via l'application Téléphone sur le réseau mobile. Configure l'orientation vidéo 3GPP CVO (`urn:3gpp:video-orientation`) et les images clés H.264 périodiques sur Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi en itinérance** | Autorise les Appels Wi-Fi en itinérance internationale et débloque le choix du mode d'itinérance. |
| **Paramètres d'appels via IMS (UT / XCAP)** | Permet de gérer le renvoi d'appel, le double appel et l'interdiction d'appel en 4G, 5G et Wi-Fi (`XCAP`) sans repasser en 2G/3G (serveurs et ports `XCAP`/`BSF`, URI de conférence VoLTE et SMS sur IMS). |
| **Codes USSD via IMS (repli 3G)** | Envoie les codes USSD en 4G, 5G et VoWiFi (`USSD_OVER_IMS_PREFERRED`) avec repli automatique en 3G/2G si l'IMS est indisponible. |
| **Appels de secours via seconde SIM (Cross-SIM)** | En double SIM, achemine les appels et SMS d'une SIM sans réseau via les données mobiles de la seconde SIM. |
| **Agrégation de porteuses et icône LTE+ / 4G+** | Supprime le seuil caché de largeur de bande du Pixel pour afficher `LTE+` / `4G+` lors de l'agrégation de fréquences et active le nœud `LTE_CA_ENABLEMENT` (`12300`) sur Tensor (Pixel 6–10). |
| **Icône 4G / 4G+ (au lieu de LTE)** | Affiche `4G` / `4G+` au lieu de `LTE` dans la barre d'état (`show_4g_for_lte_data_icon_bool = true`). |
| **Icône 5G+ (NR Advanced en Sub-6)** | Configure AOSP `NetworkTypeController` (`5g_icon_configuration_string`, bandes Sub-6 `NgranBands`, seuil NR `>= 40 MHz`, support 5G SA, contournement `PCO` et maintien en `RRC_IDLE`) pour afficher `5G+` sur les bandes larges Sub-6 (`n41`/`n77`/`n78`/`n79`) et en agrégation 5G NR-CA. |
| **Mode Appels Wi-Fi** | Définit directement la préférence `ImsMmTelManager` (**Par défaut**, **Préférer le Wi-Fi**, **Préférer le réseau mobile** ou **Wi-Fi uniquement**). |
| **Nom affiché de l'opérateur** | Définit un nom d'opérateur personnalisé (`carrier_name_string`) dans la barre d'état et l'écran verrouillé (utile pour MVNO et eSIM de voyage). |
| **Déverrouiller l'édition manuelle des APN** | Déverrouille l'ajout et la modification manuels des APN dans les paramètres Android. |

#### Boutons d'action et carte « Options »

- **« Appliquer »** — Écrit la configuration sélectionnée sur la SIM et relance l'enregistrement IMS.
- **« Réinitialiser »** — Supprime les surcharges de la SIM et restaure les APN d'origine et le profil système.
- **« Paramètres SIM »** — Ouvre directement les paramètres système Android de cette SIM.
- **« Appliquer à toutes les SIM »** *(avec deux SIM actives)* — Configure toutes les SIM actives séquentiellement.
- **« Appliquer automatiquement au démarrage »** *(dans **Options**)* — Recommandé sur Android 16 QPR2+ et Android 17+. Les **APN** (et la **VoLTE de base sur Pixel 6–10**) persistent dans `telephony.db`, tandis que les valeurs de session `CarrierConfig` (**VoLTE sur Pixel 11+**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**) sont réinitialisées à l'extinction. Lorsqu'elle est activée, l'application restaure la configuration via Wi-Fi après un démarrage, une mise à jour OTA ou applicative, un changement de SIM / eSIM ou une réinitialisation externe de `CarrierConfig` (comme la fermeture de `*#*#4636#*#*`). Elle démarre automatiquement le Débogage sans fil s'il est arrêté et nettoie la surcharge de l'emplacement lors de l'insertion d'une autre SIM.
- **« Désactiver le Débogage sans fil si inactif »** *(dans **Options**, désactivé par défaut)* — Définit `adb_wifi_enabled = 0` à la sortie de l'application, après 60 s d'inactivité et après l'application en arrière-plan afin d'économiser la batterie et de masquer la notification permanente. Nécessite **« Toujours autoriser sur ce réseau »**. Sur Android 12–17, le débogage démarre automatiquement lorsque vous appuyez sur **« Appliquer »** (**« En veille — Débogage sans fil arrêté (démarre sur Appliquer) »**). Sur Android 18+, Android empêche le démarrage automatique (`MANAGE_DEBUGGING`). L'application arrête toujours le débogage par le shell ADB à la sortie et après l'application en arrière-plan. Activez le Débogage sans fil manuellement avant la prochaine application ou après un redémarrage.
- **« Test Internet (Captive Portal) »** *(carte dépliable)* — Configure les serveurs globaux `captive_portal_http_url` et `captive_portal_https_url` (`generate_204`) dans `Settings.Global` avec des profils globaux (**Google**, **Cloudflare**, **GrapheneOS**), des profils Chine / OEM (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), une mesure de latence moyenne **« Tester (204) »** sur plusieurs requêtes et la détection des surcouches `NetworkStack`. Persiste après redémarrage.
- **« Diagnostic »** *(bouton dans la carte **« Journal »**)* — Génère localement un rapport de dépannage avec vérifications automatiques (outils IMS concurrents, paquets système désactivés, écarts UI vs `CarrierConfig` actif, état `siminfo` / MMTel, chaîne d'accès 5G NR / EN-DC et bandes actives, sessions PDN actives, liste des APN et événements IMS/IWLAN/radio nettoyés) à prévisualiser, copier, partager en `.txt` ou ouvrir dans le formulaire GitHub Issues du navigateur (conforme au RGPD : aucun envoi automatique ; numéros, IMSI, ICCID, IMEI/EID, domaines personnels, IP et ID de cellule masqués localement).
- **« Vérifier les mises à jour »** *(bouton en bas de page)* — Interroge GitHub Releases via HTTPS uniquement sur appui (aucun trafic réseau en arrière-plan) et ouvre la page de téléchargement lorsqu'une nouvelle version est disponible.

---

### Dépannage (FAQ)

<details>
<summary><b>1. Après avoir appuyé sur « Appliquer », l'état reste « IMS : Non enregistré ». Que vérifier ?</b></summary>

1. Vérifiez que **l'option VoLTE est activée sur votre ligne** auprès de votre opérateur.
2. Assurez-vous que l'appareil capte la **4G (LTE) ou la 5G**.
3. Si votre opérateur ne propose pas la VoWiFi, décochez **VoWiFi (appels Wi-Fi et icône)** et appuyez à nouveau sur **« Appliquer »**.
4. Activez le **Mode avion** pendant 5 à 10 secondes puis désactivez-le.
</details>

<details>
<summary><b>2. Les réglages sont-ils conservés après un redémarrage sans Wi-Fi ?</b></summary>

- **Tous les APN (`Internet`, `IMS`, `MMS`, `XCAP`) et la VoLTE de base sur Pixel 6–10 (`ShannonImsService`) sont conservés au redémarrage** sans Wi-Fi (`telephony.db`).
- **Sous Android 12–15 et Android 16 avant QPR2 :** Toute la configuration est permanente (`[persistent]`).
- **Sous Android 16 QPR2+ et Android 17+ :** Les fonctions de session `CarrierConfig` (**VoLTE sur Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**, **ViLTE**, **icônes LTE+ / 5G+**) sont réinitialisées à l'extinction. Conservez l'application installée avec **« Appliquer automatiquement au démarrage »** coché pour les restaurer sur un Wi-Fi approuvé.
</details>

<details>
<summary><b>3. « Canal ADB local » indique « Non connecté » après une association précédente. Faut-il réassocier ?</b></summary>

**Non.** Connectez-vous à un réseau Wi-Fi approuvé et appuyez sur **« Vérifier »** — l'application démarre automatiquement le Débogage sans fil s'il a été arrêté après un redémarrage.
</details>

<details>
<summary><b>4. « IMS : Enregistré » s'affiche, mais les appels Wi-Fi (VoWiFi) ne fonctionnent pas.</b></summary>

Appuyez sur **« Paramètres SIM »** → **Appels Wi-Fi**, activez l'interrupteur et choisissez **« Appeler via le Wi-Fi »**. Pour tester, activez le Mode avion, activez le Wi-Fi et passez un appel.
</details>

<details>
<summary><b>5. L'application affecte-t-elle Google Wallet, les banques ou les mises à jour OTA ?</b></summary>

**Non.** Aucun Root ni déverrouillage du bootloader, aucune modification de `/system` et aucune connexion internet externe en arrière-plan (ADB utilise la boucle locale `127.0.0.1` ; les requêtes externes n'ont lieu qu'en appuyant sur **« Tester (204) »** ou **« Vérifier les mises à jour »**). Google Wallet, les applications bancaires et les mises à jour OTA fonctionnent normalement.
</details>

<details>
<summary><b>6. Comment restaurer les paramètres d'usine ?</b></summary>

Appuyez sur **« Réinitialiser »** sur la carte SIM lorsque le canal ADB est connecté (ou en veille), ou désinstallez l'application, redémarrez l'appareil et rétablissez les APN par défaut dans Android.
</details>

---

### Architecture technique : prévention du blocage de 30 minutes après passage en 3G via les masques binaires de l'APN `ims`

Sans APN `ims` dédié (ou avec un APN manuel dont le masque vaut `0` = tous réseaux y compris 2G/3G), lors d'un bref passage en **3G** (ascenseur, métro, parking), Android demande l'`IMS PDN` en 3G, reçoit `P-CSCF = []` vide et `ShannonImsService` déclenche `BLOCK_PDN_BY_INVALID_PCSCF = 1`, bloquant VoLTE et VoWiFi pendant **30 à 90 minutes**. `ApnProvisioner` écrit l'APN `ims` avec des masques binaires excluant 2G/3G (`network_type_bitmask` et `lingering_network_type_bitmask` = `659456` pour `LTE|IWLAN|NR` ou `528384` pour `LTE|NR`, `bearer_bitmask` = `663552` ou `532480`), déconnectant proprement l'IMS en 3G et le réenregistrant en 1 à 2 secondes au retour de la 4G/5G. Si le signal passe de la 4G à la 3G pendant une requête LTE `ims`, une passerelle 3G à wildcard-APN peut renvoyer `P-CSCF = []` avant la fermeture de la session 3G (`RAT_NOT_ALLOWED`). Pour les SIM non certifiées par Google sur Pixel 6–10 (`ImsStack.SHANNON`), `Config` définit `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. Il règle aussi le délai de blocage sur la valeur `reg_retry_base_time` du Samsung S26 (`30 000 ms` par défaut, et non `1 800 000 ms`).

---

### Compilation depuis les sources

```sh
./build.sh    # génère pixel-ims-apn-tuner.apk
```

#### Mettre à jour la base opérateurs (`generate-carrier-db.py`)

`res/raw/carrier_db.json` est déjà fourni dans le dépôt. Pour le régénérer via [`generate-carrier-db.py`](./generate-carrier-db.py) (Python 3 standard) :

<details>
<summary><b>Fichiers requis et extraction</b></summary>

1. **Google Pixel** (`./firmware/pixel/CarrierSettings/`) : `carrier_list.pb`, `others.pb` et `*.pb` — via ADB sans Root depuis un Pixel (`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`) ou depuis une image officielle Pixel (`product.img` sur [developers.google.com/android/images](https://developers.google.com/android/images)).
2. **Samsung One UI avec modem Exynos/Shannon** (`./firmware/samsung/`) : `apns-conf.xml`, `ts32profileupdate.json`, `epdg_apns_conf.xml` et `build.prop` (optionnels) ainsi que `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` (dans `res/raw/` de `/system/priv-app/imsservice/imsservice.apk`) — via `adb pull` sans Root depuis un Galaxy Exynos (S24/S25/S26 modèle `B`) ou extraits de `system.img` d'un firmware officiel (`SM-S942B` via `Bifrost` / `samloader`).
3. **Exécution :** `./generate-carrier-db.py --update && ./build.sh` *(le dossier `./firmware/` est exclu par `.gitignore` et ne doit pas être commité).*
</details>

---

### Remerciements et travaux open-source utilisés

**Conception originale de ce projet :** La configuration automatique des **APN permanents pour l'IMS** (`Internet`, `IMS` protégé contre le blocage `invalid P-CSCF` en 3G, `MMS`, `XCAP`) et la construction de `CARRIER_DB` en croisant la base opérateurs de Google Pixel avec celle du firmware du Samsung Galaxy S26 (même famille de modems Shannon) constituent une conception et une implémentation originales de ce projet.

Pour le canal ADB local et les surcharges `CarrierConfig`, ce projet s'appuie sur les travaux open-source suivants :

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Architecture autonome par boucle locale Débogage sans fil + `UiAutomation` et compilation via `build.sh` sans Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Surcharge `CarrierConfig` sur Pixel, remplacement de `ims.ims_user_agent_string`, drapeaux `UiAutomation` préservant les services d'Accessibilité et support double SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — `Instrumentation` privilégiée (`--no-restart`), clés de contournement MMTEL/Entitlement pour Android 14–17 et auto-attribution des autorisations.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Démarrage automatique du Débogage sans fil (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), application au démarrage liée au Wi-Fi (`JobScheduler`), exécution détachée sur Android 12–13 et lecture via `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — Paramètre `--no-hidden-api-checks`, option ViLTE, raccourci vers les paramètres SIM et application groupée à toutes les SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Client embarqué ADB over TLS / SPAKE2 et accès aux API cachées d'Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) & **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Spécification officielle **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) et référence sur le repli VoLTE universel.

---

## Licence

[MIT](./LICENSE) — basé sur [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
