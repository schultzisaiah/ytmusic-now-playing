<p align="center">
  <img src="android-tv/docs/banner.svg" width="480" alt="Playwall">
</p>

<h3 align="center">Your music, on the wall.</h3>

<p align="center">
  A living now-playing screen for Google TV. When the music's on and the remote's down,<br>
  your TV turns into a slowly breathing poster of what you're listening to.
</p>

<p align="center">
  <img src="android-tv/docs/screen.png" alt="Playwall showing a song: the cover in a slowly turning shape, the title and artist, a wavy progress bar, the queue, and a visualizer along the bottom, all colored from the cover">
</p>

## What it does

You put on an album with YouTube Music on your TV, set the remote down, and the screen just sits on a video player. Playwall fixes that. After a few seconds without a remote press, it fades in on top of YouTube (which keeps playing underneath) and gives the room something worth looking at:

- **Colors from the cover.** Every song repaints the whole screen, background to buttons, from its album art.
- **The cover, alive.** It turns slowly, pulses with the beat, and blooms into a flower when the song changes. Pick a scalloped cookie, a rounded square, a circle, or a new shape every song.
- **A visualizer** that listens to what's actually playing, in the cover's colors.
- **Up next.** The rest of the queue glides past on the right, when the player shares it.
- **A QR code for the song**, so anyone on the sofa can open it on their phone.
- **Made for the sofa.** Big, readable type, and it creeps a few pixels every few minutes so nothing burns into your screen.

It gets out of the way when it should: it never opens over a video you're watching (podcasts included), Back closes it for the rest of the song, and if you pause and walk away, it closes so your TV can sleep.

## Using it

Playwall opens by itself, so mostly you just play music. While it's showing:

| Remote | |
|---|---|
| **OK** | Play / pause |
| **◀ ▶** | Previous / next song |
| **▲** | Like (when the player supports it) |
| **Back** | Close it, for the rest of this song |
| **Home**, and buttons like Settings or an app's | Close it and do what that button normally does |

Volume and media keys work as usual.

Open **Playwall** from your apps to change how it looks, with a live preview that takes on the colors of what's playing:

<p align="center">
  <img src="android-tv/docs/settings.png" width="720" alt="Playwall's settings: a live preview of the screen next to the settings list">
</p>

- **Open by itself**, and how long to wait: 8 s, 15 s, 30 s or 1 min without a remote press
- **Cover shape:** cookie, rounded, circle, or a new one every song
- **Visualizer** on or off
- **Song QR code** on or off
- **Full screen:** the real thing, right now

## Install

Playwall isn't in the Play Store (yet); you install it yourself. It takes about five minutes and you only do it once.

**You'll need** a Google TV or Android TV device on Android 12 or newer. It's made for and tested on the **Google TV Streamer**. It works with **YouTube Music**, which on TV plays inside the YouTube app, and with other music apps that tell Android what's playing.

### On the TV, with Downloader

1. **Turn on developer mode:** Settings › System › About, then click **Android TV OS build** seven times, until it says you're a developer.
2. **Get Downloader:** install **Downloader by AFTVnews** from the Play Store.
3. **Let Downloader install apps:** Settings › Apps › Security & restrictions › Unknown sources, and switch on **Downloader**.
4. **Download Playwall:** open Downloader and enter
   ```
   https://github.com/schultzisaiah/ytmusic-now-playing/releases/latest/download/playwall.apk
   ```
   then choose **Install** when it finishes.

### Or from a computer, with adb

Turn on developer mode as above, then **Wireless debugging** under Settings › System › Developer options, and pair your computer with it. Download `playwall.apk` from the [latest release](https://github.com/schultzisaiah/ytmusic-now-playing/releases/latest), then:

```sh
adb connect <the TV's IP address:port>
adb install -r -g playwall.apk
```

### Set it up

Open **Playwall** from your apps. It walks you through two switches in your TV's settings. Until both are on, it shows a **Set up** row for each, which takes you straight there:

1. **Notification access** (Settings › Privacy › Special app access › Notification access › Playwall). This is how Android lets an app see what's playing.
2. **The overlay** (Settings › System › Accessibility › Playwall). This lets Playwall notice when you've put the remote down, and show itself on top of YouTube without stopping the music.

When it asks to **record audio**, allow it for the visualizer. It only hears the levels of the sound the TV is already playing, never a microphone.

That's it. Put on some music and set the remote down.

**Updating:** install the new `playwall.apk` the same way. Your settings stay.

## Privacy

Everything happens on your TV. Playwall has no accounts, no ads and no analytics.

- **Remote presses** are only used to tell when you've stopped using the remote, and to control the screen while it's showing.
- **Before it opens,** it takes a few tiny screenshots, so it never covers a video you're watching. They're checked on the TV and thrown away, never stored or sent.
- **Album covers:** YouTube only shares a cropped thumbnail, so Playwall looks up the full cover on Apple's iTunes Search. That sends the artist and album (or title) of each new song to Apple.
- **The visualizer** reads the levels of what's playing. Nothing is recorded.

## Also for your computer

Playwall started as a [userscript for YouTube Music in the browser](https://github.com/schultzisaiah/ytmusic-now-playing) (on the `main` branch): the same screen, for a monitor or a second screen.

## For developers

Building, the modules and what the Google TV Streamer taught us: [`android-tv/README.md`](android-tv/README.md).

---

Playwall is a personal project and isn't affiliated with or endorsed by Google, YouTube or Apple. [MIT License](LICENSE).
