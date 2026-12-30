"""Scores report.tsv against the PDB names. usage: score.py [-v] <tag>... (run in test/work)"""
import sys, re, collections as C
v = '-v' in sys.argv; tot = C.Counter()
def base(n):            # last name component, without templates, underscores and parameters
    n = re.sub(r'\(.*', '', n) if not n.startswith('operator()') else n
    while re.search(r'<[^<>]*>', n): n = re.sub(r'<[^<>]*>', '', n)
    return n.split('::')[-1].split(' ')[-1].lstrip('_').rstrip('_')
def lam(n): return set(re.findall(r'lambda_[0-9a-f]+', n))
for t in [a for a in sys.argv[1:] if a != '-v']:
    if not __import__('os').path.exists(f'{t}.fid/report.tsv'): print(t, 'no report'); continue
    T = C.defaultdict(set)
    for l in open(f'{t}.truth/names.tsv', encoding='utf8'):
        a, s, p, n = l.rstrip('\n').split('\t', 3)
        if s != 'DEFAULT': T[a].add(n)
    R = C.OrderedDict()
    for l in list(open(f'{t}.fid/report.tsv', encoding='utf8'))[1:]:
        x = l.rstrip('\n').split('\t'); R.setdefault(x[0], []).append(x)
    c = C.Counter()
    for a, rows in R.items():
        def good(r): return any(n.lstrip('_') == r[4].lstrip('_') for n in T[a]) or any(base(n) == base(r[5]) and (not lam(n) or not lam(r[5]) or lam(n) == lam(r[5])) for n in T[a])
        k = 'no truth' if not T[a] else ('open' if rows[0][1] in ('open', 'likely') else 'right' if good(rows[0]) else 'WRONG')
        if k == 'open': k += ' (true name offered)' if any(map(good, rows)) else ' (true name not offered)'
        if k == 'WRONG' and not any(map(good, rows)): k = 'WRONG (true name not offered)'
        c[k] += 1
        if v: print(' ', a, k, '| truth', sorted(T[a])[0][:75] if T[a] else '-', '|', '; '.join(f'{r[2]} {r[5][:60]}' for r in rows[:3]))
    tot += c; print(t, len(R), dict(c))
print('TOTAL', sum(tot.values()), dict(tot))
