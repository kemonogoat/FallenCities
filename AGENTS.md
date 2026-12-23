# Guía para continuar el proyecto

Punto de partida para cualquier persona o agente de IA que vaya a modificar Fallen Cities. Resume lo imprescindible; el detalle está en `docs/`.

## Qué es

Mod de NeoForge para Minecraft 1.21.1 que genera ciudades abandonadas con Create: metrópolis, pueblos, metro, carreteras, centrales, represas, minas y refugios.

- **Id:** `fallencities`. **Paquete:** `com.fallencities`. **Java:** 21, con Gradle lanzado desde JDK 17.
- **Obligatorios:** Create, Create Deco y Another Furniture. Todo lo demás es opcional.
- **Idioma:** código comentado, documentación y commits en español.

## Qué leer

| Documento | Para qué |
| --- | --- |
| [docs/arquitectura.md](docs/arquitectura.md) | Cómo funciona por dentro. Leer al menos «Idea general» y «Reglas que no se pueden romper» |
| [docs/desarrollo.md](docs/desarrollo.md) | Compilar, probar, añadir contenido y publicar |
| [docs/pendientes.md](docs/pendientes.md) | Qué falta, fallos conocidos e ideas |
| [README.md](README.md) | Qué ve el jugador: opciones, órdenes e instalación |
| [MODS.md](MODS.md) | Versiones probadas de cada mod |
| [CHANGELOG.md](CHANGELOG.md) | Qué cambió en cada versión |
| [CREDITOS.md](CREDITOS.md) | Autores de los modelos incluidos en el jar |

## Cómo está organizado

```
semilla + terreno + configuración  →  plan/  →  gen/ + build/  →  chunk  →  Events, Trains, Vehicles…
                                     qué hay     bloques                     lo que pasa con jugadores cerca
```

| Carpeta | Contenido |
| --- | --- |
| `src/main/java/com/fallencities/plan` | Decide qué hay y dónde, sin tocar bloques. Se entra por `WorldPlan` |
| `…/gen` | Escribe los bloques de cada chunk a partir del plano. Se entra por `CityGen.run` |
| `…/build` | Dibuja los edificios como volúmenes (`Vox`). Se entra por `Buildings.make` |
| `…/cable` | Cable colgante: bloque, objeto y dibujo |
| `…/compat` | Estructuras vacías que anuncian las ciudades a los mods de trenes |
| `…/mixin` | Enganches con Minecraft y con la carga de Create |
| `…/util` | Azar determinista (`Rand`), ruido (`Noise`) y caché entre hilos (`Memo`) |
| `…` (raíz) | Configuración, órdenes, trenes, vehículos y zombies en marcha |
| `src/dev` | Visor y órdenes de prueba. No entra en el jar |
| `src/main/resources` | Loot, idiomas, recetas, estructuras y mixins |
| `tools` | Scripts de compilación, pruebas, loot y paquetes de edificios |
| `incluido/` | Modelos de otros autores que van en el jar. **No está en git** ([cómo obtenerla](docs/desarrollo.md#modelos-incluidos)) |

## Reglas imprescindibles

1. **Cada chunk escribe solo dentro de sí mismo**, siempre a través de `gen/W`.
2. **El plano es una función pura** de la semilla, el terreno, la configuración y los modelos instalados. Nada de hora, orden de generación ni `level.random`.
3. **Las fases nuevas usan `r.fork(n)`** con un número libre. Una tirada directa de `r` cambia todo lo que viene detrás.
4. **Nada se planea en el hilo del servidor.** Ahí solo se usan las consultas que no calculan (`cityReady`, `known`, `railReady`…).
5. **Una estructura solo consulta a las de mayor prioridad** ([orden](docs/arquitectura.md#orden-entre-estructuras)). Al revés, dos cálculos se esperan entre sí y el servidor se cuelga.
6. **Las vías no programan ticks al generarse.** Create recorrería toda la línea y pararía el servidor.
7. **Un mod opcional ausente no rompe nada.** Los bloques se piden con alternativa vanilla y los objetos de loot van en etiquetas opcionales.
8. **El loot va en barriles**, nunca en cofres.
9. **Sin contenido ajeno en git.** Los edificios de DeceasedCraft tampoco pueden ir en el jar ([detalle](docs/desarrollo.md#contenido-de-otros-autores)).
10. **No se usan** Lootr, MrCrayfish, The Hordes ni Zombie Awareness.

## Dónde tocar

| Para cambiar… | Archivos | Guía |
| --- | --- | --- |
| Un edificio | `build/`, `Buildings`, `plan/Pool` | [Un edificio](docs/desarrollo.md#un-edificio) |
| Una sala, tienda, distrito u objeto de calle | `Rooms`, `Urban`, `Pool`, `PropArt` | [Un tipo de lugar](docs/desarrollo.md#un-tipo-de-lugar) |
| Estadio, centro comercial, Torre Eiffel, cráter y estructuras grandes | `plan/Landmarks`, `plan/Crater` y su clase en `gen/` | [Una construcción fuera de la ciudad](docs/desarrollo.md#una-construcción-fuera-de-la-ciudad) |
| Una construcción aislada en el campo | Una clase en `plan/`, otra en `gen/` y `WorldPlan` | [Una construcción fuera de la ciudad](docs/desarrollo.md#una-construcción-fuera-de-la-ciudad) |
| El trazado de las ciudades | `plan/City`, `plan/Ways` | [Ciudad](docs/arquitectura.md#ciudad) |
| Las carreteras | `plan/Road`, `plan/Levels` | [Carretera](docs/arquitectura.md#carretera) |
| El metro | `plan/MetroPlan`, `gen/Metro*` | [Metro](docs/arquitectura.md#metro) |
| Los trenes | `Models`, `Trains`, `gen/TrainGen` | [Trenes](docs/arquitectura.md#trenes) |
| La unión con otros mods de vías | `RailLink`, `Lines`, `LineTrains`, `compat/` | [Trenes de fuera de la ciudad](docs/arquitectura.md#trenes-de-fuera-de-la-ciudad) |
| Los vehículos | `Vehicles`, `vehicles.json` | [Un vehículo](docs/desarrollo.md#un-vehículo) |
| El loot | `tools/loot.py`, nunca los JSON | [Una tabla de loot](docs/desarrollo.md#una-tabla-de-loot) |
| Los mobs | `FCConfig`, `build/Mobs`, `Events` | [Un mob](docs/desarrollo.md#un-mob) |
| Una opción | `FCConfig` y la tabla del README | [Una opción](docs/desarrollo.md#una-opción-de-configuración) |
| Una orden | `Events` y los archivos de `lang/` | [Órdenes](docs/arquitectura.md#órdenes) |

## Ciclo de trabajo

```bash
tools/build.sh                          # compila; muestra solo los errores
tools/run.sh /ruta/absoluta/guion.txt   # ejecuta órdenes de prueba en un servidor y saca PNG
```

1. Leer la parte de la arquitectura que toque y [pendientes](docs/pendientes.md).
2. Hacer el cambio más pequeño que resuelva el problema.
3. Compilar y probar con un guion. **Mirar las imágenes**: que compile no demuestra que se vea bien.
4. Si afecta a la generación, medir tiempos con `gen` antes y después, y pasar `todo` y `apoyo`.
5. Actualizar en el mismo commit la documentación que cambie, y anotar el cambio en `CHANGELOG.md`.
6. Si se mueven ciudades o edificios, avisar en `CHANGELOG.md` de que hace falta un mundo nuevo.

No hay pruebas automáticas. Al informar de un cambio, distinguir lo comprobado de lo que solo compila.
