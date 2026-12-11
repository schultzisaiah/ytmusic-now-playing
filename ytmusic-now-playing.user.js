// ==UserScript==
// @name         YT Music: Now Playing Screen (Material Expressive)
// @namespace    ytm-now-playing
// @author       schultzisaiah
// @homepageURL  https://github.com/schultzisaiah/ytmusic-now-playing
// @supportURL   https://github.com/schultzisaiah/ytmusic-now-playing/issues
// @downloadURL  https://raw.githubusercontent.com/schultzisaiah/ytmusic-now-playing/main/ytmusic-now-playing.user.js
// @updateURL    https://raw.githubusercontent.com/schultzisaiah/ytmusic-now-playing/main/ytmusic-now-playing.user.js
// @license      MIT
// @version      3.12.0
// @description  A full-screen, album-art-driven "now playing" screen for YouTube Music (and music on YouTube) in a Material 3 Expressive style: dynamic color from the cover, shape-morphing controls, wavy progress, spectrum analyzer and up-next queue. Press \ or click the monitor icon in the player bar.
// @match        https://music.youtube.com/*
// @match        https://www.youtube.com/*
// @grant        GM_xmlhttpRequest
// @grant        unsafeWindow
// @grant        GM_registerMenuCommand
// @connect      googleusercontent.com
// @connect      lh3.googleusercontent.com
// @connect      yt3.googleusercontent.com
// @connect      ytimg.com
// @connect      i.ytimg.com
// @run-at       document-idle
// @noframes
// ==/UserScript==

(function () {
  'use strict';
  if (window.__ytmnpLoaded) return;
  window.__ytmnpLoaded = true;

  const W = typeof unsafeWindow !== 'undefined' ? unsafeWindow : window;
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
  const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  const txt = (root, sel) => { const e = root && root.querySelector(sel); return e ? e.textContent.trim() : ''; };
  const TAU = Math.PI * 2;
  /* The same screen runs on music.youtube.com and on youtube.com (for whatever plays in the watch player,
     music videos especially). YouTube-specific hooks are in the "youtube.com" section. */
  const YT = location.hostname === 'www.youtube.com'; // anything else (incl. the dev mock page) is YT Music
  const APP = YT ? 'YouTube' : 'YouTube Music';

  /* ------------------------------------------------------------ prefs */
  const PREF_KEY = 'ytmnp:prefs';
  const MODES = [['bars', 'Bars'], ['stereo', 'Stereo bars'], ['wave', 'Wave'], ['off', 'Off']];
  const SHAPES = [['cookie', 'Cookie'], ['rounded', 'Rounded'], ['circle', 'Circle']];
  const prefs = { mode: 'bars', shape: 'cookie', queue: true, idleMs: 3000, idleHoverMs: 10000, autoOpen: true, autoMin: 3, awaySec: 10 };
  try { Object.assign(prefs, JSON.parse(localStorage.getItem(PREF_KEY) || '{}')); } catch (e) { /* ignore */ }
  const savePrefs = () => { try { localStorage.setItem(PREF_KEY, JSON.stringify(prefs)); } catch (e) { /* ignore */ } };

  /* ------------------------------------------------------------ shapes */
  const toPolygon = (pts) => 'polygon(' + pts.map((p) => (p[0] * 100).toFixed(2) + '% ' + (p[1] * 100).toFixed(2) + '%').join(',') + ')';

  /* ------------------------------------------------------------ icons (no innerHTML: YT Music enforces Trusted Types) */
  const NS = 'http://www.w3.org/2000/svg';
  const ICONS = {
    play: 'M8 5.14v13.72a1 1 0 0 0 1.52.85l10.6-6.86a1 1 0 0 0 0-1.7L9.52 4.29A1 1 0 0 0 8 5.14z',
    pause: 'M7 5h3a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zm7 0h3a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-3a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z',
    prev: 'M7 6a1 1 0 0 1 1 1v10a1 1 0 0 1-2 0V7a1 1 0 0 1 1-1zm3.6 6.82 7.83 5.2A1 1 0 0 0 20 17.2V6.8a1 1 0 0 0-1.57-.82l-7.83 5.2a1 1 0 0 0 0 1.64z',
    next: 'M17 6a1 1 0 0 1 1 1v10a1 1 0 0 1-2 0V7a1 1 0 0 1 1-1zm-3.6 6.82-7.83 5.2A1 1 0 0 1 4 17.2V6.8a1 1 0 0 1 1.57-.82l7.83 5.2a1 1 0 0 1 0 1.64z',
    close: 'M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z',
    fs: 'M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z',
    fsExit: 'M5 16h3v3h2v-5H5v2zm3-8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z',
    queue: 'M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z',
    viz: 'M10 20h4V4h-4v16zm-6 0h4v-8H4v8zM16 9v11h4V9h-4z',
    shape: 'M12 2l-5.5 9h11L12 2zm5.5 11a4.5 4.5 0 1 0 0 9 4.5 4.5 0 0 0 0-9zM3 13.5h8v8H3v-8z',
    likeOn: 'M1 21h4V9H1v12zm22-11c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.59 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2z',
    likeOff: 'M9 21h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.58 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2zM9 9l4.34-4.34L12 10h9v2l-3 7H9V9zM1 9h4v12H1z',
    dislikeOn: 'M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5c0-1.1-.9-2-2-2zm4 0v12h4V3h-4z',
    dislikeOff: 'M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5c0-1.1-.9-2-2-2zm0 12-4.34 4.34L12 14H3v-2l3-7h9v10zm4-12h4v12h-4z',
    drag: 'M11 18c0 1.1-.9 2-2 2s-2-.9-2-2 .9-2 2-2 2 .9 2 2zm-2-8c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0-6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm6 4c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z',
    playNext: 'M3 6h12v2H3zm0 4h12v2H3zm0 4h8v2H3zm11 0v6l5-3z',
    remove: 'M7 11v2h10v-2H7zm5-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z',
    warn: 'M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z',
    ok: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z',
    history: 'M13 3a9 9 0 0 0-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42A8.954 8.954 0 0 0 13 21a9 9 0 0 0 0-18zm-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8H12z',
    timer: 'M6 2v6h.01L6 8.01 10 12l-4 4 .01.01H6V22h12v-5.99h-.01L18 16l-4-4 4-3.99-.01-.01H18V2H6zm10 14.5V20H8v-3.5l4-4 4 4zm-4-5-4-4V4h8v3.5l-4 4z',
    check: 'M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z',
    sparkle: 'M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z',
    screen: 'M21 2H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h7v2H8v2h8v-2h-2v-2h7c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 14H3V4h18v12z',
  };
  function icon(name) {
    const s = document.createElementNS(NS, 'svg');
    s.setAttribute('viewBox', '0 0 24 24');
    const p = document.createElementNS(NS, 'path');
    p.setAttribute('d', ICONS[name]);
    s.append(p);
    return s;
  }
  const setIcon = (btn, name) => btn.querySelector('path').setAttribute('d', ICONS[name]);
  /* The two background decorations are official Material 3 Expressive shapes (Compose's
     MaterialShapes.Clover8Leaf and Sunny), as outlines sampled in a 0-100 box. The
     Android TV app draws the same ones; regenerate both together (see android-tv/README.md). */
  const DECO = {
    clover8: [50,7.1,51,6.6,52,6.1,53.2,5.5,54.5,4.9,55.8,4.5,57.1,4.2,58.4,3.9,59.7,3.8,61,3.7,62.3,3.7,63.6,3.9,64.9,4.1,66.1,4.3,67.3,4.7,68.5,5.1,69.7,5.7,70.8,6.3,71.9,6.9,73,7.7,74,8.5,74.9,9.4,75.8,10.3,76.6,11.3,77.4,12.4,78.1,13.6,78.7,14.8,79.2,16,79.7,17.3,80,18.6,80.3,19.7,81.4,20,82.5,20.4,83.8,20.8,85.1,21.3,86.3,21.9,87.4,22.6,88.5,23.4,89.6,24.2,90.5,25.1,91.4,26,92.2,27,93,28,93.7,29.1,94.3,30.2,94.8,31.4,95.3,32.6,95.7,33.8,96,35.1,96.2,36.3,96.3,37.6,96.3,38.9,96.3,40.2,96.2,41.5,95.9,42.8,95.6,44.1,95.2,45.4,94.7,46.6,94.1,47.9,93.5,49,92.9,50,93.4,51,93.9,52,94.5,53.2,95.1,54.5,95.5,55.8,95.9,57.1,96.1,58.4,96.2,59.7,96.3,61,96.3,62.3,96.2,63.6,95.9,64.9,95.7,66.1,95.3,67.3,94.8,68.5,94.3,69.7,93.7,70.8,93.1,71.9,92.3,73,91.5,74,90.6,74.9,89.7,75.8,88.7,76.6,87.6,77.4,86.5,78.1,85.2,78.7,84,79.2,82.7,79.7,81.4,80,80.3,80.3,80,81.4,79.6,82.5,79.2,83.8,78.7,85.1,78.1,86.3,77.4,87.4,76.6,88.5,75.8,89.6,75,90.5,74,91.4,73,92.2,72,93,70.9,93.7,69.8,94.3,68.6,94.8,67.4,95.3,66.2,95.7,64.9,96,63.7,96.2,62.4,96.3,61.1,96.3,59.8,96.3,58.5,96.2,57.2,95.9,55.9,95.6,54.6,95.2,53.4,94.7,52.1,94.1,51,93.5,50,92.9,49,93.4,48,93.9,46.8,94.5,45.5,95.1,44.2,95.5,42.9,95.9,41.6,96.1,40.3,96.2,39,96.3,37.7,96.3,36.4,96.2,35.1,95.9,33.9,95.7,32.7,95.3,31.5,94.8,30.3,94.3,29.2,93.7,28.1,93.1,27,92.3,26,91.5,25.1,90.6,24.2,89.7,23.4,88.7,22.6,87.6,21.9,86.5,21.3,85.2,20.8,84,20.3,82.7,20,81.4,19.7,80.3,18.6,80,17.5,79.6,16.2,79.2,14.9,78.7,13.7,78.1,12.6,77.4,11.5,76.6,10.4,75.8,9.5,75,8.6,74,7.8,73,7,72,6.3,70.9,5.7,69.8,5.2,68.6,4.7,67.4,4.3,66.2,4,64.9,3.8,63.7,3.7,62.4,3.7,61.1,3.7,59.8,3.8,58.5,4.1,57.2,4.4,55.9,4.8,54.6,5.3,53.4,5.9,52.1,6.6,51,7.1,50,6.6,49,6.1,48,5.5,46.8,4.9,45.5,4.5,44.2,4.2,42.9,3.9,41.6,3.8,40.3,3.7,39,3.7,37.7,3.9,36.4,4.1,35.1,4.3,33.9,4.7,32.7,5.1,31.5,5.7,30.3,6.3,29.2,6.9,28.1,7.7,27,8.5,26,9.4,25.1,10.3,24.2,11.3,23.4,12.4,22.6,13.6,21.9,14.8,21.3,16,20.8,17.3,20.3,18.6,20,19.7,19.7,20,18.6,20.4,17.5,20.8,16.2,21.3,14.9,21.9,13.7,22.6,12.6,23.4,11.5,24.2,10.4,25.1,9.5,26,8.6,27,7.8,28,7,29.1,6.3,30.2,5.7,31.4,5.2,32.6,4.7,33.8,4.3,35.1,4,36.3,3.8,37.6,3.7,38.9,3.7,40.2,3.7,41.5,3.8,42.8,4.1,44.1,4.4,45.4,4.8,46.6,5.3,47.9,5.9,49,6.6],
    sunny: [99.7,50,99.6,51.3,99.3,52.5,98.7,53.7,98,54.8,97.2,55.8,96.3,56.8,95.5,57.8,94.7,58.7,93.8,59.7,93,60.7,92.2,61.7,91.4,62.6,90.5,63.6,89.7,64.6,89.1,65.8,88.6,67,88.4,68.2,88.3,69.5,88.2,70.8,88.1,72.1,88,73.4,87.9,74.6,87.8,75.9,87.7,77.2,87.6,78.4,87.5,79.7,87.3,81.1,86.9,82.4,86.2,83.7,85.4,84.7,84.4,85.6,83.2,86.4,81.9,86.9,80.5,87.2,79.2,87.3,78,87.4,76.7,87.5,75.4,87.6,74.2,87.7,72.9,87.8,71.6,87.9,70.3,88,69,88.1,67.8,88.2,66.5,88.6,65.4,89.1,64.3,89.9,63.3,90.7,62.4,91.6,61.4,92.4,60.4,93.2,59.4,94,58.5,94.9,57.5,95.7,56.5,96.5,55.5,97.4,54.4,98.2,53.2,98.8,51.8,99.2,50.5,99.4,49.1,99.3,47.8,99,46.5,98.4,45.4,97.6,44.4,96.8,43.4,95.9,42.4,95.1,41.4,94.3,40.5,93.4,39.5,92.6,38.5,91.8,37.5,91,36.6,90.1,35.5,89.3,34.4,88.7,33.2,88.3,31.9,88.1,30.6,88,29.3,87.9,28.1,87.8,26.8,87.7,25.5,87.6,24.2,87.5,23,87.4,21.7,87.3,20.4,87.2,19,87,17.7,86.5,16.5,85.9,15.4,85,14.6,83.9,13.9,82.8,13.4,81.5,13.1,80,13,78.8,12.9,77.5,12.8,76.2,12.7,75,12.6,73.7,12.5,72.4,12.4,71.1,12.3,69.8,12.2,68.6,12,67.3,11.7,66.1,11.1,64.9,10.3,63.9,9.5,62.9,8.6,61.9,7.8,60.9,7,60,6.2,59,5.3,58,4.5,57,3.7,56.1,2.8,55.1,2,53.9,1.4,52.7,1.1,51.4,0.9,50,1.1,48.6,1.4,47.3,2,46.1,2.8,44.9,3.7,43.9,4.5,43,5.3,42,6.2,41,7,40,7.8,39.1,8.6,38.1,9.5,37.1,10.3,36.1,11.1,35.1,11.7,33.9,12,32.7,12.2,31.4,12.3,30.1,12.4,28.9,12.5,27.6,12.6,26.3,12.7,25.1,12.8,23.8,12.9,22.5,13,21.2,13.1,20,13.4,18.5,13.9,17.2,14.6,16.1,15.4,15,16.5,14.1,17.7,13.5,19,13,20.4,12.8,21.7,12.7,23,12.6,24.2,12.5,25.5,12.4,26.8,12.3,28.1,12.2,29.3,12.1,30.6,12,31.9,11.9,33.2,11.7,34.4,11.3,35.5,10.7,36.6,9.9,37.5,9,38.5,8.2,39.5,7.4,40.5,6.6,41.4,5.7,42.4,4.9,43.4,4.1,44.4,3.2,45.4,2.4,46.5,1.6,47.8,1,49.1,0.7,50.5,0.6,51.8,0.8,53.2,1.2,54.4,1.8,55.5,2.6,56.5,3.5,57.5,4.3,58.5,5.1,59.4,5.9,60.4,6.8,61.4,7.6,62.4,8.4,63.3,9.3,64.3,10.1,65.4,10.8,66.5,11.4,67.8,11.8,69,11.9,70.3,12,71.6,12.1,72.9,12.2,74.2,12.3,75.4,12.4,76.7,12.5,78,12.6,79.2,12.7,80.5,12.8,81.9,13.1,83.2,13.6,84.4,14.4,85.4,15.3,86.2,16.4,86.9,17.6,87.3,18.9,87.5,20.3,87.6,21.6,87.7,22.8,87.8,24.1,87.9,25.4,88,26.7,88.1,27.9,88.2,29.2,88.3,30.5,88.4,31.8,88.6,33,89.1,34.2,89.7,35.4,90.5,36.4,91.4,37.4,92.2,38.3,93,39.3,93.8,40.3,94.7,41.3,95.5,42.2,96.3,43.2,97.2,44.2,98,45.2,98.7,46.3,99.3,47.5,99.6,48.7],
  };
  function shapeSvg(cls, flat) {
    const s = document.createElementNS(NS, 'svg');
    s.setAttribute('viewBox', '0 0 100 100');
    s.setAttribute('class', cls);
    const p = document.createElementNS(NS, 'path');
    let d = '';
    for (let i = 0; i < flat.length; i += 2) d += (i ? 'L' : 'M') + flat[i] + ' ' + flat[i + 1];
    p.setAttribute('d', d + 'Z');
    if (/np-deco/.test(cls)) {
      // A soft dark halo behind the shape, so it still reads when its color is close to the background's (a grey
      // cover: grey shapes on grey). Round, so spinning with the shape changes nothing; drawn once with the shape,
      // no live blur. Under the shape's own opacity it's only a faint shading on colorful backgrounds.
      const id = 'ytmnp-halo-' + cls.slice(-1), g = document.createElementNS(NS, 'radialGradient');
      g.setAttribute('id', id);
      for (const [o, a] of [[0, 'var(--halo)'], [0.62, 'var(--halo)'], [0.8, 'calc(var(--halo) * .45)'], [1, '0']]) {
        const st = document.createElementNS(NS, 'stop');
        st.setAttribute('offset', String(o)); st.style.stopColor = '#000'; st.style.stopOpacity = a;
        g.append(st);
      }
      const c = document.createElementNS(NS, 'circle');
      c.setAttribute('cx', '50'); c.setAttribute('cy', '50'); c.setAttribute('r', '66'); c.setAttribute('fill', `url(#${id})`);
      const defs = document.createElementNS(NS, 'defs'); defs.append(g);
      s.append(defs, c);
    }
    s.append(p);
    return s;
  }

  function h(tag, props, ...kids) {
    const el = document.createElement(tag);
    if (props) for (const [k, v] of Object.entries(props)) {
      if (v == null) continue;
      if (k === 'class') el.className = v;
      else if (k === 'text') el.textContent = v;
      else if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
      else el.setAttribute(k, v);
    }
    for (const kid of kids.flat()) if (kid != null) el.append(kid);
    return el;
  }
  const btn = (ic, title, fn, cls) =>
    h('button', { class: 'np-btn' + (cls ? ' ' + cls : ''), title, 'aria-label': title, onclick: (e) => { e.stopPropagation(); fn(); poke(); } }, icon(ic));

  /* ------------------------------------------------------------ styles */
  const ROLES = ['p', 'on-p', 'pc', 'on-pc', 'sc', 'on-sc', 't', 'tc', 'on-tc', 's', 's1', 's2', 's3', 'on-s', 'on-sv', 'out', 'inv', 'on-inv'];
  // Before a cover's colors are known: the flat grey the TV app starts from (Scheme.Default, the scheme of a
  // plain grey cover), so nothing flashes a stray accent color.
  const NEUTRAL_PAL = { accents: [], dominant: [[120, 120, 120]] };
  const NEUTRAL = scheme(NEUTRAL_PAL.dominant);
  const ROLE_INIT = Object.fromEntries(ROLES.map((r) => [r, '#' + NEUTRAL[r].map((x) => Math.round(x).toString(16).padStart(2, '0')).join('')]));
  const PROPS = ROLES.map((r) => `@property --${r}{syntax:'<color>';inherits:true;initial-value:${ROLE_INIT[r]}}`).join('\n');
  const COLOR_TRANSITIONS = ROLES.map((r) => `--${r} 1.4s ease`).join(',');
  const SPRING = 'linear(0,0.009,0.035 2.1%,0.141 4.4%,0.723 12.9%,0.938 16.7%,1.017 19.4%,1.067,1.099 24.3%,1.108 26%,1.104,1.086 30.3%,1.004 38.7%,0.987 42.1%,0.983 45%,0.989 50.8%,1.001 61.8%,1.004 69.2%,1)';
  const SPRING_SOFT = 'linear(0,0.034 1.9%,0.136 4%,0.494 9.9%,0.792 16.3%,0.906 20.3%,0.981 25.1%,1.02 30.6%,1.03 35.4%,1.025 42%,1.005 58%,1)';

  const CSS = `
${PROPS}
#ytmnp{position:fixed;inset:0;z-index:2147483000;background:var(--s);color:var(--on-s);overflow:hidden;
  font-family:"Google Sans Flex","Google Sans","YouTube Sans","Roboto",system-ui,sans-serif;-webkit-font-smoothing:antialiased;
  font-variation-settings:"ROND" 100;
  --spring:${SPRING};--spring-soft:${SPRING_SOFT};--qw:clamp(300px,27vw,420px);
  opacity:0;visibility:hidden;transition:opacity .6s ease,visibility 0s linear .6s,${COLOR_TRANSITIONS}}
#ytmnp.np-open{opacity:1;visibility:visible;transition:opacity .6s ease,${COLOR_TRANSITIONS}}
#ytmnp *{box-sizing:border-box}
#ytmnp.np-idle,#ytmnp.np-idle *{cursor:none!important}
#ytmnp button{font:inherit}

/* ---- background: blurred cover, tonal tint, floating Material shapes */
#ytmnp .np-bg{position:absolute;inset:-12%;animation:ytmnp-drift 60s ease-in-out infinite alternate}
#ytmnp .np-bg img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;opacity:0;transition:opacity 2s ease}
/* the cover arrives already blurred (blurredBg); a live blur only if that wasn't possible */
#ytmnp .np-bg img.np-live{filter:blur(90px) saturate(1.4) brightness(.55)}
#ytmnp .np-bg img.on{opacity:1}
@keyframes ytmnp-drift{0%{transform:scale(1) rotate(0)}50%{transform:scale(1.15) rotate(4deg) translate(-2%,1%)}100%{transform:scale(1.06) rotate(-3deg) translate(2%,-1%)}}
#ytmnp .np-tint{position:absolute;inset:0;background:var(--s);opacity:.5}
#ytmnp .np-deco{position:absolute;pointer-events:none;overflow:visible;--halo:.5}
#ytmnp .np-deco path{transition:fill 1.4s ease}
#ytmnp .np-deco.a{width:95vh;height:95vh;left:-30vh;bottom:-42vh;opacity:.42;animation:ytmnp-spin 150s linear infinite}
#ytmnp .np-deco.a path{fill:var(--pc)}
#ytmnp .np-deco.b{width:62vh;height:62vh;right:-16vh;top:-24vh;opacity:.32;animation:ytmnp-spin 200s linear infinite reverse}
#ytmnp .np-deco.b path{fill:var(--tc)}
/* wider than 3:2 (widescreen with the cover left, and 16:10 / MacBook screens): the Clover balances the player from the
   bottom-right and a smaller Sunny frames the clock in the top-left, clear of the cover. Up to 3:2 keeps the corners above. */
@media (min-aspect-ratio:1501/1000){#ytmnp .np-deco.a{left:auto;right:-30vh}#ytmnp .np-deco.b{right:auto;left:-12vh;top:-17vh;width:44vh;height:44vh}}
@keyframes ytmnp-spin{to{transform:rotate(360deg)}}
#ytmnp .np-shade{position:absolute;inset:0;pointer-events:none;background:linear-gradient(to top,rgba(0,0,0,.45),rgba(0,0,0,0) 40%)}

#ytmnp .np-viz{position:absolute;left:-16px;bottom:-12px;width:calc(100% + 32px);height:calc(34vh + 12px);pointer-events:none;opacity:.92;translate:var(--bx,0) var(--by,0);transition:translate 20s linear;
  -webkit-mask-image:linear-gradient(to top,#000 35%,transparent);mask-image:linear-gradient(to top,#000 35%,transparent)}

/* ---- stage */
#ytmnp .np-stage{position:absolute;inset:0;padding:7vh 5vw 9vh;container:stage/size;translate:var(--bx,0) var(--by,0);transition:padding .8s var(--spring-soft),translate 20s linear}
#ytmnp.np-with-queue .np-stage{padding-right:calc(var(--qw) + 4vw)}
#ytmnp .np-center{width:100%;height:100%;display:flex;align-items:center;justify-content:center;gap:5cqw;transition:transform 1.2s cubic-bezier(.3,.7,.2,1)}

#ytmnp .np-art{position:relative;flex:0 0 auto;width:min(66cqh,44cqw);aspect-ratio:1/1;will-change:transform}
#ytmnp .np-glow{position:absolute;inset:6%;border-radius:50%;background:var(--p);filter:blur(80px);opacity:.38}
#ytmnp .np-shadow{position:absolute;inset:0;filter:drop-shadow(0 34px 50px rgba(0,0,0,.55))}
#ytmnp .np-frame{position:absolute;inset:0;overflow:hidden;background:var(--s2);transition:filter .8s ease}
#ytmnp .np-frame img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;opacity:0;transition:opacity 1s ease}
#ytmnp .np-frame img.on{opacity:1}
#ytmnp.np-paused .np-frame{filter:saturate(.55) brightness(.78)}
#ytmnp .np-art.np-swap .np-shadow{animation:ytmnp-pop .9s var(--spring) both}
@keyframes ytmnp-pop{from{transform:scale(.86)}to{transform:scale(1)}}

/* ---- text */
#ytmnp .np-meta{flex:1 1 auto;min-width:0;max-width:52cqw;display:flex;flex-direction:column;align-items:flex-start;gap:1.4vh;position:relative}
#ytmnp .np-title{font-size:min(5.4cqw,8.6cqh);line-height:1.04;font-weight:750;letter-spacing:-.02em;margin:.4vh 0 0;width:100%;
  font-variation-settings:"ROND" 100,"wdth" 100;
  display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden;text-wrap:balance;padding-bottom:.06em}
#ytmnp .np-title[data-len=s]{font-size:min(8.5cqw,14cqh)}
#ytmnp .np-title[data-len=m]{font-size:min(6.8cqw,11cqh)}
#ytmnp .np-title[data-len=xl]{font-size:min(4.3cqw,6.8cqh)}
#ytmnp .np-artist{font-size:clamp(16px,min(3cqw,4.6cqh),36px);font-weight:600;color:var(--p);width:100%;
  white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#ytmnp .np-album{font-size:clamp(13px,min(1.7cqw,2.7cqh),19px);color:var(--on-sv);width:100%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}

/* ---- wavy progress */
#ytmnp .np-progress{margin-top:2.4cqh;width:min(100%,640px)}
#ytmnp .np-pcan{display:block;width:100%;height:32px;cursor:pointer}
#ytmnp .np-times{display:flex;justify-content:space-between;font-size:14px;font-weight:500;color:var(--on-sv);font-variant-numeric:tabular-nums;margin-top:2px}

/* ---- buttons (shape-morphing button group) */
#ytmnp .np-btn{appearance:none;border:0;padding:0;margin:0;display:grid;place-items:center;cursor:pointer;flex:0 0 auto;
  transition:border-radius .55s var(--spring),width .55s var(--spring),background-color .25s ease,color .25s ease}
#ytmnp .np-btn svg{fill:currentColor}
#ytmnp .np-controls{--b:clamp(46px,9cqh,72px);display:flex;align-items:center;justify-content:center;gap:8px;width:min(100%,640px);margin-top:1cqh;transition:opacity .6s ease}
/* side by side, only title → progress is centred on the cover: the controls are faded out most of the time (np-idle), so they
   hang below (same spacing) instead of pushing the text up, and sit a little low when they show. Stacked layouts keep them in the flow. */
#ytmnp .np-meta>.np-controls{position:absolute;top:100%;left:0;margin-top:calc(1.4vh + 1cqh)}
#ytmnp .np-controls .np-btn{height:var(--b);width:var(--b);border-radius:calc(var(--b)/2);background:transparent;color:var(--on-s)}
#ytmnp .np-controls .np-btn svg{width:calc(var(--b)*.42);height:calc(var(--b)*.42)}
#ytmnp .np-controls .np-btn:hover{background:color-mix(in srgb,var(--on-s) 10%,transparent)}
#ytmnp .np-controls .np-btn:active{width:calc(var(--b)*1.2);border-radius:calc(var(--b)*.25)}
#ytmnp .np-controls .np-rt[hidden]{display:none}
#ytmnp .np-controls .np-dis{margin-right:calc(var(--b)*.32)}
#ytmnp .np-controls .np-like{margin-left:calc(var(--b)*.32)}
#ytmnp .np-controls .np-btn.np-rt{width:calc(var(--b)*.6);height:calc(var(--b)*.6);border-radius:calc(var(--b)*.3);background:transparent;
  color:var(--on-sv);opacity:.7;transition:border-radius .55s var(--spring),width .55s var(--spring),background-color .25s ease,color .25s ease,opacity .25s ease}
#ytmnp .np-controls .np-btn.np-rt svg{width:calc(var(--b)*.3);height:calc(var(--b)*.3)}
#ytmnp .np-controls .np-btn.np-rt:hover{opacity:1;background:color-mix(in srgb,var(--on-s) 10%,transparent)}
#ytmnp .np-controls .np-btn.np-rt:active{width:calc(var(--b)*.74);border-radius:calc(var(--b)*.16)}
#ytmnp .np-controls .np-btn.np-rt.np-on{color:var(--t);opacity:1}
#ytmnp .np-controls .np-btn.np-rt.np-pop svg{animation:ytmnp-thumb .7s var(--spring)}
#ytmnp .np-controls .np-btn.np-rt.np-pop.np-dis svg{animation-name:ytmnp-thumb-down}
@keyframes ytmnp-thumb{0%{transform:scale(.6) rotate(-18deg)}60%{transform:scale(1.25) rotate(-10deg)}100%{transform:none}}
@keyframes ytmnp-thumb-down{0%{transform:scale(.6) translateY(-3px)}60%{transform:scale(1.15) translateY(3px)}100%{transform:none}}
#ytmnp .np-controls .np-play{width:calc(var(--b)*1.55);height:calc(var(--b)*1.22);border-radius:calc(var(--b)*.39);background:var(--p);color:var(--on-p)}
#ytmnp .np-controls .np-play svg{width:calc(var(--b)*.53);height:calc(var(--b)*.53)}
#ytmnp .np-controls .np-play:hover{background:color-mix(in srgb,var(--p),var(--on-p) 10%)}
#ytmnp.np-paused .np-controls .np-play{border-radius:calc(var(--b)*.61);width:calc(var(--b)*1.78)}
#ytmnp .np-controls .np-play:active{width:calc(var(--b)*1.9);border-radius:calc(var(--b)*.22)}
#ytmnp.np-paused .np-controls .np-play:active{width:calc(var(--b)*1.98);border-radius:calc(var(--b)*.28)}

/* ---- top bar: clock + floating toolbar */
#ytmnp .np-top{position:absolute;top:0;left:0;right:0;display:flex;justify-content:space-between;align-items:center;padding:26px 32px;z-index:5;translate:var(--bx,0) var(--by,0);transition:translate 20s linear}
#ytmnp .np-clock{font-size:clamp(24px,2.3vw,44px);font-weight:600;letter-spacing:-.01em;color:var(--on-s);opacity:.85;
  font-variant-numeric:tabular-nums;font-variation-settings:"ROND" 100,"wdth" 110}
#ytmnp .np-toolbar{display:flex;gap:4px;padding:6px;border-radius:30px;background:color-mix(in srgb,var(--s2) 82%,transparent);
  -webkit-backdrop-filter:blur(20px);backdrop-filter:blur(20px);transition:opacity .6s ease,transform .6s var(--spring)}
#ytmnp .np-toolbar .np-btn{width:48px;height:48px;border-radius:24px;background:transparent;color:var(--on-sv)}
#ytmnp .np-toolbar .np-btn svg{width:22px;height:22px}
#ytmnp .np-toolbar .np-btn:hover{background:color-mix(in srgb,transparent,var(--on-s) 10%)}
#ytmnp .np-toolbar .np-btn.np-active{background:var(--pc);color:var(--on-pc)}
#ytmnp .np-toolbar .np-btn:active{width:58px;border-radius:14px}
#ytmnp.np-idle .np-toolbar{opacity:0;pointer-events:none;transform:translateY(-12px) scale(.96)}
#ytmnp.np-idle .np-controls{opacity:0;pointer-events:none}

/* ---- up next: segmented list */
#ytmnp .np-queue{position:absolute;top:0;right:0;bottom:0;width:var(--qw);padding:14vh 32px 17vh 16px;display:flex;flex-direction:column;gap:14px;
  opacity:0;transform:translateX(48px);pointer-events:none;translate:var(--bx,0) var(--by,0);transition:opacity .6s ease,transform .8s var(--spring-soft),translate 20s linear}
#ytmnp.np-with-queue .np-queue{opacity:1;transform:none;pointer-events:auto}
#ytmnp .np-qheadrow{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:0 4px 0 8px}
#ytmnp .np-qhead{font-size:22px;font-weight:650;color:var(--on-s);font-variation-settings:"ROND" 100}
#ytmnp .np-ap{display:flex;align-items:center;gap:10px;font-size:14px;font-weight:600;color:var(--on-sv);cursor:pointer;user-select:none}
#ytmnp .np-switch{appearance:none;flex:0 0 auto;position:relative;width:52px;height:32px;padding:0;border-radius:16px;cursor:pointer;
  border:2px solid var(--out);background:var(--s3);transition:background-color .25s ease,border-color .25s ease}
#ytmnp .np-thumb{position:absolute;top:50%;left:6px;width:16px;height:16px;margin-top:-8px;border-radius:50%;background:var(--out);
  display:grid;place-items:center;transition:left .55s var(--spring),width .55s var(--spring),height .55s var(--spring),margin .55s var(--spring),background-color .25s ease}
#ytmnp .np-thumb svg{width:16px;height:16px;fill:var(--p);opacity:0;transition:opacity .2s ease}
#ytmnp .np-switch[aria-checked=true]{background:var(--p);border-color:var(--p)}
#ytmnp .np-switch[aria-checked=true] .np-thumb{left:22px;width:24px;height:24px;margin-top:-12px;background:var(--on-p)}
#ytmnp .np-switch[aria-checked=true] .np-thumb svg{opacity:1}
#ytmnp .np-switch:active .np-thumb{width:28px;height:28px;margin-top:-14px;left:4px}
#ytmnp .np-switch[aria-checked=true]:active .np-thumb{left:18px}
#ytmnp .np-qdiv{flex:0 0 auto;display:flex;align-items:center;gap:8px;padding:14px 8px 6px;font-size:13px;font-weight:650;letter-spacing:.02em;color:var(--t);white-space:nowrap}
#ytmnp .np-qdiv:first-child{padding-top:2px}
#ytmnp .np-qdiv svg{width:18px;height:18px;fill:currentColor;flex:0 0 auto}
#ytmnp .np-qdiv small{font-size:12px;font-weight:500;color:var(--on-sv)}
#ytmnp .np-qdiv::after{content:"";flex:1 1 auto;height:2px;border-radius:1px;margin-left:4px;background:color-mix(in srgb,var(--t) 40%,transparent)}
#ytmnp .np-qitem.np-auto .np-qtext,#ytmnp .np-qitem.np-auto img{opacity:.75}
/* one scroller holds "Previously played" (above) and "Up next"; it rests on Up next with a sliver of history peeking */
#ytmnp .np-qscroll{position:relative;flex:1 1 auto;min-height:0;overflow-y:auto;overscroll-behavior:contain;scrollbar-width:none;
  display:flex;flex-direction:column;gap:14px;padding-bottom:40vh;
  -webkit-mask-image:linear-gradient(transparent,#000 18px,#000 70%,transparent);mask-image:linear-gradient(transparent,#000 18px,#000 70%,transparent)}
#ytmnp .np-qscroll::-webkit-scrollbar{display:none}
#ytmnp .np-qlist,#ytmnp .np-plist{list-style:none;margin:0;padding:0;display:flex;flex-direction:column;gap:3px}
#ytmnp .np-prev{display:flex;flex-direction:column;gap:10px;transition:opacity 1.2s ease}
#ytmnp .np-prev[hidden]{display:none}
#ytmnp .np-phead{font-size:15px;font-weight:650;color:var(--on-sv);padding:0 8px;display:flex;align-items:center;gap:8px}
#ytmnp .np-phead svg{width:18px;height:18px;fill:currentColor}
#ytmnp .np-qitem.np-past:not(.np-current) .np-qtext,#ytmnp .np-qitem.np-past:not(.np-current) img,#ytmnp .np-qitem.np-past:not(.np-current) .np-qph{opacity:.62}
#ytmnp .np-qitem.np-past:hover .np-qtext,#ytmnp .np-qitem.np-past:hover img{opacity:1}
#ytmnp.np-idle .np-prev{opacity:0;pointer-events:none}
#ytmnp .np-qitem{flex:0 0 auto;display:grid;grid-template-columns:52px 1fr auto;gap:14px;align-items:center;padding:10px 16px 10px 10px;
  border-radius:6px;cursor:pointer;background:color-mix(in srgb,var(--s1) 78%,transparent);
  transition:border-radius .5s var(--spring),background-color 1s ease,opacity 1.2s ease,padding .9s var(--spring-soft)}
#ytmnp .np-qitem.np-gfirst{border-top-left-radius:26px;border-top-right-radius:26px}
#ytmnp .np-qitem.np-glast{border-bottom-left-radius:26px;border-bottom-right-radius:26px}
#ytmnp .np-qitem:hover{border-radius:26px;background:var(--s3)}
#ytmnp .np-qitem img,#ytmnp .np-qph{width:52px;height:52px;border-radius:14px;object-fit:cover;background:var(--s3);display:block;
  transition:border-radius .5s var(--spring)}
#ytmnp .np-qitem:hover img{border-radius:26px}
#ytmnp .np-qtext{min-width:0}
#ytmnp .np-qt{font-size:16px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#ytmnp .np-qb{font-size:13.5px;color:var(--on-sv);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:2px}
#ytmnp .np-qd{font-size:13px;font-weight:500;color:var(--on-sv);font-variant-numeric:tabular-nums;transition:opacity .2s ease}
/* row end: duration, swapped for quick actions on hover */
#ytmnp .np-qitem{position:relative}
#ytmnp .np-qend{display:flex;justify-content:flex-end;align-items:center}
/* quick actions float over the row's end (with a soft fade behind them), so they never take width from titles */
#ytmnp .np-qact{position:absolute;right:10px;top:50%;display:flex;gap:4px;padding-left:28px;border-radius:0 18px 18px 0;
  background:linear-gradient(to right,transparent,var(--s3) 26px);
  opacity:0;pointer-events:none;transform:translate(8px,-50%);transition:opacity .18s ease,transform .45s var(--spring)}
#ytmnp .np-qitem.np-current .np-qact{background:linear-gradient(to right,transparent,color-mix(in srgb,var(--p) 26%,var(--s1)) 26px)}
#ytmnp .np-qitem:hover .np-qact{opacity:1;pointer-events:auto;transform:translate(0,-50%)}
#ytmnp .np-qitem:hover .np-qend .np-qd{opacity:0;transition:opacity .12s ease}
#ytmnp .np-qbtn{appearance:none;border:0;padding:0;width:34px;height:34px;border-radius:17px;display:grid;place-items:center;cursor:pointer;
  color:inherit;background:color-mix(in srgb,currentColor 12%,transparent);transition:border-radius .45s var(--spring),background-color .2s ease}
#ytmnp .np-qbtn:hover{background:color-mix(in srgb,currentColor 22%,transparent)}
#ytmnp .np-qbtn:active{border-radius:10px}
#ytmnp .np-qbtn svg{width:18px;height:18px;fill:currentColor}
#ytmnp .np-qhandle{background:transparent;cursor:grab;opacity:.75}
#ytmnp .np-qhandle:hover{opacity:1;background:color-mix(in srgb,currentColor 12%,transparent)}
#ytmnp.np-idle .np-qact{display:none}
/* drag to reorder */
#ytmnp .np-qitem{user-select:none;-webkit-user-select:none}
#ytmnp .np-qitem.np-drag{cursor:grab;touch-action:none}
#ytmnp.np-dragging,#ytmnp.np-dragging *{cursor:grabbing!important;user-select:none}
#ytmnp .np-qscroll.np-dragging .np-qitem:not(.np-lift){transition:transform .42s var(--spring),border-radius .5s var(--spring),background-color 1s ease}
#ytmnp .np-qitem.np-lift{position:relative;z-index:3;transition:box-shadow .2s ease!important;background:var(--s3)!important;border-radius:22px!important;
  box-shadow:0 16px 36px rgba(0,0,0,.5),0 0 0 1px color-mix(in srgb,var(--p) 40%,transparent)}
#ytmnp .np-qitem.np-lift .np-qact{opacity:0!important}
#ytmnp .np-qitem.np-gone{animation:ytmnp-row-out .4s cubic-bezier(.4,0,1,1) forwards;pointer-events:none}
@keyframes ytmnp-row-out{to{opacity:0;transform:translateX(40px) scale(.96)}}
#ytmnp .np-qitem.np-drop{transition:transform .45s var(--spring),box-shadow .3s ease!important}
#ytmnp .np-qitem.np-settle{animation:ytmnp-settle .6s var(--spring)}
/* the current song, between Previously played and Up next */
#ytmnp .np-qitem.np-current{margin-top:8px;border-radius:26px;background:color-mix(in srgb,var(--p) 18%,var(--s1))}
#ytmnp .np-qitem.np-current:hover{background:color-mix(in srgb,var(--p) 26%,var(--s1))}
#ytmnp .np-qitem.np-current .np-qt{color:var(--p)}
#ytmnp .np-qitem.np-current img{border-radius:50%}
#ytmnp .np-eqmini{display:inline-flex;align-items:flex-end;gap:2px;height:14px;color:var(--p)}
#ytmnp .np-eqmini i{display:block;width:3px;height:100%;background:currentColor;border-radius:2px;transform-origin:bottom;animation:ytmnp-eq 1s ease-in-out infinite}
#ytmnp .np-eqmini i:nth-child(2){animation-delay:-.4s}
#ytmnp .np-eqmini i:nth-child(3){animation-delay:-.7s}
#ytmnp.np-paused .np-eqmini i{animation-play-state:paused;transform:scaleY(.3)}
@keyframes ytmnp-eq{0%,100%{transform:scaleY(.3)}50%{transform:scaleY(1)}}
#ytmnp .np-phead[hidden]{display:none}
@keyframes ytmnp-settle{from{transform:scale(1.03)}to{transform:none}}

/* self-check: quiet status button + details panel */
#ytmnp{--warn:#ffc074}
#ytmnp .np-toolbar .np-btn.np-healthbtn{color:var(--warn)}
#ytmnp .np-toolbar .np-btn.np-healthbtn[hidden]{display:none}
#ytmnp .np-hpanel{position:absolute;top:96px;right:32px;width:min(380px,calc(100vw - 64px));z-index:8;padding:18px 18px 16px;border-radius:26px;
  background:color-mix(in srgb,var(--s2) 94%,transparent);-webkit-backdrop-filter:blur(24px);backdrop-filter:blur(24px);color:var(--on-s);
  box-shadow:0 18px 50px rgba(0,0,0,.45);opacity:0;transform:translateY(-10px) scale(.96);transform-origin:top right;pointer-events:none;
  transition:opacity .2s ease,transform .5s var(--spring)}
#ytmnp .np-hpanel.show{opacity:1;transform:none;pointer-events:auto}
#ytmnp.np-idle .np-hpanel{opacity:0;pointer-events:none}
#ytmnp .np-htitle{font-size:18px;font-weight:650;margin:0 0 4px}
#ytmnp .np-hsub{font-size:13px;color:var(--on-sv);margin:0 0 12px;line-height:1.4}
#ytmnp .np-hrow{display:grid;grid-template-columns:20px 1fr;gap:10px;padding:5px 0;align-items:start}
#ytmnp .np-hrow svg{width:20px;height:20px;fill:var(--p);margin-top:1px}
#ytmnp .np-hrow.bad svg{fill:var(--warn)}
#ytmnp .np-hrow b{font-size:14px;font-weight:600;display:block}
#ytmnp .np-hrow small{font-size:12.5px;color:var(--on-sv);line-height:1.35;display:block}
#ytmnp .np-hbtns{display:flex;gap:8px;justify-content:flex-end;margin-top:14px}
#ytmnp .np-tbtn{appearance:none;border:0;height:40px;padding:0 18px;border-radius:20px;font:600 14px inherit;cursor:pointer;
  background:var(--s3);color:var(--on-s);transition:border-radius .45s var(--spring),background-color .2s ease}
#ytmnp .np-tbtn.primary{background:var(--pc);color:var(--on-pc)}
#ytmnp .np-tbtn:active{border-radius:12px}
/* ---- ambient ("screen saver") state of Up next, shown while idle; any mouse movement restores the full list */
#ytmnp .np-qhead,#ytmnp .np-ap,#ytmnp .np-qd,#ytmnp .np-qdiv small,#ytmnp .np-qdiv span,#ytmnp .np-qempty,#ytmnp .np-qitem img,#ytmnp .np-qph{
  transition:opacity 1.2s ease,transform .9s var(--spring-soft),background-color 1s ease,border-radius .5s var(--spring),width .9s var(--spring-soft),height .9s var(--spring-soft)}
#ytmnp .np-qhead{transform-origin:left center}
#ytmnp.np-idle .np-qhead{opacity:.55;transform:scale(.82)}
#ytmnp.np-idle .np-qscroll.np-noup .np-qhead{opacity:0}
#ytmnp.np-idle .np-ap{opacity:0;transform:translateX(12px) scale(.9);pointer-events:none}
#ytmnp.np-idle .np-qitem:not(.np-past){background:transparent;padding-top:6px;padding-bottom:6px;
  opacity:clamp(0,calc(.86 - var(--i,0) * .15),1)}
#ytmnp.np-idle .np-qitem.np-auto .np-qtext,#ytmnp.np-idle .np-qitem.np-auto img{opacity:1}
#ytmnp.np-idle .np-qitem:not(.np-past) img,#ytmnp.np-idle .np-qitem:not(.np-past) .np-qph{width:40px;height:40px;border-radius:20px}
#ytmnp.np-idle .np-qitem .np-qd{opacity:0}
#ytmnp.np-idle .np-qdiv{opacity:clamp(0,calc(.8 - var(--i,0) * .15),1)}
#ytmnp.np-idle .np-qdiv span,#ytmnp.np-idle .np-qdiv small{opacity:0}
#ytmnp.np-idle .np-qempty{opacity:0}
#ytmnp .np-qdiv{transition:opacity 1.2s ease}
#ytmnp .np-qempty{flex:0 0 auto;line-height:1.4;padding:14px 18px;border-radius:26px;color:var(--on-sv);font-size:15px;background:color-mix(in srgb,var(--s1) 78%,transparent)}

/* ---- tooltips (M3-style: inverse surface, label + current state + shortcut key) */
#ytmnp .np-tip{position:absolute;left:0;top:0;z-index:7;pointer-events:none;max-width:280px;
  background:var(--inv);color:var(--on-inv);border-radius:14px;padding:9px 12px 10px;box-shadow:0 6px 20px rgba(0,0,0,.35);
  display:grid;grid-template-columns:1fr auto;column-gap:14px;row-gap:2px;align-items:center;
  opacity:0;transform:translateY(var(--tdy,-6px)) scale(.9);transition:opacity .15s ease,transform .45s var(--spring)}
#ytmnp .np-tip.show{opacity:1;transform:none}
#ytmnp .np-tip b{font-size:14px;font-weight:650;white-space:nowrap}
#ytmnp .np-tip span{grid-column:1;font-size:12.5px;font-weight:500;opacity:.72;line-height:1.3}
#ytmnp .np-tip kbd{grid-column:2;grid-row:1;justify-self:end;font:600 12px/1 inherit;padding:4px 7px;border-radius:7px;
  border:1.5px solid color-mix(in srgb,var(--on-inv) 35%,transparent);background:color-mix(in srgb,var(--on-inv) 8%,transparent)}
#ytmnp.np-idle .np-tip{opacity:0}

/* ---- snackbar */
#ytmnp .np-toast{position:absolute;left:50%;bottom:5vh;z-index:6;transform:translate(-50%,24px) scale(.9);opacity:0;pointer-events:none;
  background:var(--inv);color:var(--on-inv);padding:14px 22px;border-radius:16px;font-size:15px;font-weight:500;
  box-shadow:0 8px 24px rgba(0,0,0,.35);transition:opacity .3s ease,transform .6s var(--spring);max-width:80vw;text-align:center}
#ytmnp .np-toast.show{opacity:1;transform:translate(-50%,0) scale(1)}

/* ---- track-change entrance */
@keyframes ytmnp-in{from{opacity:0;transform:translateY(26px)}to{opacity:1;transform:none}}
/* title: letters tumble out, then spring in one by one */
#ytmnp .np-w{display:inline-block;white-space:nowrap}
#ytmnp .np-c{display:inline-block;white-space:pre}
#ytmnp .np-title.np-in .np-c{animation:ytmnp-char-in 1s var(--spring) backwards;animation-delay:calc(min(var(--i) * 24ms, 650ms) + 60ms)}
#ytmnp .np-title.np-out .np-c{animation:ytmnp-char-out .34s cubic-bezier(.4,0,1,1) forwards;animation-delay:min(calc(var(--i) * 7ms), 140ms)}
@keyframes ytmnp-char-in{0%{opacity:0;transform:translateY(.55em) rotate(10deg) scale(.7);filter:blur(10px)}55%{opacity:1}100%{opacity:1;transform:none;filter:blur(0)}}
@keyframes ytmnp-char-out{to{opacity:0;transform:translateY(-.45em) rotate(-6deg) scale(.85);filter:blur(8px)}}
#ytmnp .np-artist.np-in,#ytmnp .np-album.np-in{animation:ytmnp-soft-in 1s var(--spring) backwards}
#ytmnp .np-artist.np-in{animation-delay:.3s}
#ytmnp .np-album.np-in{animation-delay:.42s}
@keyframes ytmnp-soft-in{from{opacity:0;transform:translateY(20px);filter:blur(8px);letter-spacing:.14em}to{opacity:1;transform:none;filter:blur(0)}}
#ytmnp .np-artist.np-out,#ytmnp .np-album.np-out{animation:ytmnp-soft-out .3s cubic-bezier(.4,0,1,1) forwards}
@keyframes ytmnp-soft-out{to{opacity:0;transform:translateY(-14px);filter:blur(6px)}}

/* background: new cover sweeps outward from the album art */
@property --sweep{syntax:'<percentage>';inherits:false;initial-value:0%}
#ytmnp .np-bg img.np-reveal{opacity:1;transition:none;animation:ytmnp-reveal 2.2s cubic-bezier(.35,.55,.3,1) both;
  -webkit-mask-image:radial-gradient(circle farthest-corner at var(--ox,30%) var(--oy,50%),#000 calc(var(--sweep) - 30%),transparent var(--sweep));
  mask-image:radial-gradient(circle farthest-corner at var(--ox,30%) var(--oy,50%),#000 calc(var(--sweep) - 30%),transparent var(--sweep))}
@keyframes ytmnp-reveal{from{--sweep:0%}to{--sweep:135%}}

/* numbers: each changed digit rolls in (Apple-style) */
#ytmnp .np-roll{display:inline-flex;font-variant-numeric:tabular-nums}
#ytmnp .np-slot{position:relative;display:inline-block}
#ytmnp .np-g{display:inline-block}
#ytmnp .np-g.in{animation:ytmnp-roll-in .6s var(--spring) both}
#ytmnp .np-g.out{position:absolute;left:0;top:0;animation:ytmnp-roll-out .38s cubic-bezier(.4,0,1,1) both}
#ytmnp .np-roll.down .np-g.in{animation-name:ytmnp-roll-in-down}
#ytmnp .np-roll.down .np-g.out{animation-name:ytmnp-roll-out-down}
@keyframes ytmnp-roll-in{from{opacity:0;transform:translateY(.6em) scale(.8);filter:blur(4px)}to{opacity:1;transform:none;filter:blur(0)}}
@keyframes ytmnp-roll-out{to{opacity:0;transform:translateY(-.6em) scale(.8);filter:blur(4px)}}
@keyframes ytmnp-roll-in-down{from{opacity:0;transform:translateY(-.6em) scale(.8);filter:blur(4px)}to{opacity:1;transform:none;filter:blur(0)}}
@keyframes ytmnp-roll-out-down{to{opacity:0;transform:translateY(.6em) scale(.8);filter:blur(4px)}}

/* stack cover above text whenever the free area is squarer than ~4:3 (iPad, portrait monitors, small windows) */
@container stage (aspect-ratio < 1.3){
  #ytmnp .np-center{flex-direction:column;gap:3.4cqh;text-align:center}
  #ytmnp .np-art{width:min(54cqh,80cqw)}
  #ytmnp .np-meta{max-width:94cqw;width:100%;align-items:center;gap:.9cqh}
  #ytmnp .np-title{-webkit-line-clamp:2;margin-top:.2cqh}
  #ytmnp .np-title{font-size:min(6.4cqw,6cqh)}
  #ytmnp .np-title[data-len=s]{font-size:min(10cqw,9cqh)}
  #ytmnp .np-title[data-len=m]{font-size:min(8cqw,7.4cqh)}
  #ytmnp .np-title[data-len=xl]{font-size:min(5cqw,4.6cqh)}
  #ytmnp .np-artist{font-size:clamp(16px,min(4.4cqw,3.6cqh),34px)}
  #ytmnp .np-album{font-size:clamp(13px,min(2.6cqw,2.2cqh),18px)}
  #ytmnp .np-progress{width:min(100%,560px);margin-top:1cqh}
  #ytmnp .np-controls{--b:clamp(44px,7.4cqh,68px);width:min(100%,560px)}
  #ytmnp .np-meta>.np-controls{position:static;margin-top:1cqh}
}
@container stage (aspect-ratio < 1.3) and (max-height:600px){
  #ytmnp .np-album{display:none}
  #ytmnp .np-art{width:min(50cqh,80cqw)}
}
/* iPad-like and near-square shapes (aspect 0.8 up to 16:10; the queue is on the right and the player stacks
   vertically): give the spare width to the queue and pull the two closer together */
@media (min-aspect-ratio:801/1000) and (max-aspect-ratio:8/5){
  #ytmnp{--qw:clamp(320px,34vw,470px)}
  #ytmnp .np-stage{padding-left:3vw}
  #ytmnp.np-with-queue .np-stage{padding-right:calc(var(--qw) + 1vw)}
  #ytmnp .np-queue{padding-right:24px;padding-left:8px}
}
/* iPad landscape and squarer (up to 3:2): the queue is only a preview, so it stays slim and the player gets the room.
   At 25vw the stage stays squarer than 1.3 here, so the player keeps its stacked layout (16:10 keeps the wider panel for that reason). */
@media (min-aspect-ratio:801/1000) and (max-aspect-ratio:3/2){
  #ytmnp{--qw:clamp(300px,25vw,480px)}
}
/* End of the queue, at rest: the empty panel slides away and the player glides to the true centre. The block is
   shifted sideways (half the queue's extra right padding) rather than re-laid out, so stacked layouts stay stacked. */
@media (min-aspect-ratio:801/1000){
  #ytmnp.np-with-queue.np-idle.np-noup .np-center{transform:translateX(calc((var(--qw) - 1vw) / 2))}
  #ytmnp.np-with-queue.np-idle.np-noup .np-queue{opacity:0;transform:translateX(60px)}
}
@media (min-aspect-ratio:801/1000) and (max-aspect-ratio:8/5){
  #ytmnp.np-with-queue.np-idle.np-noup .np-center{transform:translateX(calc((var(--qw) - 2vw) / 2))}
}
@media (max-width:900px){#ytmnp.np-with-queue .np-stage{padding-right:5vw}#ytmnp .np-queue{display:none}
  #ytmnp.np-with-queue.np-idle.np-noup .np-center{transform:none}}
@media (max-aspect-ratio:1/1){#ytmnp .np-stage{padding-bottom:20vh}#ytmnp .np-deco.a{left:-40vh}}
/* portrait screens: the queue moves under the player as a full-width band */
@media (max-aspect-ratio:4/5){
  #ytmnp.np-with-queue .np-stage{padding:9vh 6vw 34vh}
  #ytmnp .np-queue{display:flex;top:auto;left:0;right:0;bottom:3vh;width:auto;height:30vh;padding:0 8vw}
  /* the visualizer runs behind the queue band here: make rows solid enough to read, and the bars quieter */
  #ytmnp .np-qitem{background:color-mix(in srgb,var(--s1) 94%,transparent)}
  #ytmnp .np-viz{opacity:.5}
  #ytmnp .np-qscroll{-webkit-mask-image:linear-gradient(transparent,#000 18px,#000 60%,transparent);mask-image:linear-gradient(transparent,#000 18px,#000 60%,transparent)}
}

#ytmnp-launch.np-badge::after{content:"";position:absolute;top:7px;right:7px;width:8px;height:8px;border-radius:50%;background:#ffc074;box-shadow:0 0 0 2px #212121}
#ytmnp-launch.np-float{position:fixed;right:20px;bottom:84px;z-index:2147482000;width:46px;height:46px;opacity:.9;background:rgba(40,40,40,.9);box-shadow:0 6px 18px rgba(0,0,0,.4)}
#ytmnp-launch{position:relative;appearance:none;background:none;border:0;width:40px;height:40px;margin:0 4px;border-radius:50%;padding:0;
  color:#fff;cursor:pointer;display:inline-grid;place-items:center;opacity:.7;transition:opacity .2s,background .2s,border-radius .4s}
#ytmnp-launch:hover{opacity:1;background:rgba(255,255,255,.1);border-radius:12px}
#ytmnp-launch svg{width:22px;height:22px;fill:currentColor}
#ytmnp.np-open.np-ad{opacity:0;pointer-events:none;transition:opacity .6s ease}
#ytmnp-launch.np-ytp{width:48px;height:48px;margin:0;opacity:.9;flex:none;align-self:center}
#ytmnp-launch.np-ytp svg{width:24px;height:24px}
`;

  /* ------------------------------------------------------------ state */
  const DEFAULT_VIZ = vizStops([], NEUTRAL);
  const S = {
    open: false, built: false, raf: 0, timers: [], idleT: 0, lock: null,
    ctx: null, analyser: null, anL: null, anR: null, freq: null, freqL: null, freqR: null, hookedVideo: null, wantAudio: false, audioFailed: false,
    trackKey: '', artUrl: '', palUrl: '', qsig: '', paused: null, lastSec: -1,
    bandsN: 0, bands: null, levels: null, peaks: null, hold: null, vel: null, bass: 0, dpr: 1,
    pal: DEFAULT_VIZ.map((c) => c.slice()), palTarget: DEFAULT_VIZ.map((c) => c.slice()),
    prog: { p: NEUTRAL.p, track: NEUTRAL.s3 },
    shapeRot: 0, waveAmp: 0, wavePhase: 0, cookieAmp: 0.032, shapeFrom: null, shapeT0: 0, shapeStatic: '',
    qBrowsing: false, qProg: 0, hsig: '', burstT0: -1e9, burstRot: 0, lastC: 0, lastD: 0, nextHook: 0, hooking: false, textT: 0,
    ytLast: null, ytInfo: null, ytHist: [], ytNext: null, ytWaitId: '', ytWaitT: 0, adTimes: null,
  };
  const E = {};
  const video = () => (YT ? $('#movie_player video') : $('video')); // youtube.com also has hover previews and Shorts
  const mp = () => W.document.getElementById('movie_player');

  /* ------------------------------------------------------------ build UI */
  function build() {
    if (S.built) return;
    S.built = true;

    E.bgA = h('img', { alt: '' }); E.bgB = h('img', { alt: '' });
    E.artA = h('img', { alt: '' }); E.artB = h('img', { alt: '' });
    E.canvas = h('canvas', { class: 'np-viz' });
    E.frame = h('div', { class: 'np-frame' }, E.artA, E.artB);
    E.shadow = h('div', { class: 'np-shadow' }, E.frame);
    E.artWrap = h('div', { class: 'np-art' }, h('div', { class: 'np-glow' }), E.shadow);

    E.title = h('h1', { class: 'np-title' });
    E.artist = h('div', { class: 'np-artist' });
    E.album = h('div', { class: 'np-album' });
    E.pcan = h('canvas', { class: 'np-pcan', onclick: seekClick });
    E.cur = rollEl(); E.dur = rollEl();
    E.play = btn('play', 'Play / pause', playPause, 'np-play');
    E.prevBtn = btn('prev', 'Previous', prev); E.nextBtn = btn('next', 'Next', next);
    E.dislikeBtn = btn('dislikeOff', 'Dislike', () => rate('DISLIKE'), 'np-rt np-dis');
    E.likeBtn = btn('likeOff', 'Like', () => rate('LIKE'), 'np-rt np-like');

    E.meta = h('div', { class: 'np-meta' },
      E.title, E.artist, E.album,
      h('div', { class: 'np-progress' }, E.pcan, h('div', { class: 'np-times' }, E.cur, E.dur)),
      h('div', { class: 'np-controls' }, E.dislikeBtn, E.prevBtn, E.play, E.nextBtn, E.likeBtn));

    E.qlist = h('ol', { class: 'np-qlist' });
    E.plist = h('ol', { class: 'np-plist' });
    E.phead = h('div', { class: 'np-phead' }, icon('history'), h('span', { text: 'Previously played' }));
    E.prev = h('div', { class: 'np-prev', hidden: '' }, E.phead, E.plist);
    E.apSwitch = h('button', { class: 'np-switch', role: 'switch', 'aria-checked': 'false', 'aria-label': 'Autoplay',
      onclick: (e) => { e.stopPropagation(); e.preventDefault(); toggleAutoplay(); poke(); } }, h('span', { class: 'np-thumb' }, icon('check')));
    E.upHead = h('div', { class: 'np-qheadrow' }, h('div', { class: 'np-qhead', text: 'Up next' }),
      E.apLabel = h('label', { class: 'np-ap' }, h('span', { text: 'Autoplay' }), E.apSwitch));
    E.qscroll = h('div', { class: 'np-qscroll' }, E.prev, E.upHead, E.qlist);
    // the title (and so the queue's resting place) moves with the window's size
    window.addEventListener('resize', () => { if (S.open && !S.qBrowsing) requestAnimationFrame(() => anchorQueue(false)); });
    E.qscroll.addEventListener('scroll', () => {
      if (performance.now() < S.qProg) return;
      S.qBrowsing = E.qscroll.scrollTop < queueAnchor() - 4;
    }, { passive: true });
    E.clockRoll = rollEl();
    E.clock = h('div', { class: 'np-clock' }, E.clockRoll);
    E.autoBtn = btn('timer', 'Auto-open', toggleAutoOpen);
    E.bgWrap = h('div', { class: 'np-bg' }, E.bgA, E.bgB);
    E.modeBtn = btn('viz', 'Visualizer (V)', cycleMode);
    E.shapeBtn = btn('shape', 'Art shape (S)', cycleShape);
    E.queueBtn = btn('queue', 'Up next (Q)', toggleQueue);
    E.fsBtn = btn('fs', 'Fullscreen (F)', toggleFs);
    E.closeBtn = btn('close', 'Close (Esc)', close);
    E.toast = h('div', { class: 'np-toast' });
    E.tip = h('div', { class: 'np-tip', role: 'tooltip' });
    E.healthBtn = btn('warn', 'Feature status', toggleHealthPanel, 'np-healthbtn');
    E.healthBtn.hidden = true;
    E.hpanel = h('div', { class: 'np-hpanel', role: 'dialog', 'aria-label': 'Feature status', onclick: (e) => e.stopPropagation() });

    E.root = h('div', { id: 'ytmnp' },
      E.bgWrap,
      h('div', { class: 'np-tint' }),
      shapeSvg('np-deco a', DECO.clover8),
      shapeSvg('np-deco b', DECO.sunny),
      h('div', { class: 'np-shade' }),
      E.canvas,
      h('div', { class: 'np-stage' }, h('div', { class: 'np-center' }, E.artWrap, E.meta)),
      h('aside', { class: 'np-queue' }, E.qscroll),
      h('div', { class: 'np-top' }, E.clock,
        h('div', { class: 'np-toolbar' }, E.healthBtn, E.modeBtn, E.shapeBtn, E.queueBtn, E.autoBtn, E.fsBtn, E.closeBtn)),
      E.toast, E.tip, E.hpanel);
    E.root.addEventListener('click', () => E.hpanel.classList.remove('show'));
    E.qscroll.addEventListener('pointerdown', onRowPointerDown);
    E.qscroll.addEventListener('click', (e) => { if (performance.now() < S.noClickUntil) { e.stopPropagation(); e.preventDefault(); } }, true);
    renderHealth();
    document.body.append(E.root);

    E.g = E.canvas.getContext('2d');
    E.pg = E.pcan.getContext('2d');
    new ResizeObserver(sizeCanvas).observe(E.canvas);
    new ResizeObserver(sizeCanvas).observe(E.pcan);
    E.root.addEventListener('mousemove', () => { S.pointerIn = true; poke(); });
    // The pointer resting on the page usually means someone's reading it, so idle waits longer;
    // once it leaves the window (or the window loses focus) the short timeout applies again.
    const pointerOut = () => { S.pointerIn = false; if (S.open && !E.root.classList.contains('np-idle')) armIdle(); };
    document.documentElement.addEventListener('mouseleave', pointerOut);
    window.addEventListener('blur', pointerOut);
    E.root.addEventListener('mousedown', poke);
    E.root.addEventListener('dblclick', (e) => { if (!e.target.closest('button,.np-qitem,.np-pcan')) toggleFs(); });
    document.addEventListener('fullscreenchange', () => {
      const fs = document.fullscreenElement === E.root;
      setIcon(E.fsBtn, fs ? 'fsExit' : 'fs');
      setTip(E.fsBtn, { label: fs ? 'Exit fullscreen' : 'Fullscreen', state: fs ? 'Filling this screen' : 'Fill this screen (or double-click anywhere)', key: 'F' });
      E.fsBtn.classList.toggle('np-active', fs);
    });
    applyPrefs();
  }

  function applyPrefs() {
    E.root.classList.toggle('np-with-queue', !!prefs.queue);
    E.root.dataset.shape = prefs.shape;
    E.autoBtn.classList.toggle('np-active', !!prefs.autoOpen);
    setTip(E.autoBtn, { label: 'Auto-open', key: 'T',
      state: prefs.autoOpen ? `On: opens ${prefs.awaySec} s after you switch to another window, or after ${prefs.autoMin} min idle on this page (while music plays)` : 'Off: opens only when you press \\ or the monitor icon' });
    E.queueBtn.classList.toggle('np-active', !!prefs.queue);
    E.modeBtn.classList.toggle('np-active', prefs.mode !== 'off');
    setTip(E.modeBtn, { label: 'Visualizer style', key: 'V',
      state: 'Now: ' + (MODES.find((m) => m[0] === prefs.mode) || MODES[0])[1] + '. Cycles ' + MODES.map((m) => m[1]).join(', ') });
    setTip(E.shapeBtn, { label: 'Album art shape', key: 'S',
      state: 'Now: ' + (SHAPES.find((m) => m[0] === prefs.shape) || SHAPES[0])[1] + '. Cycles Cookie, Rounded, Circle' });
    setTip(E.queueBtn, { label: 'Up next panel', key: 'Q', state: prefs.queue ? 'Shown. Click to hide' : 'Hidden. Click to show' });
    if (!E.fsBtn._tip) setTip(E.fsBtn, { label: 'Fullscreen', state: 'Fill this screen (or double-click anywhere)', key: 'F' });
    if (!E.closeBtn._tip) {
      setTip(E.closeBtn, { label: 'Close', state: 'Back to ' + APP, key: 'Esc' });
      setTip(E.prevBtn, { label: 'Previous', key: '←', place: 'above' });
      setTip(E.nextBtn, { label: 'Next', key: '→', place: 'above' });
      setTip(E.play, { label: 'Pause', key: 'Space', place: 'above' });
    }
  }

  function sizeCanvas() {
    S.dpr = Math.min(2, window.devicePixelRatio || 1);
    for (const c of [E.canvas, E.pcan]) {
      c.width = Math.round(c.clientWidth * S.dpr);
      c.height = Math.round(c.clientHeight * S.dpr);
    }
  }

  /* ------------------------------------------------------------ open / close */
  function loadFont() {
    if (document.getElementById('ytmnp-font')) return;
    document.head.append(h('link', {
      id: 'ytmnp-font', rel: 'stylesheet',
      href: 'https://fonts.googleapis.com/css2?family=Google+Sans+Flex:opsz,wght,wdth,ROND@6..144,100..1000,25..151,0..100&display=swap',
    }));
  }

  // Like the TV app, the screen opens already in the cover's colors instead of fading over from the last ones:
  // the palette is usually computed ahead (warmColors), otherwise this waits for it, up to a second, and then
  // opens in neutral grey.
  function open(opts) {
    loadFont();
    build();
    if (S.open || S.opening) return;
    const t = readTrack(), small = t && t.art ? smallArt(t.art) : '';
    if (small && !palCache.has(small)) {
      S.opening = true;
      new Image().src = hiRes(t.art);
      const go = () => { if (S.opening) { S.opening = false; show(opts, small); } };
      warmPalette(small).then(go, go);
      setTimeout(go, 1000);
      return;
    }
    show(opts, small);
  }
  function show(opts, small) {
    S.open = true;
    // colors in place at once (no 1.4 s fade from the old ones), then the screen fades in
    S.palUrl = small;
    E.root.style.transition = 'none';
    applyScheme((small && palCache.get(small)) || NEUTRAL_PAL);
    S.pal = S.palTarget.map((c) => c.slice());
    void getComputedStyle(E.root).getPropertyValue('--p');
    E.root.style.transition = '';
    S.autoOpenedAt = opts && opts.auto ? Date.now() : 0;
    S.autoReason = opts && opts.auto;
    S.wantAudio = true;
    // YouTube's own fullscreen player would cover the screen, so take fullscreen over from it
    if (document.fullscreenElement && document.fullscreenElement !== E.root) E.root.requestFullscreen().catch(() => {});
    E.root.classList.add('np-open');
    document.documentElement.style.overflow = 'hidden';
    hookAudio();
    refreshTrack(true);
    runChecks();
    refreshQueue(true);
    requestAnimationFrame(() => anchorQueue(false));
    tickClock();
    S.timers.push(setInterval(() => refreshTrack(false), 250));
    S.timers.push(setInterval(() => refreshQueue(false), 800));
    S.timers.push(setInterval(tickClock, 1000));
    burnIn();
    S.timers.push(setInterval(burnIn, 20000));
    S.raf = requestAnimationFrame(frame);
    requestWakeLock();
    poke();
  }

  function close() {
    S.opening = false;
    if (!S.open) return;
    S.open = false;
    hideTip();
    E.root.classList.remove('np-open', 'np-idle', 'np-ad');
    S.adOn = false;
    document.documentElement.style.overflow = '';
    cancelAnimationFrame(S.raf);
    S.timers.forEach(clearInterval); S.timers = [];
    clearTimeout(S.idleT);
    if (S.lock) { S.lock.release().catch(() => {}); S.lock = null; }
    if (document.fullscreenElement === E.root) document.exitFullscreen().catch(() => {});
  }

  function poke() {
    if (!S.open) return;
    E.root.classList.remove('np-idle');
    armIdle();
  }

  function armIdle() {
    clearTimeout(S.idleT);
    S.idleT = setTimeout(() => {
      E.root.classList.add('np-idle');
      hideTip();
      E.hpanel.classList.remove('show');
      anchorQueue(true);
      setTimeout(() => { if (E.root.classList.contains('np-idle') && !S.qBrowsing) anchorQueue(true); }, 1300); // after rows finish resizing
    }, S.pointerIn ? Math.max(prefs.idleMs, prefs.idleHoverMs) : prefs.idleMs);
  }

  function toast(msg, ms = 1800) {
    E.toast.textContent = msg;
    E.toast.classList.add('show');
    clearTimeout(E.toastT);
    E.toastT = setTimeout(() => E.toast.classList.remove('show'), ms);
  }

  /* Tooltips: shown after a short hover (instantly when moving between buttons), positioned below the
     toolbar or above the player controls, kept inside the screen, and refreshed live when a click changes state. */
  function setTip(el, tip) {
    el._tip = tip;
    el.removeAttribute('title');
    if (!el._tipBound) {
      el._tipBound = true;
      el.addEventListener('pointerenter', () => {
        clearTimeout(S.tipT);
        const quick = performance.now() - (S.tipHiddenAt || 0) < 500 || E.tip.classList.contains('show');
        S.tipT = setTimeout(() => showTip(el), quick ? 0 : 380);
      });
      el.addEventListener('pointerleave', hideTip);
    }
    if (S.tipFor === el && E.tip.classList.contains('show')) showTip(el);
  }
  function showTip(el) {
    if (!el._tip || !S.open || E.root.classList.contains('np-idle')) return;
    const t = el._tip;
    E.tip.replaceChildren(...[h('b', { text: t.label }), t.key ? h('kbd', { text: t.key }) : null, t.state ? h('span', { text: t.state }) : null].filter(Boolean));
    S.tipFor = el;
    const rr = E.root.getBoundingClientRect(), br = el.getBoundingClientRect();
    const tw = E.tip.offsetWidth, th = E.tip.offsetHeight, above = t.place === 'above';
    const cx = br.left + br.width / 2 - rr.left;
    const left = clamp(cx - tw / 2, 12, rr.width - tw - 12);
    const top = above ? br.top - rr.top - th - 12 : br.bottom - rr.top + 12;
    E.tip.style.left = left + 'px'; E.tip.style.top = top + 'px';
    E.tip.style.transformOrigin = (cx - left) + 'px ' + (above ? '100%' : '0');
    E.tip.style.setProperty('--tdy', above ? '6px' : '-6px');
    E.tip.classList.add('show');
  }
  function hideTip() {
    clearTimeout(S.tipT);
    if (E.tip && E.tip.classList.contains('show')) { E.tip.classList.remove('show'); S.tipHiddenAt = performance.now(); }
    S.tipFor = null;
  }

  async function requestWakeLock() {
    try {
      if (S.open && !S.lock && 'wakeLock' in navigator && document.visibilityState === 'visible') {
        S.lock = await navigator.wakeLock.request('screen');
        S.lock.addEventListener('release', () => { S.lock = null; });
      }
    } catch (e) { /* not allowed; ignore */ }
  }
  document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') requestWakeLock(); });

  function tickClock() {
    roll(E.clockRoll, new Date().toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' }).replace(/\s?[AP]M$/i, ''));
  }

  /* Burn-in protection: the layout wanders up to ~10 px along a slow Lissajous path (minutes per cycle),
     eased by a 20 s linear transition, so it moves about 0.1 px per second: never visible as motion. */
  function burnIn() {
    const t = Date.now() / 60000;
    E.root.style.setProperty('--bx', (10 * Math.sin((t / 7.3) * TAU)).toFixed(2) + 'px');
    E.root.style.setProperty('--by', (8 * Math.sin((t / 11.7) * TAU + 1)).toFixed(2) + 'px');
  }

  /* ------------------------------------------------------------ rolling digits */
  function rollEl() { return h('span', { class: 'np-roll' }); }
  function mkSlot(c) {
    const sl = h('span', { class: 'np-slot' });
    sl.dataset.c = c;
    if (c) sl.append(h('span', { class: 'np-g', text: c }));
    return sl;
  }
  function glyphOut(g, delay) {
    g.classList.remove('in'); g.classList.add('out');
    g.style.animationDelay = delay + 'ms';
    setTimeout(() => g.remove(), 450 + delay);
  }
  function roll(el, str, down) {
    if (el._v === str) return;
    const prev = el._v;
    el._v = str;
    el.classList.toggle('down', !!down);
    if (prev == null || !S.open) { el.replaceChildren(...[...str].map(mkSlot)); return; }
    const chars = [...str];
    const slots = [...el.children].filter((x) => !x.classList.contains('gone'));
    while (slots.length < chars.length) { const sl = mkSlot(''); el.prepend(sl); slots.unshift(sl); }
    while (slots.length > chars.length) {
      const sl = slots.shift(); sl.classList.add('gone');
      const g = sl.querySelector('.np-g:not(.out)'); if (g) glyphOut(g, 0);
      setTimeout(() => sl.remove(), 420);
    }
    let k = 0;
    for (let i = chars.length - 1; i >= 0; i--) {
      const sl = slots[i], c = chars[i];
      if (sl.dataset.c === c) continue;
      const delay = k * 40;
      const old = sl.querySelector('.np-g:not(.out)');
      if (old) glyphOut(old, delay);
      const g = h('span', { class: 'np-g in', text: c });
      g.style.animationDelay = delay + 'ms';
      sl.append(g);
      sl.dataset.c = c;
      k++;
    }
  }

  /* ------------------------------------------------------------ player control */
  function clickPB(sel) {
    const host = $('ytmusic-player-bar ' + sel);
    if (!host) return;
    (host.querySelector('button') || host).click();
  }
  const prev = () => (YT ? ytPrev() : clickPB('.previous-button'));
  const next = () => (YT ? ytCall('nextVideo') : clickPB('.next-button'));
  const playPause = () => (YT ? ytPlayPause() : clickPB('#play-pause-button'));

  /* Track-relative [current, duration] in seconds.
     YT Music plays songs back to back by loading the next song into the same <video> element, so
     video.currentTime/duration can span two songs. Prefer the player's own per-track API, checked
     against the player bar's progress slider. Fall back to the <video> element only if both are missing. */
  function getTimes() {
    if (YT && ytAd()) return S.adTimes || [0, 0]; // an ad plays in the same player: hold the song's position
    const t = trackTimes();
    if (YT) S.adTimes = t;
    return t;
  }
  function trackTimes() {
    let c = NaN, d = NaN;
    const mp = W.document.getElementById('movie_player');
    try {
      if (mp && typeof mp.getDuration === 'function') { d = +mp.getDuration(); c = +mp.getCurrentTime(); }
    } catch (e) { /* ignore */ }
    const sl = $('ytmusic-player-bar #progress-bar');
    const sd = sl ? +sl.getAttribute('aria-valuemax') : NaN;
    const sc = sl ? +sl.getAttribute('aria-valuenow') : NaN;
    if (sd > 0 && (!(d > 0) || Math.abs(d - sd) > 2)) { d = sd; if (!(c >= 0) || c > sd || Math.abs(c - sc) > 3) c = sc; }
    if (!(d > 0) || !isFinite(d)) {
      const v = video();
      if (v && isFinite(v.duration) && v.duration > 0) { d = v.duration; c = v.currentTime; }
    }
    if (!(d > 0) || !isFinite(d)) return [0, 0];
    return [clamp(c || 0, 0, d), d];
  }

  function seekClick(e) {
    const [, d] = getTimes();
    if (!d) return;
    const r = E.pcan.getBoundingClientRect();
    const t = clamp((e.clientX - r.left) / r.width, 0, 1) * d;
    const mp = W.document.getElementById('movie_player');
    if (mp && typeof mp.seekTo === 'function') mp.seekTo(t, true);
    else { const v = video(); if (v) v.currentTime = t; }
  }

  function toggleFs() {
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
    else E.root.requestFullscreen().catch(() => {});
  }
  function toggleQueue() { prefs.queue = !prefs.queue; savePrefs(); applyPrefs(); }
  function cycleMode() {
    const i = MODES.findIndex((m) => m[0] === prefs.mode);
    prefs.mode = MODES[(i + 1) % MODES.length][0];
    savePrefs(); applyPrefs();
    if (S.audioFailed && prefs.mode !== 'off') toast('Visualizer unavailable: another extension is using the audio');
    else toast('Visualizer: ' + MODES.find((m) => m[0] === prefs.mode)[1]);
  }
  function toggleAutoOpen() {
    prefs.autoOpen = !prefs.autoOpen; savePrefs();
    if (S.built) { applyPrefs(); toast(prefs.autoOpen ? `Auto-open on: ${prefs.awaySec} s after you switch away, or ${prefs.autoMin} min idle here` : 'Auto-open off: open with \\ or the monitor icon'); }
  }
  function cycleShape() {
    S.shapeFrom = prefs.shape; S.shapeT0 = performance.now();
    const i = SHAPES.findIndex((m) => m[0] === prefs.shape);
    prefs.shape = SHAPES[(i + 1) % SHAPES.length][0];
    savePrefs(); applyPrefs();
    toast('Art shape: ' + SHAPES.find((m) => m[0] === prefs.shape)[1]);
  }

  /* ------------------------------------------------------------ track info */
  function resizeGoogleImg(u, size) {
    const slash = u.lastIndexOf('/'), eq = u.lastIndexOf('=');
    return (eq > slash ? u.slice(0, eq) : u) + `=w${size}-h${size}-l90-rj`;
  }
  function hiRes(u) {
    if (!u) return u;
    if (/googleusercontent\.com/.test(u)) return resizeGoogleImg(u, 1200);
    if (/ytimg\.com\/vi/.test(u)) return u.replace(/\/[a-z]*default\.jpg.*$/, '/maxresdefault.jpg');
    return u;
  }
  const smallArt = (u) => (u && /googleusercontent\.com/.test(u) ? resizeGoogleImg(u, 96) : u);

  function readTrack() {
    if (YT) return ytTrack();
    const pb = $('ytmusic-player-bar');
    const md = W.navigator.mediaSession && W.navigator.mediaSession.metadata;
    const parts = (txt(pb, '.subtitle .byline') || txt(pb, '.byline'))
      .split('•').map((s) => s.trim()).filter((s) => s && !/\b(views?|likes?|plays?)\b/i.test(s));
    const year = parts.find((p) => /^\d{4}$/.test(p)) || '';
    const title = (md && md.title) || txt(pb, '.title');
    const artist = (md && md.artist) || parts[0] || '';
    const album = (md && md.album) || parts.find((p, i) => i > 0 && p !== year) || '';
    // The cover from the same place as the title: the player bar's image is swapped a moment after the title
    // changes, which used to start each song change with the old cover. (Video thumbnails, on i.ytimg.com,
    // still come from the player bar as before.)
    let art = '';
    const mdArt = md && md.artwork && md.artwork.length ? md.artwork[md.artwork.length - 1].src : '';
    const img = pb && pb.querySelector('img.image');
    if (/googleusercontent\.com/.test(mdArt)) art = mdArt;
    else if (img && img.src && !img.src.startsWith('data:')) art = img.src;
    else art = mdArt;
    return { title, artist, album, year, art };
  }

  const titleLen = (len) => (len <= 14 ? 's' : len <= 26 ? 'm' : len <= 44 ? 'l' : 'xl');

  // Title split into per-letter spans (grouped by word so lines still wrap between words).
  function splitTitle(el, text) {
    const out = [];
    let i = 0;
    for (const part of text.split(/(\s+)/)) {
      if (!part) continue;
      if (/^\s+$/.test(part)) { out.push(' '); continue; }
      const w = h('span', { class: 'np-w' });
      for (const ch of part) { const c = h('span', { class: 'np-c', text: ch }); c.style.setProperty('--i', String(i++)); w.append(c); }
      out.push(w);
    }
    el.replaceChildren(...out);
    el.setAttribute('aria-label', text);
  }
  function setTrackText(t) {
    splitTitle(E.title, t.title || 'Nothing playing');
    E.title.dataset.len = titleLen((t.title || '').length);
    E.artist.textContent = t.artist;
    E.album.textContent = [t.album, t.year].filter(Boolean).join('  ·  ');
    for (const el of [E.title, E.artist, E.album]) { el.classList.remove('np-out', 'np-in'); void el.offsetWidth; el.classList.add('np-in'); }
    if (S.open && !S.qBrowsing) anchorQueue(true); // a title of another length starts higher or lower
  }

  /* Thumbs up/down mirror YT Music's own like buttons in the player bar. State comes from the renderer's
     like-status attribute (LIKE / DISLIKE / INDIFFERENT), which doesn't depend on the page language; the two
     buttons are used by position (like first, dislike second). Note: disliking a song makes YT Music skip it. */
  const likeRenderer = () => $('ytmusic-player-bar ytmusic-like-button-renderer');
  function likeStatus() { if (YT) return ytLikeStatus(); const r = likeRenderer(); return r ? r.getAttribute('like-status') || (r.data && r.data.likeStatus) || 'INDIFFERENT' : null; }
  function syncRating(pop) {
    const st = likeStatus();
    E.likeBtn.hidden = E.dislikeBtn.hidden = !feat('like') || st == null;
    if (st === S.likeSt && !pop) return;
    S.likeSt = st;
    const liked = st === 'LIKE', disliked = st === 'DISLIKE';
    E.likeBtn.classList.toggle('np-on', liked); E.dislikeBtn.classList.toggle('np-on', disliked);
    setIcon(E.likeBtn, liked ? 'likeOn' : 'likeOff'); setIcon(E.dislikeBtn, disliked ? 'dislikeOn' : 'dislikeOff');
    E.likeBtn.setAttribute('aria-pressed', String(liked)); E.dislikeBtn.setAttribute('aria-pressed', String(disliked));
    setTip(E.likeBtn, { label: liked ? 'Liked' : 'Like', key: '+', place: 'above', state: liked ? `In your Liked ${YT ? 'videos' : 'music'}. Click to remove` : `Add to your Liked ${YT ? 'videos' : 'music'}` });
    setTip(E.dislikeBtn, { label: disliked ? 'Disliked' : 'Dislike', key: '-', place: 'above', state: disliked ? 'Click to undo' : YT ? 'Tell YouTube you don\u2019t like it' : 'YouTube Music will skip it and play less like it' });
    if (pop) { const b = pop === 'LIKE' ? E.likeBtn : E.dislikeBtn; b.classList.remove('np-pop'); void b.offsetWidth; b.classList.add('np-pop'); }
  }
  function rate(which) {
    const r = YT ? null : likeRenderer();
    const btns = YT ? ytLikeBtns() || [] : r ? [...r.querySelectorAll('button')] : [];
    const b = which === 'LIKE' ? btns[0] : btns[1];
    if (!b) { report('like', false, `Couldn't find ${APP}'s like buttons.`); toast(`Couldn't do that. ${APP} may have changed (see the ⚠ button)`, 4000); return; }
    const before = likeStatus();
    b.click();
    if (before !== which) { // optimistic: show the new state and pop right away
      S.likeSt = null;
      const fake = which;
      E.likeBtn.classList.toggle('np-on', fake === 'LIKE'); E.dislikeBtn.classList.toggle('np-on', fake === 'DISLIKE');
      setIcon(E.likeBtn, fake === 'LIKE' ? 'likeOn' : 'likeOff'); setIcon(E.dislikeBtn, fake === 'DISLIKE' ? 'dislikeOn' : 'dislikeOff');
      const pb = fake === 'LIKE' ? E.likeBtn : E.dislikeBtn; pb.classList.remove('np-pop'); void pb.offsetWidth; pb.classList.add('np-pop');
    }
    setTimeout(() => {
      if (likeStatus() === before) report('like', false, `${APP} didn't register a like/dislike.`);
      else report('like', true, '', true);
      S.likeSt = null; syncRating();
    }, 1200);
  }

  function refreshTrack(force) {
    syncRating();
    if (YT && ytAd() !== !!S.adOn) {
      // Ads: the screen steps aside, so the ad and YouTube's own Skip button (which only takes real clicks) are
      // there to see, and comes back with the music. In our own fullscreen it stays, holding the song, and says why.
      S.adOn = ytAd();
      E.root.classList.toggle('np-ad', S.adOn && document.fullscreenElement !== E.root);
      if (S.adOn && document.fullscreenElement === E.root) toast('Ad playing. The music continues after it', 600000);
      else if (!S.adOn) E.toast.classList.remove('show');
      if (S.adOn) hideTip();
    }
    const t = readTrack();
    if (!t) return; // youtube.com: a new video's details are still on their way
    const key = t.title + '|' + t.artist + '|' + t.art;
    if (!force && key === S.trackKey) return;
    // A new title with the old cover: the cover usually follows within a moment, so wait for it (up to 0.6 s)
    // and change once. If it doesn't come, it's the same album.
    if (!force && S.shownT && t.title !== S.shownT.title && t.art === S.shownT.art) {
      if (!S.settleT0) S.settleT0 = performance.now();
      if (performance.now() - S.settleT0 < 600) return;
    }
    S.settleT0 = 0;
    S.shownT = t;
    const changed = S.trackKey && key !== S.trackKey;
    S.trackKey = key;
    clearTimeout(S.textT);
    if (changed && S.open) {
      // letters leave first, then the new title springs in; the cover shape does a little twirl meanwhile
      for (const el of [E.title, E.artist, E.album]) { el.classList.remove('np-in'); el.classList.add('np-out'); }
      S.textT = setTimeout(() => setTrackText(t), 460);
      // the spin/bloom starts with the background sweep when a new cover loads; if the cover stays the same
      // (same album), or the image is slow, it starts right away / after 600 ms at the latest
      clearTimeout(S.burstWait);
      if (hiRes(t.art) && hiRes(t.art) !== S.artUrl) S.burstWait = setTimeout(startBurst, 600); else startBurst();
    } else setTrackText(t);
    const big = hiRes(t.art);
    if (big && big !== S.artUrl) { S.artUrl = big; loadArt(big, t.art); }
  }

  function crossfade(a, b, url, live) {
    const on = a.classList.contains('on') ? a : b;
    const off = on === a ? b : a;
    off.src = url;
    if (live !== undefined) off.classList.toggle('np-live', live);
    off.classList.add('on');
    on.classList.remove('on');
  }

  function startBurst() {
    S.burstWait = 0;
    if (performance.now() - S.burstT0 < 1700) return; // already running
    S.burstT0 = performance.now(); S.burstRot = S.shapeRot;
  }
  // The new cover spreads across the background in a widening, soft-edged circle centred on the album art.
  function sweepBg(url, live) {
    const incoming = E.bgA.classList.contains('on') ? E.bgB : E.bgA;
    const outgoing = incoming === E.bgA ? E.bgB : E.bgA;
    const br = E.bgWrap.getBoundingClientRect(), ar = E.artWrap.getBoundingClientRect();
    const cx = ar.left + ar.width / 2, cy = ar.top + ar.height / 2;
    incoming.style.setProperty('--ox', (((cx - br.left) / br.width) * 100).toFixed(1) + '%');
    incoming.style.setProperty('--oy', (((cy - br.top) / br.height) * 100).toFixed(1) + '%');
    incoming.src = url;
    incoming.classList.toggle('np-live', live);
    incoming.style.zIndex = '2'; outgoing.style.zIndex = '1';
    incoming.classList.remove('np-reveal'); void incoming.offsetWidth;
    incoming.classList.add('on', 'np-reveal');
    clearTimeout(S.sweepT);
    S.sweepT = setTimeout(() => { outgoing.classList.remove('on'); incoming.classList.remove('np-reveal'); }, 2300);
  }

  function loadArt(url, fallback) {
    const img = new Image();
    const bg = blurredBg(smallArt(fallback || url)).then((src) => ({ src, live: false }), () => ({ src: url, live: true }));
    img.onload = () => {
      if (S.artUrl !== url) return;
      // a missing maxresdefault.jpg is a 404 that still sends an image (YouTube's grey 120×90 "…" placeholder)
      if (/ytimg\.com\/vi/.test(url) && img.naturalWidth <= 120) { img.onerror(); return; }
      bg.then(({ src, live }) => {
        if (S.artUrl !== url) return;
        const first = !E.artA.classList.contains('on') && !E.artB.classList.contains('on');
        crossfade(E.artA, E.artB, url);
        if (first || !S.open) crossfade(E.bgA, E.bgB, src, live); else { sweepBg(src, live); if (S.burstWait) { clearTimeout(S.burstWait); S.burstWait = 0; startBurst(); } }
        E.artWrap.classList.remove('np-swap'); void E.artWrap.offsetWidth; E.artWrap.classList.add('np-swap');
        extractPalette(smallArt(fallback || url));
      });
    };
    img.onerror = () => {
      if (fallback && fallback !== url && S.artUrl === url) { S.artUrl = fallback; loadArt(fallback, null); }
    };
    img.src = url;
  }

  /* ------------------------------------------------------------ dynamic color (Material-style tonal scheme from the cover) */
  const palCache = new Map();
  function getBitmap(url) {
    if (typeof GM_xmlhttpRequest === 'function') {
      return new Promise((res, rej) => GM_xmlhttpRequest({
        method: 'GET', url, responseType: 'blob', timeout: 10000,
        onload: (r) => (r.status < 400 && r.response ? createImageBitmap(r.response).then(res, rej) : rej(new Error('http'))),
        onerror: rej, ontimeout: rej,
      }));
    }
    return fetch(url, { mode: 'cors' }).then((r) => r.blob()).then((b) => createImageBitmap(b));
  }

  // The background is the cover blurred once into a small image, not blurred live: a 90px CSS blur on a layer
  // bigger than the screen, re-masked on every frame of the sweep, flickered black on a full-screen Retina
  // MacBook (2056×1329 at 2×: ~17M pixels a frame). After that much blur, ~160px holds all the detail there is.
  const BG_PX = 160, bgCache = new Map();
  function blurredBg(src) {
    if (!src) return Promise.reject(new Error('no art'));
    let p = bgCache.get(src);
    if (p) { bgCache.delete(src); bgCache.set(src, p); return p; }
    p = getBitmap(src).then((bmp) => new Promise((res, rej) => {
      const vw = window.innerWidth || 1600, vh = window.innerHeight || 900; // .np-bg is the screen plus 12% on each side
      const w = vw >= vh ? BG_PX : Math.round(BG_PX * vw / vh), h = vw >= vh ? Math.round(BG_PX * vh / vw) : BG_PX;
      const c = document.createElement('canvas'); c.width = w; c.height = h;
      const x = c.getContext('2d');
      if (!x || !('filter' in x)) { rej(new Error('no canvas filter')); return; }
      x.filter = `blur(${(90 * w / (vw * 1.24)).toFixed(2)}px) saturate(1.4) brightness(.55)`;
      x.imageSmoothingQuality = 'high';
      const k = Math.max(w / bmp.width, h / bmp.height), dw = bmp.width * k, dh = bmp.height * k; // object-fit: cover
      x.drawImage(bmp, (w - dw) / 2, (h - dh) / 2, dw, dh);
      c.toBlob((b) => (b ? res(URL.createObjectURL(b)) : rej(new Error('blob'))));
    }));
    bgCache.set(src, p);
    p.catch(() => bgCache.delete(src));
    if (bgCache.size > 6) { // the oldest: not on screen any more (only the last two ever are)
      const [old, op] = bgCache.entries().next().value;
      bgCache.delete(old); op.then((u) => URL.revokeObjectURL(u), () => {});
    }
    return p;
  }

  // The next song's cover and colours, fetched ahead (from its queue thumbnail, the same image), so a song
  // change between albums doesn't wait for two downloads before it can start.
  function prefetchArt(u) {
    const big = hiRes(u), small = smallArt(u);
    if (!big || S.prefetched === big) return;
    S.prefetched = big;
    new Image().src = big;
    if (small) { warmPalette(small).catch(() => {}); blurredBg(small).catch(() => {}); }
  }
  // A cover's palette, computed once (concurrent asks share the download).
  const palPending = new Map();
  function warmPalette(url) {
    if (palCache.has(url)) return Promise.resolve(palCache.get(url));
    if (!palPending.has(url)) {
      palPending.set(url, getBitmap(url).then((bmp) => { const p = paletteFrom(bmp); palCache.set(url, p); return p; })
        .finally(() => palPending.delete(url)));
    }
    return palPending.get(url);
  }
  // While the screen is closed, keep the playing song's colors ready (from the small cover only), so opening,
  // by hand or automatically, starts in them.
  function warmColors() {
    if (S.open || S.opening || document.hidden) return;
    const t = readTrack(), small = t && t.art ? smallArt(t.art) : '';
    if (small && !palCache.has(small)) warmPalette(small).catch(() => {});
  }
  setInterval(warmColors, 3000);

  function extractPalette(url) {
    if (!url) return;
    S.palUrl = url;
    if (palCache.has(url)) { applyScheme(palCache.get(url)); return; }
    warmPalette(url).then((p) => { if (S.palUrl === url) applyScheme(p); }).catch(() => { /* keep previous colors */ });
  }

  function rgb2hsl(r, g, b) {
    r /= 255; g /= 255; b /= 255;
    const mx = Math.max(r, g, b), mn = Math.min(r, g, b), l = (mx + mn) / 2;
    if (mx === mn) return [0, 0, l];
    const d = mx - mn, s = l > 0.5 ? d / (2 - mx - mn) : d / (mx + mn);
    const hh = mx === r ? (g - b) / d + (g < b ? 6 : 0) : mx === g ? (b - r) / d + 2 : (r - g) / d + 4;
    return [hh / 6, s, l];
  }
  function hsl2rgb(hh, s, l) {
    if (s === 0) return [l * 255, l * 255, l * 255];
    const q = l < 0.5 ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
    const f = (t) => { t = ((t % 1) + 1) % 1; return t < 1 / 6 ? p + (q - p) * 6 * t : t < 1 / 2 ? q : t < 2 / 3 ? p + (q - p) * (2 / 3 - t) * 6 : p; };
    return [f(hh + 1 / 3) * 255, f(hh) * 255, f(hh - 1 / 3) * 255];
  }
  const dist = (a, b) => Math.hypot(a[0] - b[0], a[1] - b[1], a[2] - b[2]);

  /* Two passes over a 64x64 copy of the cover:
     - "accents": vivid hues, found by sorting colorful pixels into 24 hue slices (15° each), so a yellow
       that covers 8% of a mostly-grey cover still counts. Each slice is ranked by how much of the cover it
       covers and how colorful it is; up to 5 distinct hues (at least 30° apart) are kept. A muted cover
       with fewer than 3 vivid hues gets a second, softer pass (chroma ≥ .10 instead of .16) for more
       distinct hues, e.g. the dark olive leaves on a beige-and-red cover.
     - "dominant": the most common colors overall (used only when the cover has no real color). */
  function paletteFrom(bmp) {
    const N = 64, total = N * N;
    const c = document.createElement('canvas');
    c.width = c.height = N;
    const x = c.getContext('2d', { willReadFrequently: true });
    x.drawImage(bmp, 0, 0, N, N);
    const d = x.getImageData(0, 0, N, N).data;
    const buckets = new Map();
    const bins = Array.from({ length: 24 }, () => ({ n: 0, r: 0, g: 0, b: 0, c: 0 }));
    const soft = Array.from({ length: 24 }, () => ({ n: 0, r: 0, g: 0, b: 0, c: 0 })); // chroma ≥ .10
    for (let i = 0; i < d.length; i += 4) {
      const r = d[i], g = d[i + 1], b = d[i + 2];
      const key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
      let o = buckets.get(key);
      if (!o) buckets.set(key, (o = { n: 0, r: 0, g: 0, b: 0 }));
      o.n++; o.r += r; o.g += g; o.b += b;
      const [hh, ss, ll] = rgb2hsl(r, g, b);
      const chroma = ss * (1 - Math.abs(2 * ll - 1));
      if (chroma >= 0.1 && ll >= 0.15 && ll <= 0.9) {
        for (const set of chroma >= 0.16 ? [bins, soft] : [soft]) {
          const bin = set[Math.floor(hh * 24) % 24];
          bin.n++; bin.r += r; bin.g += g; bin.b += b; bin.c += chroma;
        }
      }
    }
    const accents = [];
    const ranked = (set) => set.map((bn, i) => ({ i, share: bn.n / total, chroma: bn.n ? bn.c / bn.n : 0, rgb: bn.n ? [bn.r / bn.n, bn.g / bn.n, bn.b / bn.n] : null }))
      .filter((o) => o.share >= 0.004)
      .map((o) => ({ ...o, score: Math.sqrt(o.share) * (0.35 + o.chroma) }))
      .sort((p, q) => q.score - p.score);
    const take = (cand) => {
      for (const o of cand) {
        if (accents.length === 5) break;
        if (accents.every((a) => { const dd = Math.abs(a.i - o.i); return Math.min(dd, 24 - dd) >= 2; })) accents.push(o);
      }
    };
    take(ranked(bins));
    if (accents.length < 3) take(ranked(soft)); // muted cover: add its softer, distinct hues
    const dom = [...buckets.values()].map((o) => {
      const rgbv = [o.r / o.n, o.g / o.n, o.b / o.n];
      const [, ss, ll] = rgb2hsl(...rgbv);
      return { rgb: rgbv, score: o.n * (0.2 + ss * 1.8) * (ll < 0.1 || ll > 0.93 ? 0.12 : 1) };
    }).sort((p, q) => q.score - p.score);
    const dominant = [];
    for (const cd of dom) {
      if (dominant.every((p) => dist(p, cd.rgb) > 85)) dominant.push(cd.rgb);
      if (dominant.length === 3) break;
    }
    return { accents: accents.map((o) => ({ rgb: o.rgb, share: o.share })), dominant: dominant.length ? dominant : [[139, 123, 255]] };
  }

  function tone(c, L) {
    const [hh, ss] = rgb2hsl(...c);
    return hsl2rgb(hh, ss < 0.12 ? ss : clamp(ss * 1.15 + 0.1, 0.5, 1), L);
  }

  // Dark-theme roles, following Material's tone mapping (primary T80, container T30, surfaces T6-T22...)
  function scheme(cols) {
    const [h1, s1] = rgb2hsl(...cols[0]);
    const chroma = s1 < 0.1 ? s1 : clamp(s1, 0.45, 0.9);
    // tertiary: another cover color with a distinct hue that you can actually see (chroma, not HSL saturation,
    // which is high for a near-black navy); otherwise the primary's own hue, quieter. Never a made-up hue.
    let h3 = h1, c3 = chroma * 0.5;
    for (const c of cols.slice(1)) {
      const [hh, ss, ll] = rgb2hsl(...c);
      const dh = Math.min(Math.abs(hh - h1), 1 - Math.abs(hh - h1));
      if (ss * (1 - Math.abs(2 * ll - 1)) >= 0.16 && dh > 0.07) { h3 = hh; c3 = clamp(ss, 0.4, 0.85); break; }
    }
    const T = (hh, cc, t) => hsl2rgb(hh, cc, t / 100);
    const n = chroma * 0.16, nv = chroma * 0.22;
    return {
      p: T(h1, chroma, 80), 'on-p': T(h1, chroma, 20), pc: T(h1, chroma * 0.8, 30), 'on-pc': T(h1, chroma, 90),
      sc: T(h1, chroma * 0.32, 27), 'on-sc': T(h1, chroma * 0.4, 90),
      t: T(h3, c3, 80), tc: T(h3, c3 * 0.8, 30), 'on-tc': T(h3, c3, 90),
      s: T(h1, n, 6), s1: T(h1, n, 12), s2: T(h1, n, 17), s3: T(h1, n, 22),
      'on-s': T(h1, n, 92), 'on-sv': T(h1, nv, 78), out: T(h1, nv, 55), inv: T(h1, n, 90), 'on-inv': T(h1, n, 20),
      v1: T(h1, chroma, 70), v2: T(h3, c3, 72), v3: T(h1, chroma, 86),
    };
  }

  // Five gradient stops for the visualizer, left (bass) to right (treble), most prominent hue first.
  function vizStops(acc, sc) {
    if (!acc.length) return [sc.v1, sc.v2, sc.v3, sc.v2, sc.v1];
    if (acc.length === 1) { const a = acc[0]; return [tone(a, 0.56), tone(a, 0.64), tone(a, 0.74), tone(a, 0.64), tone(a, 0.56)]; }
    const t = acc.map((a) => tone(a, 0.64));
    return Array.from({ length: 5 }, (_, k) => t[Math.min(t.length - 1, Math.floor((k * t.length) / 5))]);
  }

  function applyScheme(pal) {
    // Like Material's source-color scoring: a vivid hue covering at least 1% of the cover beats a larger grey area.
    const strong = pal.accents.filter((a) => a.share >= 0.01).map((a) => a.rgb);
    const sc = scheme(strong.length ? [...strong, ...pal.dominant] : pal.dominant);
    const css = (c) => `rgb(${c.map(Math.round).join(',')})`;
    for (const r of ROLES) E.root.style.setProperty('--' + r, css(sc[r]));
    S.palTarget = vizStops(pal.accents.map((a) => a.rgb), sc);
    S.prog = { p: sc.p, track: sc.s3 };
  }

  /* ------------------------------------------------------------ queue */
  /* YT Music's own Autoplay switch lives in the (hidden) player page's queue tab. */
  const apToggle = () => (YT ? $('#movie_player .ytp-autonav-toggle-button') : $('ytmusic-tab-renderer #automix') || $('#automix'));
  function autoplayOn() {
    const t = apToggle();
    if (YT) return !t || t.getAttribute('aria-checked') === 'true';
    if (t) return !!(t.checked || t.getAttribute('aria-pressed') === 'true' || t.getAttribute('aria-checked') === 'true' || t.hasAttribute('checked'));
    const a = $('ytmusic-player-queue #automix-contents');
    return a ? getComputedStyle(a).display !== 'none' : true;
  }
  function toggleAutoplay() {
    const t = apToggle();
    if (!t) { toast(`Couldn't find ${APP}'s Autoplay switch`); return; }
    const before = autoplayOn();
    (YT ? t.closest('button') || t : t).click();
    setTimeout(() => {
      const now = autoplayOn();
      refreshQueue(true);
      toast(now === before ? `Autoplay didn't change. Try ${APP}'s own switch` : 'Autoplay ' + (now ? 'on' : 'off'));
    }, 300);
  }

  /* Upcoming tracks after the selected one. Suggested (autoplay) tracks live in #automix-contents;
     they are skipped while Autoplay is off, because YT Music won't play them. */
  function readQueue() {
    if (YT) return ytQueue();
    const ap = autoplayOn();
    const items = $$('ytmusic-player-queue-item').filter((x) => !x.closest('#counterpart-renderer'));
    const sel = items.findIndex((x) => x.hasAttribute('selected'));
    return (sel >= 0 ? items.slice(sel + 1) : items)
      .map((el) => ({ el, auto: !!el.closest('#automix-contents') }))
      .filter((x) => ap || !x.auto)
      .slice(0, 14)
      .map((x) => ({ ...x, title: txt(x.el, '.song-title'), by: txt(x.el, '.byline'), dur: txt(x.el, '.duration'), img: queueThumb(x.el) }));
  }

  function queueThumb(el) {
    const im = el.querySelector('img');
    if (im && im.src && /^https?:/.test(im.src)) return im.src;
    try {
      const d = el.data || (el.__data && el.__data.data);
      const th = d && d.thumbnail && d.thumbnail.thumbnails;
      if (th && th.length) return th[th.length - 1].url;
    } catch (e) { /* ignore */ }
    return '';
  }

  // Tracks before the current one (most recent last), i.e. what's been played in this queue.
  // Songs already played (oldest first), followed by the current song (flagged `current`).
  function readHistory() {
    if (YT) return ytHistory();
    const items = $$('ytmusic-player-queue-item').filter((x) => !x.closest('#counterpart-renderer'));
    const sel = items.findIndex((x) => x.hasAttribute('selected'));
    if (sel < 0) return [];
    return items.slice(Math.max(0, sel - 30), sel + 1).map((el, k, arr) => ({
      el, current: k === arr.length - 1, auto: !!el.closest('#automix-contents'),
      title: txt(el, '.song-title'), by: txt(el, '.byline'), dur: txt(el, '.duration'), img: queueThumb(el),
    }));
  }
  function clickQueueEl(el) {
    (el.querySelector('ytmusic-play-button-renderer .content-wrapper') || el.querySelector('ytmusic-play-button-renderer') ||
      el.querySelector('.song-info') || el).click();
  }

  // Scroll position at which "Up next" sits at the top, with ~30 px of the last played track peeking above it.
  /* "Up next" rests level with the top of the song title beside it (or with the cover's top when the player is
     stacked), idle or not: waking only brings history in above it and the rest of the queue below, without moving it.
     The panel scrolls to put it there, with room added above the list when the history is too short to reach. */
  function queueRest() {
    if (W.matchMedia('(max-aspect-ratio:4/5)').matches) return 30; // portrait: the queue is a band under the player
    const center = E.artWrap.parentElement;
    const stacked = getComputedStyle(center).flexDirection === 'column';
    const top = stacked ? center.getBoundingClientRect().top : E.title.getBoundingClientRect().top + E.title.offsetHeight * TITLE_CAP;
    return Math.max(24, Math.round(top - E.qscroll.getBoundingClientRect().top - E.upHead.offsetHeight * HEAD_CAP));
  }
  const TITLE_CAP = 0.1, HEAD_CAP = 0.36; // from each box's top to its letters' top, roughly, so the letters line up
  function queueAnchor() {
    const pad = parseFloat(E.qscroll.style.paddingTop) || 0, rest = queueRest();
    const need = Math.max(0, rest - (E.upHead.offsetTop - pad));
    if (Math.abs(need - pad) > 1) E.qscroll.style.paddingTop = need + 'px';
    return Math.max(0, E.upHead.offsetTop - rest);
  }
  function anchorQueue(smooth) {
    S.qBrowsing = false;
    S.qProg = performance.now() + (smooth ? 900 : 50);
    E.qscroll.scrollTo({ top: queueAnchor(), behavior: smooth ? 'smooth' : 'instant' });
  }

  function qbtn(ic, label, fn, state) {
    const b = h('button', { class: 'np-qbtn', 'aria-label': label, onclick: (e) => { e.stopPropagation(); fn(); } }, icon(ic));
    setTip(b, { label, state, place: 'above' });
    return b;
  }
  // Drag handle: a visual cue + tooltip; dragging works from anywhere on the row.
  function qhandle() {
    const b = h('span', { class: 'np-qbtn np-qhandle', 'aria-hidden': 'true' }, icon('drag'));
    setTip(b, { label: 'Drag to reorder', state: 'Or grab the song anywhere and drag it up or down', place: 'above' });
    return b;
  }
  // A queue row; `acts` = quick-action buttons shown in place of the duration on hover.
  function queueRow(it, cls, title, onclick, acts) {
    const row = h('li', { class: cls.join(' '), 'aria-label': title, onclick: (e) => { e.stopPropagation(); onclick(); } },
      it.img ? h('img', { src: smallArt(it.img), alt: '', loading: 'lazy' }) : h('div', { class: 'np-qph' }),
      h('div', { class: 'np-qtext' }, h('div', { class: 'np-qt', text: it.title }), h('div', { class: 'np-qb', text: it.by })),
      h('div', { class: 'np-qend' }, h('div', { class: 'np-qd', text: it.dur }), acts && acts.length ? h('div', { class: 'np-qact' }, acts) : null));
    row._it = it;
    return row;
  }

  function renderHistory(force) {
    const hist = readHistory();
    const sig = hist.map((x) => x.title + '\u0001' + x.by + '\u0001' + x.img + '\u0001' + x.current).join('\u0002');
    if (!force && sig === S.hsig) return false;
    S.hsig = sig;
    const past = hist.filter((x) => !x.current);
    E.prev.hidden = !hist.length;
    E.phead.hidden = !past.length;
    E.plist.replaceChildren(...hist.map((it, k) => {
      const own = !it.auto && feat('reorder');
      const acts = [];
      let row;
      if (it.current) {
        if (own) acts.push(qhandle());
        row = queueRow(it, ['np-qitem', 'np-past', 'np-current'].concat(own ? ['np-drag'] : []), 'Now playing. Click to play or pause', () => playPause(), acts);
        const qd = row.querySelector('.np-qd');
        qd.replaceChildren(h('span', { class: 'np-eqmini', 'aria-label': 'Now playing' }, h('i'), h('i'), h('i')));
        return row;
      }
      const cls = ['np-qitem', 'np-past'];
      if (k === 0) cls.push('np-gfirst');
      if (k === past.length - 1) cls.push('np-glast');
      if (feat('reorder')) acts.push(qbtn('playNext', 'Play next', () => playNext(it), 'Play “' + it.title + '” again right after this song'));
      if (!it.auto && feat('menu')) acts.push(qbtn('remove', 'Remove from queue', () => removeItem(it, row), 'Take “' + it.title + '” out of your queue'));
      if (own) { cls.push('np-drag'); acts.push(qhandle()); }
      row = queueRow(it, cls, 'Play again', () => { const fresh = readHistory()[k]; if (fresh) (YT ? ytPlay(fresh) : clickQueueEl(fresh.el)); }, acts);
      return row;
    }));
    return true;
  }

  function playQueueItem(i) {
    const it = readQueue()[i];
    if (!it) return;
    if (YT) { ytPlay(it); return; }
    const target = it.el.querySelector('ytmusic-play-button-renderer .content-wrapper') ||
      it.el.querySelector('ytmusic-play-button-renderer') || it.el.querySelector('.song-info') || it.el;
    target.click();
  }

  function refreshQueue(force) {
    if (S.dragging) return;
    const ap = autoplayOn();
    E.apSwitch.setAttribute('aria-checked', String(ap));
    if (E.apLabel._ap !== ap) {
      E.apLabel._ap = ap;
      setTip(E.apLabel, { label: 'Autoplay', key: 'A', state: ap ? 'On: similar songs keep playing after your queue ends' : 'Off: music stops when your queue ends' });
    }
    // keep the view steady: rest on Up next, or (if the user scrolled up into history) keep what they're looking at
    const before = E.upHead.offsetTop, scrolled = E.qscroll.scrollTop;
    const snap = flipSnap();
    const histChanged = renderHistory(force);
    const q = readQueue();
    if (q[0] && q[0].img) prefetchArt(q[0].img);
    const sig = ap + '|' + q.map((x) => x.title + '\u0001' + x.by + '\u0001' + x.img + '\u0001' + x.auto).join('\u0002');
    if (!force && sig === S.qsig) { if (histChanged) settleQueue(before, scrolled, snap); return; }
    S.qsig = sig;
    const out = [];
    q.forEach((it, i) => {
      const startsAuto = it.auto && (i === 0 || !q[i - 1].auto);
      if (startsAuto) {
        const dv = h('li', { class: 'np-qdiv' }, icon('sparkle'), h('span', { text: 'Autoplay' }), h('small', { text: 'suggested' }));
        dv.style.setProperty('--i', String(i));
        out.push(dv);
      }
      const cls = ['np-qitem'];
      if (i === 0 || startsAuto) cls.push('np-gfirst');
      if (i === q.length - 1 || (!it.auto && q[i + 1] && q[i + 1].auto)) cls.push('np-glast');
      if (it.auto) cls.push('np-auto');
      const acts = [];
      if (i > 0 && (it.auto ? feat('menu') : feat('reorder'))) acts.push(qbtn('playNext', 'Play next', () => playNext(it), (it.auto ? 'Add this suggestion to your queue, right after the current song' : 'Move it to right after the current song')));
      if (!it.auto && feat('menu')) acts.push(qbtn('remove', 'Remove from queue', () => removeItem(it, row), 'Take “' + it.title + '” out of your queue'));
      if (!it.auto && feat('reorder')) { cls.push('np-drag'); acts.push(qhandle()); }
      const row = queueRow(it, cls, it.auto ? 'Suggested by Autoplay. Play now' : feat('reorder') ? 'Play now. Drag to reorder' : 'Play now', () => playQueueItem(i), acts);
      row.style.setProperty('--i', String(i));
      out.push(row);
    });
    if (!q.length) out.push(h('li', { class: 'np-qempty', text: ap ? 'Nothing queued' : 'End of your queue. Turn on Autoplay to keep the music going.' }));
    else if (!ap) out.push(h('li', { class: 'np-qempty', text: 'End of your queue. Autoplay is off.' }));
    E.qlist.replaceChildren(...out);
    E.qscroll.classList.toggle('np-noup', !q.length); // nothing up next: the heading also fades out when idle
    E.root.classList.toggle('np-noup', !q.length);      // ...and the player glides to the centre (see CSS)
    settleQueue(before, scrolled, snap);
  }
  function settleQueue(before, scrolled, snap) {
    if (!S.qBrowsing) anchorQueue(false);
    else { S.qProg = performance.now() + 50; E.qscroll.scrollTop = scrolled + (E.upHead.offsetTop - before); }
    flipPlay(snap);
  }
  /* FLIP: when the lists are rebuilt (after a drag, a removal or a song change), each song glides from where it
     was on screen to its new place, and the Up next heading moves with them; new songs fade in. */
  function flipRows() {
    const out = [], seen = {};
    for (const r of E.qscroll.querySelectorAll('.np-qitem')) {
      const k = r._it ? r._it.title + '|' + r._it.by : r.textContent;
      seen[k] = (seen[k] || 0) + 1;
      out.push([k + '#' + seen[k], r]);
    }
    out.push(['__head', E.upHead], ['__phead', E.phead]);
    return out;
  }
  function flipSnap() {
    if (!S.open || !S.built) return null;
    const m = new Map();
    for (const [k, el] of flipRows()) if (el.getClientRects().length) m.set(k, el.getBoundingClientRect().top);
    return m;
  }
  function flipPlay(snap) {
    if (!snap || !snap.size) return;
    for (const [k, el] of flipRows()) {
      if (!el.getClientRects().length) continue;
      const old = snap.get(k);
      if (old == null) { if (k[0] !== '_') el.animate([{ opacity: 0, transform: 'scale(.96)' }, { opacity: 1, transform: 'none' }], { duration: 350, easing: 'ease-out' }); continue; }
      const dy = old - el.getBoundingClientRect().top;
      if (Math.abs(dy) > 1 && Math.abs(dy) < 1200) el.animate([{ transform: `translateY(${dy}px)` }, { transform: 'translateY(0)' }], { duration: 520, easing: SPRING_SOFT });
    }
  }

  /* ------------------------------------------------------------ queue actions
     Reordering uses YT Music's own drop path: its drag helper moves the row in #contents and then fires
     "ytmusic-reorderable-list-drop"; the queue reads the row's new position and updates its own data.
     Remove / Play next (for suggestions) click YT Music's row menu, matching options by icon (not language)
     and only clicking an option whose action is identical to that row's own menu data. */
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const queueEl = () => $('ytmusic-player-queue');
  const qContents = () => { const q = queueEl(); return q && q.querySelector('#contents'); };
  function topRow(item) { const c = qContents(); let el = item; while (el && el.parentElement !== c) el = el.parentElement; return el; }
  const selectedItem = () => $$('ytmusic-player-queue-item').filter((x) => !x.closest('#counterpart-renderer')).find((x) => x.hasAttribute('selected'));
  function queueKeys() {
    const q = queueEl();
    try { return (q.data || []).map((d) => { const j = JSON.stringify(d); const m = j.match(/"videoId":"([^"]+)"/); return (m ? m[1] : '') + j.length; }); } catch (e) { return null; }
  }
  function moveInQueue(srcItem, dstItem, after) {
    const q = queueEl(), c = qContents(), a = topRow(srcItem), b = topRow(dstItem);
    if (!q || !c || !a || !b || a === b) return false;
    const before = queueKeys();
    c.insertBefore(a, after ? b.nextSibling : b);
    q.dispatchEvent(new CustomEvent('ytmusic-reorderable-list-drop', { bubbles: true, composed: true, detail: { dragEl: a } }));
    setTimeout(() => {
      const now = queueKeys();
      if (before && now && before.join() === now.join()) {
        report('reorder', false, "YouTube Music didn't accept a queue move.");
        toast("Couldn't move that song. YouTube Music may have changed (see the ⚠ button)", 4000);
      } else report('reorder', true, '', true);
      refreshQueue(true);
    }, 650);
    return true;
  }
  const epOf = (d) => { const e = Object.assign({}, d && d.serviceEndpoint); delete e.clickTrackingParams; return JSON.stringify(e); };
  async function ytmMenu(item, iconType) {
    const mr = item.querySelector('ytmusic-menu-renderer');
    const mine = mr && mr.data && (mr.data.items || []).map((x) => x.menuServiceItemRenderer).filter(Boolean).find((x) => x.icon && x.icon.iconType === iconType);
    const opener = mr && mr.querySelector('yt-button-shape button, button, tp-yt-paper-icon-button');
    if (!mine || !opener) return false;
    opener.click();
    for (let t = 0; t < 20; t++) {
      await sleep(80);
      const pop = [...document.querySelectorAll('ytmusic-menu-popup-renderer')].find((p) => p.getClientRects().length);
      const opt = pop && [...pop.querySelectorAll('ytmusic-menu-service-item-renderer')].find((o) => o.data && o.data.icon && o.data.icon.iconType === iconType);
      if (opt && epOf(opt.data) === epOf(mine)) { (opt.querySelector('tp-yt-paper-item') || opt).click(); return true; }
    }
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', code: 'Escape', keyCode: 27, bubbles: true }));
    const dd = document.querySelector('tp-yt-iron-dropdown');
    if (dd && dd.close && dd.getClientRects().length) dd.close();
    return false;
  }
  function playNext(it) {
    if (!it.auto && feat('reorder')) {
      const sel = selectedItem();
      if (sel && moveInQueue(it.el, sel, true)) { toast('“' + it.title + '” plays next'); return; }
    }
    ytmMenu(it.el, 'QUEUE_PLAY_NEXT').then((ok) => {
      if (ok) { toast('“' + it.title + '” plays next'); setTimeout(() => refreshQueue(true), 700); }
      else { report('menu', false, "Couldn't find Play next in a song's menu."); toast("Couldn't do that. YouTube Music may have changed (see the ⚠ button)", 4000); }
    });
  }
  async function removeItem(it, row) {
    row.classList.add('np-gone');
    const ok = await ytmMenu(it.el, 'REMOVE');
    if (!ok) {
      row.classList.remove('np-gone');
      report('menu', false, "Couldn't find Remove from queue in a song's menu.");
      toast("Couldn't remove that song. YouTube Music may have changed (see the ⚠ button)", 4000);
      return;
    }
    toast('Removed “' + it.title + '”');
    setTimeout(() => {
      if (it.el.isConnected && readQueue().some((x) => x.el === it.el)) report('menu', false, 'A song stayed in the queue after Remove.');
      else report('menu', true, '', true);
      refreshQueue(true);
    }, 900);
  }

  /* Drag to reorder (own queue only): the row lifts and follows the pointer, the others spring aside,
     the list auto-scrolls near its edges, and the drop is handed to YT Music as above. */
  function onRowPointerDown(e) {
    const row = e.target.closest('.np-qitem.np-drag');
    if (!row || e.button !== 0 || (e.target.closest('.np-qbtn') && !e.target.closest('.np-qhandle'))) return;
    const rows = [...E.qscroll.querySelectorAll('.np-qitem.np-drag')]; // played + current + upcoming (own queue), in queue order
    const d = { row, rows, from: rows.indexOf(row), to: rows.indexOf(row), y0: e.clientY, s0: E.qscroll.scrollTop, y: e.clientY, active: false, id: e.pointerId };
    const move = (ev) => {
      if (ev.pointerId !== d.id) return;
      d.y = ev.clientY;
      if (!d.active) {
        if (Math.abs(d.y - d.y0) < 6) return;
        d.active = true; S.dragging = true;
        const sr = E.qscroll.getBoundingClientRect(), st = E.qscroll.scrollTop;
        d.tops = rows.map((r) => r.getBoundingClientRect().top - sr.top + st); // positions in scroll content (spans both sections)
        d.hh = row.offsetHeight;
        row.classList.add('np-lift'); E.qscroll.classList.add('np-dragging'); E.root.classList.add('np-dragging');
        hideTip();
        try { row.setPointerCapture(d.id); } catch (err) { /* ignore */ }
        const tick = () => { if (!d.active) return; autoScroll(d); layout(d); d.raf = requestAnimationFrame(tick); };
        d.raf = requestAnimationFrame(tick);
      }
      layout(d);
    };
    const up = (ev) => {
      if (ev.pointerId !== d.id) return;
      window.removeEventListener('pointermove', move, true);
      window.removeEventListener('pointerup', up, true);
      window.removeEventListener('pointercancel', up, true);
      if (!d.active) return;
      d.active = false; cancelAnimationFrame(d.raf);
      S.noClickUntil = performance.now() + 300;
      E.root.classList.remove('np-dragging');
      row.classList.remove('np-lift');
      row.classList.add('np-drop');
      const cleanup = () => { E.qscroll.classList.remove('np-dragging'); rows.forEach((r) => { r.style.transform = ''; r.classList.remove('np-drop'); }); };
      S.dragging = false;
      if (d.to !== d.from) {
        // glide into the new slot and hold the layout until the list is rebuilt from YT Music's updated queue
        row.style.transform = `translateY(${d.tops[d.to] - d.tops[d.from]}px)`;
        if (!moveInQueue(row._it.el, rows[d.to]._it.el, d.to > d.from)) { cleanup(); refreshQueue(true); }
        setTimeout(() => { if (row.isConnected) cleanup(); }, 1200);
      } else { row.style.transform = ''; setTimeout(cleanup, 450); }
      poke();
    };
    window.addEventListener('pointermove', move, true);
    window.addEventListener('pointerup', up, true);
    window.addEventListener('pointercancel', up, true);
  }
  // Rows slide into their neighbour's exact slot, so gaps (like the Up next heading) are respected.
  function layout(d) {
    const dy = d.y - d.y0 + (E.qscroll.scrollTop - d.s0);
    d.row.style.transform = `translateY(${dy}px) scale(1.03)`;
    const center = d.tops[d.from] + d.hh / 2 + dy;
    let to = 0;
    for (let j = 0; j < d.rows.length; j++) if (j !== d.from && d.tops[j] + d.hh / 2 < center) to++;
    d.to = to;
    d.rows.forEach((r, j) => {
      if (j === d.from) return;
      let off = 0;
      if (d.from < j && j <= to) off = d.tops[j - 1] - d.tops[j];
      else if (to <= j && j < d.from) off = d.tops[j + 1] - d.tops[j];
      r.style.transform = off ? `translateY(${off}px)` : '';
    });
  }
  function autoScroll(d) {
    const r = E.qscroll.getBoundingClientRect(), edge = 56;
    if (d.y < r.top + edge) E.qscroll.scrollTop -= Math.ceil((r.top + edge - d.y) / 6);
    else if (d.y > r.bottom - edge) E.qscroll.scrollTop += Math.ceil((d.y - (r.bottom - edge)) / 6);
  }

  /* ------------------------------------------------------------ youtube.com
     Everything comes from the watch player (#movie_player) and its watch-next data, not from the page's layout:
     - The song: the description's "Music" card (clean title, artist, album and a square cover on
       yt3.googleusercontent.com). Without one, the video's title minus tags like "(Official Video)", split at
       "Artist - Title", and the video's thumbnail.
     - Music or not (auto-open is for music only): that card, the video's Music category, or a "- Topic" channel.
     - Up next: the playlist / Mix panel, or the one video Autoplay will play next.
     - Previously played: the playlist panel, or the videos played in this tab.
     - Previous / Next / Play: the player's own API. An ad holds the screen on the last song. */
  const ytAd = () => { const p = mp(); return !!(p && p.classList.contains('ad-showing')); };
  function ytVideoId() { try { const d = mp().getVideoData(); return (d && d.video_id) || ''; } catch (e) { return ''; } }
  function ytCall(fn) { const p = mp(); if (p && typeof p[fn] === 'function') p[fn](); }
  function ytPlayPause() { const p = mp(); if (p) (p.getPlayerState() === 1 ? p.pauseVideo() : p.playVideo()); }
  const ytSignedIn = () => { try { return !!(W.ytcfg && W.ytcfg.get('LOGGED_IN')); } catch (e) { return false; } };
  // The watch-next data, only once it belongs to the video that's playing (it arrives a moment after the video).
  function ytWatchNext(id) {
    try {
      const wn = mp().getWatchNextResponse();
      const cur = wn && wn.currentVideoEndpoint && wn.currentVideoEndpoint.watchEndpoint;
      return cur && cur.videoId === id ? wn : null;
    } catch (e) { return null; }
  }
  const ytThumb = (id) => `https://i.ytimg.com/vi/${id}/mqdefault.jpg`; // 16:9 without black bars; hiRes() asks for maxres
  const normT = (x) => (x || '').toLowerCase().replace(/\([^)]*\)|\[[^\]]*\]/g, '').replace(/[^\p{L}\p{N}]+/gu, '');
  function findAll(o, key, out = [], depth = 0) {
    if (!o || typeof o !== 'object' || depth > 60) return out;
    if (Array.isArray(o)) { for (const x of o) findAll(x, key, out, depth + 1); return out; }
    for (const k in o) { if (k === key) out.push(o[k]); else findAll(o[k], key, out, depth + 1); }
    return out;
  }
  // The "Music" section lists each song used in the video. One card, or the one named in the video's title, is this song.
  function ytMusicCard(wn, videoTitle) {
    const cards = [], seen = new Set();
    for (const c of findAll(wn, 'videoAttributeViewModel')) {
      if (!c || c.orientation !== 'VIDEO_ATTRIBUTE_ORIENTATION_HORIZONTAL' || c.imageStyle !== 'VIDEO_ATTRIBUTE_IMAGE_STYLE_SQUARE' || !c.title || !c.subtitle) continue;
      const k = c.title + '\u0001' + c.subtitle;
      if (!seen.has(k)) { seen.add(k); cards.push(c); }
    }
    if (cards.length === 1) return cards[0];
    const vt = normT(videoTitle);
    return cards.find((c) => normT(c.title) && vt.includes(normT(c.title))) || null;
  }
  const VIDEO_TAGS = /\s*[([【]([^)\]】]*?(official|video|audio|lyrics?|visuali[sz]er|remaster(ed)?|\bhd\b|\bhq\b|\b4k\b|\bmv\b|m\/v)[^)\]】]*)[)\]】]/gi;
  // A version tag ending the part after the dash ("… - Shiloh's Version", "… - Slowed + Reverb") isn't a song title.
  const VERSION_TAIL = /\b(version|remix|mix|edit|cover|acoustic|instrumental|karaoke|slowed|sped[\s-]?up|reverb|nightcore)\s*$/i;
  function ytParseTitle(title, channel) {
    const t = title.replace(VIDEO_TAGS, '').replace(/\s*\|.*$/, '').trim() || title;
    const ch = channel.replace(/\s*-\s*Topic$/i, '').replace(/VEVO$/i, '').trim();
    const m = t.match(/^(.+?)\s+[-–—]\s+(.+)$/);
    if (m) {
      const left = m[1].trim(), right = m[2].trim().replace(/^["“](.*)["”]$/, '$1'), nc = normT(ch);
      if (nc && normT(left) === nc) return { artist: left, title: right }; // "Channel - Song": certain
      if (nc && normT(right) === nc) return { artist: right, title: left }; // "Song - Channel"
      // "Artist - Title", unless the left reads like a description ("End of Beginning by DJO but it's CINEMATIC")
      // or the right is just a version tag: then it's one title, by the channel
      if (!/\sby\s/i.test(left) && !VERSION_TAIL.test(right.replace(/\s*[([][^)\]]*[)\]]/g, ''))) return { artist: left, title: right };
    }
    return { artist: ch, title: t };
  }
  function ytTrack() {
    const p = mp();
    if (!p || ytAd()) return S.ytLast;
    const id = ytVideoId();
    if (!id) return S.ytLast;
    if (S.ytInfo && S.ytInfo.id === id) return ytSettle(S.ytInfo.track);
    const wn = ytWatchNext(id);
    if (!wn) { // give the page's data a moment, so a new video doesn't show its raw title first
      if (S.ytWaitId !== id) { S.ytWaitId = id; S.ytWaitT = Date.now(); }
      if (Date.now() - S.ytWaitT < 2500) return S.ytLast;
    }
    let vd = {}, pr = null;
    try { vd = p.getVideoData() || {}; pr = p.getPlayerResponse(); } catch (e) { /* ignore */ }
    const md = W.navigator.mediaSession && W.navigator.mediaSession.metadata;
    const vtitle = vd.title || (md && md.title) || '';
    const channel = vd.author || (md && md.artist) || '';
    if (!vtitle) return S.ytLast;
    const card = wn && ytMusicCard(wn, vtitle);
    const mf = pr && pr.microformat && pr.microformat.playerMicroformatRenderer;
    const topic = /\s-\sTopic$/.test(channel);
    const music = !!card || topic || !!(mf && mf.category === 'Music');
    let t;
    if (card) {
      const src = card.image && card.image.sources && card.image.sources[0];
      t = { title: card.title, artist: card.subtitle, album: (card.secondarySubtitle && card.secondarySubtitle.content) || '', year: '', art: (src && src.url) || ytThumb(id) };
    } else if (music) t = { ...ytParseTitle(vtitle, channel), album: '', year: '', art: ytThumb(id) };
    else t = { title: vtitle, artist: channel, album: '', year: '', art: ytThumb(id) }; // not a song: as YouTube shows it
    t.id = id;
    t.music = music;
    t.still = topic; // an auto-generated "Topic" upload is the cover on screen, not a video
    if (wn) S.ytInfo = { id, track: t };
    return ytSettle(t);
  }
  // Keeps this tab's own history: each new video pushes the last one; going back to it pops it again.
  function ytSettle(t) {
    const last = S.ytLast;
    if (last && last.id !== t.id) {
      const h = S.ytHist;
      if (h.length && h[h.length - 1].id === t.id) h.pop();
      else { h.push(last); if (h.length > 30) h.shift(); }
    }
    S.ytLast = t;
    return t;
  }
  // The playlist (or Mix) panel's rows, when something is played from one.
  function ytPanelRows() {
    let id = '';
    try { id = mp().getPlaylistId() || ''; } catch (e) { /* ignore */ }
    if (!id) return [];
    const panel = $$('ytd-playlist-panel-renderer#playlist').find((x) => x.querySelector('ytd-playlist-panel-video-renderer[selected]'));
    return panel ? $$('#items > ytd-playlist-panel-video-renderer', panel) : [];
  }
  // While music plays, queue rows read like songs too: "Toto - Africa (Official HD Video)" by TOTO becomes "Africa" by Toto.
  function ytRowText(title, channel) {
    if (!(S.ytLast && S.ytLast.music)) return { title, by: channel };
    const t = ytParseTitle(title, channel);
    return { title: t.title, by: t.artist };
  }
  function ytRow(el) {
    const d = el.data || (el.__data && el.__data.data) || {};
    const id = d.videoId || '';
    const dur = (d.lengthText && d.lengthText.simpleText) || txt(el, 'badge-shape') || txt(el, 'ytd-thumbnail-overlay-time-status-renderer');
    return { el, id, auto: false, ...ytRowText(txt(el, '#video-title'), txt(el, '#byline')), dur, img: id ? ytThumb(id) : queueThumb(el) };
  }
  // The single video Autoplay will play next (when not in a playlist), from the watch-next data.
  function ytAutoplayNext() {
    const id = ytVideoId(), wn = ytWatchNext(id);
    if (!wn) return null;
    if (S.ytNext && S.ytNext.for === id) return S.ytNext.it;
    let it = null;
    try {
      const res = wn.contents.twoColumnWatchNextResults;
      const nid = res.autoplay.autoplay.sets[0].autoplayVideo.watchEndpoint.videoId;
      const lk = findAll(res.secondaryResults, 'lockupViewModel').find((l) => l.contentId === nid);
      const cv = !lk && findAll(res.secondaryResults, 'compactVideoRenderer').find((c) => c.videoId === nid);
      let title = '', by = '', dur = '';
      if (lk) {
        const m = lk.metadata.lockupMetadataViewModel;
        title = m.title.content;
        try { by = m.metadata.contentMetadataViewModel.metadataRows[0].metadataParts[0].text.content; } catch (e) { /* ignore */ }
        dur = (findAll(lk.contentImage, 'thumbnailBadgeViewModel')[0] || {}).text || '';
      } else if (cv) {
        title = cv.title.simpleText || '';
        by = (cv.shortBylineText && cv.shortBylineText.runs[0].text) || '';
        dur = (cv.lengthText && cv.lengthText.simpleText) || '';
      }
      if (title) it = { el: null, id: nid, auto: true, ...ytRowText(title, by), dur, img: ytThumb(nid) };
    } catch (e) { it = null; }
    S.ytNext = { for: id, it };
    return it;
  }
  function ytQueue() {
    const rows = ytPanelRows();
    if (rows.length) {
      const sel = rows.findIndex((r) => r.hasAttribute('selected'));
      return rows.slice(sel + 1, sel + 15).map(ytRow);
    }
    const ap = autoplayOn() && ytAutoplayNext();
    return ap ? [ap] : [];
  }
  function ytHistory() {
    const rows = ytPanelRows();
    if (rows.length) {
      const sel = rows.findIndex((r) => r.hasAttribute('selected'));
      if (sel < 0) return [];
      return rows.slice(Math.max(0, sel - 30), sel + 1).map((el, k, arr) => ({ ...ytRow(el), current: k === arr.length - 1 }));
    }
    const cur = S.ytLast;
    if (!cur) return [];
    const item = (t, current) => ({ el: null, id: t.id, auto: false, title: t.title, by: t.artist, dur: '', img: t.art, current });
    return S.ytHist.slice(-30).map((t) => item(t, false)).concat([item(cur, true)]);
  }
  // Opens a video the way YouTube's own links do (no page reload).
  function ytNavigate(id) {
    const app = $('ytd-app');
    if (!app) { location.href = '/watch?v=' + id; return; }
    app.dispatchEvent(new CustomEvent('yt-navigate', { bubbles: true, composed: true, detail: { endpoint: {
      commandMetadata: { webCommandMetadata: { url: '/watch?v=' + id, webPageType: 'WEB_PAGE_TYPE_WATCH', rootVe: 3832 } },
      watchEndpoint: { videoId: id } } } }));
  }
  function ytPlay(it) {
    if (it.el) { (it.el.querySelector('a#wc-endpoint') || it.el.querySelector('a') || it.el).click(); return; }
    if (it.auto) { ytCall('nextVideo'); return; }
    if (it.id) ytNavigate(it.id);
  }
  // Previous: restart the song if it's past 3 s, else the playlist's previous song, else the one played before in this tab.
  function ytPrev() {
    const p = mp();
    if (!p) return;
    const rows = ytPanelRows();
    if (getTimes()[0] > 3) p.seekTo(0, true);
    else if (rows.findIndex((r) => r.hasAttribute('selected')) > 0) p.previousVideo();
    else if (S.ytHist.length) ytNavigate(S.ytHist[S.ytHist.length - 1].id);
    else p.seekTo(0, true);
  }
  // Thumbs: the watch page's like / dislike buttons (aria-pressed). Hidden when signed out (they only ask you to sign in).
  function ytLikeBtns() {
    if (!ytSignedIn()) return null;
    const m = $('ytd-watch-metadata');
    const l = m && m.querySelector('like-button-view-model button'), d = m && m.querySelector('dislike-button-view-model button');
    return l && d ? [l, d] : null;
  }
  function ytLikeStatus() {
    const b = ytLikeBtns();
    if (!b) return null;
    return b[0].getAttribute('aria-pressed') === 'true' ? 'LIKE' : b[1].getAttribute('aria-pressed') === 'true' ? 'DISLIKE' : 'INDIFFERENT';
  }
  // Launcher: in the player's control bar, next to the fullscreen button.
  const ytLaunchAnchor = () => $('#movie_player .ytp-right-controls .ytp-fullscreen-button');
  function ytLauncher() {
    const anchor = ytLaunchAnchor();
    let b = document.getElementById('ytmnp-launch');
    if (!anchor || (b && b.nextElementSibling === anchor)) return;
    if (b) b.remove();
    b = h('button', {
      id: 'ytmnp-launch', class: 'np-ytp', title: 'Now Playing screen  ( \\ )', 'aria-label': 'Open Now Playing screen',
      onclick: (e) => { e.stopPropagation(); e.preventDefault(); open(); },
    }, icon('screen'));
    if (bad().length) b.classList.add('np-badge');
    anchor.parentElement.insertBefore(b, anchor);
  }
  // Follow the song even while the screen is closed: auto-open needs to know it's music, and Previous needs the tab's history.
  if (YT) setInterval(() => { if (!S.open) ytTrack(); }, 1000);

  /* ------------------------------------------------------------ self-check
     Each feature depends on a specific part of YT Music's page. These checks run quietly (on load, on open
     and every 30 s while a song is loaded). A feature is only flagged after failing twice in a row, so brief
     glitches during page changes don't count. Flagged features are switched off individually; everything
     else keeps working. The only signals are a small ⚠ toolbar button, a dot on the launcher icon, and one
     snackbar per session, with a details panel that can open a pre-filled GitHub issue. */
  const HEALTH = YT ? [
    { id: 'launcher', name: 'Open button in the player', fix: 'Press \\ to open the screen.', test: () => location.pathname !== '/watch' || !!ytLaunchAnchor() },
    { id: 'track', name: 'Song title and artist', test: () => !!(ytVideoId() && readTrack()) },
    { id: 'controls', name: 'Play, previous and next', test: () => { const p = mp(); return !!p && ['playVideo', 'pauseVideo', 'nextVideo', 'previousVideo', 'seekTo'].every((f) => typeof p[f] === 'function'); } },
    { id: 'timing', name: 'Song position and length', test: () => { const p = mp(); return !!(p && typeof p.getDuration === 'function'); } },
    { id: 'queue', name: 'Up next and Previously played', test: () => { const p = mp(); return !!(p && typeof p.getWatchNextResponse === 'function'); } },
    { id: 'like', name: 'Like and dislike', fix: 'The thumbs buttons are hidden.', test: () => location.pathname !== '/watch' || !ytSignedIn() || !!ytLikeBtns() },
    { id: 'autoplay', name: 'Autoplay switch', fix: 'The switch is hidden.', test: () => location.pathname !== '/watch' || !!apToggle() },
    { id: 'audio', name: 'Visualizer audio', fix: 'The visualizer stays flat; everything else works.', test: () => !S.audioFailed },
  ] : [
    { id: 'launcher', name: 'Open button in the player bar', fix: 'A floating button is shown instead.',
      test: () => !!($('ytmusic-player-bar .expand-button')) },
    { id: 'track', name: 'Song title and artist', test: () => !!((W.navigator.mediaSession && W.navigator.mediaSession.metadata && W.navigator.mediaSession.metadata.title) || txt($('ytmusic-player-bar'), '.title')) },
    { id: 'art', name: 'Album art', test: () => !!(($('ytmusic-player-bar img.image') || {}).src || (W.navigator.mediaSession && W.navigator.mediaSession.metadata && W.navigator.mediaSession.metadata.artwork.length)) },
    { id: 'controls', name: 'Play, previous and next', test: () => ['.previous-button', '#play-pause-button', '.next-button'].every((x) => $('ytmusic-player-bar ' + x)) },
    { id: 'timing', name: 'Song position and length', test: () => { const mp = W.document.getElementById('movie_player'); return !!((mp && typeof mp.getDuration === 'function') || $('ytmusic-player-bar #progress-bar')); } },
    { id: 'queue', name: 'Up next and Previously played', test: () => $$('ytmusic-player-queue-item').length > 0 && !!selectedItem() },
    { id: 'reorder', name: 'Reordering and Play next', fix: 'Dragging is turned off. Play next uses the song menu where possible.',
      test: () => { const q = queueEl(); return !!(q && q.querySelector('#contents') && Array.isArray(q.data)); } },
    { id: 'menu', name: 'Remove from queue', fix: 'The Remove button is hidden.', test: () => !!$('ytmusic-player-queue-item ytmusic-menu-renderer') },
    { id: 'like', name: 'Like and dislike', fix: 'The thumbs buttons are hidden.', test: () => { const r = likeRenderer(); return !!(r && r.querySelectorAll('button').length >= 2); } },
    { id: 'autoplay', name: 'Autoplay switch', fix: 'The switch is hidden; suggestions are still shown when YouTube Music plays them.', test: () => !!apToggle() },
    { id: 'audio', name: 'Visualizer audio', fix: 'The visualizer stays flat; everything else works.', test: () => !S.audioFailed },
  ];
  const H = {};
  HEALTH.forEach((c) => { H[c.id] = { ok: true, fails: 0, note: '', rt: false }; });
  const feat = (id) => !!(H[id] && H[id].ok); // features a site doesn't have (reordering on youtube.com) are simply off
  /* report(id, ok, note): a passive check passes/fails (note empty), or a real action succeeded/failed (note
     given on failure, runtime=true on success). A failure seen during a real action stays flagged until a real
     action succeeds or the user presses "Check again"; passive checks alone can't clear it. */
  function report(id, ok, note, runtime) {
    const st = H[id];
    if (ok) {
      st.fails = 0;
      if (st.rt && !runtime) return;
      st.rt = false;
      if (!st.ok) { st.ok = true; st.note = ''; healthChanged(); }
      return;
    }
    st.fails++;
    if (note) { st.note = note; st.rt = true; }
    if (st.ok && (st.fails >= 2 || note)) { st.ok = false; console.warn('[YTM Now Playing] self-check:', id, st.note || 'check failed'); healthChanged(); }
  }
  function runChecks() {
    const v = video();
    const ready = v && (YT ? ytVideoId() && !ytAd() : txt($('ytmusic-player-bar'), '.title') || (W.navigator.mediaSession && W.navigator.mediaSession.metadata));
    for (const c of HEALTH) {
      if (!ready && c.id !== 'launcher') continue;
      if (c.id === 'audio' && !S.hookedVideo) continue;
      let ok = false;
      try { ok = !!c.test(); } catch (e) { ok = false; }
      report(c.id, ok);
    }
  }
  const bad = () => HEALTH.filter((c) => !H[c.id].ok);
  function healthChanged() {
    const n = bad().length;
    const lb = document.getElementById('ytmnp-launch');
    if (lb) lb.classList.toggle('np-badge', n > 0);
    if (!S.built) return;
    renderHealth();
    S.qsig = ''; S.hsig = '';
    if (S.open) refreshQueue(true);
    E.root.querySelector('.np-ap').style.display = feat('autoplay') ? '' : 'none';
    if (n && !S.healthToasted && S.open) {
      S.healthToasted = true;
      toast(APP + ' changed something, so ' + (n === 1 ? 'one feature is' : n + ' features are') + ' paused. Details under ⚠', 5000);
    }
  }
  function renderHealth() {
    const b = bad();
    E.healthBtn.hidden = !b.length;
    setTip(E.healthBtn, { label: 'Feature status', state: b.length ? b.length + (b.length === 1 ? ' feature' : ' features') + ' paused after a ' + APP + ' change. Click for details' : 'All features working' });
    E.hpanel.replaceChildren(
      h('h3', { class: 'np-htitle', text: b.length ? 'Some features are paused' : 'Everything is working' }),
      h('p', { class: 'np-hsub', text: b.length ? APP + ' changed part of its page that these features rely on, so they’re switched off for now. Everything else keeps working.' : 'All checks passed.' }),
      ...HEALTH.map((c) => {
        const st = H[c.id];
        return h('div', { class: 'np-hrow' + (st.ok ? '' : ' bad') }, icon(st.ok ? 'ok' : 'warn'),
          h('div', null, h('b', { text: c.name }), !st.ok ? h('small', { text: [st.note, c.fix].filter(Boolean).join(' ') || 'Couldn\u2019t find what this needs on ' + APP + '\u2019s page.' }) : null));
      }),
      h('div', { class: 'np-hbtns' },
        h('button', { class: 'np-tbtn', onclick: () => {
          HEALTH.forEach((c) => { const st = H[c.id]; st.rt = false; st.fails = 1; });
          runChecks();
          const n = bad().length;
          healthChanged();
          toast(n ? 'Checked again: ' + n + (n === 1 ? ' feature' : ' features') + ' still paused' : 'Checked again: everything is working');
        } }, 'Check again'),
        b.length ? h('button', { class: 'np-tbtn primary', onclick: reportIssue }, 'Report on GitHub') : null));
  }
  function toggleHealthPanel() { hideTip(); runChecks(); renderHealth(); E.hpanel.classList.toggle('show'); }
  function reportIssue() {
    const b = bad();
    const ver = (typeof GM_info !== 'undefined' && GM_info.script && GM_info.script.version) || '';
    const title = 'Self-check: ' + b.map((c) => c.name).join(', ');
    const body = 'The self-check flagged these features:\n\n' + b.map((c) => '- **' + c.name + '** (`' + c.id + '`): ' + (H[c.id].note || 'check failed')).join('\n') +
      '\n\nScript version: ' + ver + '\nBrowser: ' + navigator.userAgent + '\n';
    window.open('https://github.com/schultzisaiah/ytmusic-now-playing/issues/new?title=' + encodeURIComponent(title) + '&body=' + encodeURIComponent(body), '_blank', 'noopener');
  }
  setTimeout(runChecks, 8000);
  setInterval(() => { if (S.open || !document.hidden) runChecks(); }, 30000);

  /* ------------------------------------------------------------ audio / analyser */
  /* Taps the <video> element's audio for the analyser. Once an element is routed through Web Audio, a
     suspended AudioContext would silence it, so this only connects when the context is running (it needs a
     user gesture on the page). When opened automatically, the visualizer starts at the next click or key. */
  async function hookAudio() {
    const v = video();
    if (!v) return;
    if (v === S.hookedVideo) { if (S.ctx && S.ctx.state === 'suspended') S.ctx.resume().catch(() => {}); return; }
    if (S.hooking) return;
    S.hooking = true;
    try {
      if (!S.ctx) S.ctx = new (window.AudioContext || window.webkitAudioContext)();
      if (S.ctx.state !== 'running') {
        try { await Promise.race([S.ctx.resume(), new Promise((r) => setTimeout(r, 400))]); } catch (e) { /* ignore */ }
      }
      if (S.ctx.state !== 'running' || video() !== v) return;
      const src = S.ctx.createMediaElementSource(v);
      const an = S.ctx.createAnalyser();
      an.fftSize = 8192;
      an.smoothingTimeConstant = 0.72;
      an.minDecibels = -88;
      an.maxDecibels = -24;
      src.connect(S.ctx.destination); // keep sound flowing
      src.connect(an);
      // Stereo bars: one more analyser per channel, behind a splitter.
      const tap = () => {
        const a = S.ctx.createAnalyser();
        a.fftSize = an.fftSize; a.smoothingTimeConstant = an.smoothingTimeConstant;
        a.minDecibels = an.minDecibels; a.maxDecibels = an.maxDecibels;
        return a;
      };
      const split = S.ctx.createChannelSplitter(2);
      S.anL = tap(); S.anR = tap();
      src.connect(split); split.connect(S.anL, 0); split.connect(S.anR, 1);
      S.analyser = an;
      S.freq = new Uint8Array(an.frequencyBinCount);
      S.freqL = new Uint8Array(an.frequencyBinCount); S.freqR = new Uint8Array(an.frequencyBinCount);
      S.bandsN = 0;
      S.audioFailed = false;
      S.hookedVideo = v;
      v.addEventListener('play', () => { if (S.ctx.state === 'suspended') S.ctx.resume(); });
    } catch (e) {
      S.audioFailed = true;
      S.hookedVideo = v;
      console.warn('[YTM Now Playing] visualizer disabled:', e);
      setTimeout(() => toast('Visualizer unavailable: another extension (e.g. Musical Spectrum) is already using the audio', 4500), 600);
    } finally {
      S.hooking = false;
    }
  }
  ['pointerdown', 'keydown'].forEach((ev) => document.addEventListener(ev, () => {
    if (S.ctx && S.ctx.state === 'suspended') S.ctx.resume().catch(() => {});
    if (S.open && S.wantAudio && video() && video() !== S.hookedVideo) hookAudio();
  }, true));

  /* ------------------------------------------------------------ auto-open (screen saver)
     Two triggers, both only while music is playing and the page is actually visible (not a background tab):
     - away: the browser window lost focus (you're working in another window/app) for `awaySec` seconds;
     - idle: the page has focus but nothing was touched for `autoMin` minutes.
     If you come back to the window within 15 s of an "away" auto-open, it was probably just a glance, so the
     screen closes itself again. Note: focusing the browser's side panel or devtools also counts as "away". */
  let lastActivity = Date.now();
  let awaySince = document.hasFocus() ? 0 : Date.now();
  ['mousemove', 'pointerdown', 'keydown', 'wheel', 'touchstart', 'scroll'].forEach((ev) =>
    document.addEventListener(ev, () => { lastActivity = Date.now(); }, { capture: true, passive: true }));
  window.addEventListener('blur', () => { awaySince = Date.now(); });
  window.addEventListener('focus', () => {
    awaySince = 0;
    lastActivity = Date.now();
    if (S.open && S.autoReason === 'away' && Date.now() - S.autoOpenedAt < 15000) close();
  });
  setInterval(() => {
    if (S.open || !prefs.autoOpen || document.visibilityState !== 'visible') return;
    const v = video();
    if (!v || v.paused) return;
    // youtube.com: music only, never over an ad or YouTube's own fullscreen player. Sitting still in front
    // of a music video usually means watching it, so "idle" only counts for songs with a still picture.
    const yt = YT && ytTrack();
    if (YT && (!yt || !yt.music || ytAd() || document.fullscreenElement)) return;
    const now = Date.now();
    if (!document.hasFocus() && awaySince && now - awaySince >= prefs.awaySec * 1000) open({ auto: 'away' });
    else if (now - lastActivity >= prefs.autoMin * 60000 && (!YT || yt.still)) open({ auto: 'idle' });
  }, 1000);
  if (typeof GM_registerMenuCommand === 'function') {
    try {
      GM_registerMenuCommand('Open Now Playing screen', () => open());
      GM_registerMenuCommand('Run self-check', () => {
        runChecks(); runChecks();
        alert(HEALTH.map((c) => (H[c.id].ok ? '✓ ' : '⚠ ') + c.name + (H[c.id].ok ? '' : ': ' + (H[c.id].note || 'not working'))).join('\n'));
      });
      GM_registerMenuCommand('Toggle auto-open', () => { toggleAutoOpen(); alert('Auto-open is now ' + (prefs.autoOpen ? 'ON (' + prefs.awaySec + ' s after switching away, or ' + prefs.autoMin + ' min idle on the page)' : 'OFF')); });
      GM_registerMenuCommand('Set switch-away delay…', () => {
        const v = parseFloat(prompt('Open the Now Playing screen how many seconds after you switch to another window?', String(prefs.awaySec)));
        if (v >= 3 && v <= 3600) { prefs.awaySec = v; savePrefs(); if (S.built) applyPrefs(); }
      });
      GM_registerMenuCommand('Set idle-on-page delay…', () => {
        const v = parseFloat(prompt('Open the Now Playing screen after how many minutes without activity on the page itself?', String(prefs.autoMin)));
        if (v > 0 && v < 600) { prefs.autoMin = v; savePrefs(); if (S.built) applyPrefs(); }
      });
    } catch (e) { /* ignore */ }
  }

  // nb log-spaced bands from 32 Hz to 16 kHz; n bars of state (n = 2 * nb for stereo).
  function ensureBands(nb, n = nb) {
    if (S.bandsN === nb && S.bands && S.levels.length === n) return;
    const sr = S.ctx.sampleRate, N = S.analyser.fftSize, fmin = 32, fmax = 16000;
    S.bands = [];
    for (let i = 0; i < nb; i++) {
      const f0 = fmin * Math.pow(fmax / fmin, i / nb), f1 = fmin * Math.pow(fmax / fmin, (i + 1) / nb);
      S.bands.push([(f0 * N) / sr, (f1 * N) / sr]);
    }
    S.levels = new Float32Array(n); S.peaks = new Float32Array(n);
    S.hold = new Float32Array(n); S.vel = new Float32Array(n);
    S.bandsN = nb;
  }
  function sample(d, b0, b1) {
    if (b1 - b0 < 1) {
      const c = (b0 + b1) / 2, i = Math.floor(c), fr = c - i;
      return d[i] * (1 - fr) + d[i + 1] * fr;
    }
    let m = 0;
    for (let k = Math.floor(b0), e = Math.ceil(b1); k < e; k++) if (d[k] > m) m = d[k];
    return m;
  }

  /* ------------------------------------------------------------ render loop */
  const fmt = (s) => {
    s = Math.max(0, Math.floor(s));
    const hh = Math.floor(s / 3600), m = Math.floor(s / 60) % 60, ss = String(s % 60).padStart(2, '0');
    return hh ? hh + ':' + String(m).padStart(2, '0') + ':' + ss : m + ':' + ss; // long YouTube mixes run for hours
  };
  const rgb = (c, a) => `rgba(${c[0] | 0},${c[1] | 0},${c[2] | 0},${a})`;

  function frame() {
    S.raf = requestAnimationFrame(frame);
    const v = video();
    let frac = 0;
    if (v) {
      if (S.wantAudio && v !== S.hookedVideo && performance.now() > S.nextHook) { S.nextHook = performance.now() + 1500; hookAudio(); }
      const [c, d] = getTimes();
      if (d > 0) {
        frac = c / d;
        const key = Math.floor(c) + '/' + Math.round(d);
        if (key !== S.lastSec) {
          S.lastSec = key;
          roll(E.cur, fmt(c), c < S.lastC - 0.5);
          roll(E.dur, fmt(d), d < S.lastD);
          S.lastC = c; S.lastD = d;
        }
      }
      if (v.paused !== S.paused) {
        S.paused = v.paused;
        setIcon(E.play, v.paused ? 'play' : 'pause');
        setTip(E.play, { label: v.paused ? 'Play' : 'Pause', key: 'Space', place: 'above' });
        E.root.classList.toggle('np-paused', v.paused);
      }
    }
    for (let i = 0; i < 5; i++) for (let j = 0; j < 3; j++) S.pal[i][j] += (S.palTarget[i][j] - S.pal[i][j]) * 0.04;
    draw();
    drawProgress(frac);
    updateShape();
  }

  /* Cover shapes as radius functions r(θ) (1 = touches the square's edge), so any shape can morph into any
     other: the S key blends between them with a little overshoot, and on a track change the outline
     briefly blooms into an 8-petal flower and twirls back. The cookie slowly rotates; on the beat its scallops flatten as if pushed outward. */
  const SHAPE_R = {
    cookie: (t) => 1 - S.cookieAmp + S.cookieAmp * Math.cos(12 * (t + S.shapeRot)),
    circle: () => 1,
    rounded: (t) => { const c = Math.abs(Math.cos(t)), n = 4.5, sn = Math.abs(Math.sin(t)); return Math.pow(Math.pow(c, n) + Math.pow(sn, n), -1 / n); },
  };
  const easeOutBack = (x) => 1 + 2.4 * Math.pow(x - 1, 3) + 1.4 * Math.pow(x - 1, 2);
  function updateShape() {
    const now = performance.now();
    if (!S.paused && prefs.shape === 'cookie') S.shapeRot += 0.0012;
    // On the beat the scallops flatten out (the art "pushes outward" against its outline), then relax back.
    // The cover's overall size still pulses separately (see draw()).
    S.cookieAmp = 0.04 * (1 - 0.4 * Math.min(1, Math.max(0, (S.bass - 0.5) / 0.4))); // at most 40% shallower: always a cookie
    const mt = S.shapeFrom ? clamp((now - S.shapeT0) / 800, 0, 1) : 1;
    const mix = easeOutBack(mt);
    const bt = (now - S.burstT0) / 1400;
    const burst = bt >= 0 && bt < 1 ? Math.pow(Math.sin(Math.PI * bt), 2) : 0;
    // Track change: the cut-out makes a half turn over 1.7 s. It gets going within the first third (quadratic
    // ease-in) and then coasts to a long, soft stop (quartic ease-out); speed is continuous where they meet.
    // Every shape (12 scallops, 8 petals, rounded square) maps onto itself after 180°, so it lands seamlessly.
    const sp = (now - S.burstT0) / 1700;
    const ease = (x) => (x < 1 / 3 ? 4.5 * x * x : 1 - 0.5 * Math.pow(1 - (x - 1 / 3) * 1.5, 4));
    const spin = sp >= 0 && sp < 1 ? Math.PI * ease(sp) : 0;
    const animating = mt < 1 || burst > 0 || spin > 0 || prefs.shape === 'cookie';
    if (!animating && S.shapeStatic === prefs.shape) return;
    S.shapeStatic = animating ? '' : prefs.shape;
    const to = SHAPE_R[prefs.shape] || SHAPE_R.cookie;
    const from = mt < 1 ? SHAPE_R[S.shapeFrom] : null;
    if (mt >= 1) S.shapeFrom = null;
    const pts = [];
    for (let i = 0; i < 144; i++) {
      const t = (i / 144) * TAU, ts = t - spin; // ts: angle in the spinning shape's own frame
      let r = to(ts);
      if (from) { const r0 = from(ts); r = r0 + (r - r0) * mix; }
      if (burst) { const f = 0.8 + 0.12 * Math.cos(8 * (ts - S.burstRot)); r += (f - r) * burst * 0.85; }
      pts.push([0.5 + 0.5 * r * Math.cos(t), 0.5 + 0.5 * r * Math.sin(t)]);
    }
    E.frame.style.clipPath = toPolygon(pts);
  }

  // Material 3 Expressive wavy progress indicator.
  function drawProgress(frac) {
    const g = E.pg, Wd = E.pcan.width, H = E.pcan.height, dpr = S.dpr;
    if (!Wd) return;
    g.clearRect(0, 0, Wd, H);
    const mid = H / 2, lw = 4 * dpr, gap = 7 * dpr, wl = 34 * dpr;
    S.waveAmp += ((S.paused ? 0 : 1) - S.waveAmp) * 0.06;
    if (!S.paused) S.wavePhase += 0.07;
    const amp = 3.2 * dpr * S.waveAmp;
    const x = clamp(frac, 0, 1) * Wd;
    g.lineCap = 'round';
    g.lineWidth = lw;

    const end = x - gap;
    if (end > lw / 2) {
      g.strokeStyle = rgb(S.prog.p, 1);
      g.beginPath();
      const start = lw / 2;
      // fade the wave in over the first wavelength so it grows from the left end
      for (let px = start; px <= end; px += 1.5 * dpr) {
        const ramp = Math.min(1, (px - start) / wl);
        const y = mid + amp * ramp * Math.sin((px / wl) * TAU - S.wavePhase);
        px === start ? g.moveTo(px, y) : g.lineTo(px, y);
      }
      g.stroke();
    }
    const rs = x + gap, re = Wd - lw / 2;
    if (re > rs) {
      g.strokeStyle = rgb(S.prog.track, 1);
      g.beginPath(); g.moveTo(rs, mid); g.lineTo(re, mid); g.stroke();
      g.fillStyle = rgb(S.prog.p, 1);
      g.beginPath(); g.arc(re, mid, 2 * dpr, 0, TAU); g.fill();
    }
    // handle: a tall rounded bar, like the M3 Expressive slider thumb
    g.fillStyle = rgb(S.prog.p, 1);
    g.beginPath();
    const hw = 4 * dpr, hh = 22 * dpr, hx = clamp(x, hw / 2, Wd - hw / 2);
    if (g.roundRect) g.roundRect(hx - hw / 2, mid - hh / 2, hw, hh, hw / 2); else g.rect(hx - hw / 2, mid - hh / 2, hw, hh);
    g.fill();
  }

  function draw() {
    const g = E.g, Wd = E.canvas.width, H = E.canvas.height;
    g.clearRect(0, 0, Wd, H);
    if (!S.analyser || prefs.mode === 'off' || !Wd) { E.artWrap.style.transform = ''; S.bass *= 0.9; return; }

    const d = S.freq;
    S.analyser.getByteFrequencyData(d);
    const sr = S.ctx.sampleRate, N = S.analyser.fftSize;

    const b0 = Math.floor((40 * N) / sr), b1 = Math.ceil((130 * N) / sr);
    let sum = 0;
    for (let k = b0; k < b1; k++) sum += d[k];
    S.bass += (sum / ((b1 - b0) * 255) - S.bass) * 0.35;
    const kick = Math.max(0, (S.bass - 0.55) / 0.45);
    E.artWrap.style.transform = `scale(${(1 + kick * kick * 0.04).toFixed(4)})`;

    // Stereo: the same bar width, half the bands per side. Left channel on the left, right on the
    // right, bass meeting in the middle.
    const stereo = prefs.mode === 'stereo' && !!S.anR;
    const nw = prefs.mode === 'wave' ? 52 : clamp(Math.round(E.canvas.clientWidth / 16), 40, 128);
    const nb = stereo ? nw >> 1 : nw, n = stereo ? nb * 2 : nw;
    ensureBands(nb, n);
    let dL = d, dR = d;
    if (stereo) {
      S.anL.getByteFrequencyData(S.freqL); S.anR.getByteFrequencyData(S.freqR);
      dL = S.freqL; dR = S.freqR.some((x) => x) ? S.freqR : S.freqL; // a mono source leaves the right silent
    }
    for (let i = 0; i < n; i++) {
      const b = !stereo ? i : i < nb ? nb - 1 - i : i - nb, src = !stereo ? d : i < nb ? dL : dR;
      let v = sample(src, S.bands[b][0], S.bands[b][1]) / 255;
      v = Math.min(1, Math.pow(v, 1.45) * (0.88 + 0.3 * (b / nb)));
      const L = S.levels[i];
      S.levels[i] = v > L ? L + (v - L) * 0.6 : L - (L - v) * 0.22;
      if (S.levels[i] >= S.peaks[i]) { S.peaks[i] = S.levels[i]; S.hold[i] = 24; S.vel[i] = 0; }
      else if (S.hold[i] > 0) S.hold[i]--;
      else { S.vel[i] += 0.0009; S.peaks[i] = Math.max(0, S.peaks[i] - S.vel[i]); }
    }
    if (prefs.mode === 'wave') drawWave(g, Wd, H, n); else drawBars(g, Wd, H, n, stereo);
  }

  // Pill-shaped bars with round "dot" peaks. Stereo mirrors the colors too: bass hue in the middle.
  function drawBars(g, Wd, H, n, stereo) {
    const slot = Wd / n, bw = Math.max(2, slot * 0.6), maxH = H * 0.86, base = H - bw * 0.2;
    const grad = g.createLinearGradient(0, 0, Wd, 0);
    if (stereo) for (let k = 0; k < 5; k++) { grad.addColorStop(0.5 - k * 0.125, rgb(S.pal[k], 1)); grad.addColorStop(0.5 + k * 0.125, rgb(S.pal[k], 1)); }
    else for (let k = 0; k < 5; k++) grad.addColorStop(k / 4, rgb(S.pal[k], 1));
    g.fillStyle = grad;
    g.beginPath();
    for (let i = 0; i < n; i++) {
      const hh = Math.max(S.levels[i] * maxH, bw), x = i * slot + (slot - bw) / 2;
      if (g.roundRect) g.roundRect(x, base - hh, bw, hh, bw / 2); else g.rect(x, base - hh, bw, hh);
    }
    g.fill();
    g.beginPath();
    for (let i = 0; i < n; i++) {
      if (S.peaks[i] < 0.03) continue;
      const cx = i * slot + slot / 2, cy = base - Math.max(S.peaks[i] * maxH, bw) - bw * 0.95;
      g.moveTo(cx + bw / 2, cy);
      g.arc(cx, cy, bw / 2, 0, TAU);
    }
    g.fill();
  }

  function drawWave(g, Wd, H, n) {
    const dpr = S.dpr, total = n * 2, maxH = H * 0.85;
    const mirror = (arr, k) => arr[k < n ? n - 1 - k : k - n];
    const path = (arr, closed) => {
      g.beginPath();
      let px = 0, py = H - mirror(arr, 0) * maxH;
      if (closed) { g.moveTo(0, H); g.lineTo(px, py); } else g.moveTo(px, py);
      for (let k = 1; k < total; k++) {
        const x = (k / (total - 1)) * Wd, y = H - mirror(arr, k) * maxH;
        g.quadraticCurveTo(px, py, (px + x) / 2, (py + y) / 2);
        px = x; py = y;
      }
      g.lineTo(Wd, py);
      if (closed) { g.lineTo(Wd, H); g.closePath(); }
    };
    const grad = (a) => {
      const gr = g.createLinearGradient(0, 0, Wd, 0);
      for (let k = 4; k >= 0; k--) gr.addColorStop(0.5 - k * 0.125, rgb(S.pal[k], a));
      for (let k = 1; k < 5; k++) gr.addColorStop(0.5 + k * 0.125, rgb(S.pal[k], a));
      return gr;
    };
    path(S.peaks, true); g.fillStyle = grad(0.16); g.fill();
    path(S.levels, true); g.fillStyle = grad(0.5); g.fill();
    g.lineCap = 'round'; g.lineJoin = 'round';
    path(S.levels, false); g.strokeStyle = grad(1); g.lineWidth = 4 * dpr; g.stroke();
  }

  /* ------------------------------------------------------------ keyboard */
  window.addEventListener('keydown', (e) => {
    const t = (e.composedPath && e.composedPath()[0]) || e.target;
    const typing = t && (t.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName));
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    if (!S.open) {
      if (!typing && e.key === '\\') { e.preventDefault(); e.stopImmediatePropagation(); open(); }
      return;
    }
    if (E.root.classList.contains('np-ad') && e.key !== 'Escape' && e.key !== '\\') return;
    let handled = true;
    switch (e.key) {
      case 'Escape': if (E.hpanel.classList.contains('show')) E.hpanel.classList.remove('show'); else close(); break;
      case '\\': close(); break;
      case 'f': case 'F': toggleFs(); break;
      case 'v': case 'V': cycleMode(); break;
      case 's': case 'S': cycleShape(); break;
      case 'q': case 'Q': toggleQueue(); break;
      case 'a': case 'A': toggleAutoplay(); break;
      case 't': case 'T': toggleAutoOpen(); break;
      case ' ': case 'k': case 'K': playPause(); break;
      case 'ArrowRight': case 'n': case 'N': next(); break;
      case 'ArrowLeft': case 'p': case 'P': prev(); break;
      case '+': case '=': if (feat('like')) rate('LIKE'); break;
      case '-': case '_': if (feat('like')) rate('DISLIKE'); break;
      default: handled = false;
    }
    if (handled) { e.preventDefault(); e.stopImmediatePropagation(); poke(); }
  }, true);

  /* ------------------------------------------------------------ launcher button in the player bar */
  // Launcher icon next to the player bar's expand arrow; if YT Music moves that, a small floating button appears instead.
  const launcherBorn = Date.now();
  function ensureLauncher() {
    if (YT) { ytLauncher(); return; }
    const anchor = $('ytmusic-player-bar .right-controls-buttons .expand-button') || $('ytmusic-player-bar .expand-button');
    let b = document.getElementById('ytmnp-launch');
    if (b && (b.classList.contains('np-float') ? !anchor : true)) return;
    if (!anchor && Date.now() - launcherBorn < 15000) return;
    if (b) b.remove();
    b = h('button', {
      id: 'ytmnp-launch', title: 'Now Playing screen  ( \\ )', 'aria-label': 'Open Now Playing screen',
      onclick: (e) => { e.stopPropagation(); e.preventDefault(); open(); },
    }, icon('screen'));
    if (bad().length) b.classList.add('np-badge');
    if (anchor && anchor.parentElement) anchor.parentElement.insertBefore(b, anchor);
    else { b.classList.add('np-float'); document.body.append(b); report('launcher', false, 'The player bar\u2019s expand button moved.'); }
  }

  const style = document.createElement('style');
  style.id = 'ytmnp-style';
  style.textContent = CSS;
  (document.head || document.documentElement).append(style);
  ensureLauncher();
  setInterval(ensureLauncher, 2000);
})();
