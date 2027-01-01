"""orbsize.py clip.mp4 from to [cx cy] : the star's radius frame by frame (in a 640 wide picture), and how far it strays from steady growth."""
import sys, subprocess, numpy as np
f, a, b = sys.argv[1], float(sys.argv[2]), float(sys.argv[3]); cx, cy = (float(sys.argv[4]), float(sys.argv[5])) if len(sys.argv) > 5 else (320, 156)
raw = subprocess.run(['ffmpeg', '-v', 'error', '-ss', str(a), '-t', str(b - a), '-i', f, '-vf', 'scale=640:360', '-r', '30', '-f', 'rawvideo', '-pix_fmt', 'gray', '-'], capture_output=True).stdout
v = np.frombuffer(raw, np.uint8).reshape(-1, 360, 640).astype(float)
t = np.linspace(0, 2 * np.pi, 180, endpoint=False); r = np.arange(20, 110, .5)
X, Y = (cx + np.outer(r, np.cos(t))).round().astype(int).clip(0, 639), (cy + np.outer(r, np.sin(t))).round().astype(int).clip(0, 359)
size, light = [], []
for p in v:
    m = np.median(p[Y, X], axis=1); d = m[:-8] - m[8:]; size.append(r[int(d.argmax())] + 2); light.append(p.mean())
s = np.array(size); n = np.arange(len(s)); s = np.array([np.median(s[max(0, i - 1):i + 2]) for i in n])
fit = np.polyval(np.polyfit(n, s, 4), n); off = (s - fit) / fit * 100
print(f.split('/')[-1], 'frames', len(s), 'radius', s[::max(1, len(s) // 14)].tolist()); print('  strays from steady growth: %.1f%% typical, %.1f%% most; gets smaller in %d steps' % (off.std(), np.abs(off).max(), (np.diff(s) < -1).sum()))
