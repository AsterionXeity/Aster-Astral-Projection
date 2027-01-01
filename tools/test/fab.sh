#!/bin/bash
# fab.sh: builds the Fabric test jar (unless NOBUILD=1), closes my last Fabric test game, starts a new one and waits for its world
cd /e/Projects/AsterianAstral; R=build/run-fabric
[ -n "$NOBUILD" ] || ./build.sh fabrictest 2>&1 | grep "error\|WARN\|built"
gone() { ! powershell -NoProfile -Command "if(!(Get-Process -Id $(cat build/t/fabpid.txt) -EA 0)){exit 1}"; }
[ -f build/t/fabpid.txt ] && powershell -NoProfile -Command "\$p=Get-Process -Id $(cat build/t/fabpid.txt) -EA 0; if(\$p){[void]\$p.CloseMainWindow(); if(!\$p.WaitForExit(20000)){\$p.Kill()}}"
python tools/test/fabric.py ${HEAP:-5} $WORLD
for i in $(seq 1 ${MAX:-14}); do sleep 4; grep -aq "joined the game" $R/out.txt && { echo open; break; }; gone && { echo gone; break; }; done
grep -ai "error\|exception\|warn\|caused\|at dev\|crash" $R/out.txt | grep -avi "realms\|yggdrasil\|authenticat" | cut -c1-320 | uniq | head -${LINES1:-30}
