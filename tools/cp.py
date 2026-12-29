# Prints the library classpath (;-separated) for the given Prism meta files.
import json, os, sys
P = "C:/Users/AsterionVT/AppData/Roaming/PrismLauncher"
L = P + "/libraries/"
def lib_path(name):
    parts = name.split(":")
    g, a, v = parts[0], parts[1], parts[2]
    cls = parts[3] if len(parts) > 3 else None
    ext = "jar"
    if "@" in v: v, ext = v.split("@")
    if cls and "@" in cls: cls, ext = cls.split("@")
    fn = f"{a}-{v}" + (f"-{cls}" if cls else "") + "." + ext
    return L + g.replace(".", "/") + f"/{a}/{v}/{fn}"
out = []
for meta in sys.argv[1:]:
    d = json.load(open(P + "/meta/" + meta))
    for lib in d.get("libraries", []) + d.get("mavenFiles", []):
        art = lib.get("downloads", {}).get("artifact")
        path = L + art["path"] if art and "path" in art else lib_path(lib["name"])
        if "natives" in path: continue
        if os.path.exists(path): out.append(path)
        else: print("missing", lib["name"], file=sys.stderr)
seen = set(); res = []
for x in out:
    if x not in seen: seen.add(x); res.append(x)
print(";".join(res))
