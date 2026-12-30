# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [**Español**](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [Português](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Configura APN persistentes del operador y activa VoLTE, VoWiFi, VoNR y 5G NSA/SA en Google Pixel 6–11 y dispositivos Android 12–17+ compatibles (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS y LineageOS). No requiere Root, PC ni aplicaciones externas (Shizuku).**

📦 Descargar: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Capturas de pantalla

<p align="center">
  <img src="./screenshots/es.png" alt="Pixel IMS &amp; APN Tuner — IMS: Registrado (VoWiFi)" width="320">
</p>

---

### Descripción del problema

Los teléfonos Google Pixel activan VoLTE, VoWiFi y 5G por defecto únicamente para los operadores incluidos en la lista de certificación de Google. Al insertar una tarjeta SIM de un operador no certificado (por ejemplo, en Latinoamérica, Europa del Este o Asia), se producen estas limitaciones:

- **Las llamadas de voz cambian a 3G o 2G**, o fallan en regiones sin red 3G. Los datos móviles se interrumpen durante la llamada.
- **Los interruptores de VoLTE, Llamadas Wi-Fi (VoWiFi) y 5G no aparecen** en los ajustes de la SIM.
- **VoLTE se bloquea durante 30 minutos tras pasar brevemente a 3G** (por ejemplo, en un ascensor o metro) por el error `invalid P-CSCF` en los APN predeterminados. Sin los APN `ims`, `xcap` y `mms`, fallan los MMS, el desvío de llamadas y VoWiFi.
- **Algunos operadores rechazan el encabezado SIP `User-Agent`** de los Google Pixel no certificados, aunque los módems de Pixel 6–10 (Samsung Shannon) y Pixel 11 (MediaTek M90 / AOSP `ImsStack`) cumplen con el estándar 3GPP IMS.

**Pixel IMS & APN Tuner** resuelve estas limitaciones en una sola aplicación autónoma (~800 KB):
- **Base de operadores integrada (`1.902` perfiles: `964` MNO + `938` MVNO; `877` en Pixel identificados por `SPN`, `GID1` o `IMSI`):** Extraída del firmware del **Samsung Galaxy S26** y actualizaciones GSMA TS.32 (`ts32profileupdate.json`). Escribe APN permanentes **Internet, IMS, MMS y XCAP** con máscaras de red que evitan bloqueos en 3G.
- **Parámetros completos de señalización IMS:** Configura servidores y puertos `XCAP` y `BSF` (GBA), respaldo `ISIM`/`USIM`, URI de conferencias VoLTE a 3, SMS y USSD sobre IMS, protección de llamadas en espera `RTP`/`RTCP`, `SIP`/`IPsec`/`GRUU`/emergencias `5G NR`/`single-SA ePDG` (Pixel 11) y temporizadores SIP `reg_expires`.
- **Activación de funciones IMS y 5G:** Habilita VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE y llamadas de respaldo Cross-SIM. Permite aplicar el **IMS User-Agent de Samsung S26** (`75` plantillas MNO y `57` MVNO específicas).
- **Integridad del sistema intacta:** Funciona localmente sin Root, sin desbloquear el bootloader, sin PC y sin Shizuku. Google Wallet, aplicaciones bancarias y actualizaciones OTA funcionan con normalidad.

---

### Inicio rápido

#### Procedimiento 1. Configuración inicial (una sola vez)

1. Conecte el dispositivo a una red Wi-Fi (hogar, oficina o punto de acceso móvil).
   > **Nota:** Android requiere Wi-Fi activo para iniciar la Depuración inalámbrica. Tras aplicar los ajustes, VoLTE y 5G funcionan con datos móviles sin Wi-Fi.
2. Abra **Ajustes → Información del teléfono** y pulse 7 veces en **Número de compilación** para activar las **Opciones para desarrolladores**.
3. Abra **Ajustes → Sistema → Opciones para desarrolladores → Depuración inalámbrica** y active el interruptor.
4. Marque **«Permitir siempre en esta red»** en el aviso del sistema y pulse **Permitir**.
   > **Nota OEM:** En **Xiaomi MIUI / HyperOS**, active también **«Depuración USB (Ajustes de seguridad)»**. En **ColorOS / OxygenOS / Realme UI**, active **«Desactivar supervisión de permisos»**.
5. Abra **Pixel IMS & APN Tuner** y conceda los permisos solicitados (Teléfono, Notificaciones y, en Android 17+, Red local / Dispositivos cercanos).
6. Pulse **«Iniciar vinculación»** en la tarjeta **Canal ADB local**. La aplicación mostrará una notificación y abrirá **Depuración inalámbrica**.
7. Pulse **«Vincular dispositivo con código de vinculación»**. Mantenga abierto el cuadro con el código de 6 dígitos.
8. Abra el panel de notificaciones, pulse **«Introducir código»**, escriba los 6 dígitos y pulse Enviar.
9. Vuelva a la aplicación y verifique que **Canal ADB local** muestre **«Conectado — listo para aplicar ajustes»**.

#### Procedimiento 2. Operación estándar

1. Revise el panel de la tarjeta SIM. Las funciones recomendadas para su operador están seleccionadas automáticamente.
2. Pulse **«Aplicar»** (o **«Aplicar a todas las SIM»** en dispositivos Dual-SIM).
3. Espere 3–5 segundos y verifique que aparezcan **«IMS: Registrado»** y **«Funciones activas: VoLTE, …»**.
4. Si activó **VoWiFi**, pulse **«Ajustes SIM»** → **Llamadas por Wi-Fi**, active el interruptor y elija el modo preferido.

---

### Referencia de indicadores, opciones y controles

#### Indicadores de la tarjeta SIM

- **`Perfil del operador: <Nombre> (<MCCMNC>) · <Modo> / <Indicadores>`** — La tarjeta SIM coincide con la base integrada de 1.902 perfiles (`964` MNO + `938` MVNO; `877` en Pixel):
  - `LTE_WIFI`: Compatible con VoLTE y VoWiFi.
  - `LTE_ONLY`: Compatible solo con VoLTE.
  - `EVS`: Compatible con el códec 3GPP EVS (HD+ Voice).
  - `USSI`: Compatible con códigos USSD sobre IMS.
  - `ePDG`: Incluye parámetros `Iwlan` / `ePDG` IKEv2 del Samsung S26.
  - `MVNO`: Operador virtual identificado por `SPN`, `GID1` o `IMSI`.
- **`Operador certificado por Google (perfil Pixel de fábrica)`** — El operador dispone de un perfil oficial `CarrierSettings` de Google en el Pixel. Las funciones activas de fábrica quedan bloqueadas con `(perfil del sistema)`. El User-Agent Samsung S26 y la escritura de APN se desactivan. Las funciones ausentes (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) se aplican mediante un delta específico sin modificar ePDG, XCAP, códecs ni MTU originales.
- **`Perfil estándar GSMA #4 / #6 (conserva APN de Internet de fábrica)`** — El operador no figura en la base ni está certificado por Google. Aplica el perfil **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) #4 (VoLTE) / #6 (VoWiFi)** ([referencia](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, respaldo `ISIM`/`USIM`, rekey `Iwlan` de 18 h y temporizadores NAT-T/DPD), conserva los APN de Internet/MMS actuales y habilita la opción **APN 3GPP estándar "ims"**.
- **`IMS: Registrado (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: No registrado`** — Indica en tiempo real el registro en el servidor de voz del operador y la tecnología activa.
- **`Funciones activas: ...`** — Muestra las funciones efectivas leídas desde `CarrierConfigLoader` (por ejemplo, `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Casillas bloqueadas con `(perfil del sistema)`** — Protegen funciones activas de fábrica frente a una desactivación accidental.

#### Opciones principales de la SIM

| Opción | Función |
| :--- | :--- |
| **VoLTE (llamadas 4G)** | Habilita llamadas de voz HD en 4G LTE sin cambiar a 3G/2G y mantiene los datos móviles activos durante la llamada. Recomendado para todas las redes LTE. |
| **VoWiFi (llamadas Wi-Fi e icono)** | Permite llamadas y SMS por redes Wi-Fi sin cobertura móvil. Fija **Llamar por Wi-Fi** por defecto respetando el ajuste manual de la SIM y aplica parámetros **`Iwlan` / `ePDG` IKEv2** (`214` perfiles de `epdg_apns_conf.xml` del Samsung S26: FQDN/IP ePDG dedicados, `DEVICE_IDENTITY` IMEI, grupos DH `MODP 3072/4096`, Child SA PFS y temporizadores IKE/ESP rekey) en redes no certificadas por Google. |
| **VoNR (llamadas 5G)** | Mantiene las llamadas de voz directamente en 5G NR sin cambiar a 4G LTE. |
| **5G NSA/SA y barras de señal NR** | Habilita **5G NSA y 5G SA** (`[1, 2]`), abre las máscaras NR (`USER` / `CARRIER`) y `EN-DC`, impide que la pila IMS desactive 5G SA sin VoNR (`ims.sa_disable_policy_int = 0`) y alinea las **barras de señal 5G NR (`SS-RSRP`)** con la escala estándar de 4G LTE (`[-128, -118, -108, -98]` dBm). |
| **APN del operador (Internet, IMS, MMS, XCAP · 1902)** | Escribe los APN verificados del Samsung S26 (`Internet`, `MMS`, `IMS` con máscaras 4G/5G/IWLAN y `XCAP`), incluyendo L3 **`MTU` sincronizado (`mtu`, `mtu_v4`, `mtu_v6`)** en Android 13–17. **Se conserva permanentemente tras reiniciar.** |
| **APN 3GPP estándar "ims" (IPv4v6, 4G/5G/Wi-Fi)** | Visible solo para operadores desconocidos en el perfil GSMA. Crea un APN `ims` estándar sin alterar los APN de Internet o MMS existentes. |

#### Opciones avanzadas (`Avanzado ▸`)

| Opción avanzada | Función |
| :--- | :--- |
| **IMS User-Agent de Samsung S26** | Configura el encabezado SIP `User-Agent` de un **Samsung Galaxy S26** certificado (`75` MNO y `57` MVNO específicos más el perfil predeterminado). Resuelve rechazos de registro en redes que bloquean Pixel no certificados. Se marca automáticamente solo cuando la base define un `User-Agent` específico del operador. |
| **Códec de audio EVS (HD+ Voice)** | Configura **3GPP EVS (`nb-swb` hasta 32 kHz, `5.9–24.4 kbps`)** desde `imsprofile.json` + `ts32profileupdate.json` del Samsung S26 en **Pixel 6–10 (`ShannonImsService`)** y **Pixel 11 (`com.android.imsstack` / MediaTek M90)** con respaldo a `AMR-WB` / `AMR-NB`, umbral **SIP `UDP → TCP` MTU (`mss_size`, máximo `1200` bytes en VoWiFi)**, protección **`RTP`/`RTCP` y llamada en espera**, **`SIP`/`IPsec`/cifrados/`GRUU`** (Pixel 11) y temporizadores **SIP (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Seleccionado automáticamente para los `417` perfiles con EVS (`302` MNO + `115` MVNO). |
| **ViLTE (videollamadas 4G/5G)** | Habilita videollamadas nativas desde la aplicación Teléfono por red móvil. Configura la orientación de vídeo 3GPP CVO (`urn:3gpp:video-orientation`) y los fotogramas clave H.264 periódicos en Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi en roaming** | Permite usar Llamadas Wi-Fi en roaming internacional y habilita el selector de modo en roaming. |
| **Ajustes de llamadas por IMS (UT / XCAP)** | Permite gestionar desvío, llamada en espera y restricción de llamadas sobre 4G, 5G y Wi-Fi (`XCAP`) sin cambiar a 2G/3G (con servidores y puertos `XCAP`/`BSF`, URI de conferencias VoLTE y SMS sobre IMS). |
| **Códigos USSD por IMS (respaldo 3G)** | Envía códigos USSD por 4G, 5G y VoWiFi (`USSD_OVER_IMS_PREFERRED`) con respaldo automático en 3G/2G cuando IMS no está disponible. |
| **Llamadas de respaldo por segunda SIM (Cross-SIM)** | En teléfonos Dual-SIM, enruta llamadas y SMS de una SIM sin cobertura a través de los datos móviles de la segunda SIM. |
| **Agregación de portadoras e icono LTE+ / 4G+** | Elimina el umbral oculto de ancho de banda del Pixel para mostrar `LTE+` / `4G+` durante la agregación de frecuencias y activa el nodo `LTE_CA_ENABLEMENT` (`12300`) en Tensor (Pixel 6–10). |
| **Icono 4G / 4G+ (en lugar de LTE)** | Muestra `4G` / `4G+` en lugar de `LTE` en la barra de estado (`show_4g_for_lte_data_icon_bool = true`). |
| **Icono 5G+ (NR Advanced en Sub-6)** | Configura AOSP `NetworkTypeController` (`5g_icon_configuration_string`, bandas Sub-6 `NgranBands`, umbral NR `>= 40 MHz`, soporte en 5G SA, omisión de `PCO` y retención en `RRC_IDLE`) para mostrar `5G+` en Sub-6 de banda ancha (`n41`/`n77`/`n78`/`n79`) y agregación 5G NR-CA. |
| **Modo de Llamadas Wi-Fi** | Define directamente la preferencia de `ImsMmTelManager` (**Predeterminado**, **Preferir Wi-Fi**, **Preferir red móvil** o **Solo Wi-Fi**). |
| **Nombre visible del operador** | Establece una etiqueta de red personalizada (`carrier_name_string`) en la barra de estado y pantalla de bloqueo (ideal para OMV y eSIM de viaje). |
| **Desbloquear edición manual de APN** | Desbloquea la creación y edición manual de APN en los ajustes de SIM de Android. |

#### Botones de acción y tarjeta «Opciones»

- **«Aplicar»** — Escribe la configuración seleccionada en la SIM y reinicia el registro IMS.
- **«Restablecer»** — Elimina los cambios de la SIM y restaura los APN de fábrica y el perfil predeterminado.
- **«Ajustes SIM»** — Abre directamente la pantalla de ajustes de Android de esa SIM.
- **«Aplicar a todas las SIM»** *(con dos SIM activas)* — Configura todas las tarjetas SIM activas secuencialmente.
- **«Aplicar automáticamente al iniciar»** *(en **Opciones**)* — Recomendado en Android 16 QPR2+ y Android 17+. Los **APN** (y el **VoLTE básico en Pixel 6–10**) persisten en `telephony.db`, mientras que los valores de sesión de `CarrierConfig` (**VoLTE en Pixel 11+**, **VoWiFi**, **5G / VoNR**, **Samsung S26 User-Agent**, **Cross-SIM**) se restablecen al apagar. Con esta opción activa, la aplicación restaura la configuración por Wi-Fi tras reiniciar, actualizar el sistema (OTA) o la aplicación, cambiar de SIM / eSIM o tras un restablecimiento externo de `CarrierConfig` (como al salir de `*#*#4636#*#*`). Inicia la Depuración inalámbrica automáticamente si está detenida y limpia el perfil de la ranura al insertar otra SIM.
- **«Desactivar Depuración inalámbrica en reposo»** *(en **Opciones**, desactivado por defecto)* — Establece `adb_wifi_enabled = 0` al salir de la aplicación, tras 60 s de inactividad y tras la aplicación en segundo plano para ahorrar batería y ocultar la notificación permanente. Requiere **«Permitir siempre en esta red»**. En Android 12–17, la depuración se inicia automáticamente cuando pulsa **«Aplicar»** (**«En espera — Depuración inalámbrica detenida (inicia al pulsar Aplicar)»**). En Android 18+, Android impide el inicio automático (`MANAGE_DEBUGGING`). La aplicación sigue deteniendo la depuración a través del shell ADB al salir y tras la aplicación en segundo plano. Active la Depuración inalámbrica manualmente antes de volver a aplicar o tras reiniciar.
- **«Comprobación de Internet (Captive Portal)»** *(tarjeta desplegable)* — Configura los servidores globales `captive_portal_http_url` y `captive_portal_https_url` (`generate_204`) en `Settings.Global` con ajustes globales (**Google**, **Cloudflare**, **GrapheneOS**), ajustes de China / OEM (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), prueba de latencia media **«Probar (204)»** en múltiples solicitudes y detección de superposiciones `NetworkStack`. Persiste tras reiniciar.
- **«Diagnóstico»** *(botón en la tarjeta **«Registro»**)* — Genera localmente un informe técnico con comprobaciones automáticas (herramientas IMS en conflicto, paquetes del sistema desactivados, diferencias entre la interfaz y `CarrierConfig` efectivo, interruptores `siminfo` / MMTel, acceso 5G NR / EN-DC y bandas activas, sesiones PDN activas, lista de APN y eventos IMS/IWLAN/radio depurados) para previsualizar, copiar, compartir como `.txt` o abrir el formulario de GitHub Issues en el navegador (conforme al RGPD: sin envíos automáticos; números, IMSI, ICCID, IMEI/EID, dominios personales, IP e ID de celda ocultos localmente).
- **«Buscar actualizaciones»** *(botón inferior)* — Consulta GitHub Releases por HTTPS únicamente al pulsarlo (sin tráfico de red en segundo plano) y abre la página de descarga si hay una nueva versión.

---

### Solución de problemas (FAQ)

<details>
<summary><b>1. Tras pulsar «Aplicar», sigue indicando «IMS: No registrado». ¿Qué debo comprobar?</b></summary>

1. Verifique que **VoLTE esté activo en su línea con su operador**.
2. Compruebe que el dispositivo esté conectado a **4G (LTE) o 5G**.
3. Si su operador no ofrece VoWiFi, desmarque **VoWiFi (llamadas Wi-Fi e icono)** y pulse **«Aplicar»** de nuevo.
4. Active el **Modo avión** durante 5–10 segundos y desactívelo.
</details>

<details>
<summary><b>2. ¿Se conservan los ajustes al reiniciar el teléfono sin Wi-Fi?</b></summary>

- **Todos los APN (`Internet`, `IMS`, `MMS`, `XCAP`) y el VoLTE básico en Pixel 6–10 (`ShannonImsService`) se conservan al reiniciar** sin Wi-Fi (`telephony.db`).
- **En Android 12–15 y Android 16 anterior a QPR2:** Toda la configuración es permanente (`[persistent]`).
- **En Android 16 QPR2+ y Android 17+:** Las funciones de sesión de `CarrierConfig` (**VoLTE en Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**, **ViLTE**, **iconos LTE+ / 5G+**) se restablecen al apagar. Mantenga la aplicación instalada con **«Aplicar automáticamente al iniciar»** activo para restaurarlas al conectar a un Wi-Fi de confianza.
</details>

<details>
<summary><b>3. «Canal ADB local» indica «No conectado» tras haber vinculado antes. ¿Debo vincular otra vez?</b></summary>

**No.** Conéctese a una red Wi-Fi autorizada y pulse **«Comprobar»** — la aplicación iniciará automáticamente la Depuración inalámbrica si Android la detuvo tras reiniciar.
</details>

<details>
<summary><b>4. Indica «IMS: Registrado», pero las llamadas por Wi-Fi (VoWiFi) no se activan.</b></summary>

Pulse **«Ajustes SIM»** → **Llamadas por Wi-Fi**, active el interruptor y seleccione **«Llamar por Wi-Fi»** como preferencia. Para probarlo, active el Modo avión, encienda el Wi-Fi y realice una llamada.
</details>

<details>
<summary><b>5. ¿Afecta a Google Wallet, aplicaciones bancarias o actualizaciones OTA?</b></summary>

**No.** No requiere Root ni abrir el bootloader, no modifica `/system` y no realiza conexiones externas en segundo plano (ADB funciona localmente en `127.0.0.1`; solo se envían solicitudes externas al pulsar **«Probar (204)»** o **«Buscar actualizaciones»**). Google Wallet, bancos y actualizaciones OTA funcionan sin restricciones.
</details>

<details>
<summary><b>6. ¿Cómo restauro los valores de fábrica?</b></summary>

Pulse **«Restablecer»** en el panel de la SIM con el canal ADB conectado (o en espera), o desinstale la aplicación, reinicie el dispositivo y restablezca los APN predeterminados en Android.
</details>

---

### Arquitectura técnica: prevención del bloqueo de 30 minutos en 3G mediante máscaras de bits del APN `ims`

Sin un APN `ims` dedicado (o con un APN manual cuya máscara es `0` = todas las redes incluidas 2G/3G), al pasar brevemente a **3G** (ascensor, metro, sótano) Android solicita el `IMS PDN` en 3G, recibe `P-CSCF = []` vacío y `ShannonImsService` activa `BLOCK_PDN_BY_INVALID_PCSCF = 1`, bloqueando VoLTE y VoWiFi durante **30–90 minutos**. `ApnProvisioner` escribe el APN `ims` con máscaras que excluyen 2G/3G (`network_type_bitmask` y `lingering_network_type_bitmask` = `659456` para `LTE|IWLAN|NR` o `528384` para `LTE|NR`; `bearer_bitmask` = `663552` o `532480`), desconectando IMS limpiamente en 3G y reconectando en 1–2 segundos al volver a 4G/5G. Si la señal pasa de 4G a 3G durante una solicitud LTE `ims`, una pasarela 3G con wildcard-APN puede devolver `P-CSCF = []` antes de cerrar la sesión 3G (`RAT_NOT_ALLOWED`). Para las SIM no certificadas por Google en Pixel 6–10 (`ImsStack.SHANNON`), `Config` establece `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. También fija el temporizador de bloqueo al valor `reg_retry_base_time` del Samsung S26 (`30 000 ms` por defecto, no `1 800 000 ms`).

---

### Compilación desde el código fuente

```sh
./build.sh    # genera pixel-ims-apn-tuner.apk
```

#### Actualizar la base de operadores (`generate-carrier-db.py`)

`res/raw/carrier_db.json` ya está incluido en el repositorio. Para regenerarlo con [`generate-carrier-db.py`](./generate-carrier-db.py) (Python 3 estándar):

<details>
<summary><b>Archivos necesarios y obtención</b></summary>

1. **Google Pixel** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb` y `*.pb` — mediante ADB sin Root desde cualquier Pixel (`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`) o desde la imagen oficial de Pixel (`product.img` en [developers.google.com/android/images](https://developers.google.com/android/images)).
2. **Samsung One UI con módem Exynos/Shannon** (`./firmware/samsung/`): `apns-conf.xml`, `ts32profileupdate.json`, `epdg_apns_conf.xml` y `build.prop` (opcionales) y `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` (en `res/raw/` dentro de `/system/priv-app/imsservice/imsservice.apk`) — mediante `adb pull` sin Root desde un Galaxy Exynos (S24/S25/S26 serie `B`) o extrayendo `system.img` del firmware oficial (`SM-S942B` con `Bifrost` / `samloader`).
3. **Ejecutar:** `./generate-carrier-db.py --update && ./build.sh` *(la carpeta `./firmware/` figura en `.gitignore`; no suba volcados de firmware a Git).*
</details>

---

### Agradecimientos y proyectos de referencia

**Desarrollo original de este proyecto:** La provisión automática de **APN permanentes para IMS** (`Internet`, `IMS` con protección frente al bloqueo `invalid P-CSCF` en 3G, `MMS`, `XCAP`) y la construcción de `CARRIER_DB` cruzando la base de Google Pixel con el firmware del Samsung Galaxy S26 (misma familia de módems Shannon) son diseños e implementaciones originales de este proyecto.

Para el canal ADB local y los mecanismos de `CarrierConfig`, el proyecto se apoya en trabajos open-source de:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Arquitectura autónoma de bucle local mediante Depuración inalámbrica + `UiAutomation` y compilación con `build.sh` sin Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Parches `CarrierConfig` para Pixel, reemplazo de `ims.ims_user_agent_string`, indicadores `UiAutomation` compatibles con Accesibilidad y soporte Dual-SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — `Instrumentation` privilegiada (`--no-restart`), claves de omisión MMTEL/Entitlement en Android 14–17 y autoconcesión de permisos.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Inicio automático de Depuración inalámbrica (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), aplicación tras el inicio con Wi-Fi (`JobScheduler`), ejecución desacoplada en Android 12–13 y lectura en tiempo real mediante `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — Parámetro `--no-hidden-api-checks`, opción ViLTE, acceso directo a ajustes de SIM y aplicación a todas las SIM.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** y **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Cliente integrado ADB over TLS / SPAKE2 y acceso a APIs ocultas de Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) y **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Especificación oficial de **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) y referencia sobre el respaldo global de VoLTE.

---

## Licencia

[MIT](./LICENSE) — basado en [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
