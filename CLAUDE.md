# CLAUDE.md: maintainer notes for ytmusic-now-playing

Everything here is for people (and AI assistants) working on the script. The README is the public showcase; keep implementation detail out of it and put it here instead.

## What this is

One Tampermonkey userscript, `ytmusic-now-playing.user.js` (~2,300 lines, no build step), that adds a full-screen "now playing" screen to `music.youtube.com`, and to `www.youtube.com` for whatever plays in the watch player (see "youtube.com" below): Material 3 Expressive styling, colors from the album art, a spectrum analyzer, an editable queue, and screen-saver behavior (auto-open, ambient idle state, burn-in drift).

- **Distribution:** users install from the raw GitHub URL. The `@updateURL` / `@downloadURL` headers point at `main`, so **every push to `main` with a bumped `@version` is a release**. Tampermonkey compares versions, so always bump `@version` (semver-ish: patch for fixes and tweaks, minor for features).
- **Identity:** keep `@name` and `@namespace` (`ytm-now-playing`) unchanged, or Tampermonkey treats it as a different script and users end up with two.
- **Sites:** `@match` covers `music.youtube.com` and `www.youtube.com`.
- **Grants:** `GM_xmlhttpRequest` (fetching cover images for color extraction, since the image hosts send no CORS headers), `unsafeWindow` (the page's `movie_player` API), `GM_registerMenuCommand` (menu items). `@connect` covers `googleusercontent.com` and `ytimg.com`.

## The `android-tv` branch is a separate product

The Android TV app lives only on the `android-tv` branch, and that branch holds only the TV app. **Never merge between `main` and `android-tv`**, in either direction. Things meant to stay in parity (the color-finder, the background shapes, the general look and motion) are changed on purpose on both branches, as two commits with the same numbers. Read the TV code without switching: `git show android-tv:android-tv/app/src/main/java/dev/ytmnp/tv/ui/Palette.kt`. The root `.gitignore` ignores `android-tv/`, because its git-ignored build output stays on disk after switching branches (that's how 1,500+ build files once landed on `main`).

## Code map (sections in the script, top to bottom)

| Section | What it does |
|---|---|
| prefs | `localStorage['ytmnp:prefs']`: `mode` (bars/stereo/wave/off), `shape` (cookie/rounded/circle), `queue`, `idleMs` (pointer away), `idleHoverMs` (pointer resting on the page), `autoOpen`, `autoMin` (idle-on-page minutes), `awaySec` (switch-away seconds) |
| shapes, icons | Polar shape generator (`blob`), SVG icon paths (Material Symbols), `h()` DOM helper |
| styles | One big CSS string. Color roles are `@property`-registered so they animate. Spring easings are CSS `linear()` curves (`--spring`, `--spring-soft`) |
| state / build UI | `S` (runtime state) and `E` (elements). The overlay is `#ytmnp`; all classes are `np-*` |
| open / close | Font loading, timers, wake lock, idle (`np-idle`) via `poke()`, tooltips, burn-in drift |
| rolling digits | `roll()` per-character slots for the clock and timers |
| player control | Clicks YT Music's own player-bar buttons; `getTimes()`; seek; toggles |
| track info | `readTrack()`, art loading, letter-by-letter title animation, background sweep, shape "burst" timing, like/dislike sync |
| dynamic color | Palette extraction and the Material-style tonal scheme |
| queue | Reading Up next / history, Autoplay switch, rendering, FLIP animations |
| queue actions | Reorder, Play next, Remove, drag-and-drop |
| self-check | Feature health checks and the ⚠ panel |
| audio | Web Audio analyser hook (gesture-safe) |
| auto-open | Switch-away and idle triggers; Tampermonkey menu commands |
| render loop | Per-frame: timers, palette lerp, visualizer, wavy progress, cover shape |
| youtube.com | Everything site-specific for `www.youtube.com` (`yt*` functions); the rest of the script branches on `YT` |
| keyboard / launcher | Shortcuts; the player-bar launcher button (with floating fallback) |

## How it hooks into YouTube Music (the fragile part)

All of these were verified on the live site in Dec 2026. When something breaks after a YouTube update, start here. The self-check tests most of them.

| Need | Source | Notes |
|---|---|---|
| Title / artist / album / art | `navigator.mediaSession.metadata`, falling back to `ytmusic-player-bar .title`, `.byline` (`Artist • Album • Year`) and `img.image` | Art URLs on `googleusercontent.com` accept a `=w1200-h1200-l90-rj` size suffix; `ytimg.com/vi/` gets `maxresdefault.jpg` with a fallback |
| Position / length | `#movie_player.getCurrentTime()` / `.getDuration()` (via `unsafeWindow`), cross-checked with `ytmusic-player-bar #progress-bar` `aria-valuenow` / `aria-valuemax` | **Never use `<video>.currentTime/duration`**: YT Music plays songs back to back by loading the next song into the same element, so its duration can span two songs (we saw 7+ minutes on a 3:23 song) |
| Transport | Click `ytmusic-player-bar .previous-button`, `#play-pause-button`, `.next-button` (the inner `button`) | |
| Queue rows | `ytmusic-player-queue-item`, excluding those inside `#counterpart-renderer` (each song has a hidden song/video twin) | Own queue lives in `ytmusic-player-queue #contents`; autoplay suggestions in `#automix-contents`; the current row has the `selected` attribute |
| Queue thumbnails | `img.src` if it's `http(s)`, otherwise the row's `.data.thumbnail.thumbnails` | YT Music lazy-loads thumbnails, so `img.src` is often a `data:` placeholder |
| Autoplay | `ytmusic-tab-renderer #automix` (`tp-yt-paper-toggle-button`): read `.checked` / `aria-pressed`, toggle with `.click()` | When off, `#automix-contents` is `display:none` and its songs won't play, so hide them |
| **Reorder** | Move the row (the direct child of `#contents`) in the DOM, then dispatch `CustomEvent('ytmusic-reorderable-list-drop', {bubbles, composed, detail: {dragEl: row}})` on `ytmusic-player-queue` | This is exactly what YT Music's own drag helper does: the queue's `onDrop` reads the row's new DOM index and updates its store. Synthetic mouse/pointer drags do **not** work. Verify via `ytmusic-player-queue.data` |
| Play next (own songs) | A reorder to right after the `selected` row | |
| Remove / Play next (suggestions) | Open the row's `ytmusic-menu-renderer`, then click the popup option whose `data.icon.iconType` is `REMOVE` / `QUEUE_PLAY_NEXT` | Match on icon type, **not label text** (labels are localized). The shared popup copies the data, so only click an option whose `serviceEndpoint` (minus `clickTrackingParams`) equals the row's own menu item, to be sure it belongs to the right song. There's also `REMOVE_FROM_PLAYLIST`; don't confuse the two |
| Like / dislike | `ytmusic-player-bar ytmusic-like-button-renderer`: state from the `like-status` attribute (`LIKE` / `DISLIKE` / `INDIFFERENT`); buttons by position (like first, dislike second) | Disliking makes YT Music skip the song (its own behavior) |
| Launcher spot | Before `ytmusic-player-bar .expand-button` (in `.right-controls-buttons`) | Floating fallback button after 15 s if it's missing |

**Page constraints**
- **Trusted Types:** YT Music enforces them, so **never use `innerHTML`**. Build DOM with `h()` / `createElementNS`.
- **Fonts:** `fonts.googleapis.com` stylesheets and gstatic font files load fine (Google Sans Flex with the `ROND` axis).
- **No `beforeunload` from us:** the "Leave site?" prompt on refresh while playing is YT Music's own.

## youtube.com

`YT` is true only on `www.youtube.com` (the dev mock page runs as YT Music). Hooks, verified Dec 2026, logged out:

| Need | Source | Notes |
|---|---|---|
| Song | `#movie_player.getWatchNextResponse()`: the description's Music card, a `videoAttributeViewModel` (horizontal, square image) | `title` / `subtitle` (artist) / `secondarySubtitle.content` (album) / `image.sources[0].url` (square cover on `yt3.googleusercontent.com`, takes the same size suffix). Several cards: use the one named in the video title. Search the whole response, once per video |
| Matching data | `getWatchNextResponse().currentVideoEndpoint.watchEndpoint.videoId` must equal `getVideoData().video_id` | The response arrives ~1 s after the video changes. `ytTrack()` waits up to 2.5 s rather than flash the raw title |
| No Music card | `getVideoData().title` / `.author`; `ytParseTitle()` drops "(Official Video)"-style tags and splits `Artist - Title`, unless the channel's name is one side (it's the artist) or the left reads like a description (` by `) / the right is only a version tag (`VERSION_TAIL`): then the whole title, by the channel | Only for music (card, category `Music` from `getPlayerResponse().microformat`, or a `- Topic` channel); other videos keep their title, with the channel as artist. Art: `i.ytimg.com/vi/ID/mqdefault.jpg` (no letterbox bars, unlike `hqdefault`) |
| Transport / time | `movie_player`: `playVideo` / `pauseVideo` / `nextVideo` / `previousVideo` / `seekTo`, `getCurrentTime` / `getDuration` | Previous = restart past 3 s, else the playlist's previous, else the video played before in this tab (`S.ytHist`) |
| Queue | `ytd-playlist-panel-renderer#playlist` rows (`selected` attribute) when `getPlaylistId()`; otherwise the one Autoplay video, `contents.twoColumnWatchNextResults.autoplay.autoplay.sets[0]`, with details from the matching `lockupViewModel` | Rows play by clicking their `a#wc-endpoint`. No reorder / remove / play next here (`reorder` and `menu` aren't in `HEALTH` on YouTube, so `feat()` is false) |
| Open a video | `CustomEvent('yt-navigate', {detail: {endpoint: {commandMetadata…, watchEndpoint: {videoId}}}})` on `ytd-app` | YouTube's own SPA navigation, no reload |
| Likes | `ytd-watch-metadata like-button-view-model button` / `dislike-button-view-model button`, `aria-pressed` | Hidden when signed out (`ytcfg.get('LOGGED_IN')`): the buttons only ask you to sign in |
| Autoplay | `#movie_player .ytp-autonav-toggle-button` `aria-checked`; click its parent `button` | |
| Launcher | Before `#movie_player .ytp-right-controls .ytp-fullscreen-button` | |
| Ads | `#movie_player.ad-showing` | The screen fades out (`np-ad`) so the ad and **Skip** are visible: Skip ignores script clicks, so don't try. Track and times hold meanwhile |

- **`$('video')` is wrong here:** hover previews and Shorts have their own. Use `#movie_player video`.
- **Auto-open is music only** and never over an ad or YouTube's fullscreen player. The idle trigger only counts for `- Topic` uploads (a still cover): sitting still in front of a music video usually means watching it.
- **Opening over YouTube's fullscreen player** moves fullscreen to `#ytmnp`, or the player would cover it.
- **Testing:** there's no mock for youtube.com. Use headless Chrome via Playwright against the live site (`bypass_csp=True` to `add_script_tag` the script; wait ~15 s for the page). Logged out, ads are frequent: Playwright's `page.click()` on `.ytp-skip-ad-button` is a trusted click, and works through the faded screen.

## Gotchas we've hit

- **Web Audio can mute the music.** `createMediaElementSource` reroutes the `<video>` through the AudioContext, and a *suspended* context means silence. `hookAudio()` therefore connects only once `ctx.state === 'running'`, which needs a user gesture. An auto-open without one shows a flat visualizer until the next click or key, by design. Only one `MediaElementSource` per element is allowed, so other visualizer extensions (e.g. *YouTube Musical Spectrum*) conflict, and the script reports that.
- **Class-name collisions inside `#ytmnp`.** `np-thumb` was the Autoplay switch knob (`position:absolute`), so thumbs buttons using it flew to the left edge. Grep for a class before reusing a name.
- **Animation fill modes.** An entrance animation with `fill-mode: both` kept elements at opacity 1 and overrode the idle fade. Use `backwards`.
- **Long idle transitions override hover.** The idle state uses a 1.2 s opacity transition; hover states that need to be snappy set their own `transition`.
- **Symmetric shapes don't read as spinning.** The 12-scallop cookie looks the same every 30°. The track-change spin is a half turn, so every shape (12 scallops, 8 petals, squircle) maps onto itself and lands seamlessly.
- **No live blur on screen-sized layers.** The background used to be the cover under `filter: blur(90px)`, revealed by a per-frame mask during the song-change sweep; on a full-screen Retina MacBook (2056×1329 at 2×) that's ~17M pixels a frame and it flickered black for the whole sweep. `blurredBg()` now blurs each cover once into a ~160px image (canvas `filter`), and the live CSS blur (`np-live`) is only the fallback. Headless Chrome doesn't show the black tiles; compare GPU time in a trace instead.
- **Hidden-but-present buttons take layout space.** The queue's hover actions are absolutely positioned over the row end, so titles keep their full width.
- **Near-square windows exist.** E.g. a browser with a side panel open, aspect ~0.98. Layout bands are: portrait (queue at the bottom) at aspect ≤ 0.8; otherwise the queue is on the right; the iPad-style tightening applies from 0.8 to 1.6, with a slimmer queue (25vw) up to 3:2 so the player gets the room (at 16:10 it stays wider, or the player would flip to side by side); the stacked player is decided by a container query on the stage (`aspect-ratio < 1.3`). Test 1126×1145 as well as 16:9, 4:3 and portrait.
- **Switch-away auto-open counts any focus loss**, including Chrome's side panel and devtools. Returning within 15 s of an "away" auto-open closes it again (a quick glance).

## Self-check design

`HEALTH` lists one check per feature (`launcher`, `track`, `art`, `controls`, `timing`, `queue`, `reorder`, `menu`, `like`, `autoplay`, `audio`). Checks run 8 s after load, on open and every 30 s.

- **When a feature is flagged:** after **two consecutive passive failures**, or immediately when a real action fails (`report(id, false, note)`).
- **Sticky action failures:** they stay flagged until a later action succeeds or the user presses *Check again*. Passive checks alone can't clear them.
- **Gating:** each feature is switched off on its own via `feat(id)`. Everything else keeps working.
- **Signals:** quiet only. A ⚠ toolbar button, a dot on the launcher, one snackbar per session, and a details panel with a pre-filled GitHub issue link.

When adding a feature that touches YT Music's page, add a `HEALTH` entry, gate the UI on `feat(id)`, verify actions after they run and `report()` the result.

## Design decisions (from the owner's feedback, so don't regress these)

- **Material 3 Expressive throughout:** tonal color roles from the cover, shape morphing with spring easing, Google Sans Flex with `ROND` 100, M3-style tooltips (label + state line + shortcut key chip) on every control. No native `title` tooltips inside the overlay.
- **Color:** vivid hues are found per hue slice (24 × 15°), so a small yellow on a grey cover still wins (Material's "source color" behavior). The visualizer spreads up to 5 cover hues from bass to treble. A muted cover with fewer than 3 vivid hues (chroma ≥ .16) gets a second, softer pass (≥ .10) for more distinct hues (e.g. dark olive leaves on a beige-and-red cover).
- **Background decorations are official M3 Expressive shapes:** an 8-leaf Clover and Sunny. Placement follows the layout band: wider than 3:2 (widescreen, and 16:10 / MacBook screens, where the corners below crowded the title and queue) puts the Clover bottom-right and a smaller Sunny top-left around the clock; up to 3:2 (iPad-shaped) they sit bottom-left and top-right, embedded as sampled outlines (`DECO`) that the Android TV app exports from Compose's `MaterialShapes`. Both versions draw the same outlines. Each shape has a soft dark round halo (a radialGradient under the shape's own opacity), so grey shapes still read on a grey cover; it's drawn with the shape, never a live blur (the TV app bakes it with the shape cut out).
- **No made-up colors:** the tertiary role (the small Sunny decoration, `--t`/`--tc`) is a second cover hue only if its *chroma* is ≥ .16 (HSL saturation lies near black: Green Day's black is `rgb(1,3,18)`, which used to turn indigo). Otherwise it's the primary's own hue at half chroma; no Material 60° rotation.
- **The screen opens already in the cover's colors** (as on TV). While closed, `warmColors()` keeps the playing song's palette ready from its small cover; `open()` waits up to 1 s for it if needed and applies it with transitions off. Before any colors are known (or on a timeout) it's neutral grey: the scheme of a flat `[120,120,120]` cover, the same as the TV app's `Scheme.Default`. No purple Material defaults.
- **The color-finder is shared with the Android TV app** (`android-tv/app/.../ui/Palette.kt` on the `android-tv` branch, a straight port of `paletteFrom` / `scheme` / `vizStops`). Change both together, with the same numbers, as a separate commit on each branch (see below).
- **Calm by default.** The control row is `dislike · prev · PLAY · next · like`, centred under the progress bar. Only Play is a filled shape; the others are icon buttons; thumbs are small and dim until active.
- **Highlighting:** only the **Now playing** row is highlighted in the queue. The next-up row looks like every other row.
- **Ambient idle (10 s with the pointer resting on the page, 3 s once it leaves the window or the window loses focus; someone with the pointer on the page is probably reading):** controls, toolbar, Autoplay switch, history, durations and the empty-queue heading fade away; queue rows lose their cards; at the end of the queue the player glides to the true centre.
- **Song change:** letters tumble out and spring in; the background sweeps out from the cover with a **soft** edge; the cover's outline blooms and makes a **half** turn (quadratic-in / quartic-out, starting together with the sweep); the clock and timers roll digit by digit. The light rings that used to ripple out were removed on purpose.
- **Cookie and the beat:** on a beat the scallops get at most 40% shallower (it must always read as a cookie), and the cover's size pulses separately.
- **The queue panel behaves like YT Music's queue:** history + Now playing + Up next form one drag group; list rebuilds use FLIP so nothing jumps. **Up next rests level with the song title's top** (letters aligned; the cover's top when the player is stacked), idle or awake: waking only reveals history above and the rest below, without moving the heading (`queueRest()`; the list gets top padding when history is too short). An earlier version centred the idle rows on the player instead, and it landed in the wrong place for short queues.

## Testing

There's no unit test suite; behavior is checked in a real browser against a stand-in page.

- **`dev/mock/index.html`** imitates every YT Music hook listed above (queue data and drop event, menus with icon types, like status, the Autoplay toggle, `movie_player`). Query params pick the cover, title, selected row and Autoplay; `window.__ignoreDrops = true` simulates a broken reorder, to exercise the self-check.
- **`python3 dev/make_assets.py`** generates the made-up covers, queue thumbnails and a synthetic 104-bpm music loop, and fetches **Google Sans Flex (OFL) from npm** (`@fontsource-variable/google-sans-flex`, the latin "full" file, which has the `ROND` axis). Use this when Google Fonts isn't reachable; the font is git-ignored and never shipped.
- **`python3 dev/shoot.py`** serves the mock page, injects the script with Playwright + Chrome, and writes `docs/*.png` and `docs/demo.gif` (needs ffmpeg).
- For ad-hoc checks, the same pattern works: load the mock page, `add_script_tag` the userscript, click `#ytmnp-launch`, play the `<video>`, then drive and screenshot. Launch Chrome with `--autoplay-policy=no-user-gesture-required`.
- **Before shipping anything that touches YT Music**, confirm the hook on the real site, read-only where possible. For queue edits, move a song and put it back; never remove anything from someone's queue to test.
- `node --check ytmusic-now-playing.user.js` catches syntax errors.

**README images use made-up covers, songs and artists only. Never ship real album art or screenshots of a real queue.**

## Release checklist

1. Bump `@version` in the userscript header.
2. `node --check ytmusic-now-playing.user.js`
3. Check the change on the mock page, and against the live site when it touches YT Music's page.
4. If the UI changed visibly, regenerate the images (`python3 dev/make_assets.py && python3 dev/shoot.py`).
5. Update the README only for user-facing changes (features, shortcuts, FAQ); implementation notes go here.
6. Commit and push to `main`. Installed copies update on Tampermonkey's next check (users can force it with *Check for updates*).
