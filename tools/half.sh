# Source it: this shell and all it starts use only half of the processors, so the computer stays usable (wish of the user, 24.12.2026).
HALF=$(( ${NUMBER_OF_PROCESSORS:-2} / 2 )); [ $HALF -ge 1 ] || HALF=1
powershell.exe -NoProfile -Command "(Get-Process -Id $(cat /proc/$$/winpid)).ProcessorAffinity = [IntPtr][int64]([math]::Pow(2, $HALF) - 1)" || { echo "cannot limit the processors"; exit 1; }
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=$HALF"
export GRADLE_OPTS="$GRADLE_OPTS -Dorg.gradle.workers.max=$HALF" # a daemon that runs already is not of this shell
