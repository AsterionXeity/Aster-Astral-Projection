#!/bin/bash
# Builds Astral Projection for NeoForge 1.21.1 and (Neo)Forge 1.20.1 without Gradle.
# 1.21.1 compiles straight against Prism's Mojang-named NeoForge jars.
# 1.20.1 compiles against SRG->Mojang remapped copies (build/libs120), then the mod jar is remapped back to SRG.
set -e
cd "$(dirname "$0")"
ROOT=$(pwd)
VER=1.0.0
L=C:/Users/AsterionVT/AppData/Roaming/PrismLauncher/libraries
JDK="/c/Program Files/Eclipse Adoptium/jdk-21.0.13.9-hotspot/bin"
ART="$L/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
which=${1:-all} # all, 121, 120, or test: 1.21.1 with the test driver of neoforge-1.21.1/dev in it, into dist/test

pack() { # $1 classes dir, $2 jar, $3 extra manifest line
  printf 'Manifest-Version: 1.0\nImplementation-Title: asterian_astral\nImplementation-Version: %s\nImplementation-Vendor: AsterionVT\n%s' "$VER" "$3" > "$1/../MANIFEST.MF"
  rm -f "$2"
  (cd "$1" && "$JDK/jar" --create --file "$2" --manifest ../MANIFEST.MF .)
}

if [ "$which" = all ] || [ "$which" = 121 ] || [ "$which" = test ]; then
  OUT=build/out121; TO=dist; FROM=neoforge-1.21.1/src
  if [ "$which" = test ]; then OUT=build/outtest; TO=dist/test; FROM="neoforge-1.21.1/src neoforge-1.21.1/dev"; mkdir -p $TO; fi
  rm -rf $OUT; mkdir -p $OUT/classes
  NF="$L/net/neoforged/neoforge/21.1.268"
  CP="$NF/neoforge-21.1.268-client.jar;$L/net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-srg.jar;$NF/neoforge-21.1.268-universal.jar;$(cat build/cp121.libs)"
  # compile-only: optional mods the code talks to when they are present (never packed into the jar)
  for j in build/compileonly/121/*.jar; do CP="$CP;$j"; done
  find $FROM -name '*.java' > $OUT/sources.txt
  "$JDK/javac" --release 21 -g -nowarn -Xlint:-options -encoding UTF-8 -proc:none -cp "$CP" -d $OUT/classes @$OUT/sources.txt
  cp -r common-res/. $OUT/classes/
  cp -r neoforge-1.21.1/res/. $OUT/classes/
  pack "$ROOT/$OUT/classes" "$ROOT/$TO/asterian_astral-$VER-neoforge-1.21.1.jar" ""
  echo "built $TO/asterian_astral-$VER-neoforge-1.21.1.jar"
fi

if [ "$which" = all ] || [ "$which" = 120 ]; then
  OUT=build/out120; rm -rf $OUT; mkdir -p $OUT/classes
  W=E:/Projects/AsterianAstral
  NAMED="$W/build/libs120/forge-client-named.jar;$W/build/libs120/client-named.jar;$W/build/libs120/forge-universal-named.jar"
  find forge-1.20.1/src -name '*.java' > $OUT/sources.txt
  # classpath goes through an argfile so Git Bash cannot rewrite the path list
  OPT=""; for j in build/compileonly/120/*.jar; do OPT="$OPT;$W/$j"; done
  printf -- '-cp "%s;%s%s"\n' "$NAMED" "$(tr -d '\r\n' < build/cp120.libs)" "$OPT" > $OUT/cp.arg
  "$JDK/javac" --release 17 -g -nowarn -Xlint:-options -encoding UTF-8 -proc:none @$OUT/cp.arg -d $OUT/classes @$OUT/sources.txt
  cp -r common-res/. $OUT/classes/
  cp -r forge-1.20.1/res/. $OUT/classes/
  pack "$ROOT/$OUT/classes" "$ROOT/$OUT/named.jar" "MixinConfigs: asterian_astral.mixins.json
"
  rm -f "dist/asterian_astral-$VER-forge-1.20.1.jar"
  "$JDK/java" -jar "$ART" --input $OUT/named.jar --output "dist/asterian_astral-$VER-forge-1.20.1.jar" --map build/named2srg.tsrg \
     -e build/libs120/forge-client-named.jar -e build/libs120/client-named.jar -e build/libs120/forge-universal-named.jar --threads 4 --log $OUT/art.log
  echo "built dist/asterian_astral-$VER-forge-1.20.1.jar"
fi
