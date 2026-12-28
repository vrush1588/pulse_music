# Pulse Music

**Your body writes the music.** No hands, no instrument skills.

Pulse Music is an Android app that turns your live pulse, breathing, heart-rate variability and
(optionally) facial expression into music while you sit in front of your phone. It reads them with
the front camera and the **Presage SmartSpectra SDK**, all on the phone. Your heart rate sets the
tempo and a "lub-dub" kick drum, your breathing swells the chords, and a smile switches to a bright
key. At the end you get a track that your body wrote, which you can play back, share or delete.

Built for the **Presage SmartSpectra SDK Challenge (round 2)**.

- DEV post: [Pulse Music: Your Heartbeat Writes the Song](https://dev.to/vrushali_dev_15/heartbeat-studio-compose-a-song-with-your-heartbeat-3gn)
- Demo video: [watch on YouTube](https://www.youtube.com/watch?v=dOQ49upN-is) (1:37)

## Prize categories

- **Best Game or Interactive Experience:** live body signals change what you hear *and* see,
  beat by beat. Breathing reacts within about a second, pulse and HRV over tens of seconds.
- **Best Accessibility or Wellbeing Use:** making music with **no hands and no instrument skills**.
  Every control can be played with the body alone. Expressions are opt-in, with a single button as
  the alternative. Simulated mode lets anyone try it without a camera. Consent comes first, and the
  only thing saved is the track itself.

## Screenshots

| Ready | Jam | Track |
|---|---|---|
| <img src="docs/screenshots/ready.jpg" width="240" alt="Ready screen: jam length and starting mood"> | <img src="docs/screenshots/jam.jpg" width="240" alt="Jam screen: live pulse and breathing waves, tempo and breathing rate"> | <img src="docs/screenshots/track.jpg" width="240" alt="Track screen: player and summary of how your body shaped the track"> |

## Flow (4 screens, one Activity)

1. **Consent:** what the camera does, what is saved and what is not. The camera checkbox is
   required. Two optional switches, both **off** by default: *Facial expressions change the key*
   and *Share SDK diagnostics with Presage*. There is also a "Try simulated mode (no camera)" link.
2. **Ready:** choose a length (1, 3 or 5 min) and a starting key (Bright / Moody), plus tips for a
   good signal. Shows how many tracks are saved, with "Delete all my tracks".
3. **Jam:** a full-screen visualizer driven by your body (see below). Live numbers show what each
   signal controls, plus the layers playing right now. If expressions are off: Bright/Moody
   buttons and a **Crash** button. There is a "Camera on" badge, a countdown, an optional small
   camera preview, and **Stop and save track**.
4. **Track:** a summary of how your body shaped the track (tempo range, peak intensity, key,
   breathing, crashes), a player, **Share…** and **Delete track**.

## How your body plays the music

| Your body | SDK signal | Music | Visuals |
|---|---|---|---|
| Pulse | `metrics.cardio.pulseRateList`, `arterialPressureTraceList` | **Tempo** = your heart rate (60–140 bpm). Rising above your own resting pulse adds layers: hats → bass → snare → fast hats, and the kick goes from beats 1 & 3 to every beat | Your live **pulse wave** (the SDK’s pulse waveform), plotted like Pause Pal’s waves; the mascot hops on every kick |
| Breathing (belly, chest as fallback) | `metrics.breathing.lowerTraceList` / `upperTraceList` | Breathing **in** makes the chord pad louder and opens a low-pass filter (brighter). Breathing **out** softens it | Your live **breathing wave** (belly trace, chest as fallback) |
| Breathing rate | `metrics.breathing.rateList` | Shown live | Shown live |
| Heart-rate variability (RMSSD) | `metrics.cardio.hrvList[].rmssd` | **Melody variety**: more passing notes and jumps | Shown live |
| Expression (opt-in) | `metrics.face.expressionList` | Happy → **major key**; Sad, Angry, Fear, Disgust, Contempt → minor; **Neutral → no change**; Surprise → **cymbal crash** (4 s cooldown) | Live expression emoji; warm / cool colours and a 😊 / 😔 mood smiley; on a crash the mascot jumps with arms up and the screen flashes white |
| Framing | `sdk.validationStatus` | n/a | Positioning hints ("Keep your upper chest in view") |
| SDK state | `sdk.processingStatus`, `sdk.error` | n/a | Starting / error messages |

**Personal baseline:** the first 10 pulse readings (about 15 s) become your resting pulse for that
jam. Intensity is measured from *your* baseline, not a population average: resting = 35%, +20 bpm
above it = 100%.

**Timing:** the SDK pulse is about a 12 s average, so tempo and intensity follow changes over
10–20 s. Breathing is the fast channel. The breath trace arrives about every second, so the pads
and the breathing wave move with each breath. HRV starts after about 60 s.

### Bright vs Moody

The music always plays in one of two moods. They change how it sounds and how the screen looks.
Tempo, drums and the breathing pad work the same in both.

| | **Bright** 😊 | **Moody** 😔 |
|---|---|---|
| Key | Major key: happy, uplifting | Minor key: sad, thoughtful |
| Chords | I – V – vi – IV (the classic cheerful pop progression) | i – VI – III – VII (darker, more cinematic) |
| Melody sound | Sharper, sparkly pluck | Softer, rounder pluck |
| Screen colours | Warm orange / pink | Cool blue / purple |
| Mood smiley | 😊 | 😔 |
| Mascot | Smiles | Small frown |

**What switches it:**
- **Expressions on (camera):** smiling switches to Bright. A sad, angry, fearful, disgusted or
  contemptuous face switches to Moody. A neutral face keeps the current mood. The switch is
  smoothed, so a quick flicker of expression won't flip it.
- **Expressions off, or simulated mode:** tap the **Bright** / **Moody** buttons.
- **Start of a jam:** set by "Starting key" on the Ready screen.

The track screen at the end says which mood your track was mostly in.

## Where to verify the SDK use

All SmartSpectra SDK calls are in **one file**:
[`app/src/main/java/com/heartbeatstudio/presage/PresageSession.kt`](app/src/main/java/com/heartbeatstudio/presage/PresageSession.kt)
(reused from my round 1 app, Pause Pal, with only the package changed).

- Setup and control: `SmartSpectraSdk.shared`, `config.apiKey`, `config.imageOutputEnabled = false`,
  `config.enableTelemetry`, `config.previewSurfaceProvider`,
  `config.requestedMetrics = breathingMetrics + cardioMetrics (+ EXPRESSIONS if opted in)`,
  `useCamera(CameraSelection.Front)`, `start()`, `stop()`.
- Readings are passed on only when their timestamp is newer than the last one, so empty updates
  never overwrite a valid value.

Everything new for round 2 is in `music/` and `ui/`:

| File | What it does |
|---|---|
| `music/SignalMapper.kt` | Body signals → `MusicParams` (tempo, energy, key, variety, breath). Pure Kotlin, unit tested |
| `music/HeartbeatComposer.kt` | Writes the music one beat at a time: chord progressions, melody, synthesized drums and instruments. No sound files |
| `music/HeartbeatMusicEngine.kt` | Plays through `AudioTrack` and streams the same audio to a `.wav` file |
| `music/HeartbeatViewModel.kt` | App state, SDK callbacks → mapper, jam timer, simulated mode, saved tracks |
| `ui/Visualizer.kt` | Canvas visualizer, kept in time with the audio using the `AudioTrack` playback position |
| `ui/Screens.kt` | Consent, Ready, Jam and Track screens |

### Audio engine notes
- **No sound files.** Kick, snare, hats, crash, bass, plucked melody and pad are all generated in
  code (sine lookup table, noise, envelopes). Every note stays in the current key.
- **Two mix buses.** The pad is rendered a bar ahead, but its volume and filter are applied only
  when each beat is mixed, using the breath phase *at that moment*. That's why the pad can follow
  your breathing with about one beat of delay.
- **About 1 s `AudioTrack` buffer and non-blocking writes:** no clicks when a beat takes longer to
  render, and Stop can't hang.
- **Streams to disk:** memory use stays flat however long the jam lasts.

## Consent and Data Handling

- **Camera consent and stop control.** The camera never starts until you tick
  "I agree to use my camera for this jam", tap **Start jam**, and grant Android's camera
  permission. A red-dot "Camera on" badge is shown for the whole jam, and **Stop and save track**
  stops it at any time. Leaving the app (`onPause`) ends the jam immediately, so the camera and the
  music **never run in the background**.
- **On-device frame processing.** The SmartSpectra SDK analyses video frames on the phone. The app
  sets `imageOutputEnabled = false`, so it never even receives camera images. Nothing is recorded.
- **Live readings are memory-only.** Pulse, breathing, HRV and expression live in the ViewModel
  and are erased when the jam ends. They are never written to files, preferences, databases or
  Logcat.
- **The only saved data is your track.** A `.wav` file in the app's private storage
  (`filesDir/tracks`). The consent screen says plainly that **a track's tempo follows your pulse**,
  so the track reveals how your heart rate changed during the jam.
- **You control your tracks.** "Delete track" on the result screen, and "Delete all my tracks" on
  the Ready screen. `android:allowBackup="false"` and the data-extraction rules keep tracks out of
  cloud backup and device transfer.
- **Sharing only when you ask.** **Share…** sends one track through the Android share sheet, using
  a `FileProvider` URI that grants read access to that file only. Nothing is ever uploaded
  automatically.
- **Expressions are opt-in.** Off by default. With them off, you choose the key and trigger crashes
  with buttons.
- **SDK telemetry: off by default, opt-in.** In SDK 3.4.0 `enableTelemetry` defaults to `true`, so
  the app **forces it to `false` at launch** (`PresageSession.applyPrivacyDefaults()` in
  `MainActivity.onCreate`). It is set to `true` for a jam only if you turn on
  "Share SDK diagnostics with Presage". It then sends session summaries (such as SDK version, device
  model, OS, performance and error codes), not video frames or measured vital signs. Requests are
  authenticated, so don't treat them as anonymous. See Presage's
  [Telemetry and Privacy](https://smartspectra.presagetech.com/docs/telemetry-and-privacy) page.
- **The SDK contacts Presage's servers** to check the API key and download its models. The app
  uploads no video frames.
- **No accounts, ads, analytics or AI services.** Consent choices are memory-only and reset when
  the app closes.
- **Not a medical device.** It's a creative toy: no diagnosis, no health advice.

## Accessibility

- The whole jam can be played **hands-free**. Pulse, breathing and (opt-in) expression are the
  controls.
- Each expression-based control has a **one-tap alternative** (Bright / Moody / Crash).
- **Simulated mode** (no camera) for anyone who can't or doesn't want to use the camera. It's also
  a quick way to hear the music engine.
- Dark, high-contrast theme. Large 56 dp main buttons. Whole rows are tap targets for switches and
  the checkbox. Headings are marked for screen readers. The visualizer has a spoken description
  (key, number of layers, breathing).
- The music tells you what is happening. Tempo and layers are audible, so you don't need to watch
  the screen.

## Setup

### Toolchain (as built and tested to compile)
- Android Studio with **AGP 9.2.1**, **Gradle 9.4.1**, **Kotlin 2.2.10** (Compose compiler plugin)
- **compileSdk 37** (SmartSpectra needs 36.1+; core 1.19 and lifecycle 2.11 need 37). targetSdk 36,
  **minSdk 28**
- JDK 17+ (the Android Studio bundled JBR works)
- Dependencies: `com.presagetech:smartspectra:3.4.0`, `androidx.camera:camera-view:1.6.0`, Compose
  (BOM 2026.02.01)

### API key
1. Get an API key from Presage (https://physiology.presagetech.com).
2. Add it to **`local.properties`** in the project root (git-ignored):
   ```properties
   PRESAGE_API_KEY=your_key_here
   ```
3. Rebuild. The key is injected into `BuildConfig.PRESAGE_API_KEY` by `app/build.gradle.kts` and is
   never committed. Without a key, a camera jam shows an error. Simulated mode still works.

### Run
- Use a **physical Android phone** (Android 9 / API 28+, arm64). The emulator gives no usable
  camera signal, but simulated mode works there.
- `./gradlew :app:installDebug`, or Run from Android Studio.
- Unit tests: `./gradlew :app:testDebugUnitTest` (signal mapping, key changes, crash cooldown,
  personal baseline, breath phase, composer output, WAV header).

## Tips for a good jam
- **Headphones or a speaker.** The pads and bass get lost on a phone speaker.
- Prop the phone up. Keep your **face and upper chest in view**, with soft, even light.
- Sit still and don't talk for the first ~15 s while your resting pulse is learned.
- **Want the drums?** Do 10–15 squats, then sit back down. Over the next 10–20 s the tempo rises
  and hats, bass and snare come in. As you recover, they drop out again.
- Breathe slowly and deeply to hear the pads swell with you.

## Credits
- Presage SmartSpectra SDK for contactless pulse, breathing, HRV and expression.
- `PresageSession.kt` and the consent approach come from my round 1 entry, Pause Pal. The music
  engine, visualizer and app are new for round 2.
