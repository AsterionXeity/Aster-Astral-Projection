#!/usr/bin/env python3
"""Makes fabric-1.21.1/src from the NeoForge 1.21.1 source: the same code, with NeoForge's own classes swapped for the
stand-ins of fabric-1.21.1/compat. The entry points and what only Fabric needs are hand-written in fabric-1.21.1/hand."""
import os, re, sys, shutil
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FROM, TO = os.path.join(ROOT, 'neoforge-1.21.1', 'src'), os.path.join(ROOT, 'fabric-1.21.1', 'src')
HAND = {'dev/asterion/astral/AstralProjection.java', 'dev/asterion/astral/client/AstralProjectionClient.java'}
NEW = 'dev.asterion.astral.fabric.'
SPECIFIC = {}
exec(open(os.path.join(ROOT, 'tools', 'portfabric_rules.py'), encoding='utf-8').read())


def port(rel, s):
    s = s.replace('net.neoforged.', NEW)
    for a, b in SPECIFIC.get(rel[len('dev/asterion/astral/'):], []):
        if a not in s:
            sys.exit('portfabric: %s: expected text not found:\n%s' % (rel, a))
        s = s.replace(a, b)
    for a, b in GENERAL:
        s = a.sub(b, s)
    return s


def main(src, dst):
    seen = set()
    for d, _, fs in os.walk(src):
        for f in fs:
            if not f.endswith('.java'):
                continue
            rel = os.path.relpath(os.path.join(d, f), src).replace('\\', '/')
            if rel in HAND or f in SKIP:
                continue
            out = os.path.join(dst, rel)
            seen.add(os.path.normcase(os.path.abspath(out)))
            t = port(rel, open(os.path.join(d, f), encoding='utf-8').read())
            os.makedirs(os.path.dirname(out), exist_ok=True)
            if not os.path.exists(out) or open(out, encoding='utf-8').read() != t:
                open(out, 'w', encoding='utf-8', newline='\n').write(t)
    print('portfabric: %d files' % len(seen))


SKIP = set()
main(FROM, TO)
SKIP = {'TestBot.java'}
main(os.path.join(ROOT, 'neoforge-1.21.1', 'dev'), os.path.join(ROOT, 'fabric-1.21.1', 'dev'))
