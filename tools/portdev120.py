"""The test driver for Forge 1.20.1 (./build.sh test120): neoforge-1.21.1/dev through the rules of port120.py, without the second player and the pad."""
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import port120 as P
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A, B = os.path.join(R, 'neoforge-1.21.1/dev/dev/asterion/astral/client'), os.path.join(R, 'forge-1.20.1/dev/dev/asterion/astral/client')
RULES = {'TestDriver.java': [], 'TestFilm.java': []}
exec(open(os.path.join(R, 'tools', 'portdev120_rules.py'), encoding='utf-8').read())
os.makedirs(B, exist_ok=True)
for f in RULES:
    s = open(os.path.join(A, f), encoding='utf-8').read()
    for a, b in P.BULK: s = s.replace(a, b)
    for a, b in RULES[f]:
        if a not in s: sys.exit(f'portdev120: {f}: not found: {a[:120]}')
        s = s.replace(a, b)
    open(os.path.join(B, f), 'w', encoding='utf-8', newline='\n').write(s)
