# SpaceBeamPlay

stream audio from your android device to airplay speakers.

![android](https://img.shields.io/badge/android-11%2B-green)
![airplay](https://img.shields.io/badge/airplay-1%20%2B%202-blue)
![license](https://img.shields.io/badge/license-agpl--3.0-yellow)
[![build](https://github.com/dinhanhtu/SpaceBeamPlay/actions/workflows/build.yml/badge.svg)](https://github.com/dinhanhtu/SpaceBeamPlay/actions/workflows/build.yml)

<div align="center">
  <img src="images/demo.gif" width="200" />
  <img src="images/main.png" width="200" />
  <img src="images/streaming.png" width="200" />
  <img src="images/settings.png" width="200" />
</div>

<div align="center">
  <p><i>main interface • active streaming • settings</i></p>
</div>

## the story

started as a way to breathe new life into a bang & olufsen beosound century - a beautiful 1990s hi-fi system with stunning sound quality but no wireless capabilities. by adding a raspberry pi running [shairport-sync](https://github.com/mikebrady/shairport-sync), the century can now receive airplay streams.

SpaceBeamPlay completes the chain by letting android devices stream system audio to shairport-sync (or any airplay receiver), effectively turning a vintage b&o system into a modern wireless speaker.

## features

- **one tap to play**: tap a speaker and your phone's audio plays there. tap more speakers for multi-room, each with its own volume.
- **in the system output switcher**: your airplay speakers show up in the media controls' output picker of any app, next to bluetooth devices.
- **volume buttons control the speakers**, and the system volume panel slider follows them.
- **phone stays silent** while streaming.
- **auto-play on my speakers** (optional): music starts at home → it plays on your usual speakers by itself.
- **quick settings tile, home-screen widget, launcher shortcuts, sleep timer.**
- **lossless alac** (apple's own encoder), resend of lost packets, drift-free sync, automatic reconnect.
- **track info and artwork** on speakers that have a display.
- **airplay 1 and airplay 2**: transient pairing (homepod, sonos, macs) and one-time **pairing with a code** (apple tv, password-protected speakers) that's remembered.
- **remote control from the speaker side** (dacp): receiver remotes can play/pause/skip and change volume.
- **recent groups**: one tap brings back "living room + kitchen".
- **per-speaker audio delay** to line up speakers or match video, and an option to keep game sounds on the phone.

## lossless & hi-res audio

### does it work with apple music?

no. apple music blocks capture (android would only give 16 khz mono). most other apps (e.g. spotify, youtube music, vlc,
podcast apps, browsers) work, and the app tells you when one blocks capture.

### android audio resampling

| source | android behavior | stream output |
|--------|------------------|---------------|
| 44.1 khz (cd quality) | no resampling | bit-perfect |
| 48 khz | native | bit-perfect |
| 96 khz hi-res | resampled to 48 khz | downsampled |
| 192 khz hi-res | resampled to 48 khz | downsampled |

key points:
- android's mixer typically runs at 48 khz.
- hi-res content is downsampled by android before reaching this app.
- airplay streams 16-bit/44.1 khz, so additional resampling may occur.
- audio is sent as alac (lossless compression), so nothing is lost on the way to the speaker.
- for true bit-perfect playback, exclusive usb audio mode would be required.

bottom line: excellent quality, but not bit-perfect hi-res. cd quality (16-bit/44.1khz) is handled cleanly.

## supported protocols

| protocol | status | notes |
|----------|--------|-------|
| airplay 1 (raop) | working | alac or l16, optional aes, resends, metadata, passwords |
| airplay 2 (realtime) | working | transient pairing (pin 3939), ntp timing, alac; no fairplay needed |
| fairplay-only receivers | unsupported | e.g. airscreen (`et=5` without `et=1`) |

## requirements

- android 11 (api 30) or higher.
- airplay-compatible receiver (e.g. shairport-sync, airport express, homepod, apple tv, sonos, macs).

## installation

### from source

1. clone the repository:
   ```bash
   git clone https://github.com/dinhanhtu/SpaceBeamPlay.git
   cd SpaceBeamPlay
   ```

2. build with gradle:
   ```bash
   JAVA_HOME=/path/to/jdk17 ./gradlew assembleDebug   # needs the android ndk (alac encoder)
   ```

3. install the apk:
   ```bash
   adb install app/build/outputs/apk/debug/app-debug.apk
   ```

### from release

download `SpaceBeamPlay-v2.1.4.apk` from the [latest release](https://github.com/dinhanhtu/SpaceBeamPlay/releases/latest). it installs over v2.0 and v1.x.
every push to master also builds a debug apk (actions → build → artifacts).

#### sideloaded apk: notifications denied (android 13+)

an apk installed outside the play store is under android's *restricted settings*: the notifications toggle says "app was denied access" / "restricted permission", and turning off play protect doesn't lift it. streaming works anyway; only the notification banners are lost, and alerts show as short on-screen messages instead. to get the banners back, either:

- app info → ⋮ (top right) → **allow restricted settings**, then turn notifications on (the main screen has a "notification settings" button that opens app info), or
- `adb shell pm grant com.airplay.streamer android.permission.POST_NOTIFICATIONS`

## usage

1. open SpaceBeamPlay and tap a speaker. that's it — tap more speakers to add them, tap again to remove.
2. the first time, android asks to allow audio capture (see below to skip it).
3. from then on you can also use the media controls' output picker, the quick settings tile, the widget or the volume buttons.

### skip the capture prompt (adb)

connect the phone once with usb debugging on and run:

```bash
adb shell appops set com.airplay.streamer PROJECT_MEDIA allow
```

android then stops asking for the screen-capture approval (`... PROJECT_MEDIA default` undoes it). this only skips the prompt: it doesn't bypass apps that block capture. some manufacturers ignore or reset it. (tip from [vistvan20002-cpu's fork](https://github.com/vistvan20002-cpu/centuryplay).)

### control from home assistant, tasker or adb

turn on **settings → allow external control** (off by default: any app on the phone can then send these). actions:

| action | extras |
|---|---|
| `com.airplay.streamer.action.START` | `device`: speaker name, comma-separated for several; none = the speakers used last time |
| `com.airplay.streamer.action.STOP` | `device` (optional): only those speakers |
| `com.airplay.streamer.action.TOGGLE` | |
| `com.airplay.streamer.action.SET_VOLUME` | `volume`: 0-100; `device` (optional): only those speakers, else all |

```bash
adb shell am broadcast -p com.airplay.streamer -a com.airplay.streamer.action.START --es device "Kitchen"
adb shell am broadcast -p com.airplay.streamer -a com.airplay.streamer.action.SET_VOLUME --ei volume 30
```

the broadcast must name the package (`-p com.airplay.streamer`, tasker's "package" field): android drops broadcasts that don't. home assistant companion app: `command_broadcast_intent` with `intent_package_name: com.airplay.streamer` and the action above, or `command_activity`.
broadcasts can only start streaming when capture needs no prompt (the adb appops command); send the
command as an activity (`command_activity`, `am start -a …`) and SpaceBeamPlay can show the prompt itself.
each command answers with a `com.airplay.streamer.action.RESULT` broadcast (`action`, `success`, `message`) for tasker.

## how it works

uses android's `audioplaybackcapture` api to capture system audio, then streams it to airplay receivers using raop (remote audio output protocol).

```
┌─────────────┐     ┌──────────────┐     ┌────────────────┐
│   android   │────▶│  airplay     │────▶│   airplay      │
│   device    │     │  streamer    │     │   receiver     │
│  (audio)    │ pcm │  (this app)  │ rtp │  (speaker)     │
└─────────────┘     └──────────────┘     └────────────────┘
```

### architecture

c4 model of the app (context, containers, components, code), generated from the source with the `sdd-architecture` skill. the model is [docs/architecture.json](docs/architecture.json); [docs/architecture.archify.html](docs/architecture.archify.html) is the interactive version with one page per level up to the code level, [open it in the browser](https://dinhanhtu.github.io/SpaceBeamPlay/architecture.archify.html). regenerate with `em render-architecture docs/architecture.json docs/architecture.archify.html --archify` after structural changes.

<div align="center">
  <img src="images/architecture.png" width="720" alt="c4 architecture of spacebeamplay: system context, containers and components" />
</div>

### technical details

- capture: mediaprojection playback capture.
- audio: alac (apple's reference encoder via jni) or l16, 352 frames per packet, 44.1 khz stereo.
- transport: rtp over udp; rtsp control; lost packets resent from an ~8 s backlog.
- timing: ntp-style timing + sync packets derived from the capture clock (no drift), shared by all speakers (multi-room).
- airplay 2: hap transient pairing (srp-6a), chacha20-poly1305 audio and control channels.
- discovery: android's own mdns (nsdmanager).

see [docs/RESEARCH_AND_ROADMAP.md](docs/RESEARCH_AND_ROADMAP.md) for design notes, verified findings and the roadmap, and
see [docs/airplay_protocol.md](docs/AIRPLAY_PROTOCOL.md) for detailed protocol documentation.

## tested receivers

| receiver | protocol | status | notes |
|----------|----------|--------|-------|
| shairport-sync 4.x (airplay 1 build) | airplay 1 | verified | alac, metadata, multi-room |
| shairport-sync 4.x (airplay 2 build) | airplay 1 | verified | its airplay 2 mode is ptp-only, so SpaceBeamPlay uses its airplay 1 endpoint |
| macos airplay receiver | airplay 2 | connects | the mac asks to accept each new sender (15 s) |
| airport express | airplay 1 | expected to work | |
| homepod / apple tv (transient pairing) | airplay 2 | expected to work | pyatv-compatible path |
| sonos / ikea symfonisk | airplay 2 | expected to work | owntone-compatible alac path; reports welcome |
| airscreen / samsung | raop + fairplay | unsupported | requires fairplay sapv2 (`et=5`) sender crypto |

## speakers from raspberry pis

any raspberry pi running shairport-sync shows up as a speaker, so a few pis give you whole-home audio for very little money. a pi zero w or zero 2 w is enough.

1. flash raspberry pi os lite, join the wifi (same subnet as the phone, so mdns works) and install shairport-sync:

   ```sh
   sudo apt install shairport-sync
   ```

   the stock raspberry pi os package is the airplay 1 build, which SpaceBeamPlay supports fully (see [tested receivers](#tested-receivers)).

2. pick the output. the zero has no analog jack, so use a usb sound card, an i2s dac hat (e.g. hifiberry) or hdmi. `aplay -l` lists the cards; note the number of yours.

3. name the speaker and point it at the card in `/etc/shairport-sync.conf`:

   ```
   general = { name = "kitchen"; };
   alsa = { output_device = "hw:1"; };
   ```

   `hw:1` is card 1 from `aplay -l`. give each pi its own name.

4. `sudo systemctl enable --now shairport-sync`. the speaker appears in the app within a few seconds; tap all the pis you want.

tips:

- every pi gets its own stream from the phone, with its own volume. all of them share one clock, so they stay in sync.
- if two rooms echo, use the per-speaker audio delay in the app to line them up (different dacs and wifi paths can be a few ms apart).
- both zeros are 2.4 ghz only; if a pi drops out, move it closer or put it on ethernet (usb adapter).
- raise the latency (limitations below) if a weak link stutters.

## an old android phone as a speaker

a spare android phone can be a receiver too, no pi needed. [shairport-android](https://github.com/hkfuertes/shairport-android) packages shairport sync as an app (airplay 1 and 2, android 8.1 or newer):

1. on the old phone, download the apk from the [shairport-android releases](https://github.com/hkfuertes/shairport-android/releases/latest) and install it (allow installs from unknown sources).
2. open it, name the speaker and start the service. keep the phone on the same wifi as the one running SpaceBeamPlay, plugged in, and let the app ignore battery optimisation so android does not stop it with the screen off.
3. the phone shows up in SpaceBeamPlay like any other speaker; tap it. use the phone's headphone jack or a bluetooth speaker paired to it for better sound than its own speaker.

alternative: [AirSpeaker](https://play.google.com/store/apps/details?id=com.vnd.airplay) on google play (android 8.0 or newer) needs no sideloading. install it, open it and keep it running; the phone appears under the name shown in the app. the free version plays 30 minutes of music a day from 24 january 2027; a one-time in-app purchase removes the limit.

both are third-party apps and i have not tested either with SpaceBeamPlay; if the speaker does not appear, check [tested receivers](#tested-receivers) and the app's own notes.

## limitations

- some apps block audio capture (netflix, apple music) — SpaceBeamPlay tells you when that happens.
- latency: 1 s by default (adjustable 0.15–4 s; lower it for snappier playback on a good network); use the per-speaker audio delay to line up speakers or video.
- fairplay-only receivers can't be supported.

## changelog

### v2.1.4 (december 2026)
- the dotmatrix backdrop is a staggered hex grid, like the dotmatrix terminal tool.

### v2.1.3 (december 2026)
- renamed to SpaceBeamPlay, with a dark neon theme and a new icon.
- stereo level meter (bars, needle, tall looks) in a floating window you can move, resize and make see-through, full screen on tap, and on the xiaomi super island.
- sub bass, mid and super treble tone trims.
- dotmatrix animation behind the speaker list, with a setting to pick its style or turn it off; speaker connect/disconnect and play/pause show at once.

### v2.1.2 (october 2026)
- shizuku at the top of settings: its state, what it unlocks (apple music, no capture prompt, silent phone, auto-play) and the next step.
- the shizuku prompt also shows when shizuku is installed but not running; dismiss hides it for good.

### v2.1.1 (october 2026)
- tablet layout: speakers in a two-column grid, and in landscape a full-height player with big artwork.
- volume buttons control the speakers on android 17 while the music app is playing.

### v2.1.0 (october 2026)
- casting from other apps (youtube music, output switcher) works every time, not only the first (#9).
- android 17: speakers are found again (local network / nearby devices permission, #10); shizuku setup grants it too.
- homepod mini setup fix, android 11 tv capture and volume-down fixes, 0.2 s default latency (#15, #16).
- no second player in the media controls; 16 kb page size compatible; mac code-pairing fixes.

### v2.0 (september 2026)
- new streaming engine: alac, resends, drift-free sync, multi-room, auto-reconnect, metadata + artwork.
- airplay 2 (transient pairing) with automatic fallback to airplay 1.
- system integration: output switcher entries for any app, volume buttons, media notification, tile, widget, shortcuts, auto-play.
- shizuku: one-tap setup and silent-phone capture.
- discovery via android nsd (fixes the android 17 crash) with self-healing, sleep timer, per-speaker delay, redesigned ui.
- airplay 2 pairing with a code (pair-setup + pair-verify, remembered), dacp remote control, recent groups,
  "stream game sounds" toggle, the consent dialog asks for the whole screen directly (android 14+).

### v1.0 (january 2026)
- music player integration: real-time metadata (title, artist, art) and controls.
- ui polish: minimal aesthetics, lowercase typography, neutral status indicators.
- settings: keep screen on, auto-connect, and layout fixes.
- technical: project configuration updated for stable release.

### v0.2 (january 2026)
- wavy volume slider.
- material 3 theming.
- connection monitoring.
- crash fixes.

### v0.1 (december 2025)
- initial release.
- airplay 1 (raop) support.
- mdns device discovery.
- encrypted audio streaming.

## development

see [development.md](DEVELOPMENT.md) for notes.

### tech stack

- language: kotlin
- ui: android views (viewbinding)
- architecture: mvvm + stateflow
- concurrency: coroutines + flow
- networking: raw sockets, nsdmanager (jmdns fallback)
- audio: apple alac encoder (ndk/jni)
- crypto: bouncycastle, platform chacha20-poly1305

## contributing

contributions welcome. submit a pull request.

## license

gnu agpl v3. see [license](LICENSE). bundled apple alac codec: apache 2.0 (app/src/main/cpp/alac).

## acknowledgments

- [shairport-sync](https://github.com/mikebrady/shairport-sync)
- [pyatv](https://github.com/postlund/pyatv) and [owntone](https://github.com/owntone/owntone-server) (airplay 2 reference)
- [apple alac](https://github.com/macosforge/alac) (apache 2.0)
- [scrcpy](https://github.com/Genymobile/scrcpy) (audio policy capture technique)
- [unofficial airplay protocol spec](https://nto.github.io/AirPlay.html)

---

disclaimer: airplay is a trademark of apple inc. this project is not affiliated with apple inc.
