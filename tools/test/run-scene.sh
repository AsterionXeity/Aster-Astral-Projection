#!/bin/bash
# run-scene.sh <scene file> <prefix> [instance]: plays a scene in the running test game and waits until it is done
I="/c/Users/AsterionVT/AppData/Roaming/PrismLauncher/instances/${3:-Astral Test 1.21.1}/minecraft"
sed "s/NAME/$2/" "$1" > "$I/astral_test_new.txt"; mv "$I/astral_test_new.txt" "$I/astral_test.txt"
for n in $(seq 1 100); do sleep 1; grep -aq "DBG == done $2\$" "$I/logs/latest.log" && break; done
grep -a "DBG fps\|DBG == done\|DBG failed\|Failed to\|could not be loaded\|ERROR.*render\|error C\|GL_INVALID\|OpenGL debug" "$I/logs/latest.log" | sed 's/^\[[^ ]* \([0-9:.]*\)\].*\]: /\1 /' | cut -c1-220 | sort -u | tail -12
