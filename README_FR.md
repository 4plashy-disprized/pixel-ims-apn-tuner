# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [**Français**](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Activez VoLTE, VoWiFi, VoNR (appels 5G), 5G SA et les profils APN opérateur automatiques sur Google Pixel 6–11 — sans Root, sans PC et sans application externe (Shizuku).**

📦 Télécharger : **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a>

---

### Quel problème cette application résout-elle ?

Les smartphones Google Pixel n'activent par défaut la VoLTE, les appels Wi‑Fi (VoWiFi) et la 5G que pour les opérateurs figurant sur la liste blanche de Google. Avec une carte SIM d'un opérateur ou d'un pays non certifié, on rencontre généralement ces problèmes :

- **Les appels basculent en 3G/2G** (ou échouent là où la 3G est coupée) et la connexion internet mobile s'interrompt pendant les appels.
- **Les options VoLTE, Appels Wi‑Fi et 5G sont totalement absentes** des paramètres SIM.
- Même avec des patchs classiques, **la VoLTE peut se bloquer pendant 30 minutes après un passage en 3G** (ascenseur, métro, parking — erreur `invalid P-CSCF`), ou les MMS, le renvoi d'appel et la VoWiFi ne fonctionnent pas faute d'APN `ims` / `xcap` / `mms` adaptés.
- Certains opérateurs vérifient l'identifiant SIP `User-Agent` et **rejettent les Google Pixel non certifiés**, bien que les modems des Pixel 6–10 (Samsung Shannon) et Pixel 11 (MediaTek M90 / AOSP `ImsStack`) soient pleinement compatibles.

**Pixel IMS & APN Tuner** règle tout cela dans une seule application autonome (~800 Ko) :
1. **Base `CARRIER_DB` intégrée de 848 profils (546 MNO + 302 MVNO via `SPN` / `GID1` / `IMSI`, incluant les mises à jour GSMA TS.32 `ts32profileupdate.json`)** extraite du firmware du **Samsung Galaxy S26** : configure automatiquement les APN permanents **Internet, IMS, MMS et XCAP** protégés contre les blocages 3G, ainsi que les serveurs/ports/règles `XCAP`/`BSF`, le repli `ISIM`/`USIM`, les URI et événements de conférence VoLTE à 3, les SMS/USSD sur IMS, la protection d'appel en attente (`RTCP`/`RTP`), `SIP`/`IPsec`/`GRUU`/urgences `5G NR`/`single-SA ePDG` (Pixel 11) et les temporisateurs SIP & `reg_expires`.
2. **Débloque VoLTE, VoWiFi, VoNR, 5G SA, ViLTE et les appels de secours (Cross-SIM)**, et applique si besoin le **User-Agent IMS du Samsung S26** (avec 75 profils opérateurs dédiés).
3. **Sans Root, sans PC et sans Shizuku** — Google Wallet, les applications bancaires et les mises à jour Android fonctionnent normalement.

---

### Démarrage rapide (2 minutes)

#### Étape 1. Association unique (une seule fois)

1. **Connectez-vous à n'importe quel réseau Wi‑Fi** (domicile, bureau ou partage de connexion d'un autre téléphone).
   > ⚠️ Le Wi‑Fi n'est requis qu'au moment de la configuration ; ensuite, la VoLTE et la 5G fonctionnent sur le réseau mobile sans Wi‑Fi.
2. **Activez les « Options pour les développeurs »** *(si ce n'est pas déjà fait)* :
   Ouvrez **Paramètres → À propos du téléphone**, descendez tout en bas et **appuyez 7 fois sur « Numéro de build »** jusqu'au message confirmant le mode développeur.
3. **Activez le « Débogage sans fil »** :
   Allez dans **Paramètres → Système → Options pour les développeurs → Débogage sans fil**, activez-le et cochez *« Toujours autoriser sur ce réseau »*.
4. **Associez l'application** :
   - Ouvrez **Pixel IMS & APN Tuner** et accordez les autorisations demandées (Téléphone, Notifications, ainsi que Réseau local / Appareils à proximité sous Android 17+).
   - Appuyez sur **« Démarrer l'association »** — une notification s'affiche et l'écran « Débogage sans fil » s'ouvre.
   - Appuyez sur **« Associer l'appareil avec un code d'association »** — un code à **6 chiffres** s'affiche.
   - **Laissez cette boîte ouverte**, déroulez le volet des notifications, appuyez sur la notification de l'application, saisissez les 6 chiffres et envoyez.
5. Revenez dans l'application — la carte ADB indique **Prêt**. Vous n'aurez plus jamais besoin de refaire cette association !

#### Étape 2. Appliquer les paramètres à votre SIM

1. Sur la carte de votre SIM, les options recommandées pour votre opérateur sont **déjà précochées**.
2. Appuyez sur **« Appliquer »** (ou **« Appliquer à toutes les SIM »** en double SIM).
3. En quelques secondes, l'état passe à **« IMS : enregistré »** avec la liste des fonctions actives.
4. **Si vous avez activé la VoWiFi :** appuyez sur **« Paramètres SIM »** → **Appels Wi‑Fi** et vérifiez que l'interrupteur est activé.

---

### Guide complet de toutes les options et boutons

#### Indicateurs de la carte SIM

- **`CARRIER_DB: ...`** — votre SIM est reconnue dans la base de 848 profils (`546` MNO + `302` MVNO ; `LTE_WIFI` = VoLTE + VoWiFi ; `LTE_ONLY` = VoLTE uniquement ; `, EVS` = compatible 3GPP EVS HD+ Voice ; `, USSI` = USSD sur IMS ; `, ePDG` = profil `Iwlan` / `ePDG` IKEv2 Samsung S26 ; `, MVNO` = opérateur virtuel reconnu par `SPN` / `GID1` / `IMSI`).
- **`Certifié par Google (profil Pixel d'origine)`** — votre opérateur dispose déjà d'un profil officiel Google `CarrierSettings` sur Pixel. Toutes les fonctions activées d'origine (options principales et avancées) sont verrouillées avec `(profil système)`, l'User-Agent Samsung S26 et l'écriture d'APN sont désactivés, et seules les fonctions manquantes (telles que `5G NSA/SA`, `VoNR`, `ViLTE` ou `LTE+`) restent sélectionnables via un delta chirurgical qui ne modifie jamais les réglages ePDG, XCAP, codecs ou MTU d'origine.
- **`Absent de CARRIER_DB — Profil GSMA #4 / #6 (APN Internet d'origine conservé)`** — l'opérateur n'est ni dans `CARRIER_DB` ni certifié par Google ; applique le profil **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) #4 (VoLTE) / #6 (VoWiFi)** ([contexte sur Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/) ; `SIP QoS Preconditions`, repli `ISIM`/`USIM`, rekey `Iwlan` 18 h et temporisateurs NAT-T/DPD), conserve les APN Internet/MMS existants et propose en option l'**APN 3GPP standard « ims »** (`IPV4V6`, 4G/5G/Wi‑Fi).
- **`IMS : enregistré (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `non enregistré`** — confirme en direct que le téléphone est connecté au serveur vocal de l'opérateur, avec la technologie radio active.
- **`Actif dans le système : ...`** — affiche les drapeaux réellement actifs dans Android (ex. `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Cases grisées `(profil système)`** — protègent les fonctions déjà prises en charge d'origine par Google tout en permettant d'activer celles qui manquent.

#### Options principales

| Option | Explication simple |
| :--- | :--- |
| **VoLTE (appels 4G)** | Appels voix HD en 4G LTE sans basculer en 3G/2G et sans coupure des données mobiles pendant l'appel. **Toujours recommandé.** |
| **VoWiFi (appels Wi‑Fi + icône)** | Permet d'appeler et d'envoyer des SMS via n'importe quel Wi‑Fi même sans réseau mobile (sous-sols, zones blanches ou à l'étranger au tarif local), avec **Appels via Wi‑Fi** par défaut tout en conservant le choix manuel des paramètres SIM et une stabilisation **`Iwlan` / `ePDG` IKEv2 par opérateur (`214` profils issus de `epdg_apns_conf.xml` du Samsung S26 : FQDN/IP ePDG dédiés, `DEVICE_IDENTITY` IMEI, groupes DH `MODP 3072/4096` + Child SA PFS et minuteries IKE/ESP rekey — sans toucher aux profils déjà certifiés par Google)**. *À activer si votre opérateur propose les Appels Wi‑Fi.* |
| **VoNR (appels 5G)** | Maintient les appels vocaux directement en 5G sans retomber en 4G. |
| **5G (NSA / SA + seuils de signal NR)** | Active dans Android la **5G NSA et 5G SA** (`[1, 2]`), ouvre les masques réseau NR (`USER` / `CARRIER`) et l'`EN-DC` (5G NSA), empêche la pile IMS de couper la 5G SA en l'absence de VoNR (`ims.sa_disable_policy_int = 0`) et aligne l'**échelle des barres de réception 5G (`SS-RSRP`)** de la barre d'état sur celle de la 4G LTE (`[-128, -118, -108, -98]` dBm au lieu des seuils stricts `[-110, -90, -80, -65]` dBm affichant 0 barre dès `-111` dBm). |
| **Profils APN (Internet, IMS, MMS, XCAP) depuis CARRIER_DB** | Enregistre les APN vérifiés du Samsung S26 (`Internet`, `MMS`, `IMS` protégé contre les blocages 3G de 30 min et `XCAP`), y compris le **`MTU` L3 synchronisé (`mtu`, `mtu_v4` et `mtu_v6` pour IPv4/IPv6 sous Android 13–17)**. **Conservés de façon permanente après redémarrage.** |

#### Section « Avancé ▸ »

| Option avancée | Utilité |
| :--- | :--- |
| **User-Agent IMS Samsung S26 (Shannon)** | Présente le modem au réseau opérateur comme un **Samsung Galaxy S26** certifié (avec 75 MNO et 57 MVNO spécifiques). Résout les rejets VoLTE/VoWiFi sur les Pixel non certifiés. *Pré-coché uniquement si `CARRIER_DB` définit un `User-Agent` Samsung spécifique pour cet opérateur ; décoché par défaut sinon.* |
| **Codec EVS (HD+ Voice)** | Configure le profil opérateur du codec **3GPP EVS (jusqu'à 32 kHz `nb-swb`, `5.9–24.4 kbit/s`, extrait de `imsprofile.json` + `ts32profileupdate.json` du Samsung Galaxy S26)** sur **Pixel 6–10 (`ShannonImsService`)** et **Pixel 11 (`com.android.imsstack` / MediaTek M90)**, avec repli automatique vers `AMR-WB` / `AMR-NB`, seuil **MTU SIP `UDP → TCP` (`mss_size`, plafonné à `≤ 1200` octets en VoWiFi)**, protection contre les coupures **RTP/RTCP et mise en garde**, transport **SIP / IPsec / chiffrements / GRUU** (sur Pixel 11) et temporisateurs **SIP (`T1`/`T2`/`T4`/`B`…`J`) + `reg_expires`**. *Coché automatiquement pour les 417 profils EVS de `CARRIER_DB` (302 MNO + 115 MVNO).* |
| **ViLTE (appels vidéo 4G/5G)** | Active les appels vidéo natifs via l'application Téléphone sur le réseau mobile. *Décoché par défaut (sauf s'il est activé dans le profil Pixel d'origine).* |
| **VoWiFi en itinérance** | Autorise les Appels Wi‑Fi à l'étranger et débloque le choix du mode d'itinérance. |
| **Services supplémentaires (UT / XCAP)** | Permet de gérer le renvoi d'appel, le double appel et l'interdiction d'appel directement en 4G/5G/Wi‑Fi sans repasser en 2G/3G (avec serveurs et ports `XCAP`/`BSF`, URI de conférence VoLTE à 3, SMS sur IMS et temporisateurs SIP issus du Samsung S26). |
| **USSD via IMS (4G / Wi-Fi, repli 3G)** | Envoie les codes USSD directement en 4G/5G/VoWiFi (`USSD_OVER_IMS_PREFERRED`) sans basculer en 3G, tout en conservant le repli automatique en 3G/2G si l'IMS est indisponible (*pré-coché selon `CARRIER_DB`*). |
| **Cross-SIM / Appels de secours** | En double SIM, permet à une SIM sans réseau de passer des appels et SMS **via les données mobiles de la seconde SIM** (idéal avec une eSIM de voyage). *Décoché par défaut.* |
| **LTE+ / 4G+ (agrégation & icône)** | Supprime le seuil caché de largeur de bande du Pixel pour afficher `LTE+` / `4G+` dès qu'il y a agrégation de fréquences, et vérifie/active le nœud Samsung Shannon RIL `LTE_CA_ENABLEMENT` (`12300`) sur Tensor (Pixel 6–10) s'il était désactivé. |
| **Autoriser l'ajout d'APN dans les paramètres** | Déverrouille l'ajout et la modification manuels des APN dans les paramètres Android. |

#### Boutons d'action & « Options »

- **« Appliquer »** — enregistre et applique les réglages pour cette SIM.
- **« Réinitialiser »** — supprime les modifications et restaure les APN d'usine.
- **« Paramètres SIM »** — ouvre directement les paramètres système de cette SIM.
- **« Appliquer à toutes les SIM »** *(si 2 SIM actives)* — configure les deux SIM en un seul geste.
- **« Réappliquer au démarrage »** *(recommandé sur Android 16 QPR2+ et Android 17+)* — la **VoLTE de base et les APN** restent permanents ; cette option attend le Wi‑Fi après un redémarrage, une mise à jour de l'application ou un changement de SIM / eSIM, réveille automatiquement le Débogage sans fil si nécessaire et restaure en arrière-plan les fonctions `CarrierConfig` (**VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**), tout en nettoyant automatiquement la surcharge de l'emplacement si une autre SIM est insérée.

---

### Questions fréquentes et dépannage (FAQ)

<details>
<summary><b>1. J'ai appuyé sur « Appliquer les paramètres », mais il est toujours écrit « IMS : non enregistré ». Que vérifier ?</b></summary>

1. Vérifiez que **l'option VoLTE est bien activée sur votre forfait** auprès de votre opérateur.
2. Assurez-vous que le téléphone capte la **4G (LTE) ou la 5G**.
3. Si votre opérateur ne propose pas la VoWiFi, décochez *VoWiFi* et appuyez à nouveau sur *Appliquer les paramètres*.
4. Activez le **Mode avion** pendant 5 à 10 secondes puis désactivez-le.
</details>

<details>
<summary><b>2. Les réglages disparaissent-ils après un redémarrage (même sans Wi‑Fi) ?</b></summary>

- **La VoLTE de base (appels 4G) et tous les APN (`Internet`, `IMS`, `MMS`, `XCAP`) NE disparaissent PAS au redémarrage** — même sous Android 16 QPR2 / Android 17 et sans Wi‑Fi, car ils sont inscrits durablement dans `telephony.db`.
- **Sous Android 12–15 et Android 16 avant QPR2**, tout est conservé de façon permanente (`[persistent]`).
- **Sous Android 16 QPR2+ et Android 17**, seules les fonctions propres à `CarrierConfig` (**VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**, **ViLTE**, **icône LTE+**) sont réinitialisées à l'extinction et restaurées automatiquement dès la connexion à un Wi‑Fi connu si *« Réappliquer au démarrage »* est coché.
</details>

<details>
<summary><b>3. La carte ADB indique « Non connecté » alors que j'ai déjà fait l'association. Faut-il réassocier ?</b></summary>

**Non !** Connectez-vous simplement à un réseau Wi‑Fi approuvé et appuyez sur **« Revérifier »** — l'application réactive automatiquement le Débogage sans fil s'il s'est désactivé après un redémarrage.
</details>

<details>
<summary><b>4. Il est écrit « IMS : enregistré », mais les appels Wi‑Fi (VoWiFi) ne passent pas.</b></summary>

Appuyez sur **« Ouvrir les paramètres SIM »** → **Appels Wi‑Fi** → activez l'interrupteur et choisissez **« Appeler via le Wi‑Fi »**. Pour tester, activez le Mode avion, rallumez le Wi‑Fi et passez un appel.
</details>

<details>
<summary><b>5. Est-ce sans risque pour Google Wallet, les banques et les mises à jour Android ?</b></summary>

**Totalement sûr.** Aucun Root ni déverrouillage du bootloader, aucune connexion internet externe (tout passe en local sur `127.0.0.1`). Google Wallet, les applications bancaires et les mises à jour OTA fonctionnent normalement.
</details>

<details>
<summary><b>6. Comment tout remettre à l'état d'usine ?</b></summary>

Appuyez sur **« Réinitialiser »** sur la carte SIM lorsque le canal ADB est prêt, ou désinstallez l'application, redémarrez le téléphone et rétablissez les APN par défaut dans Android.
</details>

---

### Résolution du blocage de 30 minutes après passage en 3G via les masques binaires de l'APN `ims`

Sans APN `ims` dédié (ou avec un APN créé manuellement dont le masque vaut `0` = tous réseaux y compris 2G/3G), lors d'une brève chute en **3G** (ascenseur, métro, parking), Android tente de maintenir l'`IMS PDN` en 3G, reçoit `P-CSCF = []` vide et `ShannonImsService` déclenche `BLOCK_PDN_BY_INVALID_PCSCF = 1`, bloquant VoLTE et VoWiFi pendant **30 à 90 minutes**. `ApnProvisioner` configure l'APN `ims` avec des masques binaires excluant 2G/3G (`network_type_bitmask` et `lingering_network_type_bitmask` = `659456` pour `LTE|IWLAN|NR` ou `528384` pour `LTE|NR`, `bearer_bitmask` = `663552` ou `532480`), suspendant proprement l'IMS en 3G avec reconnexion immédiate au retour de la 4G/5G.

---

### Compilation depuis les sources

```sh
./build.sh    # génère pixel-ims-apn-tuner.apk
```

#### Mettre à jour `CARRIER_DB` (`generate-carrier-db.py`)

`res/raw/carrier_db.json` est déjà fourni dans le dépôt. Pour le régénérer vous-même via [`generate-carrier-db.py`](./generate-carrier-db.py) (Python 3 standard) :

<details>
<summary><b>Fichiers requis et comment les obtenir</b></summary>

1. **Google Pixel** (`./firmware/pixel/CarrierSettings/`) : `carrier_list.pb`, `others.pb` et `*.pb` — récupérables via ADB sans Root depuis un Pixel (`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`) ou depuis une image officielle Pixel (`product.img` sur [developers.google.com/android/images](https://developers.google.com/android/images)).
2. **Samsung One UI avec modem Exynos/Shannon** (`./firmware/samsung/`) : `apns-conf.xml`, `ts32profileupdate.json`, `epdg_apns_conf.xml` et `build.prop` (optionnels) ainsi que `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` (dans `res/raw/` de `/system/priv-app/imsservice/imsservice.apk`) — via `adb pull` sans Root depuis un Galaxy Exynos (S24/S25/S26 modèle `B`) ou extraits de `system.img` d'un firmware officiel (`SM-S942B` via `Bifrost` / `samloader`).
3. **Exécution :** `./generate-carrier-db.py --update && ./build.sh` *(le dossier `./firmware/` est ignoré par Git et ne doit jamais être commité).*
</details>

---

### Remerciements et projets ayant inspiré des idées

**Innovation propre à ce projet :** l'idée de configurer automatiquement des **profils APN permanents pour l'IMS** (`Internet`, `IMS` protégé contre le blocage `invalid P-CSCF` en 3G, `MMS`, `XCAP`) et de constituer la base `CARRIER_DB` en croisant la base opérateurs de Google Pixel avec celle du firmware du Samsung Galaxy S26 (équipé de la même famille de modems Shannon) est **notre propre idée et implémentation originale**.

Pour le canal ADB local et la surcharge `CarrierConfig`, ce projet s'appuie également sur des idées de la communauté open-source :

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — architecture autonome par boucle locale Débogage sans fil + `UiAutomation` (sans Shizuku) et compilation via `build.sh` sans Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — pionnier du patch `CarrierConfig` sur Pixel, concept de surcharge `ims.ims_user_agent_string`, drapeaux `UiAutomation` préservant les services d'Accessibilité et gestion double SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — `Instrumentation` privilégiée (`--no-restart`), clés de contournement MMTEL/Entitlement pour Android 14–17 et auto-attribution des autorisations.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — réveil automatique du Débogage sans fil (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), réapplication au démarrage liée au Wi‑Fi (`JobScheduler`), mode détaché sur Android 12–13 et lecture en direct via `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — option `--no-hidden-api-checks`, bascule ViLTE, raccourci vers les paramètres SIM et application groupée à toutes les SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** & **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — client embarqué ADB over TLS / SPAKE2 et accès aux API cachées d'Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) & **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — spécification officielle des profils **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) et présentation du repli VoLTE universel.

---

## Licence

[MIT](./LICENSE) — basé sur [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
