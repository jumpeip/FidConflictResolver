"""Checks the program after the script ran: one label per renamed function, no conflict names left on them; rank of the true name in open ones."""
import sys, collections as C
src = open('../score.py').read().split('for t in [a')[0]; args = sys.argv[1:]; exec(src)
bad = 0; done = 0; rank = C.Counter(); ex = []
for t in args:
    A = C.defaultdict(list)
    for l in open(f'{t}.fid/after.tsv', encoding='utf8'):
        a, s, p, n = l.rstrip('\n').split('\t', 3); A[a].append((s, n))
    B = {l.split('\t')[0] for l in open(f'{t}.fid/names.tsv', encoding='utf8') if 'FID_conflict:' in l}
    Af = {a for a in A if any('FID_conflict:' in n for _, n in A[a])}
    T = C.defaultdict(set)
    try:
        for l in open(f'{t}.truth/names.tsv', encoding='utf8'):
            a, s, p, n = l.rstrip('\n').split('\t', 3); T[a].add(n)
    except FileNotFoundError: pass
    R = C.OrderedDict()
    for l in list(open(f'{t}.fid/report.tsv', encoding='utf8'))[1:]:
        x = l.rstrip('\n').split('\t'); R.setdefault(x[0], []).append(x)
    res = {a for a in R if R[a][0][1] == 'resolved'}
    done += len(res)
    if B - Af != res: print(t, 'conflict names gone:', len(B - Af), 'resolved:', len(res))
    for a in res:
        if len(A[a]) != 1 or A[a][0][0] != 'ANALYSIS': bad += 1; ex.append((t, a, A[a]))
    ex += [(t, a, A[a]) for a in sorted(res)[:2]]
    for a in R:
        if a in res or not T[a]: continue
        g = [any(n.lstrip('_') == r[4].lstrip('_') for n in T[a]) or any(base(n) == base(r[5]) and (not lam(n) or not lam(r[5]) or lam(n) == lam(r[5])) for n in T[a]) for r in R[a]]
        rank['not in database' if True not in g else 'first' if g[0] else 'second or third' if g.index(True) < 3 else 'later'] += 1
print('resolved', done, 'with extra labels', bad); print('open ones, true name is:', dict(rank))
for e in ex[:24]: print(e)
