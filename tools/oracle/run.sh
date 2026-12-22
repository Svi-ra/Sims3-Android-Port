#!/bin/bash
# Usage: run.sh <name> <script tokens...>   (tokens: see j2me/src/scripted/java/j2me/ScriptHost.java). REBUILD=0 skips compilation.
cd "$(dirname "$0")/../.."; O=work/oracle
if [ "$REBUILD" != 0 ]; then
  mkdir -p $O/classes
  java tools/patcher/Patcher.java original/game.jar $O/game.jar $O/res || exit 1
  javac -encoding UTF-8 -nowarn -cp $O/game.jar -d $O/classes $(find j2me/src/main/java j2me/src/scripted/java tools/oracle/src -name '*.java') || exit 1
fi
out=$1; shift
exec java -Djava.awt.headless=true -cp "$O/classes;$O/game.jar" oracle.Main $O/res "$O/$out" "$@"
