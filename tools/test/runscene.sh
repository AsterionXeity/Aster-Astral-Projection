# runscene.sh <scene file in tools/test/scenes> <prefix> [seconds to wait, 130]: queues the scene, waits for its "say done",
# tiles its pictures <prefix>1.. into build/t/<prefix>.png, then closes the test game unless it is in front
T=/e/Projects/AsterianAstral/tools/test
I="/c/Users/AsterionVT/AppData/Roaming/PrismLauncher/instances/Astral Test 1.21.1/minecraft"
sed "s/NAME/$2/" "$T/scenes/$1" > "$I/astral_test_new.txt"; mv "$I/astral_test_new.txt" "$I/astral_test.txt"
sleep 20
for n in $(seq 1 ${3:-130}); do sleep 1; grep -aq "DBG == done" "$I/logs/latest.log" && break; done
grep -a "DBG\|\[dev.asterion.*\(WARN\|ERROR\)" "$I/logs/latest.log" | sed 's/^.*DBG/DBG/' | cut -c1-200
cd $T; python tile.py $2 3 $(ls "$I/screenshots" | grep -o "zz_${2}[0-9]*" | sed s/zz_// | sort -V)
powershell -NoProfile -File "$(cygpath -w $T/cycle.ps1)"
