#!/bin/bash
# play.sh <scene> <prefix> [KEY=value...]: hands a scene to the test game once its world is open, waits for its end, lists what went wrong
G="${GAME:-$APPDATA/PrismLauncher/instances/Astral Test 1.21.1/minecraft}"; L="$G/logs/latest.log"; S=$1; N=$2; shift 2
L0=1
A=(-e "s/NAME/$N/g"); for kv in "$@"; do A+=(-e "s/${kv%%=*}/${kv#*=}/g"); done
from=$(wc -l < "$L"); sed "${A[@]}" "/e/Projects/AsterianAstral/tools/test/scenes/$S.txt" > "$G/astral_test_new.txt"; mv "$G/astral_test_new.txt" "$G/astral_test.txt"
for i in $(seq 1 ${MAX:-90}); do sleep 2; tail -n +$from "$L" | grep -q "done $N" && break; tail -n +$from "$L" | grep -q "Crash report\|#@!@#" && break; done
tail -n +$from "$L" | grep "DBG\|asterian\|astral\|GL_\|OpenGL\|Shader\|WARN\|ERROR\|Exception\|at dev" | grep -v "Yggdrasil\|certificate\|Realms\|DBG shot\|telemetry\|DistantHorizons\|Sodium\|SoundEngine\|Your OpenGL" | cut -c1-260 | uniq | tail -${LINES1:-45}
