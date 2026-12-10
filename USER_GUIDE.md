# Onnkiosk (Android) — User Guide & Operational Reference

> [!IMPORTANT]
> **MANDATE FOR ALL AGENTS WORKING IN THIS REPOSITORY:**
> When adding, modifying, or removing features, UI widgets, network calls, OAuth logic, or settings in `android-oauth/` (Onnkiosk), you **MUST** update this document (`android-oauth/USER_GUIDE.md`) and keep `android-oauth/README.md` and `AGENTS.md` synchronized in the exact same commit/turn.

---

## 1. Overview & Architecture

**Onnkiosk** is a standalone, native Android (Jetpack Compose) ambient smart dashboard and digital picture frame designed for kitchen countertops and wall-mounted tablets (target-tuned for 1280×800 landscape screens such as the Walmart Onn 8" Tablet / `ceres-b3`, and automatically adaptive to portrait tablets such as 1200×1920 Fire Tablets).

### Key Principles
1. **Direct API Integration**: Communicates directly with Google Cloud APIs (Calendar v3, Tasks v1, Photos Picker), optional Gemini API (`gemini-2.5-flash`), and RainViewer / Open-Meteo. No intermediate proxy servers.
2. **Hardware-Adaptive Capabilities**: Automatically detects camera, microphone, speakers, and on-device speech recognition at launch (`DeviceCapabilitiesDetector`) — enabling Voice Assistant, Audible Event Alerts, and Camera Motion Wake/Auto-Sleep on tablets with those sensors (such as Fire Tablets on LineageOS) while omitting them on sensor-less frames (such as `ceres-b3`).
3. **Offline-First Resilience**: All active calendars, tasks, local Memory Book entries, and recent photo metadata are cached locally to disk (`oauth_album_library_cache.json`, `memory_book_local.json`). The dashboard paints instantly on boot even if Wi-Fi is down.
4. **Ambient Touch Ergonomics**: Oversized hit targets (min 48dp, 56–64dp primary), high-contrast warm palette (`#000000` background, `#faf8f5` text, `#f5f2eb` gold/cream accents), zero outer-screen scrolling, and high-visibility status chips readable from 6–10 feet.

---

## 2. Setup & Installation

### A. One-Command Automated Tablet Installer (`install-tablet.sh`)
For fastest setup on any Android tablet, connect via USB-C and run:
```bash
./install-tablet.sh
```
The helper script automatically detects the device, downloads the latest release APK, configures kiosk hardware flags (`stay_on_while_plugged_in`), grants self-update permissions, installs the app, and launches Onnkiosk.

Run `./install-tablet.sh --help` to view all flags (`--latest`, `--local`, `--build`, `--setup-only`, `--device`).

---

### B. Manual Tablet Hardware Preparation (Developer Mode & Stay Awake)
1. Open Android **Settings** → **About tablet**.
2. Scroll to **Build number** and tap it **7 times** until you see *"You are now a developer!"*.
3. Go back to **Settings** → **System** → **Developer options**.
4. Enable:
   - **USB debugging**: `ON` (tap "Always allow from this computer" when plugged in).
   - **Stay awake**: `ON` (ensures the screen never turns off while plugged into charging power).

### B. Installing the Application
- **Via ADB**:
  ```bash
  adb install -r app-release.apk
  ```
- **Via APK Direct Download**: Download the latest release `.apk` in Chrome on the tablet. Open Android Settings → Apps → Special app access → **Install unknown apps** → Grant permission for **Onnkiosk** (also required for in-app self-updates).

### C. Boot Receiver, Default Home Launcher & Kiosk Auto-Start
Onnkiosk (and Nernal) declare `CATEGORY_HOME` and include a `BootReceiver` listening for `BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED`, and `MY_PACKAGE_REPLACED`. On startup, the app checks `RoleManager.ROLE_HOME` (plus overlay and battery optimization status) and prompts with a one-tap **Set as Default Home** dialog if another launcher (such as Frameo) is still set as Home, preventing the tablet from rebooting into the wrong app. `./install-tablet.sh` also sets `ROLE_HOME` and Doze whitelist automatically over ADB.

---

## 3. Google OAuth & Account Connection

Onnkiosk supports connecting your Google account directly using your own OAuth Client ID.

### Connection Methods:
1. **In-App Embedded Browser / Direct Web Flow**:
   - Tap **Settings** (gear icon) in the top-right bar.
   - Tap **Google Account** → enter your **Client ID** and **Client Secret** (or leave Secret empty if using a Public Client).
   - Tap **Start Sign-In**. An embedded custom tab/browser opens Google's standard consent screen.
2. **Local Area Network (LAN) Companion Pairing**:
   - When you tap **Start Sign-In**, Onnkiosk starts a temporary local HTTP loopback server (e.g. port `3000`, `8080`, or `8089`).
   - A companion URL is displayed: `http://<tablet-ip>:3000/start`.
   - You can open that URL from any phone or computer on the same Wi-Fi network, sign in with Google, and the authorization code redirects straight back to the tablet automatically.
3. **Manual Code / URL Paste Fallback**:
   - If local redirects are intercepted or blocked by browser sandboxes, paste either the full redirect URL (`http://localhost:3000/auth/callback?code=...`) or the raw `code=...` parameter into the input box and tap **Connect Onnkiosk**.

---

## 4. Dashboard Features & Daily Operation

### Left Wing: Informational Telemetry
- **Clock, Weather & Next Event Header**: Top-aligned single-line auto-fitting ambient clock & Day/Date (`EEE, MMM d`, dynamically sized to fit without wrapping) with location underneath, real-time temperature, today's high/low/precip, and 4 larger upcoming forecast cards (day abbreviation + weather icon on the same line, no duplicate "Today" card). Tap the chevron icon right beside the Radar button to collapse weather into a compact `[icon temp° ▾]` badge by the location, or tap that badge to expand it again.
- **Interactive Weather Assessment**: Tap the current weather area or any future forecast card to open the detailed Weather Assessment modal with a plain-English summary, feels-like temps, precipitation expected, wind/gusts & direction, UV index, sunrise/sunset, hourly outlook, and quick links to **Open Radar** or **Read Aloud**.
- **Dismissible NWS Weather Alerts**: Active alerts appear as a compact warning icon by the location; tap it to inspect full alert details and dismiss individual alerts.
- **Doppler Radar Modal**: Tap the Radar icon right beside the current temperature (to the left of the weather collapse button) to open the fullscreen interactive RainViewer/NEXRAD radar modal with zoom, pan, play/pause controls, and frame scrubber.
- **Home Hub (Events & Google Tasks)**:
  - **Events (`Itinerary / 3-Day / Week / Month / None`) ▾** dropdown to pick your calendar layout or select **None** to hide events and view only Tasks.
  - **Tasks** dropdown pill: tapping **Tasks** when off turns Tasks on and immediately opens a checkable dropdown of your Google Task lists below (with **None** at the bottom to turn Tasks off). Tap **Tasks ▾** anytime while active to check/uncheck specific task lists or choose **None** to hide Tasks across Itinerary, 3-Day, Week, Month, and standalone (`Events: None`) views.
  - Swipe left or right on **3-Day**, **Week**, or **Month** calendars to step backward/forward in time.
  - Multi-day all-day events consolidate cleanly into a single entry with a `Through YYYY-MM-DD` note, and all-day events stay pinned cleanly to the top of day views.
  - **Month View Day Pop-out**: Tap any day in Month view to pop out a modal list of that day's events and tasks; tap **+ Add Task / Event** to schedule a Task (to a chosen or default Task list) or Event directly on that date (remembering your last chosen type), or tap any event in the pop-out to open full Event Details.
  - Tap any event or task row to inspect details (location/calendar/list, notes, and a **Delete** button in the bottom-left corner).
  - Tap circular checkboxes to mark Google Tasks done (with strikethrough styling and automatic Google sync), check/uncheck individual task lists from the **Tasks ▾** dropdown, and use the 5-second **Undo** bar after deleting an item.
  - Tap the **+** button in the top-right to open the **New Entry** dialog and add a **Task** (picking which Google Task list or setting a Default) or **Event** directly to your Google account; the dialog remembers whether you last chose **Task** or **Event**. You can also set your **Default** Google Task list under **Settings → Google Account → Task Lists**.
  - **Calendar Primary Mode**: Tap the bottom-right collapse icon (`▸|` in landscape, `▾` in portrait) on the photo bar (or toggle **Make Calendar Primary** in Settings) to expand Calendar & Tasks full-screen while preserving full date/time, weather, and forecast cards (with the same weather collapse toggle); tap the restore icon (`|◂` in landscape, `▴` in portrait) in the exact same bottom-right corner to bring the photo carousel back.

### Adaptive Portrait Mode
When held or mounted vertically (`height > width`), Onnkiosk automatically reorganizes into a full-width 3-tier vertical stack:
1. **Top**: Unified Clock, Day/Date, Location, Weather Collapse, Utility Controls (`🎤` Speak, Memories, Eye, Night, Settings), and collapsible Current Weather + 4-day forecast cards.
2. **Middle**: Full-width **Home Hub** (`Events` (`Itinerary / 3-Day / Week / Month / None`) + independent `Tasks` dropdown).
3. **Bottom**: Full-width **Photo Carousel** with clean photo bar controls (`<`, `Pause/Play`, `Fullscreen`, `>`, `★ Only / Off`, `★` favorite, and `▾` hide; hiding photos expands Home Hub cleanly down to the bottom).

### Right Wing: Lifestyle, Photos & Adaptive Smart Controls
- **Overlaid Top Utility Controls**: The photo card aligns flush with the left column (`20dp` rounded corners); **Settings**, **Apps** (grid icon — opens a launcher drawer of all installed apps so you can switch to other apps when Onnkiosk is your default Home launcher), **Night** (moon), **TV** (random YouTube video), and **Eye** (Camera Motion Wake, when available) — plus **Speak** (`🎤`), **Memories**, and setup shortcuts when active — float cleanly over the top edge of the picture card and remain in the top-right corner when the photo panel is collapsed. User Guide (`?`), Account, Wi-Fi, and manual Photo Refresh live inside **Settings** after initial setup.
- **Voice Assistant (`🎤` button — visible when microphone, speakers, and on-device speech recognition are available)**:
  - **On-Device Speech (Zero API Key Needed)**: Tap `🎤` to ask for the time, date, weather/forecast, morning briefing, schedule, or active tasks; say *"Remind me to..."* or *"Add event..."* to add items; or say *"Open radar"*, *"Next photo"*, *"Star this photo"*, *"Fullscreen"*, *"Show calendar"*, or *"Dim screen"*. On frames without a microphone or Android on-device speech recognition, the `🎤` button is automatically hidden.
  - **"Super Onnkiosk" Gemini AI & Natural AI Voice (Optional Gemini API Key in Settings)**: Settings includes an easy 3-step guide to grab a free Gemini API key from `aistudio.google.com/apikey` and beam it over Wi-Fi using **Send from Phone/PC** (scan the QR code or open the local Wi-Fi URL — or pick a key from Google Tasks, or type/paste). Even on speaker-only frames without a built-in Android TTS engine (such as `ceres-b3`), adding a Gemini API key unlocks natural AI voice (`gemini-3.8-flash-lite-tts`) for **Read Aloud**, weather summaries, event alerts, and morning briefings — plus full conversational Q&A, camera vision, and Memory Book voice commands on mic-capable devices.
  - **Top Subtitles & Quick Answer Card**: Spoken interactions display live transcripts in a top overlay and detailed responses in a dismissible Quick Answer Card with a **Read Aloud / Stop** button.
- **Morning Alarm, Video Wake & Manual Night Mode**:
  - **Morning Alarm & Daily Brief (in Settings, when speakers are detected)**: Set a wake time, days of week, and Daily Brief timing (**When Silenced**, **At Alarm Time**, or **Chime Only**). When the alarm fires, it automatically ends Night Mode, wakes the screen, chimes, and offers **Snooze 5m** or **Silence & Start Day** (speaking your weather & schedule brief when voice is available).
  - **Wake with Random YouTube Video (in Settings → Morning Alarm)**: Toggle on and tap **Import My YouTube Subs** (uses a dedicated YouTube-only read-only Google consent flow isolated from Calendar/Photos scopes, letting you pick your YouTube channel/Brand Account and toggle individual subs or tap **Refresh Subs** / **Use All Subs**) or manually add channels (`@handle`, channel URL, or `UC...` ID). At alarm time (or anytime via the top-right **TV** icon, **Play Now**, or **Test Video Alarm**), Onnkiosk fetches recent videos from a random sample of your channels' public RSS feeds, skips recently watched videos, prefers full-length videos over Shorts, and launches a random pick fullscreen inside an in-app browser overlay (`m.youtube.com/watch`, avoiding embed restrictions and app-switching) with **Next** and **Close** controls (falling back to the chime alarm if offline). If no YouTube channels are configured yet, tapping the **TV** icon scrolls Settings directly to the highlighted YouTube Channels setup card with instructions. You can hide or show the top-right TV icon anytime via **Show TV Button on Home Screen** in Settings.
  - Tap the **Moon** icon for manual **Night Mode** — the display never sleeps automatically on inactivity, and stays in Night Mode until you tap the screen to turn it off or your Morning Alarm fires. When an alarm is armed (or snoozed), Night Mode prominently displays the upcoming alarm (`ALARM COMING UP · Tomorrow · 7:00 AM` or `ALARM SNOOZED`) right on the sleep screen.
- **Audible Event Alerts & Read Aloud (hidden on devices without speakers)**:
  - When speakers are detected, upcoming events (1–5 minutes before start) play a gentle 4-note chime and speak the event aloud (toggleable in Settings, with a **Test Chime & Voice** button), and Event Details, Weather Assessment, Quick Answers, and Memory Book entries provide a **Read Aloud** button.
- **Memory Book (`Memories` book button)**: Browse saved local recipes and family notes, with category filtering and Read Aloud.
- **Google Photos Ambient Slideshow**:
  - Automatically rotates photos at configurable intervals (`5s`, `10s`, `15s`, `20s`, `30s`, `60s`), with swipe left/right navigation and tap-to-enter persistent fullscreen mode. Starred photos show a subtle top-right `★` badge.
  - **Multi-Year & Album Filters**: Filter photos across specific years or all years in Settings, or filter by album.
  - **Bottom Control Bar (left to right)**: Uniform 48dp buttons for **Prev (`<`)**, **Pause/Play (`⏸/▶`)**, **Fullscreen (`⛶`)**, and **Next (`>`)** on the left, with **Star filter (`★ Only / ☆ Off`)**, **Favorite (`★`)**, and **Hide (`▸|`)** on the right (no Album · Year label clutter).
  - **Fullscreen Slideshow Mode**: Tap any photo (or the fullscreen icon in the bottom photo bar) for an edge-to-edge frame view that stays full brightness unless you tap the **Dim** (moon) button in the bottom control bar. Continues rotating photos indefinitely until you tap the photo or **Exit**; upcoming event alerts, alarms, and morning YouTube videos still pop up on top of fullscreen photos.
  - **Auto-Detect Album Links**: Add a Google Task containing a `photos.app.goo.gl` link and Onnkiosk imports it into the slideshow automatically and marks the task complete.

---

## 5. Private Feedback, In-App Updates & Maintenance

- **Send Private Feedback (`?` → Send Feedback)**:
  - Tap the **?** button in the top bar (or open the User Guide) and tap **Send Feedback**.
  - Enter a bug report or feature request, choose whether to attach scrubbed diagnostic logs (enabled by default), and tap **Send Feedback**.
  - Submissions include your signed-in Google email (or `"Not signed in"`) and go through a write-only Cloud Run relay (`onnkiosk-feedback-relay`) into the **private** `derallo/onnkiosk-feedback` GitHub repository (`feedback/YYYY-MM-DD/*.md` and Issues). No GitHub token is embedded in the APK, and other users can never read your email or logs.
  - **Checking Submissions (Maintainers)**: Run `gh issue list --repo derallo/onnkiosk-feedback` or `gh api /repos/derallo/onnkiosk-feedback/contents/feedback`.
- **Automatic GitHub Release Checks**: Onnkiosk checks the GitHub repository (`derallo/onnkiosk`) for new releases periodically in the background.
- **Update Modal**: When a newer release is published, an update chip appears. Tap **Update** to review changelog release notes, download the APK, and trigger the Android package installer directly.
- **Log Inspection, Android Settings & Exiting to Home**: Tap **Settings** → **Diagnostics** to view token refresh status, memory usage, and background sync health. Tap **Android Settings** (or **Device Wi-Fi Settings**) inside **Settings** to open the tablet's system screens — when overlay permission (`SYSTEM_ALERT_WINDOW`) is granted, a draggable floating **Return to App** button stays visible so you can return to Onnkiosk anytime — tap **Close (`×`)** to dismiss Settings, or tap **Exit App** (power icon) to close Onnkiosk to the Android Home launcher.

---

## 6. Instructions for Future Agents
1. **Keep Documentation In Sync**: Whenever modifying Compose UI layouts, ViewModel states, API calls in `NernalRepository.kt`, or OAuth handling in `GoogleAuthManager.kt`, you must update this file, `README.md`, and the root `AGENTS.md`.
2. **Never Break Offline Fallback**: Ensure any change to models or preferences respects `frame_offline_cache.json` and graceful network error handling.
3. **Verify Tablet Constraints**: Avoid adding dependencies that introduce large native blobs or increase APK size unnecessarily. Keep target rendering smooth at 60fps on low-tier quad-core ARM chips.
