"""Tries decision rules on saved reports: sweep.py <tag>... (approximate: ignores that settled conflicts feed back)"""
import re, collections as C, sys
src = open('../score.py').read().split('for t in [a')[0]; sys_argv = sys.argv; exec(src)
D = []
for t in sys_argv[1:]:
    T = C.defaultdict(set)
    for l in open(f'{t}.truth/names.tsv', encoding='utf8'):
        a, s, p, n = l.rstrip('\n').split('\t', 3)
        if s != 'DEFAULT': T[a].add(n)
    R = C.defaultdict(list)
    for l in list(open(f'{t}.fid/report.tsv', encoding='utf8'))[1:]:
        x = l.rstrip('\n').split('\t'); R[x[0]].append(x)
    for a, r in R.items():
        if not T[a]: continue
        g = lambda r: any(n.lstrip('_') == r[4].lstrip('_') for n in T[a]) or any(base(n) == base(r[5]) and (not lam(n) or not lam(r[5]) or lam(n) == lam(r[5])) for n in T[a])
        s = [float(x[2]) for x in r] + [0]
        D.append((g(r[0]), s[0], s[1], 'lambda_' in r[0][4], t))
for lamrule in ('same', 'never', 'x2'):
    for m in (.5, .75, 1.0):
        for ratio in (1, .85, .75, .65, .5):
            ok = bad = 0
            for g, a, b, l, t in D:
                if l and lamrule == 'never': continue
                mm, rr = (m * 2, ratio * .75) if l and lamrule == 'x2' else (m, ratio)
                if a >= .5 and a - b >= mm and b <= a * rr:
                    ok += g; bad += not g
            print(f'lambda {lamrule:5} margin {m:4} ratio {ratio:4}: right {ok:3} wrong {bad:2}  {100*ok/max(1,ok+bad):.1f}%')
