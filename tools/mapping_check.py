"""Checks docs/mapping.tsv: every member must exist in the decompiled class exactly once, names must not repeat."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
rows = [l.split('\t') for l in (root/'docs/mapping.tsv').read_text('utf8').splitlines()[1:]]
bad, seen = 0, set()
for r in rows:
    if len(r) != 6: print('columns', r); bad += 1; continue
    c, m, name = r[:3]; src = (root/f'work/cfr/{c}.java').read_text('utf8')
    if m.endswith(')'): n = len(re.findall(r'^    [\w ,\[\]]*?(?:\b)' + re.escape(m) + r' \{', src, re.M))
    else: n = len(re.findall(r'^    (?:(?:public|private|protected|static|final) )*[\w\[\]]+ ' + re.escape(m) + r'(?: = .*)?;', src, re.M))
    if n != 1: print(f'{c}.{m}: found {n} times'); bad += 1
    if (c, m) in seen or (c, name) in seen: print('repeated', c, m, name); bad += 1
    seen |= {(c, m), (c, name)}
print(len(rows), 'names,', bad, 'problems'); sys.exit(bad > 0)
