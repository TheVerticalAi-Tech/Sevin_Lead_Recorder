# Sevin

<img alt="Logo" src="graphics/icon.webp" width="120" />

**Sevin** is a voice recorder with built-in lead management — record audio, attach it to your leads, scan business cards, and send everything straight to your API from one app.

Built for salespeople, field teams, and anyone who follows up with people by phone: capture the conversation context, keep every lead's details in one place, and push lead + audio + business card to your backend in a single upload.

## 📞 Lead management

- **Leads tab** — create leads with name, phone number, email, website, company, location, and address; search and sort them from one list.
- **Record per lead** — tap the mic on any lead to record audio directly against it. Only one lead recording runs at a time, and the active lead is shown on the recorder screen.
- **Play back instantly** — the latest recording for each lead plays inline from the list, with its duration.
- **Send lead + audio** — one tap uploads the lead's details and its recording to your configured API endpoint as a multipart request (`name`, `number`, `email`, `website`, `company`, `location`, `address`, `audio`, and `card`).
- **Lead details page** — tap a lead to see everything: contact information, company details, location, the scanned business card photo, and the last recording with a play/pause button. Edit any field from the toolbar.

## 💳 Business card scanning

- Tap the **camera FAB** on the Leads tab and photograph a business card with the system camera.
- **ML Kit text recognition** (bundled, on-device) reads the card and smart-parses it into email, phone, website, address, company, and person name.
- The parsed values **prefill the Add Lead form** — review, adjust, save. The card photo is stored with the lead and uploaded alongside the audio.

## 🎙️ Recording

- **High-quality capture** — AAC, Opus, MP3 (LAME), OGG and M4A output with configurable bitrate, sample rate, and audio source (mic, camcorder, voice recognition, and more).
- **Full transport controls** — start, pause, resume, and stop from the notification or the app; live amplitude visualizer while recording.
- **Works in the background** — recordings run as a foreground service with a persistent notification, plus an optional home-screen widget.
- **Smart filenames** — fully customizable filename patterns with date/time placeholders.
- **Recycle bin** — deleted recordings are restorable until you empty the bin.

## ⚙️ Settings

- **API endpoint** — point Sevin at your backend (`http://` or `https://`); validated before saving.
- Save location, filename pattern, bitrate, sample rate, audio source, microphone mode.
- Start-recording-on-launch, keep-screen-on, recycle-bin behavior.
- Theme customization with Material You dynamic colors and dark theme.

## 🔒 Privacy first

Sevin stores recordings and leads **locally on your device** and only talks to the API endpoint *you* configure. No ads, no tracking, no unnecessary permissions. The app is fully open-source under GPLv3.

## 🛠️ Build

```bash
# debug APK (F-Droid flavor)
./gradlew assembleFossDebug

# release
./gradlew assembleFossRelease
./gradlew bundleGplayRelease
```

- JDK 17+, Android SDK via `local.properties` / `ANDROID_HOME`
- Two flavors: `foss` and `gplay` (Play build disables donations)
- CI runs `./gradlew :app:testFossDebugUnitTest`, `./gradlew detekt`, `./gradlew lint`
- Kotlin, classic Views + ViewBinding, single `:app` module; shared UI/theming from `org.fossify:commons`

## 📁 Project layout

```
app/src/main/kotlin/org/fossify/voicerecorder/
├── activities/      # MainActivity, LeadDetailActivity, SettingsActivity, …
├── adapters/        # LeadsAdapter, RecordingsAdapter
├── dialogs/         # AddLeadDialog, ApiEndpointDialog, rename/delete dialogs
├── fragments/       # Recorder, Player, Leads, Trash tabs
├── helpers/         # LeadsHelper, ApiUploader, BusinessCardParser, Config
├── models/          # Lead, LeadDraft, Recording, EventBus events
├── recorder/        # MediaRecorderWrapper (AAC/Opus), Mp3Recorder (LAME)
└── services/        # RecorderService (foreground recording)
```

## Credits

Sevin is a fork of [Fossify Voice Recorder](https://github.com/FossifyOrg/Voice-Recorder), based on the Fossify open-source ecosystem.

➡️ Original Fossify project: https://www.fossify.org<br>
➡️ Open-Source code: https://www.github.com/FossifyOrg

License: [GNU GPLv3](LICENSE)
