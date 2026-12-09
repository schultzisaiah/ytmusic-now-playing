# Playwall for Android TV (exploration)

<img src="docs/icon.svg" width="96" alt="Playwall icon"> <img src="docs/banner.svg" width="171" alt="Playwall banner">

Playwall brings the userscript's now-playing screen to Google TV as a native app. Work in progress on the `android-tv` branch.

## What the Google TV Streamer taught us (Dec 2026)

Tested on the owner's Google TV Streamer (Android 14, MT8696, PowerVR GE9215, 1080p UI on 4K output):

- **YouTube Music plays inside the YouTube app** (`com.google.android.youtube.tv`, session `starboard`); the YouTube Music app just opens it.
- **Its session shares:** title, artist, album, duration, position, play/pause/next/prev/seek. **It doesn't share:** a queue, like/dislike, or square art (only a 544×306 thumbnail: the square cover scaled to full width with the top and bottom cut off).
- **YouTube stops playback when anything else comes to the front,** another activity or a screensaver (screensavers are `DreamActivity` on Android 11+). It also holds the screen awake while playing, so the system screensaver never starts. No setting or Premium changes this on TV; only unofficial clients with background playback get around it.
- **An overlay works:** YouTube keeps playing under it. Hence the accessibility-service overlay below.
- **The output-mix visualizer hears YouTube.**
- **Song changes arrive in steps:** no metadata, then a title-less update with the old art, then the new title (with the old art when going back), then the new art ~0.2 s later. Going back also tears the session down and recreates it. `NowPlayingRepo` holds the current song through all of that.

## `app/`: Playwall

A Compose app (`dev.ytmnp.tv`) with three surfaces that share one screen (`ui/NowPlayingHost`):

- **`overlay/NowPlayingOverlayService`** is the main one for YouTube. An accessibility service sees remote keys. Once something has played with no remote press for 8 s, with the player's own app in front (not while you browse or sit in Settings), it takes three small screenshots 0.7 s apart and opens only if the picture holds still, so never over a video, podcasts included. A track without an album also has to show YouTube's audio-mode layout. Then it shows the now-playing screen as a non-focusable, **opaque** accessibility overlay over YouTube, which keeps playing. While it's up it handles OK, ◀ ▶ and ▲ itself. Back closes it, and it stays closed for the rest of the track. Paused for 90 s, it closes so the TV can idle and sleep as usual (and so it doesn't hide YouTube's "still watching?" prompt); resuming opens it again. OK plays/pauses at once, even while the controls are faded (on the web the first press only wakes them; the Streamer's remote has no play/pause button). Home and other navigation keys close it and pass through; media keys pass through.

- **`MainActivity`**, opened from the launcher: the settings screen (`ui/SettingsScreen`). A live preview of the now-playing screen (what's playing, or Mock Music's made-up songs drawn in code by `ui/Demo`, changing every 16 s, with a synthesized 104-bpm spectrum and a QR badge of random modules that looks real but can't be scanned) sits next to a short list: *Open by itself* (the overlay's auto-open) and *Idle for* (8 s / 15 s / 30 s / 1 min), *Cover shape* (Cookie / Rounded / Circle, or Cycle: the next shape on every song, morphing in with the song-change bloom; the cycle position is app-wide, see `ShapeCycle`), *Visualizer* and *Song QR code* (switching it off plays its ripple-in backwards). Set-up rows appear only when notification access or the accessibility service is missing. The page takes the preview's cover colors. ◀ ▶ pick a choice, OK toggles or cycles. *Full screen* grows the preview into the real screen (remote: OK = play/pause, ◀ ▶ = previous/next, ▲ = like; controls fade after 3 s); Back shrinks it back. Settings live in `Prefs` (SharedPreferences + StateFlows), shared live with the overlay and the screensaver.
- **`NowPlayingDream`**, the screensaver: the same screen, always idle. DreamService isn't a LifecycleOwner, so it supplies the lifecycle and saved-state owners Compose needs.

How it maps to the userscript:

Ported from the userscript with its exact values. CSS px become dp at 0.5, because a 1080p TV is 960 dp wide; vh/vw/cq units map directly.

| Userscript | Here |
|---|---|
| Reading YT Music's page | `media/NowPlaying.kt`: `NowPlayingRepo` follows the best media session (YT Music first, then whatever is playing), via notification-listener access |
| Dynamic color (`paletteFrom` / `scheme` / `vizStops`) | `ui/Palette.kt`, a straight port |
| Spring easings (`--spring`, `--spring-soft` as CSS `linear()`) | `ui/Motion.kt`: `cssLinear()` parses the same strings; `cssBlur()` matches CSS blur σ |
| Background: blurred cover, tint, two spinning blobs, shade, the soft-edged sweep | `ui/Background.kt`. The 90 px blur is a pre-blurred 48 px copy, stretched |
| Cover: polar cookie, slow turn, 8-petal bloom + half turn, beat flattening and pulse, glow, drop shadow, pop, paused dimming | `ui/Cover.kt` (`CoverMotion` is `updateShape()`) |
| Title letters (in/out with blur), artist/album soft-in, rolling digits | `ui/Text.kt`. The title is laid out once; each glyph is its own layer |
| Shape-morphing button group, thumbs pop, wavy progress with handle | `ui/Controls.kt` |
| Analyser + bars visualizer (122 bars, dot peaks, 5 cover hues) | `media/Spectrum.kt` (output mix via `Visualizer(0)`, same smoothing, bands and dynamics) + `ui/Visualizer.kt` |
| Stage layout, clock, burn-in drift, ambient idle | `ui/NowPlayingScreen.kt` |
| Up next panel (**switched off for now**: `QUEUE_ENABLED = false` in `media/NowPlaying.kt`, since YouTube's TV app shares no queue; the code is kept): history + current + Up next in one list resting on Up next, row glide (FLIP), ambient idle, end-of-queue centring | `ui/Queue.kt`, built from the session queue split around the active item. **TV-specific sizing:** 21vw wide (web: 27vw; see Sofa readability), a 2vw gap to the player (web: 4vw), and "Up next" rests level with the cover's top edge, so the player dominates |
| `font-optical-sizing: auto` | `Fonts.flex(…, cssPx)` sets `opsz` to each text's CSS px size. Without it, display text sets ~6% wider than on the web |

**Sofa readability** (`ui/Sofa.kt`): at exact parity the secondary text came out at 6.5–9.5 sp, unreadable at TV distance. The hero type (title, cover, artist, clock) stays as designed. Secondary text gets a floor of ~12 sp (album 14, times 12, queue rows 13/11, "Up next" 16). Controls (×1.2), the progress bar (×1.4) and queue rows (×1.3) scale as units. Queue rows drop durations to keep the panel at 21vw. Every TV size lives in that one file, with its web equivalent noted.

Deliberately left out:
- **The wave visualizer:** the TV has bars or nothing. (The cover shapes are all there, with the web's .8 s overshooting morph; the rounded square gets its own cached blurred shadow.)
- **The toolbar:** there's no pointer on a TV.
- **The Autoplay switch and the "suggested" divider:** a media session has no Autoplay setting and doesn't mark suggestions.
- **Reorder/remove:** Android's media controls can't do either. Jumping to a queue item (`skipToQueueItem`) is possible later with remote focus.

The output-mix visualizer is shared by every app on the device. If another app already has it enabled, the capture size can't change, so `Spectrum` keeps whatever size is in use.

Like/dislike are matched on the custom action's id and label; a label starting with "Remove …" counts as active (Mock Music's convention). YouTube on the Streamer offers no such actions, so the thumbs stay hidden there.

The font (and Mock Music's assets) come from one script (needs `numpy`, `Pillow`, `npm`, and `fonttools` + `brotli` for the font):

```sh
python3 android-tv/tools/make_assets.py
```

The launcher icon and the TV banner (shown above) are vector drawables written by `tools/make_icons.py` (needs the font above, `fonttools` and `uharfbuzz`). Unlike the assets, its output is committed. The mark is the song-change bloom filled with a stand-in cover gradient, with a dark play glyph. The adaptive icon has background, foreground and monochrome layers. The banner's wordmark is converted to outlines, because a vector drawable can't draw text. It also writes the SVG previews in `docs/` from the same paths. To rename the app, change `WORDMARK`, rerun the script, and change `android:label` in the manifest and the name in `SettingsScreen`, `Host` and `strings.xml`.

Build needs compileSdk 37.1 (Compose 1.13 / Material 3 1.5); `targetSdk` stays 36.

**Always use the release build on real hardware.** Debug builds are debuggable, so ART mostly interprets them; on the Streamer that was 87% of the main thread and ~2 fps. The release build is minified and signed with the local debug key, so it installs over either.

```sh
./gradlew :app:assembleRelease && adb install -r -g app/build/outputs/apk/release/app-release.apk
adb shell cmd notification allow_listener dev.ytmnp.tv/dev.ytmnp.tv.media.NowPlayingListener
# the overlay (keep any services already listed in enabled_accessibility_services):
adb shell settings put secure enabled_accessibility_services dev.ytmnp.tv/dev.ytmnp.tv.overlay.NowPlayingOverlayService
adb shell settings put secure accessibility_enabled 1
# optional, for players that keep playing in the background (not YouTube):
adb shell settings put secure screensaver_components dev.ytmnp.tv/dev.ytmnp.tv.NowPlayingDream
```

**Shared with the userscript:** the color-finder (`ui/Palette.kt` = `paletteFrom` / `scheme` / `vizStops`) and the background shapes (`decoOutlines()` = the userscript's `DECO`). Change both together. To regenerate `DECO` after changing the shapes: `adb shell am broadcast -a dev.ytmnp.tv.OVERLAY --es do dumpshapes`, pull `/sdcard/Android/data/dev.ytmnp.tv/files/shapes.json`, and embed it (×100, one decimal).

Debug commands (shell only): `adb shell am broadcast -a dev.ytmnp.tv.OVERLAY --es do show|hide|dumpart`, `--es do idle --ei seconds N`, `--es do perf --ei off <mask>` (see `ui/Perf.kt`). Simulated key presses (`input keyevent`, the emulator console) never reach an accessibility service, so remote behavior needs a real remote.

**Performance on the Streamer** went from 1.6 to ~47 fps:
- release build;
- an opaque overlay (a translucent one made SurfaceFlinger GPU-composite YouTube's layer and ours, both upscaled to 4K, every frame);
- the background baked into one image per cover, with the filter and tint folded into its pixels;
- glow and shadow as cached radial gradients instead of live blurs;
- the cover as a texture-filled path instead of a clip;
- one shared shader for the visualizer, with no offscreen layer.

Measure with `dumpsys gfxinfo dev.ytmnp.tv` and use "Total frames" (framestats keeps only 120 frames).

**Album art:** `media/ArtLookup.kt` looks up the full square cover on the iTunes Search API. A candidate is accepted only if its middle band matches YouTube's strip pixel for pixel at thumbnail size (≤ 0.11 mean difference), or if it's clearly the best match (≤ 0.2, at least 0.07 ahead of the runner-up) and the album name matches too. Results and misses are cached in memory and on disk. Privacy: each new track's artist and album/title go to Apple.

## `mockplayer/`: Mock Music, a stand-in for YT Music

YouTube won't run on the emulator, so this app plays YT Music's part, the way `dev/mock/index.html` does for the userscript. It publishes an ordinary media session with the made-up songs and covers and plays the 104-bpm loop. It needs `python3 android-tv/tools/make_assets.py` first, because its assets come from `mockplayer/mock-assets` (git-ignored).

```sh
adb shell am start-foreground-service -n dev.ytmnp.mockplayer/.PlayerService -a play   # or pause · next · prev · stop
```

Profiles imitate things YT Music may or may not expose, so the fallbacks get exercised: `--ez queue false` (no queue), `--ez thumbs false` (no like/dislike), `--ez awake true` (its player screen keeps the display on, which blocks screensavers). Disliking skips the song, as YT Music does.

## `probe/`: a diagnostic app

It answers what another app can learn from YouTube Music for TV (`com.google.android.youtube.tvmusic`) before we design around it:

- **Session dump:** state, supported actions, custom actions (with icon resource names, to spot like/dislike), every metadata key, the queue, and the extras.
- **Controls:** with the probe open, OK = play/pause, ◀ ▶ = previous/next, 1–9 = send custom action *n*.
- **Visualizer:** taps the output mix (session 0) and reports whether it hears anything (`nonSilent`, `peak`).
- **Screensaver:** `ProbeDream` logs `DREAM STARTED` and shows the same dump.

Everything is also logged under the `YTMNP` tag (`adb logcat -s YTMNP`), but only when something other than the position changes.

### Build and install

```sh
cd android-tv
JAVA_HOME=/Library/Java/JavaVirtualMachines/amazon-corretto-21.jdk/Contents/Home ./gradlew :probe:assembleDebug
adb install -r -g probe/build/outputs/apk/debug/probe-debug.apk      # -g grants RECORD_AUDIO
adb shell cmd notification allow_listener dev.ytmnp.probe/dev.ytmnp.probe.ProbeListener
```

### Screensaver

Google TV has no picker for third-party screensavers, so choose it with adb:

```sh
adb shell settings put secure screensaver_components dev.ytmnp.probe/dev.ytmnp.probe.ProbeDream
# back to Ambient mode:
adb shell settings put secure screensaver_components com.google.android.backdrop/.Backdrop
```

### Emulator notes

- The `Television_4K` AVD (Android TV 16, API 36) has YT Music for TV installed, but YouTube refuses to run on emulators. Real session data needs a real device.
- The screensaver only starts on idle there with `stay_on_while_plugged_in 0`, `screensaver_activate_on_sleep 1` and a short `screen_off_timeout`. The emulator isn't "docked", which is what the stock setting waits for.
- `cmd dreams start-dreaming` needs root, which `google_atv` images don't have.
