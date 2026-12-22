"""Recover original resource names: CRC16-CCITT over UTF-16BE names, see x.short_a(String)."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent/'work'
def crc(s):
    c = 0xFFFF
    for b in s.encode('utf-16-be'):
        c ^= b << 8
        for _ in range(8): c = ((c << 1) ^ 0x1021 if c & 0x8000 else c << 1) & 0xFFFF
    return c
names = set()
for p in (root/'cfr').glob('*.java'):
    for s in re.findall(r'"([A-Za-z0-9_./]+)"', p.read_text('utf8', 'replace')):
        names |= {s, s+'.mid', s+'.wav'}
by = {}
for n in names: by.setdefault(crc(n), []).append(n)
rows = [l.split('\t') for l in (root/'res/index.tsv').read_text().splitlines()]
out = root/'res_named'; out.mkdir(exist_ok=True); miss = 0; lines = ['\t'.join(rows[0]+['name'])]
for r in rows[1:]:
    c = by.get(int(r[5], 16), []); 
    if len(c) != 1: miss += 1; print('unresolved', r, c)
    n = c[0] if len(c) == 1 else f'unk_{r[0]}.{r[6]}'
    (out/n).write_bytes((root/f'res/{int(r[0]):03d}.{r[6]}').read_bytes()); lines.append('\t'.join(r+[n]))
(root/'res/index_named.tsv').write_text('\n'.join(lines)); print('named', len(rows)-1-miss, 'of', len(rows)-1)
