#!/usr/bin/env python3
"""Generate Mock Music's made-up album covers, queue thumbnails and synthetic 104-bpm loop, and fetch Google Sans
Flex (OFL) from npm for the app's font. (A copy of the web branch's dev/make_assets.py, same covers.)

    python3 android-tv/tools/make_assets.py   # writes mockplayer/mock-assets/ and app/fonts/gsf.ttf (both git-ignored)

Needs: numpy, Pillow; npm and fontTools + brotli (only for the font)."""
import os, subprocess, tarfile, tempfile, wave
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))  # android-tv/
OUT = os.path.join(ROOT, 'mockplayer', 'mock-assets')
FONT = os.path.join(ROOT, 'app', 'fonts', 'gsf.ttf')
S = 900
rng = np.random.default_rng(4)
yy, xx = np.mgrid[0:S, 0:S] / S


def neon():  # magenta/cyan flowing bands with a sun
    w = np.sin(xx * 9 + np.sin(yy * 5) * 2) * 0.5 + 0.5
    a = np.stack([40 + 200 * w * (1 - yy) + 30, 30 + 60 * yy + 150 * (1 - w) * yy, 120 + 120 * (1 - w)], -1)
    im = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)); d = ImageDraw.Draw(im)
    d.ellipse([560, 140, 800, 380], fill=(255, 214, 120))
    return im.filter(ImageFilter.GaussianBlur(1.5))


def field():  # ochre/green geometric
    im = Image.new('RGB', (S, S), (236, 226, 200)); d = ImageDraw.Draw(im)
    cols = [(46, 110, 80), (214, 150, 48), (186, 70, 48), (30, 60, 90), (120, 160, 110)]
    r = np.random.default_rng(4)
    for i in range(9):
        x, y = r.integers(0, S - 200, 2); s = r.integers(140, 360); c = cols[i % 5]
        if i % 3 == 0: d.ellipse([x, y, x + s, y + s], fill=c)
        elif i % 3 == 1: d.rectangle([x, y, x + s, y + s // 2], fill=c)
        else: d.polygon([(x, y + s), (x + s // 2, y), (x + s, y + s)], fill=c)
    return im


def static():  # mostly grey grunge with a yellow band and a green splash (tests accent-color extraction)
    a = rng.normal(190, 28, (S, S, 1)) * np.ones((1, 1, 3))
    im = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)); d = ImageDraw.Draw(im)
    for _ in range(60):
        x, y = rng.integers(0, S, 2); r = rng.integers(8, 60); d.ellipse([x, y, x + r, y + r], fill=(18, 18, 18))
    d.polygon([(80, 400), (840, 330), (820, 500), (110, 580)], fill=(240, 212, 40))
    d.polygon([(680, 120), (880, 70), (880, 250)], fill=(76, 178, 90))
    d.rectangle([120, 90, 560, 170], fill=(12, 12, 12))
    return im


def orbit():  # deep blue/violet planet
    a = np.stack([20 + 60 * yy, 15 + 30 * yy, 60 + 120 * (1 - yy)], -1)
    im = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)); d = ImageDraw.Draw(im)
    for _ in range(120):
        d.point(tuple(rng.integers(0, S, 2)), fill=(255, 255, 255))
    d.ellipse([220, 260, 700, 740], fill=(140, 90, 230)); d.ellipse([300, 330, 620, 560], fill=(190, 140, 255))
    d.arc([120, 430, 800, 600], 200, 340, fill=(255, 170, 90), width=14)
    return im.filter(ImageFilter.GaussianBlur(1))


def music(path, T=30, sr=44100):  # kick/hat/chords/bass loop at 104 bpm, so the visualizer has something to show
    t = np.arange(sr * T) / sr; out = np.zeros_like(t); r = np.random.default_rng(0); beat = 60 / 104
    for k in range(int(T / beat)):
        s = int(k * beat * sr); n = int(0.35 * sr); tt = np.arange(n) / sr
        kick = np.sin(2 * np.pi * (50 + 90 * np.exp(-tt * 30)) * tt) * np.exp(-tt * 9)
        out[s:s + n] += kick[:len(out[s:s + n])] * 0.9
        hs = int((k * beat + beat / 2) * sr); seg = out[hs:hs + int(0.08 * sr)]
        seg += r.normal(0, 1, len(seg)) * np.exp(-np.arange(len(seg)) / sr * 60) * 0.25
    chords = [[220, 277, 330], [196, 247, 294], [175, 220, 262], [196, 247, 311]]
    for i, ch in enumerate(chords * 4):
        s = int(i * beat * 4 * sr) % len(t); e = min(len(t), s + int(beat * 4 * sr)); tt = t[s:e] - t[s]
        for f in ch:
            out[s:e] += 0.12 * np.sin(2 * np.pi * f * tt) * (1 - np.exp(-tt * 8)) + 0.04 * np.sin(2 * np.pi * f * 2.01 * tt)
        out[s:e] += 0.25 * np.sin(2 * np.pi * ch[0] / 4 * tt)
    out /= np.abs(out).max()
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr); w.writeframes((out * 0.9 * 32767).astype(np.int16).tobytes())


def font(path):  # Google Sans Flex (OFL) from Fontsource on npm: the latin "full" file has every axis incl. ROND
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(['npm', 'pack', '@fontsource-variable/google-sans-flex', '--silent'], cwd=tmp, check=True)
        tgz = [f for f in os.listdir(tmp) if f.endswith('.tgz')][0]
        with tarfile.open(os.path.join(tmp, tgz)) as tf:
            m = tf.getmember('package/files/google-sans-flex-latin-full-normal.woff2')
            with open(path, 'wb') as f: f.write(tf.extractfile(m).read())


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for name, fn in [('neon', neon), ('field', field), ('static', static), ('orbit', orbit)]:
        fn().save(os.path.join(OUT, name + '.jpg'), quality=92)
    for i, c in enumerate([(200, 80, 120), (60, 140, 200), (220, 190, 80), (90, 170, 120), (150, 110, 220)]):
        Image.new('RGB', (96, 96), c).save(os.path.join(OUT, f'q{i}.jpg'))
    music(os.path.join(OUT, 'a.wav'))
    try:
        from fontTools.ttLib import TTFont
        with tempfile.TemporaryDirectory() as tmp:
            font(os.path.join(tmp, 'gsf.woff2'))
            f = TTFont(os.path.join(tmp, 'gsf.woff2')); f.flavor = None
            os.makedirs(os.path.dirname(FONT), exist_ok=True); f.save(FONT)
        print('font written to', FONT)
    except Exception as e:
        print('font skipped:', e)
    print('assets written to', OUT)
