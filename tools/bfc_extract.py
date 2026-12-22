"""Unpack the *.bfc archives of the game: python bfc_extract.py <unpacked jar dir> <out dir>"""
import struct, sys, collections, pathlib
src, out = map(pathlib.Path, sys.argv[1:3])
d = (src/'head.bfc').read_bytes()
n, = struct.unpack('>H', d[:2])
assert len(d) == 2+n*10
out.mkdir(parents=True, exist_ok=True)
def kind(b):
    for m, e in ((b'\x89PNG','png'), (b'MThd','mid'), (b'RIFF','wav'), (b'#!AMR','amr')):
        if b.startswith(m): return e
    return 'bin'
used, stat, rows = collections.Counter(), collections.Counter(), []
for i in range(n):
    e = d[2+i*10:12+i*10]  # u16 CRC16(name), i8 cache flag, u24 offset, u8 file, u24 size (see x.R())
    h, flag = struct.unpack('>HB', e[:3])
    off, f, size = int.from_bytes(e[3:6], 'big'), e[6], int.from_bytes(e[7:], 'big')
    raw = (src/f'{f}.bfc').read_bytes(); b = raw[off:off+size]
    assert len(b) == size, (i, f, off, size, len(raw))
    used[f] += size; k = kind(b); stat[k] += 1
    dim = struct.unpack('>II', b[16:24]) if k == 'png' else ''
    (out/f'{i:03d}.{k}').write_bytes(b)
    rows.append(f'{i}\t{f}\t{off}\t{size}\t{flag:02x}\t{h:04x}\t{k}\t{dim}')
(out/'index.tsv').write_text('id\tfile\toffset\tsize\tflag\thash\tkind\tdim\n'+'\n'.join(rows))
print('entries', n, dict(stat))
for p in src.glob('*.bfc'):
    if p.stem.isdigit() and used[int(p.stem)] != p.stat().st_size: print('coverage gap', p.name, used[int(p.stem)], p.stat().st_size)
