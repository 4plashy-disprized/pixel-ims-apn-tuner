# Pixel IMS & APN Tuner

**Language / Мова / Язык / Idioma / 语言:** [English](./README.md) | [Беларуская](./README_BY.md) | [Українська](./README_UA.md) | [Bahasa Indonesia](./README_ID.md) | [Bahasa Melayu](./README_MS.md) | [Deutsch](./README_DE.md) | [Español](./README_ES.md) | [Filipino](./README_FIL.md) | [Français](./README_FR.md) | [**Português**](./README_PT.md) | [日本語](./README_JA.md) | [简体中文](./README_CN.md) | [繁體中文](./README_TW.md) | [한국어](./README_KO.md) | [Русский](./README_RU.md)

**Configura APNs persistentes da operadora e ativa VoLTE, VoWiFi, VoNR e 5G NSA/SA no Google Pixel 6–11 e dispositivos compatíveis com Android 12–17+ (Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO, Qualcomm Snapdragon, MediaTek, Unisoc, PixelOS e LineageOS). Não requer Root, computador nem aplicativos externos (Shizuku).**

📦 Baixar: **[Releases → pixel-ims-apn-tuner-v*.apk](https://github.com/4plashy-disprized/pixel-ims-apn-tuner/releases/latest)** &nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="48" align="absmiddle"></a> &nbsp;<a href="https://komistore.app/app/?repo=4plashy-disprized/pixel-ims-apn-tuner"><img src="https://raw.githubusercontent.com/komi-store/komi-store/3ce5237b59741002a650e73bddfe04f6d7241887/media-resources/ghs_download_badge.png" alt="Get it on Komi Store" height="37" align="absmiddle"></a> &nbsp;<a href="https://fdroid.link/#https://4plashy-disprized.github.io/pixel-ims-apn-tuner/fdroid/repo?fingerprint=627487DCD06EA852623F451340A485DA5A9AD537F4DD213D45E537DFEB5FCB8D"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="48" align="absmiddle"></a>

---

### Capturas de tela

<p align="center">
  <img src="./screenshots/pt.png" alt="Pixel IMS &amp; APN Tuner — IMS: Registrado (VoWiFi)" width="320">
</p>

---

### Visão geral do problema

Os smartphones Google Pixel ativam VoLTE, Chamadas Wi-Fi (VoWiFi) e 5G por padrão apenas para operadoras incluídas na lista de certificação do Google. Ao utilizar um cartão SIM de uma operadora não certificada (como Vivo, Claro, TIM ou operadoras de outros países), ocorrem estas limitações:

- **As chamadas de voz mudam para 3G ou 2G**, ou falham onde o 3G foi desativado. Os dados móveis param durante a ligação.
- **As opções de VoLTE, Chamadas Wi-Fi (VoWiFi) e 5G não aparecem** nas configurações do SIM.
- **O VoLTE fica bloqueado por 30 minutos após passar brevemente pelo 3G** (elevador, metrô ou subsolo) devido ao erro `invalid P-CSCF` nos APNs padrão. Sem os APNs `ims`, `xcap` e `mms`, falham MMS, encaminhamento de chamadas e VoWiFi.
- **Algumas operadoras rejeitam o cabeçalho SIP `User-Agent`** de aparelhos Pixel não certificados, embora os modems do Pixel 6–10 (Samsung Shannon) e do Pixel 11 (MediaTek M90 / AOSP `ImsStack`) sigam o padrão 3GPP IMS.

O **Pixel IMS & APN Tuner** corrige essas limitações em um único aplicativo autônomo (~800 KB):
- **Base de operadoras integrada (`1.902` perfis: `964` MNOs + `938` MVNOs; `877` no Pixel por `SPN`, `GID1` ou `IMSI`):** Extraída do firmware do **Samsung Galaxy S26** com atualizações GSMA TS.32 (`ts32profileupdate.json`). Grava APNs permanentes **Internet, IMS, MMS e XCAP** com máscaras de rede que impedem bloqueios em 3G.
- **Parâmetros completos de sinalização IMS:** Configura servidores e portas `XCAP` e `BSF` (GBA), fallback `ISIM`/`USIM`, URIs de conferência VoLTE a 3, SMS e USSD via IMS, proteção de chamada em espera `RTP`/`RTCP`, `SIP`/`IPsec`/`GRUU`/emergência `5G NR`/`single-SA ePDG` (Pixel 11) e temporizadores SIP `reg_expires`.
- **Ativação de recursos IMS e 5G:** Habilita VoLTE, VoWiFi, VoNR, 5G NSA/SA, ViLTE e chamadas de reserva Cross-SIM. Permite aplicar o **IMS User-Agent do Samsung S26** (`75` perfis MNO e `57` MVNO específicos).
- **Integridade do sistema preservada:** Opera localmente sem Root, sem desbloqueio de bootloader, sem PC e sem Shizuku. Carteira do Google, aplicativos bancários e atualizações OTA funcionam normalmente.

---

### Início rápido

#### Procedimento 1. Configuração inicial (uma única vez)

1. Conecte o dispositivo a uma rede Wi-Fi (residência, escritório ou roteador móvel).
   > **Nota:** O Wi-Fi é necessário apenas para iniciar a Depuração por Wi-Fi. Após aplicar as configurações, o VoLTE e o 5G funcionam nos dados móveis sem Wi-Fi.
2. Abra **Configurações → Sobre o telefone** e toque 7 vezes em **Número da versão** para ativar as **Opções do desenvolvedor**.
3. Abra **Configurações → Sistema → Opções do desenvolvedor → Depuração por Wi-Fi** e ative a chave.
4. Selecione **«Permitir sempre nesta rede»** no aviso do sistema e confirme.
   > **Nota OEM:** Em **Xiaomi MIUI / HyperOS**, ative também **«Depuração USB (Configurações de segurança)»**. Em **ColorOS / OxygenOS / Realme UI**, ative **«Desativar monitoramento de permissões»**.
5. Abra o **Pixel IMS & APN Tuner** e conceda as permissões solicitadas (Telefone, Notificações e, no Android 17+, Rede local / Dispositivos por perto).
6. Toque em **«Iniciar pareamento»** no cartão **Canal ADB local**. O aplicativo exibirá uma notificação e abrirá **Depuração por Wi-Fi**.
7. Toque em **«Parear o dispositivo com um código de pareamento»**. Mantenha aberta a caixa de diálogo com o código de 6 dígitos.
8. Abra o painel de notificações, toque em **«Digitar código»**, insira os 6 dígitos e toque em Enviar.
9. Volte ao aplicativo e verifique se **Canal ADB local** exibe **«Conectado — pronto para aplicar configurações»**.

#### Procedimento 2. Operação padrão

1. Verifique o painel do cartão SIM. Os recursos recomendados para sua operadora estão selecionados automaticamente.
2. Toque em **«Aplicar»** (ou **«Aplicar a todos os SIMs»** em aparelhos Dual-SIM).
3. Aguarde 3 a 5 segundos e verifique se aparecem **«IMS: Registrado»** e **«Recursos ativos: VoLTE, …»**.
4. Se ativou o **VoWiFi**, toque em **«Ajustes do SIM»** → **Chamadas por Wi-Fi**, ative a chave e escolha o modo preferido.

---

### Referência de indicadores, opções e controles

#### Indicadores do cartão SIM

- **`Perfil da operadora: <Nome> (<MCCMNC>) · <Modo> / <Indicadores>`** — O cartão SIM corresponde à base integrada de 1.902 perfis (`964` MNOs + `938` MVNOs; `877` no Pixel):
  - `LTE_WIFI`: Suporta VoLTE e VoWiFi.
  - `LTE_ONLY`: Suporta apenas VoLTE.
  - `EVS`: Suporta o codec 3GPP EVS (HD+ Voice).
  - `USSI`: Suporta códigos USSD via IMS.
  - `ePDG`: Inclui parâmetros `Iwlan` / `ePDG` IKEv2 do Samsung S26.
  - `MVNO`: Operadora virtual reconhecida por `SPN`, `GID1` ou `IMSI`.
- **`Operadora certificada pelo Google (perfil Pixel de fábrica)`** — A operadora possui um perfil oficial `CarrierSettings` do Google no Pixel. Os recursos ativos de fábrica ficam bloqueados com `(perfil do sistema)`. O User-Agent Samsung S26 e a gravação de APN são desativados. Os recursos ausentes (`5G NSA/SA`, `VoNR`, `ViLTE`, `LTE+`) permanecem selecionáveis via delta específico sem alterar ePDG, XCAP, codecs ou MTU de fábrica.
- **`Perfil padrão GSMA #4 / #6 (mantém o APN de Internet de fábrica)`** — A operadora não consta na base nem é certificada pelo Google. Aplica o perfil **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/) #4 (VoLTE) / #6 (VoWiFi)** ([referência](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/); `SIP QoS Preconditions`, fallback `ISIM`/`USIM`, rekey `Iwlan` de 18 h e temporizadores NAT-T/DPD), mantém os APNs de Internet/MMS existentes e disponibiliza o **APN 3GPP padrão "ims"**.
- **`IMS: Registrado (VoLTE / VoWiFi / VoNR / Cross-SIM)` / `IMS: Não registrado`** — Indica em tempo real o registro no servidor de voz da operadora e a tecnologia ativa.
- **`Recursos ativos: ...`** — Exibe os recursos efetivos lidos do `CarrierConfigLoader` (por exemplo, `VoLTE · VoWiFi · 5G NSA/SA · EVS`).
- **Caixas bloqueadas com `(perfil do sistema)`** — Protegem recursos ativos de fábrica contra desativação acidental.

#### Opções principais do SIM

| Opção | Função |
| :--- | :--- |
| **VoLTE (chamadas 4G)** | Habilita chamadas de voz HD em 4G LTE sem mudar para 3G/2G e mantém os dados móveis ativos durante a ligação. Recomendado para todas as redes LTE. |
| **VoWiFi (chamadas Wi-Fi e ícone)** | Permite chamadas e SMS por redes Wi-Fi sem sinal celular. Define **Ligar por Wi-Fi** como padrão preservando a escolha manual nos ajustes do SIM e aplica parâmetros **`Iwlan` / `ePDG` IKEv2** (`214` perfis de `epdg_apns_conf.xml` do Samsung S26: FQDN/IP ePDG dedicados, `DEVICE_IDENTITY` IMEI, grupos DH `MODP 3072/4096`, Child SA PFS e temporizadores IKE/ESP rekey) em redes não certificadas pelo Google. |
| **VoNR (chamadas 5G)** | Mantém as chamadas de voz diretamente na rede 5G NR sem voltar para o 4G LTE. |
| **5G NSA/SA e barras de sinal NR** | Habilita **5G NSA e 5G SA** (`[1, 2]`), abre as máscaras NR (`USER` / `CARRIER`) e `EN-DC`, impede que a pilha IMS desative o 5G SA sem VoNR (`ims.sa_disable_policy_int = 0`) e alinha as **barras de sinal 5G NR (`SS-RSRP`)** com a escala padrão do 4G LTE (`[-128, -118, -108, -98]` dBm). |
| **APNs da operadora (Internet, IMS, MMS, XCAP · 1902)** | Grava os APNs verificados do Samsung S26 (`Internet`, `MMS`, `IMS` com máscaras 4G/5G/IWLAN e `XCAP`), incluindo L3 **`MTU` sincronizado (`mtu`, `mtu_v4`, `mtu_v6`)** no Android 13–17. **Mantido permanentemente após reiniciar.** |
| **APN 3GPP padrão "ims" (IPv4v6, 4G/5G/Wi-Fi)** | Visível apenas para operadoras desconhecidas no perfil GSMA. Cria um APN `ims` padrão sem alterar os APNs de Internet ou MMS existentes. |

#### Opções avançadas (`Avançado ▸`)

| Opção avançada | Função |
| :--- | :--- |
| **IMS User-Agent do Samsung S26** | Configura o cabeçalho SIP `User-Agent` de um **Samsung Galaxy S26** certificado (`75` MNOs e `57` MVNOs específicos mais o perfil padrão). Resolve recusas de registro em redes que bloqueiam Pixels não certificados. Marcado automaticamente apenas quando a base define um `User-Agent` específico da operadora. |
| **Codec de áudio EVS (HD+ Voice)** | Configura **3GPP EVS (`nb-swb` até 32 kHz, `5.9–24.4 kbps`)** a partir de `imsprofile.json` + `ts32profileupdate.json` do Samsung S26 no **Pixel 6–10 (`ShannonImsService`)** e **Pixel 11 (`com.android.imsstack` / MediaTek M90)** com fallback para `AMR-WB` / `AMR-NB`, limite **MTU SIP `UDP → TCP` (`mss_size`, máximo `1200` bytes no VoWiFi)**, proteção **`RTP`/`RTCP` e chamada em espera**, **`SIP`/`IPsec`/cifras/`GRUU`** (Pixel 11) e temporizadores **SIP (`T1`/`T2`/`T4`/`B`…`J`, `reg_expires`)**. Selecionado automaticamente para os `417` perfis com EVS (`302` MNOs + `115` MVNOs). |
| **ViLTE (videochamadas 4G/5G)** | Habilita videochamadas nativas pelo aplicativo Telefone via rede móvel. Configura a orientação de vídeo 3GPP CVO (`urn:3gpp:video-orientation`) e quadros-chave H.264 periódicos no Pixel 11+ (`com.android.imsstack`). |
| **VoWiFi em roaming** | Permite usar Chamadas Wi-Fi no exterior e libera a seleção de modo em roaming. |
| **Ajustes de chamadas via IMS (UT / XCAP)** | Permite gerenciar encaminhamento, chamada em espera e restrição de chamadas via 4G, 5G e Wi-Fi (`XCAP`) sem mudar para 2G/3G (com servidores e portas `XCAP`/`BSF`, URIs de conferência VoLTE e SMS sobre IMS). |
| **Códigos USSD via IMS (reserva 3G)** | Envia códigos USSD por 4G, 5G e VoWiFi (`USSD_OVER_IMS_PREFERRED`) com reserva automática em 3G/2G caso o IMS esteja indisponível. |
| **Chamadas de reserva pelo segundo SIM (Cross-SIM)** | Em aparelhos Dual-SIM, encaminha chamadas e SMS de um SIM sem sinal usando os dados móveis do segundo SIM. |
| **Agregação de portadoras e ícone LTE+ / 4G+** | Remove o limite oculto de largura de banda do Pixel para exibir `LTE+` / `4G+` na agregação de frequências e ativa o nó `LTE_CA_ENABLEMENT` (`12300`) nos Pixel Tensor (Pixel 6–10). |
| **Ícone 4G / 4G+ (em vez de LTE)** | Exibe `4G` / `4G+` em vez de `LTE` na barra de status (`show_4g_for_lte_data_icon_bool = true`). |
| **Ícone 5G+ (NR Advanced em Sub-6)** | Configura o AOSP `NetworkTypeController` (`5g_icon_configuration_string`, bandas Sub-6 `NgranBands`, limite NR `>= 40 MHz`, suporte em 5G SA, liberação `PCO` e retenção em `RRC_IDLE`) para exibir `5G+` em Sub-6 de banda larga (`n41`/`n77`/`n78`/`n79`) e agregação 5G NR-CA. |
| **Modo de Chamadas Wi-Fi** | Define diretamente a preferência do `ImsMmTelManager` (**Padrão**, **Preferir Wi-Fi**, **Preferir rede móvel** ou **Somente Wi-Fi**). |
| **Nome exibido da operadora** | Define um nome personalizado (`carrier_name_string`) na barra de status e tela de bloqueio (útil para MVNOs e eSIMs de viagem). |
| **Desbloquear edição manual de APN** | Desbloqueia a criação e edição manual de APNs nas configurações do Android. |

#### Botões de ação e cartão «Opções»

- **«Aplicar»** — Grava a configuração selecionada no SIM e reinicia o registro IMS.
- **«Redefinir»** — Remove as alterações do SIM e restaura os APNs de fábrica e o perfil padrão.
- **«Ajustes do SIM»** — Abre diretamente as configurações do Android para esse SIM.
- **«Aplicar a todos os SIMs»** *(com dois SIMs ativos)* — Configura todos os cartões SIM ativos em sequência.
- **«Aplicar automaticamente ao iniciar»** *(em **Opções**)* — Recomendado no Android 16 QPR2+ e Android 17+. Os **APNs** (e o **VoLTE básico nos Pixel 6–10**) persistem em `telephony.db`, enquanto os valores de sessão do `CarrierConfig` (**VoLTE nos Pixel 11+**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**) reiniciam ao desligar. Quando selecionada, o aplicativo restaura a configuração via Wi-Fi após iniciar, atualizar o sistema (OTA) ou o aplicativo, trocar de SIM / eSIM ou após redefinições externas do `CarrierConfig` (como ao sair de `*#*#4636#*#*`). Ele inicia a Depuração por Wi-Fi automaticamente se estiver parada e limpa o perfil do slot ao inserir outro SIM.
- **«Desativar Depuração por Wi-Fi quando ocioso»** *(em **Opções**, desativado por padrão)* — Define `adb_wifi_enabled = 0` ao sair do aplicativo, após 60 s de inatividade e após a aplicação em segundo plano para poupar bateria e ocultar a notificação permanente. Requer **«Permitir sempre nesta rede»**. No Android 12–17, a depuração inicia automaticamente quando você toca em **«Aplicar»** (**«Em espera — Depuração por Wi-Fi encerrada (inicia automaticamente em Aplicar)»**). No Android 18+, o Android impede o início automático (`MANAGE_DEBUGGING`). O aplicativo continua encerrando a depuração pelo shell ADB ao sair e após a aplicação em segundo plano. Ative a Depuração por Wi-Fi manualmente antes da próxima aplicação ou após reiniciar.
- **«Verificação de Internet (Captive Portal)»** *(cartão expansível)* — Configura os servidores globais `captive_portal_http_url` e `captive_portal_https_url` (`generate_204`) em `Settings.Global` com predefinições globais (**Google**, **Cloudflare**, **GrapheneOS**), predefinições China / OEM (**Samsung** `connectivity.samsung.com.cn`, **Xiaomi**, **Huawei**, **vivo**, **OPPO / OnePlus**, **V2EX**), medição de latência média **«Testar (204)»** em múltiplas requisições e detecção de sobreposição `NetworkStack`. Persiste após reiniciar.
- **«Diagnóstico»** *(botão no cartão **«Registro»**)* — Gera localmente um relatório de solução de problemas com verificações automáticas (aplicativos IMS conflitantes, pacotes do sistema desativados, comparação entre interface e `CarrierConfig` ativo, chaves `siminfo` / MMTel, liberação de 5G NR / EN-DC e bandas ativas, sessões PDN ativas, lista de APNs e eventos IMS/IWLAN/rádio filtrados) para visualizar, copiar, compartilhar em `.txt` ou abrir o formulário do GitHub Issues no navegador (compatível com GDPR/LGPD: sem envio automático; números, IMSI, ICCID, IMEI/EID, domínios pessoais, IP e IDs de célula ocultados localmente).
- **«Verificar atualizações»** *(botão no rodapé)* — Consulta o GitHub Releases via HTTPS apenas ao tocar (sem tráfego de rede em segundo plano) e abre a página de download quando há uma nova versão.

---

### Solução de problemas (FAQ)

<details>
<summary><b>1. Após tocar em «Aplicar», continua exibindo «IMS: Não registrado». O que verificar?</b></summary>

1. Confirme se o **VoLTE está habilitado na sua linha junto à operadora**.
2. Verifique se o aparelho está conectado em **4G (LTE) ou 5G**.
3. Se sua operadora não suporta VoWiFi, desmarque **VoWiFi (chamadas Wi-Fi e ícone)** e toque novamente em **«Aplicar»**.
4. Ative o **Modo avião** por 5–10 segundos e desative.
</details>

<details>
<summary><b>2. As configurações permanecem após reiniciar o celular sem Wi-Fi?</b></summary>

- **Todos os APNs (`Internet`, `IMS`, `MMS`, `XCAP`) e o VoLTE básico nos Pixel 6–10 (`ShannonImsService`) permanecem após reiniciar** sem Wi-Fi (`telephony.db`).
- **No Android 12–15 e Android 16 antes do QPR2:** Toda a configuração é permanente (`[persistent]`).
- **No Android 16 QPR2+ e Android 17+:** Os recursos de sessão do `CarrierConfig` (**VoLTE nos Pixel 11+ (`com.android.imsstack`)**, **VoWiFi**, **5G / VoNR**, **User-Agent S26**, **Cross-SIM**, **ViLTE**, **ícones LTE+ / 5G+**) reiniciam ao desligar. Mantenha o aplicativo instalado com **«Aplicar automaticamente ao iniciar»** marcado para restaurá-los ao conectar a um Wi-Fi confiável.
</details>

<details>
<summary><b>3. «Canal ADB local» exibe «Não conectado» após pareamento anterior. Preciso parear novamente?</b></summary>

**Não.** Conecte-se a uma rede Wi-Fi autorizada e toque em **«Verificar»** — o aplicativo inicia automaticamente a Depuração por Wi-Fi caso o Android a tenha encerrado após reiniciar.
</details>

<details>
<summary><b>4. Exibe «IMS: Registrado», mas as chamadas Wi-Fi (VoWiFi) não funcionam.</b></summary>

Toque em **«Ajustes do SIM»** → **Chamadas por Wi-Fi**, ative a chave e escolha **«Ligar por Wi-Fi»** como preferência. Para testar, ative o Modo avião, ligue o Wi-Fi e faça uma chamada.
</details>

<details>
<summary><b>5. Afeta a Carteira do Google (NFC), bancos ou atualizações OTA?</b></summary>

**Não.** Não exige Root nem desbloqueio de bootloader, não altera `/system` e não faz conexões externas em segundo plano (o ADB opera localmente em `127.0.0.1`; requisições externas ocorrem apenas ao tocar em **«Testar (204)»** ou **«Verificar atualizações»**). Carteira do Google, aplicativos bancários e atualizações OTA funcionam normalmente.
</details>

<details>
<summary><b>6. Como restaurar o padrão de fábrica?</b></summary>

Toque em **«Redefinir»** no cartão do SIM com o canal ADB conectado (ou em espera), ou desinstale o aplicativo, reinicie o celular e redefina os APNs padrão nas configurações do Android.
</details>

---

### Arquitetura técnica: prevenção do bloqueio de 30 minutos em 3G via máscaras de bits do APN `ims`

Sem um APN `ims` dedicado (ou com APN manual de máscara `0` = todas as redes, incluindo 2G/3G), ao mudar brevemente para **3G** (elevador, metrô, subsolo) o Android solicita o `IMS PDN` em 3G, recebe `P-CSCF = []` vazio e o `ShannonImsService` ativa `BLOCK_PDN_BY_INVALID_PCSCF = 1`, bloqueando VoLTE e VoWiFi por **30–90 minutos**. O `ApnProvisioner` grava o APN `ims` com máscaras que excluem 2G/3G (`network_type_bitmask` e `lingering_network_type_bitmask` = `659456` para `LTE|IWLAN|NR` ou `528384` para `LTE|NR`, `bearer_bitmask` = `663552` ou `532480`), desconectando o IMS em 3G sem bloqueio e reconectando em 1–2 s ao retornar ao 4G/5G. Se o sinal mudar de 4G para 3G durante um pedido LTE `ims`, um gateway 3G com wildcard-APN pode retornar `P-CSCF = []` antes do encerramento da sessão 3G (`RAT_NOT_ALLOWED`). Para SIMs não certificados pelo Google nos Pixel 6–10 (`ImsStack.SHANNON`), `Config` define `vendor.ims.carrier_retry_count_for_invalid_pcscf_int = 1`. Também define o temporizador de bloqueio com o valor `reg_retry_base_time` do Samsung S26 (`30 000 ms` por padrão, não `1 800 000 ms`).

---

### Compilação a partir do código-fonte

```sh
./build.sh    # gera pixel-ims-apn-tuner.apk
```

#### Atualizar a base de operadoras (`generate-carrier-db.py`)

`res/raw/carrier_db.json` já vem pronto no repositório. Para recriá-lo usando [`generate-carrier-db.py`](./generate-carrier-db.py) (Python 3 padrão):

<details>
<summary><b>Arquivos necessários e obtenção</b></summary>

1. **Google Pixel** (`./firmware/pixel/CarrierSettings/`): `carrier_list.pb`, `others.pb` e `*.pb` — via ADB sem Root de qualquer Pixel (`adb pull /product/etc/CarrierSettings firmware/pixel/CarrierSettings`) ou da imagem oficial do Pixel (`product.img` em [developers.google.com/android/images](https://developers.google.com/android/images)).
2. **Samsung One UI com modem Exynos/Shannon** (`./firmware/samsung/`): `apns-conf.xml`, `ts32profileupdate.json`, `epdg_apns_conf.xml` e `build.prop` (opcionais) e `mnomap.json`, `imsswitch.json`, `imsprofile.json`, `globalsettings.json` (em `res/raw/` dentro de `/system/priv-app/imsservice/imsservice.apk`) — via `adb pull` sem Root de um Galaxy Exynos (S24/S25/S26 modelo `B`) ou extraídos de `system.img` de um firmware oficial (`SM-S942B` via `Bifrost` / `samloader`).
3. **Executar:** `./generate-carrier-db.py --update && ./build.sh` *(a pasta `./firmware/` está no `.gitignore` — mantenha arquivos de firmware apenas localmente).*
</details>

---

### Agradecimentos e projetos de referência

**Desenvolvimento original deste projeto:** O provisionamento automático de **APNs permanentes para IMS** (`Internet`, `IMS` com proteção contra bloqueio `invalid P-CSCF` em 3G, `MMS`, `XCAP`) e a construção da base `CARRIER_DB` cruzando a base do Google Pixel com o firmware do Samsung Galaxy S26 (mesma família de modems Shannon) são implementações originais deste projeto.

Para o canal ADB local e os mecanismos de `CarrierConfig`, o projeto baseia-se em trabalhos open-source de:

- **[charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle)** — Arquitetura autônoma de loopback via Depuração por Wi-Fi + `UiAutomation` e compilação via `build.sh` sem Gradle.
- **[kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch)** — Ajustes de `CarrierConfig` no Pixel, substituição de `ims.ims_user_agent_string`, flags `UiAutomation` que preservam serviços de Acessibilidade e suporte Dual-SIM.
- **[vvb2060/Ims](https://github.com/vvb2060/Ims)** — `Instrumentation` privilegiada (`--no-restart`), chaves de contorno MMTEL/Entitlement no Android 14–17 e autoconcessão de permissões.
- **[TakaiSaisei/pixel_ims](https://github.com/TakaiSaisei/pixel_ims)** — Início automático da Depuração por Wi-Fi (`WRITE_SECURE_SETTINGS` + `adb_wifi_enabled`), aplicação na inicialização via Wi-Fi (`JobScheduler`), modo desacoplado no Android 12–13 e leitura via `ICarrierConfigLoader`.
- **[VinujaHerath/PixelIMS](https://github.com/VinujaHerath/PixelIMS)** — Flag `--no-hidden-api-checks`, opção ViLTE, atalho direto para configurações do SIM e aplicação para todos os SIMs.
- **[flyfishxu/kadb](https://github.com/flyfishxu/kadb)** e **[LSPosed/HiddenApiBypass](https://github.com/LSPosed/HiddenApiBypass)** — Cliente integrado ADB over TLS / SPAKE2 e acesso a APIs ocultas do Android.
- **[GSMA PRD TS.32](https://www.gsma.com/get-involved/working-groups/gsma_resources/ts-32-technical-adaptation-of-devices-through-late-customisation/)** ([NSX](https://www.gsmaservices.com/network-services/network-settings-exchange/)) e **[Android Authority](https://www.androidauthority.com/google-pixel-phones-volte-gsma-3571825/)** — Especificação oficial dos perfis **GSMA Profile #4 (VoLTE) / Profile #6 (VoWiFi)** (`Table 6a Test Profiles`) e referência sobre fallback global de VoLTE.

---

## Licença

[MIT](./LICENSE) — baseado em [charlie-xing/volte-toggle](https://github.com/charlie-xing/volte-toggle) (© charlie-xing).
