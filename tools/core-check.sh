#!/bin/bash
# Compares the new Kotlin core with the original code, part by part. Needs original/game.jar.
cd "$(dirname "$0")/.."; O=work/oracle
bash tools/oracle/run.sh _build w1 >/dev/null || exit 1
java -cp $O/classes oracle.News $O/game.jar $O/life-classes && java -cp "$O/classes;$O/game.jar" oracle.News $O/game.jar $O/deeds-classes deeds && java -cp "$O/classes;$O/game.jar" oracle.News $O/game.jar $O/screens-classes screens && java -cp "$O/classes;$O/game.jar" oracle.News $O/game.jar $O/minigames-classes minigames || exit 1 # classes of the original that write down what they tell
dump() { CORE_PART=$1 java -Djava.awt.headless=true -cp "$3$O/classes;$O/game.jar" oracle.CoreDump $O/res "$2"; }
# nine processes at once, each with its own directory
mkdir -p $O/core-menu $O/core-people $O/core-life $O/core-deeds $O/core-talks $O/core-screens $O/core-pages $O/core-minigames
dump menu $O/core-menu & MENU=$!
dump people $O/core-people & PEOPLE=$!
dump life $O/core-life "$O/life-classes;" & LIFE=$!
dump deeds $O/core-deeds "$O/deeds-classes;" & DEEDS=$!
dump talks $O/core-talks "$O/deeds-classes;" & TALKS=$!
dump screens $O/core-screens "$O/screens-classes;" & SCREENS=$!
dump pages $O/core-pages "$O/screens-classes;" & PAGES=$!
dump minigames $O/core-minigames "$O/minigames-classes;" & MINIGAMES=$!
dump rest $O/core || exit 1
wait $MENU && cp $O/core-menu/menu.txt $O/core/menu.txt || exit 1
wait $PEOPLE && cp $O/core-people/people.txt $O/core-people/furnish.txt $O/core/ || exit 1
wait $LIFE && cp $O/core-life/life.txt $O/core/ || exit 1
wait $DEEDS && cp $O/core-deeds/deeds.txt $O/core/ || exit 1
wait $TALKS && cp $O/core-talks/talks.txt $O/core/ || exit 1
wait $SCREENS && cp $O/core-screens/screens.txt $O/core/ || exit 1
wait $PAGES && cp $O/core-pages/pages.txt $O/core/ || exit 1
wait $MINIGAMES && cp $O/core-minigames/minigames.txt $O/core/ || exit 1
./gradlew -q :importer:coreCheck
