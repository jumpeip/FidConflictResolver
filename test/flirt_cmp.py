"""Compares resolved Delphi names with an independent FLIRT run: flirt_cmp.py <report.tsv> <address\tname file>"""
import sys
def n(x):
    x = x.lower()
    for s in ('system.', 'vcl.', 'winapi.', 'data.'):
        if x.startswith(s) and x.count('.') > 1: x = x[len(s):]
    return x
ref = {int(l.split('\t')[0], 16): l.rstrip('\n').split('\t')[1] for l in open(sys.argv[2], encoding='latin-1') if '\t' in l}
seen = set(); same = diff = none = 0
for l in list(open(sys.argv[1], encoding='utf8'))[1:]:
    x = l.split('\t')
    if x[0] in seen or x[1] == 'open': continue
    seen.add(x[0]); r = ref.get(int(x[0], 16))
    if r is None: none += 1
    elif n(r) == n(x[4]): same += 1
    else: diff += 1; print('DIFF', x[:5], 'flirt:', r)
print(f'same {same}, different {diff}, no FLIRT name {none}')
