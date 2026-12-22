#!/bin/bash
# Compares the new Kotlin core with the original code, part by part. Needs original/game.jar.
cd "$(dirname "$0")/.."; O=work/oracle
bash tools/oracle/run.sh _build w1 >/dev/null || exit 1
dump() { CORE_PART=$1 java -Djava.awt.headless=true -cp "$O/classes;$O/game.jar" oracle.CoreDump $O/res "$2"; }
# three processes at once, each with its own directory
mkdir -p $O/core-menu $O/core-people
dump menu $O/core-menu & MENU=$!
dump people $O/core-people & PEOPLE=$!
dump rest $O/core || exit 1
wait $MENU && cp $O/core-menu/menu.txt $O/core/menu.txt || exit 1
wait $PEOPLE && cp $O/core-people/people.txt $O/core-people/furnish.txt $O/core/ || exit 1
./gradlew -q :importer:coreCheck
