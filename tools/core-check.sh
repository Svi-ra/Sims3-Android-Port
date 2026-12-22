#!/bin/bash
# Compares the new Kotlin core with the original code, part by part. Needs original/game.jar.
cd "$(dirname "$0")/.."; O=work/oracle
bash tools/oracle/run.sh _build w1 >/dev/null || exit 1
java -Djava.awt.headless=true -cp "$O/classes;$O/game.jar" oracle.CoreDump $O/res $O/core || exit 1
./gradlew -q :importer:coreCheck
