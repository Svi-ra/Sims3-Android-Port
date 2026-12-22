#!/bin/bash
# Compares the new Kotlin core with the original code, part by part. Needs original/game.jar.
cd "$(dirname "$0")/.."; O=work/oracle
bash tools/oracle/run.sh _build w1 >/dev/null || exit 1
dump() { CORE_PART=$1 java -Djava.awt.headless=true -cp "$O/classes;$O/game.jar" oracle.CoreDump $O/res "$2"; }
# two processes at once, each with its own directory
dump menu $O/core-menu & MENU=$!
dump rest $O/core || exit 1
wait $MENU && cp $O/core-menu/menu.txt $O/core/menu.txt || exit 1
./gradlew -q :importer:coreCheck
