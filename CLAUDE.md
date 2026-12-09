# CLAUDE.md: the `android-tv` branch

This branch holds only the **Android TV / Google TV app** (in `android-tv/`): **Playwall**, a native now-playing screen and screensaver. Everything about building, installing, the modules (`app`, `mockplayer`, `probe`) and what the Google TV Streamer taught us is in [`android-tv/README.md`](android-tv/README.md).

## Two independent branches

- **`main` is the web userscript; `android-tv` is this app.** They share history but are separate products. **Never merge between them** in either direction: a merge drags the other product's files (and, in the past, its untracked build output) across.
- **Parity is a deliberate, two-sided change.** Some things are meant to look and behave the same on both. When one of them changes, make the change on `main` and here as two separate commits, with the same numbers:
  - **The color-finder:** `ui/Palette.kt` is a straight port of the userscript's `paletteFrom` / `scheme` / `vizStops` (vivid hue per 15° slice, the softer second pass for muted covers, tertiary only from a cover hue with chroma ≥ .16, otherwise the primary's hue at half chroma, never a made-up hue; neutral grey `Scheme.Default` before any cover is known).
  - **The background shapes:** M3 Expressive Clover (8 leaf) and Sunny, placed by layout band. The userscript embeds outlines exported from this app's Compose `MaterialShapes`.
  - **Look and motion in general:** the bar is visual parity with the userscript's polish. Port exact values from the userscript rather than approximating. To compare, read it from the other branch without switching: `git show main:ytmusic-now-playing.user.js`, `git show main:docs/hero.png > /tmp/hero.png`.
- **TV-specific departures** (owner-approved): bars visualizer only (on/off in settings, no wave); all three cover shapes, chosen in the settings screen; a narrower queue; secondary text floored at about 12sp for sofa viewing (all TV sizes live in `ui/Sofa.kt`); OK plays/pauses on the first press even while the controls are faded (`Remote.kt`); title → progress is centred on the cover and the faded controls hang below it, instead of the whole column (controls included) being centred (`NowPlayingScreen.kt`'s `Meta`).

## Working here

- `python3 android-tv/tools/make_assets.py` writes Mock Music's made-up covers and loop (`mockplayer/mock-assets/`) and the font (`app/fonts/gsf.ttf`). Both are git-ignored, as are `build/`, `.gradle/` and `local.properties` (see `android-tv/.gitignore`). Never commit them.
- Use the **release build** on real hardware (debug builds are interpreted; ~2 fps on the Streamer).
- No real album art or real queues in anything committed; the mock assets are made up.
- Commits use conventional commits: `type(scope): summary`.
