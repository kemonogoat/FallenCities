#!/bin/bash
# Revisa edificios sueltos sin servidor: tools/suelto.sh <guion> [memoria]. Órdenes: las de Mar y Grande («mar suelto OIL_RIG 7», «mar pie», «mar foto …»).
P="$(cd "$(dirname "$0")/.." && pwd)"; M="${MODS:-$P/../devmods}"; [ -d "$M" ] || M="$P/../../devmods"
MC=$(ls "$P"/build/moddev/artifacts/*client-extra*.jar | head -1); D=; for q in createdeco create-1.21.1 another_furniture; do D="$D$(ls "$M"/$q-*.jar | sort -V | head -1):"; done # la más antigua, que es la de las pruebas
G="$(realpath "$1")"; cd "$P/build" || exit 1
exec timeout -k 5 ${T:-300} "$(ls -d ~/.gradle/jdks/eclipse_adoptium-21*/bin/java | head -1)" -Xmx${2:-1500m} -XX:+UseSerialGC -Dfc.jars="$MC:${D%:}" -cp "$(cat "$P/build/server.cp"):$P/build/classes/java/main:$P/build/resources/main:$P/build/classes/java/dev:$D:$EXTRA" com.fallencities.dev.Suelto "$G" </dev/null
