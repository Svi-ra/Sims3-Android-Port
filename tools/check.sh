#!/bin/bash
# All checks of the own core at once, about eight minutes on half of the processors: the comparison with the original, scenarios, random lives. Logs are in work/check.
# The answers of the original (work/oracle/core) are made by tools/core-check.sh; after a change in tools/oracle run that one.
cd "$(dirname "$0")/.."; . tools/half.sh; L=work/check; mkdir -p $L; O=work/oracle
./gradlew -q :importer:testClasses || exit 1
LIB=$(cygpath -m "$(find "$HOME/.gradle/caches/modules-2" -name "kotlin-stdlib-2*.jar" ! -name "*sources*" | sort -V | tail -1)")
CP="importer/build/resources/main;importer/build/resources/test;core/build/resources/main;importer/build/classes/kotlin/test;importer/build/classes/kotlin/main;core/build/classes/kotlin/main;$LIB"
export MSYS2_ARG_CONV_EXCL="*" # Git Bash would spoil the list of paths
J="$JAVA_HOME/bin/java"
"$J" -cp "$CP" port.sims3.importer.CoreCheckKt $O/res $O/core > $L/core.txt 2>&1 & A=$!
PLAY_ONLY=fixed "$J" -Dstdout.encoding=UTF-8 -cp "$CP" port.sims3.importer.PlayCheckKt $O/res work/preview 1 1 > $L/fixed.txt 2>&1 & B=$!
# the random lives take the longest: two processes of 24
T=$(( HALF / 2 )); [ $T -ge 1 ] || T=1
random() { PLAY_FROM=$1 PLAY_THREADS=$T PLAY_ONLY=random "$J" -Dstdout.encoding=UTF-8 -cp "$CP" port.sims3.importer.PlayCheckKt $O/res work/preview 24 ${2:-60000} > $L/random$1.txt 2>&1; }
random 0 $1 & C=$!; random 24 $1 & D=$!
R=0; for p in "$A core" "$B fixed" "$C random0" "$D random24"; do set -- $p; wait $1; e=$?; echo "$2: exit $e, $(grep -c PASS $L/$2.txt) PASS, $(grep -c FAIL $L/$2.txt) FAIL"; [ $e = 0 ] || R=1; done
for s in Pages Memory WishCame guide Building rebuilt "open door" Day Night; do grep -q "screen $s" $L/random0.txt $L/random24.txt || { echo "FAIL never seen: $s"; R=1; }; done
grep -hE "FAIL|^seed|Exception|failed:" $L/core.txt $L/fixed.txt $L/random0.txt $L/random24.txt | head -20; exit $R
