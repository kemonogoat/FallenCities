#!/bin/bash
# Juego real fuera de pantalla (EGL sin ventana): tools/client.sh <guion> [carpeta run] [memoria]. Necesita SHIM=<shim.so>
P="$(cd "$(dirname "$0")/.." && pwd)"; R="${2:-$P/run}"; cd "$R" || exit 1; rm -rf saves/prueba
sed "s#--fml.neoFormVersion#--width\n1280\n--height\n720\n--fml.neoFormVersion#" "$P/build/moddev/clientRunProgramArgs.txt" > args.txt
MC=$(ls "$P"/build/moddev/artifacts/*client-extra*.jar | head -1)
exec env -u DISPLAY -u WAYLAND_DISPLAY EGL_PLATFORM=surfaceless LD_PRELOAD="$SHIM" timeout -k 5 ${T:-200} "$(ls -d ~/.gradle/jdks/eclipse_adoptium-21*/bin/java | head -1)" -Xmx${3:-2000m} -Dfml.earlyWindowControl=false -Dfc.client="$1" -Dfc.rd=${RD:-9} -Dfml.modFolders="fallencities%%$P/build/classes/java/main:fallencities%%$P/build/resources/main:fallencities%%$P/build/classes/java/dev" @"$P/build/moddev/clientRunVmArgs.txt" -cp "$(cat "$P/build/client.cp")" net.neoforged.devlaunch.Main @args.txt </dev/null
