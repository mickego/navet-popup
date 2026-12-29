# Navet Popup – användarguide

## Översikt
Navet Popup visar popup-rutor på Google TV och Android TV. Rutan kan innehålla text, kamerabild, video och svarsknappar.

Den består av två delar:

- TV-appen (NavetPopup.apk), som ritar rutan ovanpå det du tittar på.
- Home Assistant-integrationen (navet_popup), som skickar rutor och tar emot svar.

Appen kan även användas utan Home Assistant, till exempel från Tasker.

## Installera TV-appen
1. Ladda ner NavetPopup.apk från Releases på GitHub.
2. Flytta filen till TV:n, till exempel med appen Send files to TV, och installera den. Alternativt: adb install NavetPopup.apk
3. Öppna Navet Popup en gång. Den startar sedan själv när TV:n startar.
4. Tillåt Visa över andra appar.
5. Tryck Visa testruta.

Saknar TV:n inställningssidan för visning över andra appar, aktivera felsökning på TV:n och kör från en dator:

```
adb connect TV-IP
adb shell appops set se.navet.popup SYSTEM_ALERT_WINDOW allow
```

Ge gärna TV:n en fast IP-adress i routern.

## Appens skärm
- Adress och parkopplingskod: behövs i Home Assistant och Tasker.
- Visa testruta: en ruta med tre val.
- Språk: Auto, Svenska eller English.
- Stör ej: stoppar alla rutor utom larm.
- Hjälp: den här guiden.
- Senaste rutorna: vad som visats och svarats sedan appen startade.

## Installera i Home Assistant
1. Med HACS: HACS, menyn med tre punkter, Anpassade arkiv. Klistra in arkivets adress, välj typ Integration och ladda ner Navet Popup.
2. Utan HACS: packa upp navet_popup_ha.zip i mappen /config.
3. Starta om Home Assistant.
4. Gå till Inställningar, Enheter och tjänster, Lägg till integration, Navet Popup.
5. Ange namn, TV:ns IP-adress, port 7980 och parkopplingskoden.

Har TV:n bytt IP-adress, lägg till den igen med samma kod så uppdateras adressen.

Under Inställningar, System, Nätverk måste Home Assistant ha en lokal adress som TV:n når.

## Automatisk upptäckt
TV-appen annonserar sig på nätverket. Home Assistant visar då TV:n under Inställningar, Enheter och tjänster som hittad. Tryck Lägg till, ge den ett namn och ange parkopplingskoden. Byter TV:n IP-adress uppdateras den automatiskt.

TV:n och Home Assistant måste vara på samma nätverk. Hittas den inte, lägg till den för hand enligt ovan.

## Kortet i dashboarden
Redigera en dashboard, välj Lägg till kort och sök på Navet Popup. Eller lägg in manuellt:

```
type: custom:navet-popup-card
```

Syns kortet inte, ladda om webbläsaren eller starta om Home Assistant-appen.

I kortet väljer du mall, text, TV, placering, storlek, stil, tid, kamera och upp till 4 val. Visa popup skickar direkt och visar svaret. Kortet är till för att skriva och testa; åtgärder kopplade till svaret gör du i en automation.

## Mallar i Home Assistant
En mall är sparade inställningar för en ruta. Färdiga mallar: Dörrklocka, Tvätten klar, Garageporten öppen och Larm (engelska namn om Home Assistant är på engelska).

Egna mallar skapar du i kortet med Spara som mall, eller med åtgärden navet_popup.save_template. Sparar du med samma namn skrivs mallen över. Bara egna mallar kan tas bort.

Använd en mall så här. Det du själv anger går före mallen:

```
action: navet_popup.show
data:
  template: Dörrklocka
  camera_entity: camera.ytterdorr
```

Variabler gör mallen dynamisk. Skriv {namn} i rubrik, meddelande, uppläsning eller knapptext:

```
action: navet_popup.save_template
data:
  name: Hemkomst
  title: "{vem} är hemma"
```

```
action: navet_popup.show
data:
  template: Hemkomst
  variables:
    vem: Anna
```

## Tasker-plugin
Installera NavetPopupTasker.apk på telefonen. I Tasker: ny åtgärd, Plugin, Navet Popup for Tasker, tryck på pennan.

1. Tryck Hitta TV eller skriv IP-adressen.
2. Ange parkopplingskoden.
3. Välj en mall eller fyll i rubrik, text och upp till 4 val.
4. Testa med Testa nu och tryck Spara.

Taskers variabler, till exempel %BATT, fungerar i textfälten. Egna mallar sparas i telefonen med Spara som mall.

Utseende: du kan välja accentfärg, textfärg, bakgrundsfärg, knappfärger och täckning. Tryck på en färgruta eller skriv #RRGGBB. Bakgrundsbild anges som adress, eller väljs från telefonen med Välj bild från telefonen. Bilden förminskas och följer med rutan.

Med Vänta på svaret får tasken två variabler:

- %np_answer: choice1 till choice4, ok, timeout, back, dismissed eller no_answer.
- %np_label: texten på den valda knappen.

Använd sedan If på %np_answer för att göra olika saker. Vid fel finns orsaken i %errmsg. Kamera, bild och video ingår inte i pluginet.

Stoppar telefonen Tasker eller pluginet i bakgrunden, stäng av batterioptimering för dem. Att hitta TV:n automatiskt kräver samma Wi-Fi.

## Din första ruta
Gå till Utvecklarverktyg, Åtgärder, välj Navet Popup: Visa popup. Eller använd YAML:

```
action: navet_popup.show
data:
  title: Hej
  message: Det här är en testruta
  position: top_right
  duration: 20
```

Anger du inte device_id visas rutan på alla TV-apparater.

## Placering och storlek
- position: top_left, top_center, top_right, center_left, center, center_right, bottom_left, bottom_center, bottom_right eller custom.
- x och y: procent av skärmen för rutans övre vänstra hörn, när position är custom.
- margin: avstånd från skärmkanten, 20 om inget anges.
- size: small, medium (förvalt), large, fullscreen eller banner (bred ruta med rullande text).
- width_percent: egen bredd, 15 till 100 procent.

## Tid och stängning
- duration: sekunder, 15 om inget anges. 0 betyder att rutan ligger kvar.
- ok_button: visar en OK-knapp även när rutan har en tidsgräns (via Home Assistant).
- countdown: false döljer nedräkningsraden.
- Bakåt på fjärrkontrollen stänger en ruta med knappar.

En ruta utan knappar tar inte över fjärrkontrollen. En ruta med knappar gör det tills du har svarat.

Skickar du direkt till appen (utan Home Assistant) med duration 0 måste du själv lägga till en knapp.

## Utseende
- style: info (förvalt), success, warning eller alarm.
- icon: en emoji före rubriken.
- color: accentfärg, till exempel "#a855f7".
- background: bakgrundsfärg.
- opacity: täckning 20 till 100 procent, 92 om inget anges.
- progress: förloppsstapel 0 till 100. Skicka samma id igen för att uppdatera.

- text_color: meddelandets textfärg.
- background_image: bakgrundsbild från en adress som TV:n når.
- image_dim: hur mycket bilden tonas ner med bakgrundsfärgen, 0 till 100, 45 om inget anges.

## Svarsknappar
Upp till 6 knappar. Varje knapp kan ha:

- id: det som skickas tillbaka.
- label: texten på knappen.
- color: knappens färg.
- confirm: true kräver två tryck. Bra för lås och portar.
- snooze: antal minuter innan rutan visas igen.

```
buttons:
  - {id: open, label: Lås upp, color: "#15803d", confirm: true}
  - {id: later, label: Påminn om 5 min, snooze: 5}
```

Med default_button väljer du vilken knapp som är markerad från början. Med timeout_action bestämmer du vilket svar som skickas om ingen reagerar.

## Agera på svaret
Sätt wait: true och använd response_variable:

```
- action: navet_popup.show
  data:
    title: Garageporten är öppen
    message: Ska den stängas?
    duration: 60
    wait: true
    wait_timeout: 65
    buttons:
      - {id: close, label: Stäng}
      - {id: keep, label: Låt vara}
  response_variable: svar
- if: "{{ svar.action == 'close' }}"
  then:
    - action: cover.close_cover
      target: {entity_id: cover.garage}
```

Svaret kan vara knappens id, timeout, back eller no_answer (väntetiden tog slut).

Alla svar skickas också som händelsen navet_popup_action med id, action, tv och device_id. Använd den för val som görs efter en påminnelse:

```
triggers:
  - trigger: event
    event_type: navet_popup_action
    event_data:
      action: close
```

## Blueprint utan kod
Lägg mappen blueprints från navet_popup_ha.zip i /config. Skapa sedan en automation från Navet Popup: fråga och agera. Du väljer när rutan visas, upp till 4 knapptexter och vad varje val ska göra. HACS kopierar inte blueprints automatiskt.

## Kamera, bild och video
- camera_entity: en kamera i Home Assistant.
- camera_mode: live (MJPEG, förvalt), live_hls eller snapshot.
- image_url och image_refresh: egen bild, uppdaterad med valt antal sekunders mellanrum.
- video_url och video_type: mjpeg, hls, rtsp eller mp4.
- mute: false spelar videons ljud.

```
action: navet_popup.show
data:
  title: Det ringer på dörren
  camera_entity: camera.ytterdorr
  size: large
  position: bottom_right
  duration: 30
```

Börja med live. Klarar TV:n inte live_hls går appen över till live.

## Ljud, röst och larm
- sound: none, chime eller alarm.
- tts: text som läses upp. TV:n måste ha en talsyntes för språket.
- wake: true försöker väcka skärmen.
- language: auto, en eller sv.
- style: alarm ger ljud, väcker skärmen, får hög prioritet och visas även vid Stör ej.

Om TV:n kan vakna beror på TV:n. En avstängd TV bör väckas med en egen åtgärd i Home Assistant.

## Kö, prioritet och uppdatering
- Bara en ruta visas åt gången. Övriga köas, högst 20.
- priority: 0 till 100. En ruta med högre prioritet går före.
- id: skickar du samma id igen uppdateras rutan.
- navet_popup.dismiss stänger en ruta med angivet id, eller alla om id är tomt.

## Enheter i Home Assistant
Varje TV får tre enheter. Namnen beror på TV:ns namn och språket.

- Popup (notify): för notify.send_message med rubrik och text.
- Senaste svar (sensor).
- Stör ej (switch).

## Tasker och andra program
Skicka HTTP POST till http://TV-IP:7980/notify med rubrikerna:

```
X-Navet-Token:DIN-KOD
Content-Type:application/json
```

Exempel på innehåll (Body):

```
{"title":"Hej","message":"Från mobilen","position":"center","duration":30,
 "buttons":[{"id":"ok","label":"OK"}]}
```

Andra adresser: GET /info, POST /dismiss med {"id":""} och POST /settings med {"dnd":true}.

camera_entity, ok_button och wait finns bara via Home Assistant.

Svar tillbaka till Tasker: lägg till "callback_url":"http://MOBIL-IP:1821/popup" i innehållet. Skapa en profil med händelsen Net, HTTP Request, port 1821, metod POST och sökväg /popup. Svaret finns i %http_request_body. Avsluta tasken med HTTP Response, status 200.

## Felsökning
- Ingen ruta: kontrollera att appen har öppnats, att Visa över andra appar är tillåtet och att IP-adressen stämmer.
- unauthorized: fel parkopplingskod.
- empty_popup: innehållet kom inte fram eller har fel fältnamn. received_bytes 0 betyder att inget innehåll skickades.
- bad request: JSON-texten är felaktig, ofta på grund av krulliga citattecken.
- Inga knappar: fältet buttons saknas, eller så användes notify.send_message.
- Inget svar i Home Assistant: kontrollera den lokala adressen under System, Nätverk.
- Svart videoruta: prova camera_mode snapshot för att se om TV:n når kameran.
- Appen slutar svara: stäng av energisparfunktioner för appen om TV:n har sådana.

## Säkerhet
Trafiken är okrypterad och avsedd för ditt lokala nätverk. Öppna aldrig port 7980 mot internet och dela inte parkopplingskoden. Svar till callback_url innehåller koden, så använd bara adresser du litar på.
