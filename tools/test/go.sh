#!/bin/bash
# go.sh: ports, builds the test jar (and, side by side, both release jars), closes my test game
cd /e/Projects/AsterianAstral; python tools/check_gpu.py | tail -3; python tools/port120.py | tail -1
for t in test ${ALL:+121 120}; do ./build.sh $t 2>&1 | grep -A6 "error\|built" & done; wait
powershell -NoProfile -ExecutionPolicy Bypass -File tools/test/cycle.ps1
