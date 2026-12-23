"""phone.py out.png token... : kNAME press, hNAME,ms hold, wMS wait, tX,Y touch the game (240x320), s shot, dTEXT touch a line of a dialog that contains TEXT, D whole screen instead of the pictures. Stops when the game is not in front."""
import subprocess, sys, io, json, os, time, re, html
from PIL import Image
APP = os.environ.get('APP', 'port.sims3')  # port.sims3.core: the build over the own core
A = [os.environ.get('ANDROID_HOME', 'D:/Android/Sdk') + '/platform-tools/adb.exe', '-s', os.environ['PHONE']]
sk = json.load(open(os.path.dirname(os.path.abspath(__file__)) + '/../app/src/main/assets/skins/0-nokia/skin.json', encoding='utf8'))
S = 2400 / 864; L = (1080 - round(372 * S)) // 2; GX, GY = 180, 378
N = {'up': -1, 'down': -2, 'left': -3, 'right': -4, 'ok': -5, 'l': -6, 'r': -7, 'menu': 'menu', '*': 42, '#': 35, **{str(i): 48 + i for i in range(10)}}
def sh(c): return subprocess.run(A + ['shell', c], capture_output=True).stdout.decode('utf8', 'replace')
def front():
    if APP + '/' not in next((l for l in sh('dumpsys activity activities').splitlines() if 'ResumedActivity' in l), ''): sys.exit('STOP: the game is not in front')
def press(c):
    # checked on the phone right before the press, so nothing lands in another app
    if 'OK' not in sh('dumpsys activity activities | grep ResumedActivity | grep -q ' + APP + '/ && ' + c + ' && echo OK'): sys.exit('STOP: the game is not in front')
def at(name):
    x, y, w, h = next(k['rect'] for k in sk['keys'] if k['code'] == N[name]); return int(L + (x + w / 2) * S), int((y + h / 2) * S)
def shot():
    front(); return Image.open(io.BytesIO(subprocess.run(A + ['exec-out', 'screencap', '-p'], capture_output=True).stdout)).convert('RGB')
def line(text):
    front(); sh('uiautomator dump /sdcard/ui.xml'); found = [n for n in re.findall(r'<node [^>]*>', sh('cat /sdcard/ui.xml')) if text.lower() in html.unescape(re.search(r' text="([^"]*)"', n)[1]).lower()]
    if not found: sys.exit(f'STOP: no line with {text}')
    x0, y0, x1, y1 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', found[-1]).groups()); press(f'input tap {(x0 + x1) // 2} {(y0 + y1) // 2}')
if __name__ == '__main__':
    shots = []
    for t in sys.argv[2:]:
        c, a = t[0], t[1:]
        if c == 'w': time.sleep(int(a) / 1000); continue
        if c == 's': shots.append(shot().crop((GX, GY, GX + 720, GY + 960)).resize((240, 320), 0)); continue
        if c == 'k': x, y = at(a); press(f'input swipe {x} {y} {x} {y} 60')
        elif c == 'h': n, ms = a.split(','); x, y = at(n); press(f'input swipe {x} {y} {x} {y} {ms}')
        elif c == 'd': line(a)
        elif c == 'D': shots.append(shot().resize((144 * 5 // 3, 320)))
        elif c == 't': x, y = map(int, a.split(',')); press(f'input tap {GX + x * 3 + 1} {GY + y * 3 + 1}')
    m = Image.new('RGB', (244 * max(1, len(shots)), 320))
    for i, s in enumerate(shots): m.paste(s, (244 * i, 0))
    m.resize((m.width * 3 // 2, 480)).save(sys.argv[1])
