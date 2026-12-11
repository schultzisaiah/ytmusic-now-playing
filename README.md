<div align="center">

# YouTube Music · Now Playing

**A beautiful, full-screen "now playing" screen for YouTube Music, and for music on YouTube.**<br>
Made for a second monitor, an iPad used as a display, or simply a screen saver that's worth looking at.

[**Install**](#install) · [Features](#what-you-get) · [Shortcuts](#keyboard-shortcuts) · [FAQ](#faq)

![The Now Playing screen changing songs: colors sweep across, the title animates in, the cover's shape spins and morphs](docs/demo.gif)

</div>

YouTube Music's web player is great for browsing and not much to look at while you listen. **Now Playing** turns whatever's playing into the whole scene: the album art takes center stage, its colors flow through everything, a spectrum analyzer dances along the bottom, and your queue sits quietly to the side. Leave it alone for a few seconds and the controls melt away, leaving a calm, living picture of your music.

It's a single userscript. There's nothing to sign up for, no server, and no tracking.

<sub>All album covers, songs and artists in these images are made up.</sub>

## What you get

🎨 **Colors that come from the cover.** Every song repaints the screen in the colors of its album art, from the buttons and the progress bar to the background and the visualizer. It even finds the small pop of yellow on a mostly-grey cover.

📊 **A live spectrum analyzer.** Real-time bars (mono, or left and right channels mirrored from the middle), or a glowing wave, that move with the music, plus a cover that gently pulses on the beat.

✨ **Every song change is a little moment.** The new colors sweep out from the cover, the title's letters tumble out and spring back in, the cover's scalloped outline blooms and spins, and the clock and timers roll digit by digit.

🫧 **Material 3 Expressive design.** The album art sits in a slowly turning "cookie" shape, controls squish and morph when you press them, the progress bar ripples while music plays, and everything is set in Google's rounded Google Sans Flex.

🎵 **Your queue, fully editable.** See what's up next and what's already played, drag songs into any order, hit Play next or Remove on any song, and see exactly where your own queue ends and YouTube's Autoplay suggestions begin.

👍 **Likes, Autoplay and controls** stay in sync with YouTube Music, including likes you make on your phone.

▶️ **Works on YouTube too.** Play a music video or a Mix on youtube.com and open Now Playing from the player's controls. Behind a music video it finds the actual song, artist, album and square album cover; your playlist or Mix becomes the queue; and it steps aside while an ad plays, so you can skip it.

🖥️ **Built to be left on.** It can open by itself when you switch to another window, fades into an uncluttered ambient view when you're not touching it, keeps your display awake, and shifts the layout imperceptibly over time to protect screens from burn-in.

📐 **Fits any screen.** Widescreen monitors, iPads (4:3), portrait monitors and narrow browser windows each get their own layout.

<table>
  <tr>
    <td width="50%"><img src="docs/hero.png" alt="Widescreen layout with the bars visualizer, cookie-shaped album art and the up-next queue"></td>
    <td width="50%"><img src="docs/wave.png" alt="Widescreen layout with the wave visualizer and a rounded-square album cover"></td>
  </tr>
  <tr>
    <td><img src="docs/ipad.png" alt="iPad layout with the cover stacked above the title and controls, queue on the right"></td>
    <td align="center"><img src="docs/portrait.png" alt="Portrait monitor layout with the queue along the bottom" width="62%"></td>
  </tr>
</table>

## Install

1. **Get Tampermonkey** for [Chrome](https://chromewebstore.google.com/detail/tampermonkey/dhdgffkkebhmkfjojejmpbldmpobfkfo), [Edge](https://microsoftedge.microsoft.com/addons/detail/tampermonkey/iikmkjmpaadaobahmlepeloendndfphd) or [Firefox](https://addons.mozilla.org/firefox/addon/tampermonkey/).
   On Chrome, open `chrome://extensions`, click **Details** under Tampermonkey and turn on **Allow User Scripts**.
2. **[Install Now Playing →](https://raw.githubusercontent.com/schultzisaiah/ytmusic-now-playing/main/ytmusic-now-playing.user.js)** and click **Install** on the page that opens.
3. **Open [music.youtube.com](https://music.youtube.com)**, play something, and click the new **monitor icon** in the player bar, or press <kbd>&#92;</kbd>.
   On [youtube.com](https://www.youtube.com), the monitor icon is in the video player's controls, next to fullscreen.

Updates arrive automatically through Tampermonkey.

## Using it

Move the mouse to bring up the controls; leave it still for a few seconds and the screen drifts back into its ambient view. Hover any button to see what it does, what it's set to, and its keyboard shortcut.

**It can open by itself.** While music is playing, Now Playing appears 10 seconds after you switch to another window (if you come right back, it steps aside again), or after 3 minutes without activity on the YouTube Music page. Turn this off with the ⏳ button or <kbd>T</kbd>. Both delays can be changed from the Tampermonkey menu. On youtube.com it only opens by itself for music, and not while you're sitting watching a music video.

**Editing the queue.** Drag any of your songs, played or upcoming, to reorder them. Hover a song for **Play next** and **Remove**. Scroll up in the panel to see what's already played. (Editing is for YouTube Music; on youtube.com the queue is there to see and play from.)

### Keyboard shortcuts

| Key | Action | | Key | Action |
|:---:|---|---|:---:|---|
| <kbd>&#92;</kbd> | Open / close | | <kbd>V</kbd> | Visualizer: bars → stereo bars → wave → off |
| <kbd>Space</kbd> | Play / pause | | <kbd>S</kbd> | Cover shape: cookie → rounded → circle |
| <kbd>←</kbd> <kbd>→</kbd> | Previous / next song | | <kbd>Q</kbd> | Show / hide the queue |
| <kbd>+</kbd> <kbd>-</kbd> | Like / dislike | | <kbd>A</kbd> | Autoplay on / off |
| <kbd>F</kbd> | Fullscreen (or double-click) | | <kbd>T</kbd> | Auto-open on / off |
| <kbd>Esc</kbd> | Close | | | |

Your choices are remembered between visits.

## FAQ

**The visualizer is flat.**
Browsers only let a page analyze audio after you've clicked or pressed a key on it, so if Now Playing opened by itself, the visualizer wakes up at your first click. If it says the visualizer is unavailable, another extension is already using the audio (for example *YouTube Musical Spectrum*). Turn that one off for YouTube Music and reload.

**The bars look small.**
The visualizer listens after YouTube Music's own volume slider. Keep that slider up and use your computer's volume instead.

**What's the ⚠ button?**
YouTube changes its website from time to time. Now Playing checks itself as it runs, and if a change breaks one of its features, it quietly switches just that feature off and shows the ⚠ button. Click it to see what's affected, and use **Report on GitHub** to send a pre-filled report. Everything else keeps working.

**Does it collect anything?**
No. Everything happens in your browser. The only things it downloads are your songs' cover images (to pick colors) and the Google Sans Flex font.

**Will it work in my browser?**
Desktop Chrome and Edge are the main targets. It should also work in other browsers that run Tampermonkey.

## Contributing

Bug reports and ideas are welcome. [Open an issue](https://github.com/schultzisaiah/ytmusic-now-playing/issues), ideally with a screenshot or the ⚠ panel's report. Working on the code? Start with [CLAUDE.md](CLAUDE.md), which covers how the script hooks into YouTube Music, its known gotchas, the design decisions behind it, and how to test and regenerate these screenshots.

---

<sub>Now Playing is an unofficial fan project and isn't affiliated with or endorsed by Google or YouTube. Released under the [MIT License](LICENSE).</sub>
