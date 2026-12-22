#!/bin/bash
# Plays an oracle script in the debug APK and compares every frame with the PC run.
# Usage: android-check.sh <name> ; needs work/oracle/<name>/frames.txt and a device (ADB_SERIAL to choose one).
cd "$(dirname "$0")/.."; export MSYS_NO_PATHCONV=1
ADB="${ANDROID_HOME:-D:/Android/Sdk}/platform-tools/adb.exe"; [ -n "$ADB_SERIAL" ] && ADB="$ADB -s $ADB_SERIAL"
name=$1; script=$(cat tools/oracle/scripts/${2:-$name}.txt); R=/sdcard/Android/data/port.sims3/files/script; O=work/android/$name
mkdir -p $O
$ADB shell rm -rf $R
$ADB shell "am start -n port.sims3/.ScriptActivity --es script '$script'" >/dev/null
for i in $(seq 90); do $ADB shell "[ -f $R/done.txt ]" && break; sleep 1; done
$ADB pull $R/. $O >/dev/null || exit 1
cat $O/done.txt
if cmp -s <(tr -d '\r' < $O/frames.txt) <(tr -d '\r' < work/oracle/$name/frames.txt); then echo "PASS: $(wc -l < $O/frames.txt) frames identical"
else echo "FAIL: first difference at frame $(cmp $O/frames.txt work/oracle/$name/frames.txt | grep -oE '[0-9]+$')"; exit 1; fi
