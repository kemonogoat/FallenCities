#!/bin/bash
# Compila clases y escribe el classpath; muestra solo errores.
cd "$(dirname "$0")/.." && JAVA_HOME=/usr/lib/jvm/java-17-openjdk ./gradlew launchInfo --no-daemon -q 2>&1 | grep -E 'error:|wrong|FAILED|\.java:[0-9]+' -A2 | head -${1:-40}
