# YouTube Music: Now Playing Screen

A full-screen **"now playing" display for YouTube Music**, built for a second monitor, an iPad used as an external display, or just a living-room screen saver. It turns the current track's album art into the whole scene: dynamic color, an audio spectrum analyzer, the up-next queue, and big Material 3 Expressive controls that get out of the way when you're not using them.

It's a single [Tampermonkey](https://www.tampermonkey.net/) userscript with no build step, no server and no tracking.

![Demo: the screen changing tracks and switching visualizer modes](docs/demo.gif)

> The album covers, songs and artists in these images are made up for the demo.

---

## Features

**🎨 Color from the album art**
- Picks the vivid hues out of each cover, even small ones on a mostly-grey cover, and builds a full Material-style dark theme from them.
- Buttons, text tints, the progress bar, background shapes and the visualizer all recolor and fade smoothly when the track changes.
- The visualizer spreads up to five cover colors across the spectrum, from bass to treble.

**📊 Spectrum analyzer**
- Real-time analysis of the audio that's playing, with log-spaced bands (32 Hz–16 kHz) like a hardware analyzer.
- **Bars** mode (pill-shaped bars with falling peak dots) or **Wave** mode (a mirrored, glowing waveform). Press `V` to switch, or turn it off.
- The cover pulses gently with the bass.

**✨ Song changes are an event**
- The title's letters tumble away and spring back in one by one as the new title, and the artist and album follow.
- The new cover's colors sweep across the background in a circle that grows outward from the album art.
- The cover's outline briefly blooms into a flower and twirls back, and the clock and timers roll digit by digit, Apple-style.

**🫧 Material 3 Expressive design**
- The album art sits in a slowly rotating scalloped **cookie** shape whose scallops smooth out on each beat, as if the art were pushing outward. Press `S` for **rounded square** or **circle**, and the cover morphs smoothly between shapes.
- **Thumbs up / down** next to the controls stay in sync with YouTube Music, including likes you make anywhere else, like your phone or the player bar. A liked song's button fills in and pops. Note that disliking a song makes YouTube Music skip it, as usual.
- The play button morphs between a rounded square (playing) and a pill (paused), and buttons squish with a springy feel when pressed.
- The **wavy progress bar** ripples while playing and flattens out when paused.
- Set in Google Sans Flex with its rounded style, plus a floating toolbar and segmented up-next list.
- Hover tooltips on the toolbar and player buttons show what each does, its current setting and its keyboard shortcut, and update live as you click.

**🖥️ Made for a second screen**
- The layout adapts to the screen shape: side by side on 16:9, stacked on 4:3 (iPad), and the queue moves to the bottom in portrait.
- After 3 seconds without mouse movement, the screen relaxes into an **ambient mode**. Controls, toolbar and cursor fade away, and the up-next list loses its cards and fades down the list. Move the mouse and everything is interactive again.
- **Auto-open**, like a screen saver, while music is playing and the page is visible:
  - **10 seconds after you switch to another window or app.** Good for a second monitor. If you come back within 15 seconds, it closes itself again, since that was probably just a glance.
  - **After 3 minutes without activity** if you stay on the YouTube Music page.
  - Turn it off with the ⏳ toolbar button or `T` (then it opens only when you ask), or change either delay from the Tampermonkey menu. Note that clicking into the browser's side panel or devtools also counts as switching away.
- **Burn-in protection:** the whole layout drifts by up to ~10 px over many minutes, too slowly to see. That's kinder to OLED screens and to iPads left on for hours.
- One-click fullscreen, a large clock, and a wake lock that stops the display from sleeping while the screen is open.

**🎵 Up next**
- Shows the next tracks from your queue. Click one to play it.
- **Drag to reorder** your own queue, just like YouTube Music's own queue. Already-played songs, the **Now playing** song and upcoming songs form one list, so you can drag anything anywhere, including past or onto the current song. The row lifts, the others spring into each other's spots, the list scrolls near its edges, and everything glides into its new section afterwards.
- Hover a row for quick actions: **Play next** and **Remove from queue**. Already-played songs get Play next too.
- At the end of your queue, the idle screen slides the empty panel away and glides the player to the centre of the screen, then back when you move the mouse.
- Scroll up for **Previously played**, the tracks before the current one, followed by the highlighted **Now playing** row. Click a played song to play it again, or the Now playing row to pause or resume. The panel rests on Up next with the last played track peeking above, and scrolls back there when the screen goes idle.
- An **Autoplay switch** mirrors YouTube Music's own setting, and flipping it here changes it there too (or press `A`).
- An **✨ Autoplay · suggested** divider marks where your own queue ends and YouTube's suggestions begin. When Autoplay is off, suggestions are hidden and the list shows where your queue ends.

| 16:9 monitor, Wave mode | iPad (4:3) | Portrait monitor |
|---|---|---|
| ![Wave mode on a 16:9 monitor](docs/wave.png) | ![Stacked layout on an iPad-shaped screen](docs/ipad.png) | ![Portrait layout with the queue at the bottom](docs/portrait.png) |

![Bars mode on a 16:9 monitor](docs/hero.png)

---

## Install

1. Install the **Tampermonkey** extension for your browser ([Chrome](https://chromewebstore.google.com/detail/tampermonkey/dhdgffkkebhmkfjojejmpbldmpobfkfo), [Firefox](https://addons.mozilla.org/firefox/addon/tampermonkey/), [Edge](https://microsoftedge.microsoft.com/addons/detail/tampermonkey/iikmkjmpaadaobahmlepeloendndfphd)).
   - **Chrome:** go to `chrome://extensions`, open Tampermonkey's **Details**, and turn on **Allow User Scripts**.
2. **[Click here to install the script](https://raw.githubusercontent.com/schultzisaiah/ytmusic-now-playing/main/ytmusic-now-playing.user.js)**. Tampermonkey will show an install page.
3. Open or reload [music.youtube.com](https://music.youtube.com), play something, and click the **monitor icon** in the player bar (or press `\`).

Tampermonkey checks this repo for updates automatically.

---

## Keyboard shortcuts

| Key | Action |
|---|---|
| `\` | Open / close the Now Playing screen |
| `F` or double-click | Fullscreen |
| `Space` / `K` | Play / pause |
| `→` / `N` | Next track |
| `←` / `P` | Previous track |
| `V` | Visualizer: Bars → Wave → Off |
| `S` | Album art shape: Cookie → Rounded → Circle |
| `Q` | Show / hide Up next |
| `+` / `-` | Like / dislike the current song (press again to undo) |
| `A` | Turn Autoplay on / off |
| `T` | Turn auto-open (screen saver) on / off |
| `Esc` | Close |

Your visualizer, shape and queue choices are remembered between visits.

---

## How it works

- **Track info** comes from the browser's media session (the same info your OS media controls show), with YouTube Music's player bar as a backup. The cover is loaded at 1200 px.
- **Timing** uses YouTube Music's own per-track player info, checked against its progress slider. YouTube Music can load the next song into the same audio player before the current one ends, so the player's raw time can cover two songs at once.
- **Colors:** the cover is shrunk to 64×64 pixels and its colorful pixels are sorted into 24 slices of the color wheel. Each slice is scored by how much of the cover it covers and how vivid it is, and up to five distinct hues are kept. The top hue becomes the Material source color, and dark-theme colors are built from it (primary at 80% lightness, containers at 30%, and so on).
- **Audio** goes through a Web Audio `AnalyserNode` (8192-point FFT). The script only taps the audio for analysis and passes it on to your speakers unchanged.
- **UI** is built with plain DOM calls, because YouTube Music enforces Trusted Types, which block `innerHTML`. It uses CSS container queries for the adaptive layout and spring-style easing for the shape animations.

---

## Self-check: when YouTube Music changes

This script depends on parts of YouTube Music's page that Google can change at any time. Instead of breaking loudly, it checks itself:

- About a dozen quick checks (track info, album art, controls, timing, queue, reordering, Remove, like and dislike, Autoplay switch, visualizer audio, open button) run on load, whenever the screen opens, and every 30 seconds. A feature is only flagged after failing twice in a row, or when a real action you take doesn't work.
- A flagged feature is **switched off on its own**, and everything else keeps working. For example, if reordering stops working, dragging is turned off and Play next falls back to YouTube Music's song menu.
- The only signs are a small **⚠ button** in the toolbar, a dot on the player-bar icon, and one gentle message per session. The ⚠ panel lists what's affected, has a **Check again** button, and has a **Report on GitHub** button that opens a pre-filled issue.
- If the player-bar icon's spot disappears, a small floating button appears instead, so the screen can always be opened.
- Tampermonkey menu → **Run self-check** gives the same report at any time.

## Notes & troubleshooting

- **The visualizer says it's unavailable.** Only one extension can tap a page's audio at a time. Turn off other audio visualizers for music.youtube.com, such as *YouTube Musical Spectrum*, and reload.
- **The visualizer is flat right after the screen auto-opens.** Browsers only allow audio analysis after you've clicked or pressed a key on the page, and the script never reroutes audio it isn't allowed to analyse, so your music keeps playing. If you haven't interacted with the page yet, the visualizer starts at your first click or key press.
- **Bars look small.** The analyzer reads the audio after YouTube Music's volume slider. Keep that slider high and use your system volume instead.
- **Something looks off after a YouTube Music update.** YouTube changes its page from time to time. Please [open an issue](https://github.com/schultzisaiah/ytmusic-now-playing/issues) with a screenshot.

This is an unofficial fan project and isn't affiliated with or endorsed by Google or YouTube.

## License

[MIT](LICENSE)
