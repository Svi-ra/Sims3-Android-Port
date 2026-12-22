"""Builds the Nokia skin from design/nokia-2700: draws the vector body with Edge or Chrome into two PNGs
(keys released, keys pressed) and writes skin.json. Usage: python tools/skin_nokia.py"""
import json, pathlib, re, shutil, subprocess, tempfile, time
root = pathlib.Path(__file__).resolve().parent.parent
src, out = root/'design/nokia-2700', root/'app/src/main/assets/skins/0-nokia'
X, Y, W, H, K = 14, 18, 372, 864, 3   # the body inside the 400x900 canvas, picture scale
CODES = {'soft_left': -6, 'soft_right': -7, 'dpad_up': -1, 'dpad_down': -2, 'dpad_left': -3, 'dpad_right': -4,
         'dpad_center': -5, 'call': 42, 'end': 'menu', 'key_star': 42, 'key_hash': 35, **{f'key_{i}': 48 + i for i in range(10)}}

def once(s, a, b):
    assert s.count(a) == 1, a
    return s.replace(a, b)
svg = re.search(r'<svg class="phone-svg".*?</svg>', (src/'index.html').read_text('utf8'), re.S)[0]
svg = once(svg, 'viewBox="0 0 400 900"', f'viewBox="{X} {Y} {W} {H}" width="{W*K}" height="{H*K}"')
# the app draws the game and the frame around it itself, so the glass stays whole
svg = once(svg, '<g mask="url(#screenCutoutMask)">', '<g>')
svg = re.sub(r'<rect x="79" y="166" width="242" height="322"[^>]*/>', '', svg)
# half a unit inwards: the outline of a pressed key must not reach into its neighbours
def inset(m):
    x, y, w, h = map(float, m.groups())
    return f'class="key-bg" x="{x + .5}" y="{y + .5}" width="{w - 1}" height="{h - 1}"'
svg, n = re.subn(r'class="key-bg" x="(\d+)" y="(\d+)" width="(\d+)" height="(\d+)"', inset, svg)
assert n == 21, n
css = (src/'styles.css').read_text('utf8')
css = '\n'.join(re.findall(r'^\.key-btn[^{]*\{[^}]*\}', css, re.M)) + '\n*{transition:none!important} html,body{margin:0;background:transparent} svg{display:block}'

browser = next(p for p in map(pathlib.Path, [r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe',
                                             r'C:\Program Files\Google\Chrome\Application\chrome.exe']) if p.exists())
out.mkdir(parents=True, exist_ok=True)
tmp = pathlib.Path(tempfile.mkdtemp())
for name in ('body', 'pressed'): (out/f'{name}.png').unlink(missing_ok=True)
for name, body in ('body', svg), ('pressed', svg.replace('class="key-btn"', 'class="key-btn is-active"')):
    page = tmp/f'{name}.html'
    page.write_text(f'<!DOCTYPE html><meta charset="utf-8"><style>{css}</style>{body}', 'utf8')
    subprocess.run([browser, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run', f'--user-data-dir={tmp/"profile"}',
                    '--default-background-color=00000000', '--force-device-scale-factor=1', f'--window-size={W*K},{H*K}',
                    f'--screenshot={out/(name + ".png")}', page.as_uri()], check=True, capture_output=True, timeout=60)
    # Edge may return before its background process has written the file
    for _ in range(100):
        if (out/f'{name}.png').exists() and (out/f'{name}.png').read_bytes()[-8:-4] == b'IEND': break
        time.sleep(0.2)
    else: raise SystemExit(f'{browser} did not draw {name}.png')
shutil.rmtree(tmp, ignore_errors=True)

keys = []
for b in json.loads((src/'manifest.json').read_text('utf8'))['buttons']:
    r = b['bounds']['px']
    keys.append({'code': CODES[b['id']], 'rect': [r['x'] - X, r['y'] - Y, r['width'], r['height']]})
skin = {'name': 'Nokia 2700 classic', 'width': W, 'height': H, 'smooth': True, 'background': '#0C0F13',
        'screen': {'x': 46 - X, 'y': 142 - Y, 'width': 308, 'height': 370, 'frame': '#08090B'},
        'image': 'body.png', 'imagePressed': 'pressed.png'}
text = json.dumps(skin, ensure_ascii=False, indent=1)[:-2] + ',\n "keys": [\n' + ',\n'.join('  ' + json.dumps(k) for k in keys) + '\n ]\n}\n'
json.loads(text)
(out/'skin.json').write_text(text, 'utf8', newline='\n')
print(len(keys), 'keys', *(f'{p.name} {p.stat().st_size}' for p in out.iterdir()))
