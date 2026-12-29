# scan.py named2srg.tsrg dump.txt: lists game members the 1.20.1 jar still calls by their unmapped names
import re, sys
tsrg, dump = sys.argv[1], sys.argv[2]
members, cur = {}, None
for line in open(tsrg, encoding='utf-8'):
    if not line.startswith('\t'):
        cur = members.setdefault(line.split()[0], {})
    elif not line.startswith('\t\t'):
        p = line.split()
        cur.setdefault(p[0], set()).add(p[-1])
bad = set()
for m in re.finditer(r'// (?:Method|Field|InterfaceMethod) ((?:net/minecraft|com/mojang)/[^.\s]+)\.([^:\s]+):', open(dump, encoding='utf-8', errors='replace').read()):
    cls, name = m.groups()
    srgs = members.get(cls, {}).get(name)
    if srgs and name not in srgs: bad.add(cls + '.' + name + ' -> ' + '/'.join(sorted(srgs)))
print('unmapped:', len(bad)); [print(' ', b) for b in sorted(bad)]
