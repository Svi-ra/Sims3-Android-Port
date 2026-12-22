"""Extract localized strings to work/text/<lang>.json. Format from n.a(byte[]) / n.int_a(int)."""
import struct, json, pathlib
root = pathlib.Path(__file__).resolve().parent.parent/'work'; J = root/'jar'
h = (J/'hdr').read_bytes(); u16 = lambda b, o: struct.unpack_from('>H', b, o)[0]
assert h[0] == 1 and h[1] == 0
charmask = int.from_bytes(h[2:5], 'big'); common = u16(h, 5); nl = h[7]; nblk = h[9]; p = 10; langs = []
for _ in range(nl):
    langs.append((h[p:p+5].decode().strip(), h[p+5], h[p+6])); p += 7+2*(common+1)
    last = u16(h, p-2)
p += last if common else 0
blocks = []
for _ in range(nblk):
    f = h[p]; cnt = u16(h, p+1); sz = [u16(h, p+3+2*i) for i in range(nl)]; p += 3+2*nl
    blocks.append((f, cnt, sz))
print('langs', langs, 'common', common, 'blocks', [(hex(f), c, s) for f, c, s in blocks], 'hdr left', len(h)-p)
cm = (J/'charmap').read_bytes(); (root/'text').mkdir(exist_ok=True)
for li, (lang, cs, _) in enumerate(langs):
    d = (J/f't_{lang}').read_bytes(); o = 0; res = []
    skip = sum(1 for i in range(1, cs) if charmask >> i & 1)
    m = struct.unpack_from('>128H', cm, skip*256)
    for f, cnt, sz in blocks:
        off = struct.unpack_from(f'>{cnt+1}H', d, o); o += 2*(cnt+1); b = d[o:o+sz[li]]; o += sz[li]
        for i in range(cnt):
            s = b[off[i]:off[i+1]]
            res.append(s.decode('utf-16-be') if cs == 0 or f & 0xC0 else ''.join(chr(c if c < 128 else m[c-128]) for c in s))
    (root/f'text/{lang}.json').write_text(json.dumps(dict(enumerate(res)), ensure_ascii=False, indent=0), 'utf8')
    print(lang, len(res), 'bytes used', o, 'of', len(d))
    if lang == 'ru': pathlib.Path(root/'text/ru.txt').write_text('\n'.join(f'{i}\t{s!r}' for i, s in enumerate(res)), 'utf8')
