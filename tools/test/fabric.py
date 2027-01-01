"""Starts the Fabric test build from build/run-fabric, without a Prism instance: fabric.py [heap GB]. Prints the process id.
Everything it needs is already on this disk; only an AstralThrowaway world is ever made there."""
import json, os, sys, shutil, subprocess, glob
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
P = os.path.join(os.environ['APPDATA'], 'PrismLauncher'); L = os.path.join(P, 'libraries')
RUN = os.path.join(ROOT, 'build', 'run-fabric'); MODS = os.path.join(RUN, 'mods')
def meta(c, v): return json.load(open(os.path.join(P, 'meta', c, v + '.json'), encoding='utf-8'))
def allowed(l):
    ok = 'rules' not in l
    for r in l.get('rules', []):
        o = r.get('os', {}).get('name')
        if o is None or o in ('windows', 'windows-x86_64'): ok = r['action'] == 'allow'
    return ok
def path(l):
    a = l.get('downloads', {}).get('artifact')
    p = l['name'].split(':')
    tail = '-' + p[3] if len(p) > 3 else ''
    return os.path.join(L, *p[0].split('.'), p[1], p[2], f'{p[1]}-{p[2]}{tail}.jar')
loader = sorted(os.listdir(os.path.join(L, 'net', 'fabricmc', 'fabric-loader')), key=lambda v: [int(x) for x in v.split('.')])[-1]
cp, seen, missing = [], set(), []
mc = meta('net.minecraft', '1.21.1')
lw = [r for r in mc.get('requires', []) if r['uid'] == 'org.lwjgl3'][0]
for m in (meta('net.fabricmc.fabric-loader', loader), meta('net.fabricmc.intermediary', '1.21.1'), mc, meta('org.lwjgl3', lw.get('suggests') or lw['equals'])):
    for l in m.get('libraries', []):
        if not allowed(l): continue
        p = l['name'].split(':'); key = (p[0], p[1], p[3] if len(p) > 3 else '')
        if key in seen or 'natives' in key[2] and key[2] != 'natives-windows': continue
        f = path(l)
        if not os.path.exists(f): missing.append(l['name']); continue
        seen.add(key); cp.append(f)
cp.append(os.path.join(L, 'com', 'mojang', 'minecraft', '1.21.1', 'minecraft-1.21.1-client.jar'))
if missing: print('missing', missing)
os.makedirs(MODS, exist_ok=True)
shutil.copy(os.path.join(ROOT, 'dist', 'test', 'asterian_astral-1.0.0-fabric-1.21.1.jar'), MODS)
api = [f for f in glob.glob(os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/net.fabricmc.fabric-api/fabric-api/*1.21.1/*/*.jar')) if 'sources' not in f][0]
if not os.path.exists(os.path.join(MODS, os.path.basename(api))): shutil.copy(api, MODS)
opt = os.path.join(RUN, 'options.txt')
if not os.path.exists(opt): open(opt, 'w').write('onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\ntutorialStep:none\nrenderDistance:16\nnarrator:0\nguiScale:2\nmaxFps:260\nenableVsync:false\nsoundCategory_master:0.2\n')
open(os.path.join(RUN, 'astral_test_world.txt'), 'w').write(f'AstralThrowaway{sys.argv[2] if len(sys.argv) > 2 else "F"} 4242 again\n')
java = 'C:/Program Files/Eclipse Adoptium/jdk-21.0.13.9-hotspot/bin/javaw.exe'
args = os.path.join(RUN, 'args.txt')
open(args, 'w').write('-cp "%s"\n' % ';'.join(cp).replace('\\', '/'))
heap = sys.argv[1] if len(sys.argv) > 1 else '4'
q = subprocess.Popen([java, f'-Xmx{heap}G', '-Dfabric.log.level=info', '@' + args, 'net.fabricmc.loader.impl.launch.knot.KnotClient', '--username', 'Tester', '--version', '1.21.1',
    '--gameDir', RUN, '--assetsDir', os.path.join(P, 'assets'), '--assetIndex', mc['assetIndex']['id'], '--uuid', '0' * 32, '--accessToken', '0', '--userType', 'legacy', '--width', '1600', '--height', '900'],
    cwd=RUN, stdout=open(os.path.join(RUN, 'out.txt'), 'w'), stderr=subprocess.STDOUT)
open(os.path.join(ROOT, 'build', 't', 'fabpid.txt'), 'w').write(str(q.pid)); print('loader', loader, 'pid', q.pid)
