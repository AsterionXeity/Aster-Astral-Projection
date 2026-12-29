"""Writes the VS Code setup for live-debugging the 1.21.1 build: Java project settings (sources, Minecraft and
NeoForge jars, JDK 21, hot code replace) and an attach configuration for the game's debug port.

Run from anywhere: python tools/vscode_setup.py. Re-run it after changing the NeoForge version in build.sh.
"""
import json
import pathlib
import re
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
PORT = 5005
WELLOAK_PORT = 5006  # "Welloak is modding" Prism instance; must match the -Port in .vscode/tasks.json
JDK = r"C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"


def unpatched_client_jar(nf_client, mc_client):
    """Strip classes overridden by NeoForge from the vanilla client jar.

    JDT.LS stores referencedLibraries in an unordered set when building .classpath, so
    keeping both jars lets the unpatched vanilla classes shadow NeoForge's patches.
    """
    out = ROOT / "build" / "libs121" / (pathlib.Path(mc_client).stem + "-unpatched.jar")
    src_mtime = max(pathlib.Path(nf_client).stat().st_mtime, pathlib.Path(mc_client).stat().st_mtime)
    if out.is_file() and out.stat().st_mtime >= src_mtime:
        return out.as_posix()
    out.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(nf_client) as zf:
        overridden = {n for n in zf.namelist() if n.endswith(".class")}
    tmp = out.with_suffix(".tmp")
    with zipfile.ZipFile(mc_client, "r") as zin, zipfile.ZipFile(tmp, "w", compression=zipfile.ZIP_DEFLATED) as zout:
        for info in zin.infolist():
            if info.filename.endswith(".class") and info.filename in overridden:
                continue
            zout.writestr(info, zin.read(info.filename))
    tmp.replace(out)
    return out.as_posix()


def classpath():
    """The same jars build.sh compiles the 1.21.1 build against."""
    sh = (ROOT / "build.sh").read_text(encoding="utf-8")
    libs = re.search(r"^L=(.+)$", sh, re.M).group(1).strip()
    nf = re.search(r'NF="\$L/(net/neoforged/neoforge/[^"]+)"', sh).group(1)
    cp_line = re.search(r'CP="(\$NF/neoforge-[^"]+)"', sh).group(1)
    jars = []
    for part in cp_line.split(";"):
        if "$(cat" in part:
            continue
        jars.append(part.replace("$NF", f"{libs}/{nf}").replace("$L", libs))
    extra = (ROOT / "build" / "cp121.libs").read_text(encoding="utf-8").strip()
    jars += [j for j in extra.split(";") if j]
    missing = [j for j in jars if not pathlib.Path(j).is_file()]
    if missing:
        raise SystemExit("missing jars (has Prism updated the libraries?):\n  " + "\n  ".join(missing))
    nf_client = next((j for j in jars if re.search(r"/neoforge-[^/]+-client\.jar$", j)), None)
    if nf_client:
        jars = [unpatched_client_jar(nf_client, j) if re.search(r"/client-[^/]+-srg\.jar$", j) else j for j in jars]
    return jars


def java_settings():
    return {
        "java.project.sourcePaths": ["neoforge-1.21.1/src"],
        "java.project.outputPath": "build/vscode-bin",
        "java.project.referencedLibraries": classpath(),
        "java.configuration.runtimes": [{"name": "JavaSE-21", "path": JDK, "default": True}],
        "java.import.gradle.enabled": False,
        "java.import.maven.enabled": False,
        "java.compile.nullAnalysis.mode": "disabled",
        # saving a .java file while attached pushes the changed method bodies into the running game
        "java.debug.settings.hotCodeReplace": "auto",
    }


def attach(name, port, **extra):
    return {
        "type": "java",
        "name": name,
        "request": "attach",
        "hostName": "127.0.0.1",
        "port": port,
        "timeout": 30000,
        **extra,
        "sourcePaths": ["${workspaceFolder}/neoforge-1.21.1/src"],
    }


def launch_configs():
    return [
        attach("Attach to Astral Test 1.21.1", PORT),
        # the task (.vscode/tasks.json) builds, copies the jar into the Prism instance, launches it with
        # tools/launch-debug.ps1 and returns once the game listens on the port
        attach("Debug Welloak is modding (build + launch + attach)", WELLOAK_PORT,
               preLaunchTask="Launch Welloak is modding (debug)"),
        attach("Attach to Welloak is modding", WELLOAK_PORT),
    ]


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    print("wrote", path.relative_to(ROOT))


def main():
    settings = java_settings()
    vscode = ROOT / ".vscode"
    current = {}
    if (vscode / "settings.json").is_file():
        current = json.loads((vscode / "settings.json").read_text(encoding="utf-8"))
    current.update(settings)
    write_json(vscode / "settings.json", current)

    # configurations added by hand (any name not generated here) are kept
    generated = launch_configs()
    names = {c["name"] for c in generated}
    kept = []
    if (vscode / "launch.json").is_file():
        try:
            old = json.loads((vscode / "launch.json").read_text(encoding="utf-8"))
            kept = [c for c in old.get("configurations", []) if c.get("name") not in names]
        except json.JSONDecodeError:
            print("launch.json is not plain JSON (comments?); only the generated configurations are written")
    write_json(vscode / "launch.json", {"version": "0.2.0", "configurations": generated + kept})

    # the .code-workspace file opens the folder as a workspace, where some Java settings only count at workspace level
    ws_path = ROOT / "AsterianAstral.code-workspace"
    ws = json.loads(ws_path.read_text(encoding="utf-8")) if ws_path.is_file() else {"folders": [{"path": str(ROOT)}]}
    ws.setdefault("settings", {}).update(settings)
    write_json(ws_path, ws)
    print(f"{len(settings['java.project.referencedLibraries'])} jars on the classpath")


if __name__ == "__main__":
    main()
