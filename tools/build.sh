#!/bin/bash
# Compila clases y escribe el classpath; muestra solo errores y termina con error si falla.
cd "$(dirname "$0")/.." && O=$(JAVA_HOME=/usr/lib/jvm/java-17-openjdk ./gradlew launchInfo --no-daemon -q 2>&1); R=$?
[ $R = 0 ] || echo "$O" | grep -E 'error:|wrong' -A2 | head -${1:-40}
exit $R
