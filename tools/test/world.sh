#!/bin/bash
# waits until the test game has its world open
L="${GAME:-$APPDATA/PrismLauncher/instances/Astral Test 1.21.1/minecraft}/logs/latest.log"; sleep 8
for i in $(seq 1 40); do sleep 2; [ $(( $(date +%s) - $(stat -c %Y "$L") )) -lt 60 ] && grep -q "joined the game" "$L" && { sleep 2; echo open; exit; }; done; grep DBG "$L" | tail -2; echo no world
