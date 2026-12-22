#!/bin/bash
# Lanza el servidor de desarrollo sin Gradle: tools/run.sh <guion> [carpeta run] [memoria]. Antes: ./gradlew launchInfo
P="$(cd "$(dirname "$0")/.." && pwd)"; R="${2:-$P/run}"; mkdir -p "$R" "$P/../devmods"; cd "$R" || exit 1
echo eula=true > eula.txt; [ -f server.properties ] || printf 'online-mode=false\nlevel-type=minecraft\\:normal\nmax-tick-time=-1\nspawn-protection=0\nserver-port=25599\nview-distance=6\nsync-chunk-writes=false\n' > server.properties
MC=$(ls "$P"/build/moddev/artifacts/*client-extra*.jar | head -1)
exec timeout -k 5 ${T:-110} "$(ls -d ~/.gradle/jdks/eclipse_adoptium-21*/bin/java | head -1)" -Xmx${3:-1800m} -XX:+UseSerialGC -Dfc.dev="$1" $JOPT -Dfc.jars="$MC:$P/../devmods" -Dfml.modFolders="fallencities%%$P/build/classes/java/main:fallencities%%$P/build/resources/main:fallencities%%$P/build/classes/java/dev" @"$P/build/moddev/serverRunVmArgs.txt" -cp "$(cat "$P/build/server.cp")" net.neoforged.devlaunch.Main @"$P/build/moddev/serverRunProgramArgs.txt" nogui </dev/null
