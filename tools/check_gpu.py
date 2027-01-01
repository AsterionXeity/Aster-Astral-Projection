# checks the shaders of shaders/gpu with glslangValidator (part of the Vulkan SDK)
import os, subprocess, sys, tempfile
D = os.path.join(os.path.dirname(__file__), '..', 'common-res', 'assets', 'asterian_astral', 'shaders', 'gpu')
def src(n):
    return ''.join(src(l[11:].strip()) + '\n' if l.startswith('//#include ') else l for l in open(os.path.join(D, n), encoding='utf-8'))
bad = 0
for f in sorted(os.listdir(D)):
    if f.endswith('.glsl'): continue
    p = os.path.join(tempfile.gettempdir(), 'astral_chk.' + ('vert' if f.endswith('vsh') else 'frag'))
    open(p, 'w', encoding='utf-8').write(src(f))
    r = subprocess.run(['glslangValidator', p], capture_output=True, text=True)
    if r.returncode: bad += 1; print(f, r.stdout)
print('gpu shaders bad:', bad); sys.exit(bad)
