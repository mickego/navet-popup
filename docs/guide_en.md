# Navet Popup – user guide

## Overview
Navet Popup shows popups on Google TV and Android TV. A popup can hold text, a camera picture, video and answer buttons.

It has two parts:

- The TV app (NavetPopup.apk), which draws the popup on top of what you are watching.
- The Home Assistant integration (navet_popup), which sends popups and receives answers.

The app also works without Home Assistant, for example from Tasker.

## Install the TV app
1. Download NavetPopup.apk from Releases on GitHub.
2. Move the file to the TV, for example with the app Send files to TV, and install it. Or: adb install NavetPopup.apk
3. Open Navet Popup once. After that it starts by itself with the TV.
4. Allow Display over other apps.
5. Press Show test popup.

If the TV has no settings page for display over other apps, turn on debugging on the TV and run from a computer:

```
adb connect TV-IP
adb shell appops set se.navet.popup SYSTEM_ALERT_WINDOW allow
```

Give the TV a fixed IP address in your router.

## The app screen
- Address and pairing code: needed in Home Assistant and Tasker.
- Show test popup: a popup with three choices.
- Language: Auto, Svenska or English.
- Do not disturb: blocks every popup except alarms.
- Help: this guide.
- Recent popups: what was shown and answered since the app started.

## Install in Home Assistant
1. With HACS: HACS, the three dot menu, Custom repositories. Paste the repository address, choose type Integration and download Navet Popup.
2. Without HACS: unzip navet_popup_ha.zip into the /config folder.
3. Restart Home Assistant.
4. Go to Settings, Devices and services, Add integration, Navet Popup.
5. Enter a name, the TV's IP address, port 7980 and the pairing code.

If the TV got a new IP address, add it again with the same code and the address is updated.

Under Settings, System, Network, Home Assistant needs a local address that the TV can reach.

## Automatic discovery
The TV app announces itself on the network. Home Assistant then shows the TV as discovered under Settings, Devices and services. Press Add, give it a name and enter the pairing code. If the TV gets a new IP address it is updated automatically.

The TV and Home Assistant must be on the same network. If it is not found, add it by hand as above.

## The dashboard card
Edit a dashboard, choose Add card and search for Navet Popup. Or add it manually:

```
type: custom:navet-popup-card
```

If the card does not show up, reload the browser or restart the Home Assistant app.

In the card you choose template, text, TV, position, size, style, time, camera and up to 4 choices. Show popup sends it and shows the answer. The card is for writing and testing; put actions that depend on the answer in an automation.

## Templates in Home Assistant
A template is saved settings for a popup. Built in: Doorbell, Laundry done, Garage door open and Alarm (Swedish names if Home Assistant is in Swedish).

Create your own in the card with Save as template, or with the action navet_popup.save_template. Saving with the same name overwrites it. Only your own templates can be deleted.

Use a template like this. What you give yourself wins over the template:

```
action: navet_popup.show
data:
  template: Doorbell
  camera_entity: camera.front_door
```

Variables make a template dynamic. Write {name} in title, message, speech or button text:

```
action: navet_popup.save_template
data:
  name: Arrival
  title: "{who} is home"
```

```
action: navet_popup.show
data:
  template: Arrival
  variables:
    who: Anna
```

## Tasker plugin
Install NavetPopupTasker.apk on the phone. In Tasker: new action, Plugin, Navet Popup for Tasker, tap the pencil.

1. Press Find TV or type the IP address.
2. Enter the pairing code.
3. Pick a template or fill in title, message and up to 4 choices.
4. Try it with Test now and press Save.

Tasker variables such as %BATT work in the text fields. Your own templates are saved on the phone with Save as template.

Appearance: you can set accent, text, background and button colours and opacity. Tap a colour square or type #RRGGBB. Give a background picture as an address, or choose one with Choose picture from phone. It is scaled down and sent with the popup.

With Wait for the answer the task gets two variables:

- %np_answer: choice1 to choice4, ok, timeout, back, dismissed or no_answer.
- %np_label: the text of the chosen button.

Then use If on %np_answer to do different things. On failure the reason is in %errmsg. Camera, picture and video are not part of the plugin.

If the phone stops Tasker or the plugin in the background, turn off battery optimisation for them. Finding the TV automatically needs the same Wi-Fi.

## Your first popup
Go to Developer tools, Actions, and choose Navet Popup: Show popup. Or use YAML:

```
action: navet_popup.show
data:
  title: Hello
  message: This is a test popup
  position: top_right
  duration: 20
```

Without device_id the popup is shown on all TVs.

## Position and size
- position: top_left, top_center, top_right, center_left, center, center_right, bottom_left, bottom_center, bottom_right or custom.
- x and y: percent of the screen for the popup's top left corner, when position is custom.
- margin: distance from the screen edge, 20 by default.
- size: small, medium (default), large, fullscreen or banner (wide popup with scrolling text).
- width_percent: your own width, 15 to 100 percent.

## Time and closing
- duration: seconds, 15 by default. 0 keeps the popup on screen.
- ok_button: shows an OK button even when the popup has a time limit (through Home Assistant).
- countdown: false hides the countdown bar.
- Back on the remote closes a popup that has buttons.

A popup without buttons does not take over the remote. A popup with buttons does until you have answered.

If you send directly to the app (without Home Assistant) with duration 0, add a button yourself.

## Appearance
- style: info (default), success, warning or alarm.
- icon: an emoji before the title.
- color: accent colour, for example "#a855f7".
- background: background colour.
- opacity: 20 to 100 percent, 92 by default.
- progress: progress bar 0 to 100. Send the same id again to update it.

- text_color: the colour of the message text.
- background_image: background picture from an address the TV can reach.
- image_dim: how much the picture is dimmed with the background colour, 0 to 100, 45 by default.

## Answer buttons
Up to 6 buttons. Each button can have:

- id: what is sent back.
- label: the text on the button.
- color: the button colour.
- confirm: true needs two presses. Good for locks and gates.
- snooze: minutes until the popup is shown again.

```
buttons:
  - {id: open, label: Unlock, color: "#15803d", confirm: true}
  - {id: later, label: Remind me in 5 min, snooze: 5}
```

default_button sets which button is selected at the start. timeout_action sets which answer is sent when nobody reacts.

## Act on the answer
Set wait: true and use response_variable:

```
- action: navet_popup.show
  data:
    title: The garage door is open
    message: Close it?
    duration: 60
    wait: true
    wait_timeout: 65
    buttons:
      - {id: close, label: Close}
      - {id: keep, label: Leave it}
  response_variable: answer
- if: "{{ answer.action == 'close' }}"
  then:
    - action: cover.close_cover
      target: {entity_id: cover.garage}
```

The answer is the button id, timeout, back or no_answer (the waiting time ran out).

Every answer is also fired as the event navet_popup_action with id, action, tv and device_id. Use it for choices made after a reminder:

```
triggers:
  - trigger: event
    event_type: navet_popup_action
    event_data:
      action: close
```

## Blueprint without code
Put the blueprints folder from navet_popup_ha.zip into /config. Then create an automation from Navet Popup: ask and act. You choose when the popup is shown, up to 4 button texts and what each choice does. HACS does not copy blueprints for you.

## Camera, picture and video
- camera_entity: a camera in Home Assistant.
- camera_mode: live (MJPEG, default), live_hls or snapshot.
- image_url and image_refresh: your own picture, reloaded at the given number of seconds.
- video_url and video_type: mjpeg, hls, rtsp or mp4.
- mute: false plays the video's sound.

```
action: navet_popup.show
data:
  title: Someone is at the door
  camera_entity: camera.front_door
  size: large
  position: bottom_right
  duration: 30
```

Start with live. If the TV cannot play live_hls the app switches to live.

## Sound, speech and alarms
- sound: none, chime or alarm.
- tts: text read aloud. The TV needs a speech engine for the language.
- wake: true tries to wake the screen.
- language: auto, en or sv.
- style: alarm plays a sound, wakes the screen, gets high priority and is shown during Do not disturb.

Whether the TV can wake depends on the TV. A TV that is off is better turned on by its own action in Home Assistant.

## Queue, priority and updating
- One popup is shown at a time. The others wait, at most 20.
- priority: 0 to 100. A popup with higher priority goes first.
- id: send the same id again to update the popup.
- navet_popup.dismiss closes the popup with the given id, or all when id is empty.

## Entities in Home Assistant
Each TV gets three entities. Their names depend on the TV name and language.

- Popup (notify): for notify.send_message with title and message.
- Last answer (sensor).
- Do not disturb (switch).

## Tasker and other programs
Send HTTP POST to http://TV-IP:7980/notify with the headers:

```
X-Navet-Token:YOUR-CODE
Content-Type:application/json
```

Example body:

```
{"title":"Hello","message":"From my phone","position":"center","duration":30,
 "buttons":[{"id":"ok","label":"OK"}]}
```

Other addresses: GET /info, POST /dismiss with {"id":""} and POST /settings with {"dnd":true}.

camera_entity, ok_button and wait only exist through Home Assistant.

Answers back to Tasker: add "callback_url":"http://PHONE-IP:1821/popup" to the body. Create a profile with the event Net, HTTP Request, port 1821, method POST and path /popup. The answer is in %http_request_body. End the task with HTTP Response, status 200.

## Troubleshooting
- No popup: check that the app has been opened, that Display over other apps is allowed and that the IP address is right.
- unauthorized: wrong pairing code.
- empty_popup: the content did not arrive or has wrong field names. received_bytes 0 means no body was sent.
- bad request: the JSON is broken, often because of curly quotes.
- No buttons: the buttons field is missing, or notify.send_message was used.
- No answer in Home Assistant: check the local address under System, Network.
- Black video box: try camera_mode snapshot to see whether the TV can reach the camera.
- The app stops answering: turn off power saving for the app if the TV has it.

## Security
Traffic is not encrypted and is meant for your local network. Never open port 7980 to the internet and do not share the pairing code. Answers to callback_url contain the code, so only use addresses you trust.
