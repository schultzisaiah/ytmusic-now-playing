# Android TV (exploration)

Bringing the now-playing screen to Google TV as a native app. Work in progress on the `android-tv` branch.

## `mockplayer/`: Mock Music, a stand-in for YT Music

YouTube won't run on the emulator, so this app plays YT Music's part, the way `dev/mock/index.html` does for the userscript. It publishes an ordinary media session with the made-up songs and covers and plays the 104-bpm loop. It needs `python3 dev/make_assets.py` first, because its assets come from `dev/mock` (git-ignored).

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
