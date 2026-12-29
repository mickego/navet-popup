# Navet Popup

**Guide:** [Svenska](docs/guide_sv.md) · [PDF](docs/NavetPopup_guide_sv.pdf) | [English](docs/guide_en.md) · [PDF](docs/NavetPopup_guide_en.pdf)

*[English below](#english)*

## Nytt i 1.1.0 / New in 1.1.0
- Automatisk upptäckt / automatic discovery
- Dashboardkort `custom:navet-popup-card` / dashboard card
- Mallar, även egna / templates, including your own
- Tasker-plugin `NavetPopupTasker.apk`

Se guiden för detaljer. See the guide for details.

## Svenska

Popup-rutor på Google TV från Home Assistant.

### Installera TV-appen
1. Ladda ner `NavetPopup.apk` från *Releases* och installera den på TV:n (t.ex. med appen *Send files to TV*, eller `adb install NavetPopup.apk`).
2. Öppna **Navet Popup** och tillåt "Visa över andra appar". Saknas inställningssidan:
   `adb connect <TV-IP>` och `adb shell appops set se.navet.popup SYSTEM_ALERT_WINDOW allow`
3. Tryck **Visa testruta**. Anteckna adress och parkopplingskod.

### Installera i Home Assistant
**Med HACS:** HACS → ⋮ → Anpassade arkiv → klistra in adressen till detta GitHub-arkiv, typ *Integration* →
ladda ner **Navet Popup**.
**Utan HACS:** packa upp `navet_popup_ha.zip` från *Releases* i `/config`.

Starta om HA och lägg till integrationen **Navet Popup** under Inställningar → Enheter och tjänster.
HACS kopierar inte blueprints: hämta `navet_popup_ha.zip` och lägg `blueprints/` i `/config`.

### Exempel: fråga och agera
```yaml
- action: navet_popup.show
  data:
    title: Det ringer på dörren
    camera_entity: camera.ytterdorr
    position: bottom_right
    size: large
    duration: 30
    sound: chime
    wait: true
    wait_timeout: 35
    buttons:
      - {id: open, label: Lås upp, color: "#15803d", confirm: true}
      - {id: talk, label: Jag kommer}
      - {id: later, label: Påminn om 5 min, snooze: 5}
  response_variable: svar
- choose:
    - conditions: "{{ svar.action == 'open' }}"
      sequence:
        - action: lock.unlock
          target: {entity_id: lock.ytterdorr}
    - conditions: "{{ svar.action == 'talk' }}"
      sequence:
        - action: light.turn_on
          target: {entity_id: light.hall}
```
Utan kod: skapa en automation från blueprinten **Navet Popup: fråga och agera** (upp till 4 val).

Alla svar skickas även som händelsen `navet_popup_action` (`id`, `action`, `tv`, `device_id`), vilket
också gäller val efter en påminnelse (snooze). Automationen som väntar får bara det första svaret.

### Alla möjligheter
| Fält | Gör |
|---|---|
| `duration` | Sekunder till stängning, 0 = ligger kvar |
| `ok_button` | OK-knapp även med tidsgräns |
| `buttons` | Upp till 6 val: `id`, `label`, `color`, `confirm` (tryck två gånger), `snooze` (minuter) |
| `default_button` / `timeout_action` | Förvald knapp / svar om ingen reagerar |
| `position` | 9 lägen, eller `custom` med `x` och `y` i procent |
| `size`, `width_percent` | `small`, `medium`, `large`, `fullscreen`, `banner` (rullande text) |
| `style`, `color`, `background`, `opacity`, `icon` | Utseende |
| `camera_entity` + `camera_mode` | `live` (MJPEG), `live_hls`, `snapshot` |
| `image_url`, `image_refresh`, `video_url`, `video_type`, `mute` | Egen bild eller video, t.ex. RTSP |
| `progress` | Förloppsstapel, skicka samma `id` igen för att uppdatera |
| `sound`, `tts`, `wake` | Ljud, uppläsning, väck skärmen |
| `priority` | Högre prioritet går före; övriga köas |
| `device_id` | Vilka TV-apparater (tomt = alla, första svaret gäller) |

Utan knappar stjäl rutan inte fjärrkontrollen. Med knappar gör den det tills du svarat; **Bakåt** stänger (svar `back`).
`larm`-stil (`style: alarm`) visas även vid **Stör ej**.

### Säkerhet
Allt går okrypterat på det lokala nätet. Öppna aldrig port 7980 mot internet, och dela inte parkopplingskoden.

## English

Popups on Google TV, sent from Home Assistant.

1. Install `NavetPopup.apk` on the TV, open it and allow *Display over other apps*
   (or `adb shell appops set se.navet.popup SYSTEM_ALERT_WINDOW allow`).
2. Add this repository to HACS as a custom *Integration* repository (or unzip `navet_popup_ha.zip` into `/config`), restart HA, add the **Navet Popup** integration with the
   address and pairing code shown on the TV.
3. Call `navet_popup.show` (all fields are described in the action editor) or use the blueprint
   **Navet Popup: ask and act**. Use `wait: true` with `response_variable` to act on the chosen button,
   or trigger on the `navet_popup_action` event.

Traffic is unencrypted and meant for the local network only. Do not expose port 7980.

## Build / Bygga

The signing key is not in the repository. Add it under **Settings → Secrets and variables → Actions** as
`KEYSTORE_B64` (base64 of `navet.keystore`). To release: raise `version` in
`custom_components/navet_popup/manifest.json` (and `versionName`/`versionCode` in the Android manifest),
then run the **Release** workflow. Locally: `bash android/build.sh` on Ubuntu 24.04.
