#!/usr/bin/env python3
"""Render the README screenshots and demo GIF from the mock page (made-up covers, real script, real font).

    python3 dev/make_assets.py && python3 dev/shoot.py     # writes docs/*.png and docs/demo.gif

Needs: playwright (Python) + Chrome/Chromium, ffmpeg, Pillow. Set CHROME=/path/to/chrome if it isn't found."""
import asyncio, functools, glob, http.server, os, shutil, subprocess, tempfile, threading
from urllib.parse import urlencode
from playwright.async_api import async_playwright

DEV = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(DEV)
MOCK = os.path.join(DEV, 'mock')
DOCS = os.path.join(ROOT, 'docs')
SCRIPT = os.path.join(ROOT, 'ytmusic-now-playing.user.js')
CHROME = os.environ.get('CHROME') or shutil.which('google-chrome') or shutil.which('chromium')
PORT = 8766
FONT_CSS = "@font-face{font-family:'Google Sans Flex';src:url(/gsf.woff2) format('woff2');font-weight:100 1000;font-stretch:25% 151%}"

#        file        width height  cover     title                    byline                                 keys to press
SHOTS = [('hero',     1920, 1080, 'neon',   'Glass Harbor',          'The Midnight Orchard • Neon Tide • 2026', []),
         ('wave',     1920, 1080, 'field',  'Cartography',           'Hollow Pines • Field Notes • 2025',      ['v', 's']),
         ('ipad',     1366, 1024, 'static', 'Static Bloom (Part II)', 'June Static • Static Bloom • 2024',      []),
         ('portrait', 1080, 1920, 'orbit',  'Low Orbit',             'Lumen Drive • Low Orbit • 2026',         ['s', 's'])]


def serve():
    class Quiet(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *a): pass
    srv = http.server.ThreadingHTTPServer(('127.0.0.1', PORT), functools.partial(Quiet, directory=MOCK))
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv


async def prepare(pg, **params):
    await pg.goto(f'http://127.0.0.1:{PORT}/?' + urlencode({'ap': '1', 'sel': '3', **params}))
    await pg.add_style_tag(content=FONT_CSS)
    await pg.evaluate("document.fonts.load('700 40px \"Google Sans Flex\"')")
    await pg.add_script_tag(path=SCRIPT)
    await pg.click('#ytmnp-launch')
    await pg.evaluate("document.querySelector('video').play();"
                      "document.querySelector('ytmusic-like-button-renderer').setAttribute('like-status','LIKE')")


async def change_track(pg, art, title, byline):
    await pg.evaluate(f"document.querySelector('ytmusic-player-bar img.image').src='/{art}.jpg';"
                      f"document.querySelector('ytmusic-player-bar .title').textContent={title!r};"
                      f"document.querySelector('ytmusic-player-bar .byline').textContent={byline!r}")


async def main():
    srv = serve()
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path=CHROME, args=['--autoplay-policy=no-user-gesture-required'])
        for name, w, h, art, title, byline, keys in SHOTS:
            ctx = await b.new_context(viewport={'width': w, 'height': h}); pg = await ctx.new_page()
            await prepare(pg, art=art, t=title, b=byline)
            for k in keys:
                await pg.keyboard.press(k); await pg.wait_for_timeout(200)
            await pg.wait_for_timeout(4200); await pg.mouse.move(w // 3, h // 3); await pg.wait_for_timeout(500)
            await pg.screenshot(path=os.path.join(DOCS, name + '.png'))
            print('wrote', name + '.png'); await ctx.close()

        vid = tempfile.mkdtemp()  # demo: two track changes, then the cover shape morphs twice
        ctx = await b.new_context(viewport={'width': 1280, 'height': 720}, record_video_dir=vid, record_video_size={'width': 1280, 'height': 720})
        pg = await ctx.new_page(); await prepare(pg, art='neon')
        await pg.wait_for_timeout(5200)
        await change_track(pg, 'field', 'Cartography', 'Hollow Pines • Field Notes • 2025'); await pg.wait_for_timeout(3600)
        await change_track(pg, 'static', 'Static Bloom (Part II)', 'June Static • Static Bloom • 2024'); await pg.wait_for_timeout(3400)
        for _ in range(2):
            await pg.keyboard.press('s'); await pg.wait_for_timeout(1400)
        await ctx.close(); await b.close()
    srv.shutdown()
    webm = glob.glob(os.path.join(vid, '*.webm'))[0]
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-ss', '3.2', '-i', webm, '-t', '12.5', '-vf',
                    'fps=15,scale=800:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=128:stats_mode=diff[p];'
                    '[b][p]paletteuse=dither=bayer:bayer_scale=5:diff_mode=rectangle', os.path.join(DOCS, 'demo.gif')], check=True)
    print('wrote demo.gif')
    from PIL import Image
    for name, *_ in SHOTS:
        f = os.path.join(DOCS, name + '.png'); Image.open(f).save(f, optimize=True)


if __name__ == '__main__':
    asyncio.run(main())
