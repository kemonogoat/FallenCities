# Arquitectura

Cómo funciona Fallen Cities por dentro. La guía de entrada es [AGENTS.md](../AGENTS.md). Para compilar, probar y ampliar, ver [desarrollo.md](desarrollo.md). Lo que falta está en [pendientes.md](pendientes.md).

## Idea general

El mod no guarda en disco el plano de las ciudades. Lo calcula a partir de la semilla, el terreno y la configuración, y cada chunk copia del plano la parte que le toca. Generar los chunks en otro orden, o reiniciar a mitad, da el mismo resultado.

```
semilla del mundo + altura del terreno + configuración
        │
        ▼
WorldPlan   divide el mundo en celdas de `separacion` bloques
        ├─ Site    dónde va la ciudad de la celda y con qué radio (o ninguna)
        ├─ City    plano completo: calles, manzanas, parcelas, metro, mobiliario
        ├─ Road    carretera hacia la ciudad vecina del este o del sur
        ├─ Cable   teleférico hasta una montaña cercana
        └─ Plants, Quarry, Bunkers, Mast, Convoy, Farms, Grid
                   lo que hay fuera de las ciudades
        │
        ▼
Cols        qué hay planeado en cada columna alrededor de un chunk
        │
        ▼
CityGen     escribe los bloques de ese chunk, antes que la decoración natural
        │
        ▼
chunk guardado   bloques, barriles, spawners y marcadores de vehículo
        │
        ▼
Events      con jugadores cerca: cartel, errantes, trenes y vehículos
```

Solo hay ciudades en el Overworld: `WorldPlan.of` devuelve `null` para el generador de cualquier otra dimensión.

Fuera de las ciudades, `plan/Farms` elige como mucho una casa de campo por celda de `casas_separacion`, lejos de ciudades, carreteras y torres. `gen/FarmGen` coloca cada pieza (casa, granero, pozo, huertos) a la altura de su trozo de terreno.

Todo edificio, propio o importado, termina en `Finish.last`: cicatrices, desgaste, vegetación y conexiones. Lo que cuelga no crece: hojas persistentes y lianas de cueva con la edad máxima. Los edificios volcados (`build/Toppled`) giran una torre completa; la parte que cae sobre la calle va en `Vox.over` y la dibuja `gen/Spill`, sin pasar nunca del eje de la calzada.

## Reglas que no se pueden romper

1. **Cada chunk escribe solo dentro de sí mismo.** Todo pasa por `gen/W`, que ignora lo que cae fuera y devuelve aire al leer fuera. Si algo ocupa varios chunks, cada uno dibuja su trozo a partir del mismo plano.
2. **El plano es una función pura** de la semilla, el terreno, la configuración, los paquetes de edificios y los vehículos instalados. No puede depender de los bloques ya generados, del orden de los chunks, de la hora ni de `level.random`.
3. **El azar va separado.** `util/Rand` es determinista. Cada fase usa su propia rama con `r.fork(n)`, que no hace avanzar a `r`: una fase nueva con un número libre no mueve las demás. En cambio, añadir una tirada directa de `r` cambia todo lo que venga detrás.
4. **Sin bloqueos en el hilo del servidor.** Planear una ciudad puede costar más de un segundo. En ese hilo se usan `cityReady` y `known`, que nunca calculan nada, y no `cityNear`, `cityAt`, `cols` ni `roadsNear`.
5. **Un mod opcional ausente nunca rompe la generación.** Los bloques se piden por texto con alternativas (`"createdeco:…|iron_bars"`) y los objetos de loot van en etiquetas con `required: false`.
6. **Una estructura solo consulta a las de mayor prioridad.** Ver [orden entre estructuras](#orden-entre-estructuras).
7. **Las vías no programan ticks al generarse.** Create recorre toda la vía unida y genera en el hilo del servidor los chunks que falten. Ver [trenes](#trenes).
8. **Sin contenido de otros autores en el repositorio.** El jar sí lleva modelos ajenos, con sus créditos y salvo los de DeceasedCraft. Ver [contenido de otros autores](desarrollo.md#contenido-de-otros-autores).

Cambiar las reglas 2 y 3 entre versiones corta las ciudades a medio generar de los mundos existentes. Si no hay otro remedio, hay que avisar en el `CHANGELOG.md`.

### Orden entre estructuras

De mayor a menor prioridad:

0. `Tokyo` (la ciudad de la meseta, una por mundo): solo mira el terreno y los demás planos se apartan con `tokyoNear`. `TokyoGen` se ejecuta el último en cada chunk
1. Ciudades, carreteras y vías
2. `Plants` (centrales nucleares)
3. `Landmarks` (aeropuertos, bases, puertos, isla, plataformas, campamentos y pozos, en el orden de `Struct`)
4. `Access` (carreteras de acceso a las estructuras grandes)
5. `Quarry` (minas)
6. `Bunkers` (refugios)
7. `Mast` (torres) y `Convoy` (trenes abandonados)
8. `Farms` (casas de campo)
9. `Grid` (líneas de alta tensión)
10. `Mineshafts` (minas gigantes): va la última. Prueba en cada celda, en este orden: la pared de una mina a cielo abierto, desierto o badlands y, con `galerias_probabilidad`, ladera o llano. El pueblo se planea con la mina (`Mine.town`, `Mine.box()`), lo dibuja `build/MineTown` y lo escribe `gen/MineTownGen`. Solo pregunta a las de arriba; las demás solo la tienen en cuenta en `reserved`, para no plantar estructuras ajenas en la boca.
11. `Pipeline` (tuberías entre plantas, dibujadas por `PipeGen`): consulta a las anteriores y ninguna la consulta a ella, salvo `reserved()` para las estructuras ajenas.

Cada una solo pregunta a las que tiene por encima. `Memo` bloquea mientras calcula: si dos estructuras se preguntan entre sí desde hilos distintos, se esperan para siempre y el servidor se cuelga.

Casi todas se resuelven en dos pasos, cada uno con su `Memo`:

- **`spot`** elige el sitio mirando el terreno y las estructuras superiores, sin planear carreteras.
- **`clear`** lo confirma después, cuando ya se pueden consultar las carreteras.

Para evitar el sitio de otra basta con preguntar por su `spot`, que es barato: es lo que hacen `plants.near` y `bunkers.spotNear`.

Las carreteras se piden con tres métodos de `WorldPlan`, según quién pregunte:

| Método | Incluye | Quién lo usa |
| --- | --- | --- |
| `highways` | Carreteras entre ciudades | Refugios y líneas de alta tensión |
| `mainRoads` | Lo anterior y las calles de las estaciones | Centrales y minas |
| `wayRoads` | Carreteras grandes y accesos | Minas, refugios y `Grid` |
| `roadsNear` | Lo anterior y los caminos de las minas | Las estructuras de menor prioridad y la construcción de chunks |

## Hilos

| Hilo | Qué corre ahí |
| --- | --- |
| Generación de chunks (varios a la vez) | `ChunkGeneratorMixin`, `CityGen` y casi toda la planificación: el primer chunk que necesita una ciudad la calcula |
| Servidor | `Events`: cartel, errantes, trenes y vehículos. También `Fallout`, `Lines` y `Cables` |
| Segundo plano (`Util.backgroundExecutor`) | Ciudades que pide el hilo del servidor y aún no están planeadas, y la búsqueda de `/locate` |
| Carga de mods | `LoadOrder` |

`util/Memo` permite compartir el plano: cada valor se calcula una vez, y quien pide ese mismo valor mientras tanto espera, sin frenar a quien pide otro. `Rand` y las funciones de densidad con caché no se comparten: `Terrain` guarda una copia por hilo. `CityGen.SKIP` es un `ThreadLocal` porque la decoración del chunk sigue en el mismo hilo que lo construyó.

`Memo` no descarta nada: sitios, ciudades, carreteras y teleféricos quedan en memoria hasta parar el servidor. Los edificios ya montados sí se sueltan, porque `Lot` solo retiene los 160 últimos y con referencias blandas.

## Paquetes y clases

### `com.fallencities`

| Clase | Papel |
| --- | --- |
| `FallenCities` | Entrada del mod: registra el motor viejo y la configuración |
| `FCConfig` | `config/fallencities-common.toml` |
| `Struct` | Cada tipo de estructura con su apartado del toml: encendido, mobs y, en las de `Landmarks`, medidas y frecuencia |
| `Events` | Cartel al entrar en una ciudad, errantes, avisos a `Trains` y `Vehicles`, y órdenes |
| `Trains` | Monta una sola vez el tren de la primera estación de cada línea de metro y el de cada estación de superficie |
| `Incluido` | Busca los modelos y paquetes en `config/fallencities/` y dentro del jar (`/incluido/`). Si el nombre coincide, manda `config` |
| `Blueprints` | Esquemas `.nbt` grandes de otros autores (carpeta `structures`), guardados por columnas comprimidas. Solo se conserva el aspecto; si falta uno, su estructura no se genera |
| `Fallout` | Radiación de las centrales y zombies de su recinto |
| `Models` | Lee los trenes y la estación de otros autores, sustituye lo que falta, los gira y compone los convoyes |
| `Lines` | Lo que se hace con la vía de otros mods, chunk a chunk: pasos para las carreteras del mod, trenes muertos en apartaderos y trenes que circulan |
| `LineTrains` | Monta un tren sobre una vía ajena y lo conduce |
| `Survivors` | Supervivientes: aparecen desde un marcador guardado en el chunk, una sola vez. El bando va en los datos del mob y se hace cumplir con eventos, sin clases de TaCZ |
| `IV`, `IVIdle` | Vehículos de Immersive Vehicles: escribe sus datos, y los duerme cuando no hay nadie cerca |
| `Vehicles` | Lee los esquemas `.nbt`, los varía y los ensambla con Create Aeronautics |
| `Rotors` | Molinos que giran. El generador deja un eje de molino de Create marcado (`fc_rotor` en sus datos: radio, fondo y sentido) y las aspas como bloques; al acercarse un jugador se pegan, se montan una vez y se borra la marca. Para poner uno: `Rotors.sails` o `Rotors.put` |
| `OldMotor` | Bloque `old_motor`: motor que gira solo y mueve el teleférico. Al romperlo da chatarra |
| `LoadOrder` | Hace que Create Deco espere a Create al arrancar |
| `compat/TaczNpcs`, `compat/TaczNpcsClient` | Adaptan TaCZ NPCs al TaCZ oficial, sin compilar contra ninguno de los dos |

### `plan`: qué hay y dónde

| Clase | Papel |
| --- | --- |
| `WorldPlan` | Puerta de entrada al plano. Una instancia por mundo |
| `Terrain` | Altura natural, en una rejilla de 16 bloques, y clima |
| `Density` | Fórmula de densidad del terreno, preguntada punto a punto y con atajos que no cambian el resultado |
| `RawCells` | Vía rápida para ReTerraForged |
| `Site` | Celda, centro, radio, metrópolis o pueblo, y semilla propia |
| `City` | Superficie, calles, manzanas, parcelas, metro, viaducto y mobiliario |
| `Ways` | Rotondas y diagonales: qué va en cada columna, por encima de la cuadrícula. La altura la pone la calle o el patio de debajo |
| `Big` | Recinto de varias manzanas en una metrópolis: estadio, centro comercial o torre. `City.grand` le reserva el sitio antes de repartir parcelas. `Big.KINDS` admite varias medidas de un mismo tipo: se prueban en orden y solo se coloca una |
| `Pool` | Qué se puede construir en cada distrito y con qué peso |
| `Lot` | Una parcela con su tipo, altura y semilla. Monta el edificio cuando se le pide |
| `Prop` | Objeto suelto: coche, farola, barricada… |
| `MetroPlan` | Traza las líneas de metro y elige estaciones y bocas |
| `Metro`, `Bend`, `Halt`, `Stand` | Tramo recto, curva, estación con sus bocas, y estación con lo que ocupa |
| `Viaduct` | Autopista elevada |
| `Levels` | Cuestas por niveles enteros con franja de losa: calles, carreteras y autopista |
| `Road` | Carretera entre dos ciudades, con sus lugares y restos |
| `Cable` | Teleférico |
| `PowerLine` | Tendido eléctrico a lo largo de cualquier recorrido: apoyos, estado y cables |
| `Terminal` | Empareja metrópolis vecinas y traza la línea entre sus dos estaciones. Solo mira el terreno |
| `Rail` | Esa estación ya resuelta: altura, playa de vías, cruces, calle de acceso y curvas |
| `Mast` | Torre de comunicación en un sitio remoto |
| `Convoy` | Tren abandonado en el campo: sitio, vagones y postura de cada uno |
| `Plants` | Centrales nucleares: sitio, edificios, zonas contaminadas y punto de salida de la subestación (`Outlet`) |
| `Landmarks` | Estructuras grandes sueltas: busca llano, orilla o mar abierto según `Struct.place`. `Spot` da el sitio y convierte coordenadas |
| `Access` | Carretera de acceso de cada estructura grande hasta la carretera o ciudad más cercana, en dos vueltas para que nadie se espere entre sí |
| `Outsiders` | Decide si una aldea u otra estructura ajena de superficie cabe entera fuera de lo planeado |
| `Crossing` | Cruce de una carretera con una vía: calzada a ras del carril, rampas, barreras y señales. Se mide a lo largo de la carretera, así que sirve en recta, diagonal y curva |
| `Hold` | Qué edificio de una metrópolis ocupan los supervivientes. `gen/HoldGen` lo fortifica encima |
| `Crater` | Cráter nuclear de una de cada doce metrópolis. Fórmulas sobre la semilla y el suelo: no guarda nada |
| `Rift` | Grieta de algunas metrópolis: trazado (dos brazos en X si es de lava), ramas, pasos y edificios vencidos. Quien ofrezca o monte algo en una ciudad pregunta antes a `Rift.of` (`at`, `hits`, `cuts`) |
| `Overgrowth` | Ciudades invadidas: qué edificios revientan los árboles gigantes y por dónde van las raíces, dejando libres puertas y entradas |
| `Quarry` | Minas a cielo abierto junto a los pueblos, con su camino |
| `Tokyo` | Sitio de Tokio-3: meseta, ciudad y geofrente. `gen/TokyoGround` hace el terreno y lo de abajo, `gen/TokyoCity` y `build/TokyoCity*` lo de arriba |
| `Bunkers` | Refugios secretos en laderas |
| `Farms` | Casas de campo aisladas, por piezas |
| `Grid` | Líneas de alta tensión desde cada central y cada estructura con corriente hasta la ciudad, o hasta un tendido que ya llegue a una. Mínimo, 4 torres en la estación de lanzamiento y 2 en las demás |
| `Cols` | Ventana de 52 × 52 columnas alrededor de un chunk (16 y un margen de 18 por lado) |
| `Names` | Nombres de ciudades y estaciones |

### `gen`: del plano a los bloques

| Clase | Papel |
| --- | --- |
| `CityGen` | Construye un chunk: terreno, calles, edificios, objetos, viaducto y subsuelo |
| `W` | Única vía de escritura. Bloques, datos de bloque, entidades y copia de volúmenes |
| `SewerGen`, `CableGen` | Alcantarillas y teleférico |
| `MetroGen` | Reparte el metro de un chunk y pone vías, trenes y señales |
| `MetroTunnel`, `MetroStation`, `MetroMouth` | Túneles y curvas, andenes y vestíbulo, y bocas |
| `Outskirts`, `PowerGen`, `MastGen` | Lo de fuera de las ciudades: tendidos eléctricos y torres remotas |
| `ConvoyGen`, `Rust` | Tren abandonado en el campo: plataforma, vía perdida, óxido y maleza |
| `RailCross` | Paso a nivel, arco o puente donde una carretera se topa con la vía de otro mod |
| `Gauge` | Hueco que necesita un tren, 5 de ancho y 6 de alto a lo largo de la vía. Quita lo que caiga dentro, salvo balasto, señales y andenes de estación |
| `River` | Hace sitio a los ríos que Dynamic Waters excava al generar cada chunk: puentes en calles y vías, canal en solares |
| `Prints` | Dibuja en un chunk su parte de un modelo de `Blueprints` |
| `PlantGen` | Allana el recinto de la central, coloca los edificios que tocan el chunk y traza su camino |
| `CraterGen` | Destruye, al final de la ciudad, lo que ya se ha escrito en el chunk. Quien ofrezca o monte algo en una ciudad pregunta antes a `Crater.of` |
| `ClimateGen` | Arena y nieve de las ciudades, tras su superficie. `ClimateMap` difumina el bioma por columna; `ClimateField` calcula el grosor solo con el plano, igual en chunks vecinos y con topes junto a lo que debe quedar libre; `ClimateIce` pone el hielo. La nieve se repone en `after`, al acabar la decoración del juego, que la dejaría en una capa |
| `RiftGen` | La grieta de `plan/Rift`: hunde los bordes, corta calles, edificios y subsuelo, sella la roca y pone pasos, lava y restos |
| `OvergrowthGen` | Escribe en cada chunk los árboles y raíces de `plan/Overgrowth` |
| `IVGen`, `IVProps` | Vehículos de Immersive Vehicles, como entidades del chunk, y sus señales, semáforos y objetos |
| `TubeGen` | Tubo de cristal de las travesías de agua honda que `Road.sink()` decide hundir |
| `AbyssTentacles` | Tentáculos de bedrock de la mitad de los pozos sin fondo |
| `FaunaGen` | Cabras y zorros árticos al generar una ciudad nevada; `Fauna` trae más después, con tope |
| `FloatGen` | La ciudad desconocida: hoyos de los edificios arrancados y lo que flota. `plan/Floating` elige edificios, alturas y cadenas la primera vez, y para eso construye muchos: tarda unos segundos, nunca en el hilo del servidor. `build/Adrift` hace el terrón y `build/Chains` las cadenas |
| `GridGen` | Red de alta tensión: torres, cables, subestaciones de fin de línea y pórticos. `Outskirts` llama a `run` antes de `LandmarkGen` y a `portals` después |
| `UndercityGen` | Ciudad subterránea: vacía la caverna, sella su roca y dibuja encima. `plan/Undercity` da suelo, techo, calles y parcelas |
| `BackroomsGen` | Backrooms: `plan/Backrooms` da el laberinto. Se dibujan después de la naturaleza de su chunk, para que nada las rompa. `BackroomsSilence` calla los sonidos en el cliente |
| `SculkGen` | Focos de sculk de las ciudades que elige `plan/Infection`. Pasa lo último en la ciudad |
| `HarborGen`, `CoastPlan` | Ciudad costera (`HARBOR`). `CoastPlan` traza calles, desniveles y parcelas; `build/CoastHomes` hace las casas y `build/CoastParts` la iglesia, la lonja y las piezas sueltas. La carretera llega a la cota `Spot.door`, no a `Spot.g` |
| `Terminal` (en `gen/`), `RefineryGen` | Terminal petrolera del puerto y la refinería pegada a él (la refinería no se genera sola) |
| `plan/Isles`, `build/Greek*` | Islas griegas: `Isles` da relieve, calles, puentes y parcelas; `GreekGround` el terreno, `GreekTown` el reparto de piezas y las demás los edificios |
| `QuarryGen`, `BunkerGen`, `FarmGen` | Minas, refugios y casas de campo |
| `LandmarkGen` | Nivela el recinto de cada `Landmarks.Spot` y llama a su dibujo: `AirportGen`, `MilitaryGen`, `OilRigGen`, `HarborGen`, `LibertyGen`, `CampGen`, `AbyssGen`, `LaunchGen`, `SeaBaseGen`, `ColosseumGen`, `ObservatoryGen`, `AntennaGen`, `SolarGen`, `DishGen`, `DugaGen`, `WindfarmGen`, `TruckstopGen`, `JunkyardGen` y `WaterworksGen`. `MillGen` va aparte: no allana la montaña |
| `Grounds` | Suelo de un recinto en el campo, columna a columna: valla, calzadas, caminos y maleza |
| `Pieces` | Volúmenes de una estructura grande, hechos cuando los pide un chunk y guardados en `SoftReference` |
| `BigGen` | Dibuja por piezas los recintos de `Big` |
| `RailFell` | Retira torres, postes y pilares sobre los que otro mod ha puesto su vía. Los vuelve a dibujar con una goma que solo borra bloques iguales a los suyos |
| `Spill` | Parte de un edificio volcado que cae sobre la calle |
| `RailGen`, `TrainGen` | Vía de superficie con su explanada, y trenes enteros o en ruinas |
| `PropArt` | Dibuja cada `Prop` |

### `build`: edificios

| Clase | Papel |
| --- | --- |
| `Buildings` | Entrada única: `make(tipo, ancho, fondo, plantas, semilla, desgaste, clima)` |
| `Urban`, `Civic`, `Homes`, `Wrecks` | Torres y tiendas; edificios públicos e industria; viviendas y árboles; vehículos y aeronaves siniestrados |
| `Wrecks.parkAt`, `Wrecks.mend` | El primero deja, según `vehiculos_proporcion`, el sitio de un vehículo utilizable en lugar del de adorno. El segundo, al final de `Finish.last`, repone los enteros tras el desgaste y despeja esos sitios. `nombre#k` es un modelo girado k cuartos de vuelta |
| `Arch` | Fachadas, forjados, escaleras, particiones, azoteas y carteles |
| `Rooms` | Muebles, barriles y spawners por tipo de sala |
| `Masts`, `Pen` | Torres de telecomunicaciones, su recinto y las antenas de azotea. `Pen` es el lienzo: un `Vox` o el terreno del chunk |
| `Skyline` | Rascacielos del centro, de 30 a 45 plantas |
| `Parks`, `Statues` | Jardines cuidados, plazas y biblioteca; monumentos y fuentes |
| `Halls` | Estación de autobuses, juzgado, invernadero y mercado cubierto |
| `Toppled` | Edificios volcados, desplomados o partidos |
| `Depot` | Nave de la estación de tren |
| `Homestead` | Piezas de las casas de campo |
| `Nuclear`, `Substation`, `Pit`, `Bunker` | Centrales nucleares, subestaciones de ciudad, restos de las minas y refugios |
| `Energy` | Piezas de Create Nuclear y Power Grid, cada una con su sustituto de Minecraft, y barrido de piezas sueltas |
| `Chernobyl`, `ChernobylUnits`, `ChernobylSite` | Central de Chernóbil: conjunto, bloques con sus reactores y obras de alrededor |
| `PripyatBuild` y las demás `Pripyat…` | Edificios, plaza, parque y objetos de Prípiat |
| `Stadium`, `Mall`, `MallShops`, `Eiffel`, `Catacombs`, `Glyphs` | Recintos grandes de ciudad, y las letras de sus rótulos. `Mall` dibuja el centro comercial por brazos (`u` a lo ancho, `t` hacia fuera), con cualquier medida par desde 124x108, y `MallShops` hace los locales |
| `FireStation`, `Hospital` | Parque de bomberos y hospital |
| `Airport`, `Plane`, `Yard` | Aeropuerto, aviones y piezas comunes de los recintos grandes |
| `Military`, `OilRig`, `Camp` | Bases militares, plataformas petrolíferas y campamentos |
| `LaunchHeavy`, `LaunchTower`, `LaunchHall`, `LaunchControl` | Las dos plataformas de lanzamiento, el edificio de ensamblaje y el centro de control |
| `SeaBase` | Base submarina grande: exterior, salas, piscina de inmersión y sala inundada |
| `SeaPods`, `SeaPodsTech`, `SeaPodsDock` | Módulos pequeños. `SeaPods` tiene el casco y las ayudas comunes, y además invernadero y laboratorio; las otras dos heredan de ella: reactor, almacén y camarotes, y hangar y mirador |
| `SeaPodsBerth`, `SeaPodsPit` | Dársena cubierta para una nave que flote (`Vehicles.SEA`), y restos de la obra en el foso |
| `Colosseum` | Coliseo y arco de triunfo |
| `Observatory` | Observatorio entero, con su plaza y su mirador |
| `Antennas` | Radiotelescopio, parabólicas, mástil y centro de control |
| `Plant` | Plano de un recinto grande: el suelo va por columnas y los edificios son piezas. Lo usan `SolarPlant` y `WaterPlant` |
| `SolarPlant`, `SolarTower`, `SolarField` | Campo solar: plano y paneles, las dos torres y los edificios de servicio |
| `WaterPlant`, `Waterworks` | Depuradora: plano y piezas. Las galerías van 8 bloques por debajo de las calles |
| `Dish`, `Duga` | Antena gigante orientable y radar Duga con su guarnición |
| `Turbine` | Aerogenerador de tres palas |
| `Descent` | Caseta y escalera cuadrada hasta una sala honda; la usan la cisterna y la cueva de cristales |
| `Gate`, `GateTower`, `GateFort` | Puente colgante gigante: tablero, cables y anclajes; torres; fuerte de ladrillo. `plan/Strait.link` lo planea con las carreteras, uno como mucho por pareja de ciudades vecinas; las demás estructuras se apartan de él (`gateNear`, `nearSpot`). La variante seca ya no sale sola |
| `Inverted` | Ciudad de cabeza: losa, edificios colgando y torre rota; `gen/InvertedGen` la escribe y excava su hoyo |
| `Cistern`, `Crystals` | Cisterna de columnas y cueva de cristales gigantes |
| `SaltMine`, `SaltKit`, `SaltStatues` | Mina de sal, sus piezas y sus estatuas. `SaltKit.shell` forra de roca los huecos para que no entren cuevas ni agua |
| `Derinkuyu` | Planea cada nivel (salas, túneles en árbol con lazos y escaleras al siguiente) y luego talla un bloque macizo |
| `Park`, `ParkCoaster`, `ParkRides`, `ParkShops` | Parque de diversiones: plano y lista de piezas, montañas rusas como curvas 3D, atracciones y edificios |
| `Truckstop`, `Junkyard` | Área de servicio y desguace, cada uno en una sola pieza |
| `Port`, `Ship`, `Liberty` | Piezas del puerto, barcos y Estatua de la Libertad |
| `Works` | Vigas, tubos, escaleras y barandillas para estructuras de obra |
| `Finish` | Pasadas finales: derrumbe, pilares, desgaste, vegetación y conexión de rejas y escaleras |
| `Pack` | Edificios de los paquetes locales |
| `Vox` | Volumen de bloques |
| `B` | Bloques por texto, con alternativas y mezclas con pesos |
| `Mobs` | Contenido de los spawners y elección de mobs |
| `Theme` | Clima de la zona: templado, frondoso, seco o frío |

### `cable` y `compat`

| Clase | Papel |
| --- | --- |
| `Cables` | Registro y lo que decide el servidor: tender, cortar y explosiones |
| `ConnectorBlock`, `ConnectorEntity`, `CableItem`, `Link` | Conector, sus datos, el objeto que tiende el cable y un cable visto desde un extremo |
| `client/` | Dibujo y movimiento de los cables |
| `RailStructures`, `RailPlacement` | Estructuras vacías que señalan estaciones y ciudades a los mods de vías |

### `util` y `mixin`

`Rand` (azar), `Noise` (ruido suave) y `Memo` (caché entre hilos). Los mixins se explican [más abajo](#mixins).

## Cómo se planea

### Sitio

Cada celda sortea primero si tiene ciudad (`probabilidad`) y si intenta ser metrópolis (`metropolis`). Después prueba 28 puntos y se queda con el más llano y seco. Si una metrópolis no encuentra sitio, repite con radios menores y acaba probando como pueblo. Si nada sirve, la celda queda vacía.

El centro se aleja del borde de la celda según el radio y un décimo de la `separacion`, así que entre dos ciudades vecinas siempre queda campo. Ese margen tiene un tope: con radios muy grandes y una `separacion` pequeña ya no alcanza ([pendientes.md](pendientes.md)).

### Ciudad

El constructor de `City` sigue este orden, y cada paso usa el resultado de los anteriores:

1. **Superficie.** Recorta los montes y barrancos del entorno, aplica mediana y medias móviles y limita la pendiente.
2. **Calles.** Líneas en X y en Z. Las manzanas miden múltiplos de 16 para que los edificios encajen.
3. **Cruces.** La altura se redondea en escalones de 3 bloques en metrópolis y de 2 en pueblos, así que casi todas las calles quedan llanas.
4. **Manzanas** (`blocks`). Descarta las que caen en montaña o agua y conserva solo las conectadas con el centro. Asigna un distrito a cada una.
   - **Lo que rompe la cuadrícula.** `open` elige rotondas en cruces de avenidas y diagonales entre ellas, y las guarda en `Ways`; `merge` une manzanas iguales de altura y quita la calle que las separaba; `towers` reserva los rascacielos en las manzanas más cercanas al centro; `cut`, ya con las calles puestas, cierra algunas a media manzana.
5. **Unión con el entorno** (`blending`). Cuánto sube o baja el terreno natural hasta 112 bloques fuera de la ciudad.
6. **Edificios enormes** (`big`), solo en metrópolis. Pueden unir varias manzanas.
7. **Trazado** (`streets`). Hay calle donde bordea una manzana viva. Las dos avenidas centrales cruzan además los huecos, con túneles o puentes.
8. **Parcelas** (`build`). Primero los edificios singulares y luego el relleno de los cuatro frentes de cada manzana.
9. **Metro y autopista** (`transit`), solo en metrópolis.
10. **Mobiliario** (`furnish`). Farolas, árboles, coches, paradas, escombros y barricadas.

Los distritos son los de `Pool.Zone`: centro, oficinas y pisos, comercio, viviendas e industria. `ARMY` existe, pero `City` no la asigna a ninguna manzana.

### Carretera

Une la ciudad con la siguiente hacia el este y hacia el sur, saltando como mucho una celda vacía. Busca el camino más suave con A* sobre una rejilla de 32 bloques, lo convierte en curva y calcula el perfil. Cada bloque del recorrido lleva modo (calzada, puente o túnel) y calidad, de 0 a 4, peor cuanto más lejos de las ciudades. La calidad 5 marca el centro caído de los puentes largos.

### Calles: curvas, cuestas y apoyo

- **Cuestas** (`Levels`). La calzada va por niveles de bloque entero y en cada cambio hay **una sola fila de losa**, con al menos tres filas llanas entre cambios. En una calle los cambios van juntos en el centro del tramo (`ramp`), así que las parcelas de cada esquina quedan al nivel de su cruce. Carreteras y autopista siguen un perfil (`follow`), que además ignora las lomas de menos de 9 bloques.
- **Esquinas** (`City.corner`). En los cruces se redondea el bordillo. Donde solo hay dos brazos en ángulo (`City.bends`, casi siempre en el borde de la ciudad) gira la calle entera: calzada, bordillo y acera son arcos con el mismo centro. El radio está limitado por la acera de dentro, porque la parcela de la esquina empieza justo detrás.
- **Carreteras** (`Road.spline`, `Road.sample`). El recorrido se alisa y se remuestrea a un punto por bloque. Cada columna se mide por su distancia lateral al eje: 13 bloques de calzada y 1 de arcén por lado, igual en recta que en curva. Los primeros 28 bloques salen rectos y centrados con la avenida, y en los 18 primeros la calzada y las aceras de la avenida se estrechan hasta el ancho de la carretera.
- **Líneas pintadas** (`City.trace`). Una sola columna por paso del eje principal, así que en diagonal ni se ensanchan ni se cortan. Los trazos son de 4 pintados y 4 vacíos según la distancia recorrida. El desgaste quita bloques sueltos.
- **Pretiles** (`CityGen.rim`). En los puentes, toda columna que toca el vacío, también en diagonal. Van seguidos entre pilares cada 12 bloques y faltan por tramos enteros.
- **Terreno de alrededor** (`CityGen.apron`, `rise`). Dos bloques llanos, cuesta tendida hasta unos 10 y libre a partir de ahí, donde manda el monte. Un ruido suave evita terrazas paralelas a la calle. Usa la altura de lo construido más cercano, y por eso necesita el margen de `Cols`.
- **Acera.** Es una losa sobre un bloque macizo (bordillo de medio bloque). Nada se apoya en la losa: la capa 1 de un `Prop` la sustituye y descansa en el bloque macizo. `Prop.y` es siempre ese bloque. Lo que deba quedar más alto que la acera lleva su propia plataforma, como la marquesina.
- **Dónde caben los objetos** (`City.prop`, `Road.put`). Solo donde toda la huella está a la misma altura, sobre calzada o acera. En una fila de losa no se pone nada, salvo en la acera, que ahí es de bloque entero.

La orden `apoyo` de `src/dev` cuenta los fallos ([desarrollo.md](desarrollo.md#ciudades-y-mundo)).

### Unidades de `Cols`

- `h2` va en **medios bloques**: un valor impar significa una losa encima. En calles y carreteras solo es impar en las franjas de cambio de nivel.
- `aux` y `along` cambian de sentido según el tipo de columna. En una calle, `aux` guarda la distancia al eje más 64 y el medio ancho, y `along` la distancia al cruce y si es zona exterior. En una carretera, `aux` añade la calidad y `along` es el punto del recorrido. En un cruce, `aux` vale -1. En una calle que gira, `aux` es la distancia al arco central y `along` empieza en 100 (sin paso de cebra).
- `ref` apunta a lo que ocupa la columna: `Lot`, `Road` o `City`.

## Cómo se construye un chunk

`CityGen.run` se ejecuta al principio de `applyBiomeDecoration`. Así los árboles respetan el asfalto y la nieve cubre los tejados.

1. Pide las columnas (`cols`) y la ciudad más cercana. Sin nada planeado ni terreno que ajustar, solo quedan por comprobar el subsuelo y el teleférico.
2. Mide el suelo real y decide qué decoración natural se omite (`SKIP`). Si el chunk acaba con el suelo a otra altura (`MOVED`), también se saltan los pasos de Terralith y ReTerraForged que pelan la roca en los acantilados: junto a un chunk aún sin retocar verían un escalón falso y dejarían una raya de piedra en cada borde.
3. `apron`: une lo planeado con el campo mediante taludes.
4. `column`: suelo, calzada, acera, puente o túnel.
5. `lots`: copia el trozo de cada edificio.
6. `details` y `props`: árboles y objetos sueltos.
7. `viaduct`: autopista elevada.
8. `under`: alcantarillas y metro.
9. `Outskirts`: todo lo de fuera de la ciudad (tendidos, centrales, torres, trenes abandonados, minas, refugios y casas de campo).
10. `CableGen`: pilares y andenes del teleférico.
11. `RailGen`: vía de superficie de las estaciones.

### Edificios

Un `Vox` es un volumen con el **frente al norte** (`z = 0`). La capa `g` es el suelo de la planta baja y lo que hay debajo es sótano. Una celda `null` no toca el mundo y `B.AIR` la vacía. `Lot` gira el volumen hacia su calle.

`Buildings.make` construye el edificio y aplica las pasadas de `Finish`. Los tipos `pack:<nombre>` van a `Pack.make`, que tiene sus propias pasadas. Un tipo desconocido no falla: sale un solar en ruinas. Si un edificio lanza una `RuntimeException`, `Lot` la registra y deja el solar vacío para no dejar el chunk a medias.

### Paquetes de edificios

`Pack` lee los `.zip` de dentro del jar (`/incluido/packs/`) y los de `config/fallencities/packs/`, que mandan si se llaman igual, cuando se planea la primera ciudad. Los guarda en memoria comprimidos (unos 5 MB) y descomprime cada edificio al usarlo. El formato está descrito en `tools/pack/packfile.py`.

`Pool.pick` decide qué va en cada hueco, en este orden:

1. Un importado del distrito que aún no haya salido en esa ciudad.
2. Uno de un distrito parecido que tampoco haya salido.
3. El que tenga su copia más lejos, si está a más de 260 bloques.
4. Un edificio propio. También salen de relleno en el 7 % de los huecos (20 % en la zona industrial).

`Pool.Used` recuerda dónde está cada copia; vive lo que dura el plano de la ciudad. Los que miden más de 48 bloques de lado se tratan como edificios enormes: cada uno sale una vez como mucho.

## Tendidos eléctricos y torres

### Tendido

`PowerLine.along(terreno, x, z, y, lado, extra, entorno, semilla)` reparte apoyos a un lado de un recorrido y decide los cables. Sirve para carreteras (`Road.power`) y para cualquier otra lista de puntos, como una vía:

1. `x`, `z` e `y` son los puntos del recorrido, a un bloque de distancia más o menos, con la altura de su calzada. `lado` es 1 o -1, y `extra` aleja los apoyos si el recorrido es más ancho que una carretera.
2. `entorno` (`PowerLine.Place`) dice la altura del suelo ya terminado y dónde no cabe un apoyo: edificios, ciudades y agua. `PowerLine.of` es el ejemplo para carreteras.
3. El resultado se guarda junto al recorrido y cada chunk lo dibuja con `PowerGen.run(w, línea)`. Un chunk sin nada solo hace dos búsquedas en un mapa.

Hay tres modelos (celosía, H y poste simple) y cuatro estados (en pie, inclinado, partido y caído), más óxido y maleza. Los estados siguen un ruido suave: hay tramos enteros derribados y otros casi intactos. Un cable solo se tiende si no roza el terreno ni cruza la calzada o un puente a poca altura.

Los cables no son bloques. `PowerLine` agrupa sus `Wire` por conector (`Hook`), y cada chunk escribe solo los conectores que caen en él, con el dato completo de cada cable; quien crea una línea solo añade `Wire`. Un cable roto cuelga a plomo o cae en curva y acaba tendido por el suelo. En un apoyo inclinado, el aislador y el conector se desplazan lo mismo que su cruceta.

### Cables colgantes (`cable/`)

- **Datos:** `ConnectorEntity` guarda una lista de `Link` (desplazamiento al otro extremo, flecha y tipo) y la envía con el chunk y al cambiar. No tiene tick. Los dos extremos guardan el mismo cable con el signo cambiado; si solo lo tiene uno y el chunk del otro está cargado, es un resto: no se dibuja y al cortarlo no suelta nada. No se borra al cargar, porque con `/clone` o un esquema el otro extremo llega después. Nunca se cargan chunks para mirarlo.
- **Servidor (`Cables`):** tender, cortar y explosiones, todo por sucesos. Una explosión corta a menos de `radio × 0,75` bloques (6 como mucho); más lejos solo envía la onda.
- **Dibujo (`client/`):** cada cable tiene un `Strand` y lo dibuja un solo conector, el de menor posición si está cargado. Usa `RenderType.entityCutoutNoCull` y el formato de vértices de las entidades, sin shaders propios; comprobado con Sodium 0.8.15 e Iris 1.8.14 (MakeUp UltraFast 9.6b, encendido y apagado). Catenaria de 5 a 32 tramos: prisma a menos de 14 bloques y cinta que mira a la cámara más allá, nunca más fina que un píxel. `shouldRenderOffScreen` más una caja que abarca todo el cable evitan que desaparezca al mirar a su centro. Luz de cinco puntos, renovada cada segundo y pico.
- **Movimiento:** el viento es una fórmula del tiempo, la lluvia y la fase del cable. Los empujones son muelles amortiguados que solo se calculan mientras quedan activos. `Falling` anima el cable cortado.
- **Vientos de las torres:** el anclaje va a la altura prevista por `Mast.stay`, igual para todos los chunks, y su dado de hormigón baja hasta el terreno real.

Los apoyos y las torres evitan las estaciones de tren y su vía con `WorldPlan.railBlocks`, que solo usa `Terminal`. No puede usar `Rail`: la vía depende de las carreteras y las dos se esperarían entre sí.

`metal_girder` de Create no se gira bien con `BlockState.rotate`: pierde el eje. Por eso las vigas solo se usan al dibujar sobre el terreno, donde cada una se pide ya orientada, y no dentro de un `Vox`.

### Torres de comunicación

El mundo se divide en celdas de `torres_separacion` bloques, independientes de las de las ciudades. `Mast.spot` prueba 30 puntos y elige la loma que más destaca, a más de 260 bloques de toda ciudad. Solo mira el terreno. La torre se confirma después (`Mast.clear`), al generar un chunk cercano o con `/locate`: si una carretera pasa por encima, no se construye.

`MastGen` allana el recinto con taludes, coloca `Masts.compound` y dibuja la torre. En las torres y los postes caídos, la altura pasa a ser distancia y **cada columna se apoya en su propio suelo**, así que nunca flotan ni se entierran aunque el terreno sea desigual.

La celosía (`Masts.Art.lattice`) calcula el medio ancho de cada altura y de ahí salen las patas, las aspas y los aros. Las patas son macizas en lo ancho y finas en lo estrecho. La escalera sube pegada al alma central y atraviesa todas las plataformas.

`Masts` dibuja sobre un `Pen`, y la misma torre sirve en el campo, en los solares de la ciudad (`telecom`, `radio`) y en las azoteas. `Arch.roof` pone antenas en los edificios propios y `Masts.roofs`, en los importados: solo donde hay 3 × 3 bloques macizos y llanos con el cielo despejado.

### Centrales nucleares

`Plants` va por celdas de ciudad: casi la mitad de las metrópolis (`nucleares_probabilidad`) busca el sitio más llano entre 190 y 570 bloques más allá de su borde, mejor con agua cerca. Como con las torres, el sitio solo mira el terreno y se confirma después: si una carretera o un teleférico lo pisan, no hay central. Entre eso y las que no encuentran un llano, debería quedar una por cada tres o cuatro metrópolis. `plants.near(x, z, margen)` sirve para que otras construcciones la eviten sin planear nada.

El recinto mide 176 × 176 con el frente hacia la ciudad (`Nuclear.parts`). Cada edificio es un `Vox` aparte que se construye cuando lo pide el primer chunk que lo toca y queda en una `SoftReference`. `Fallout` mira cada dos segundos si algún jugador está cerca de una central, una Prípiat o un cráter ya calculados; nunca planea nada en el hilo del servidor. Si coinciden varias zonas cuenta la más fuerte: no se suman.

### Prípiat y Chernóbil

`Pripyat.lucky` elige por la semilla una de cada ocho celdas de ciudad, y solo vale si es metrópolis. `City` lo guarda en `pripyat` y cambia el reparto: una plaza y un parque (`Big.pripyat`), edificios únicos por ciudad y bloques de pisos (tipos `pri_…`, en `PripyatBuild`).

Su central la pone `Plants` (`giant`), con las piezas de `Chernobyl`. A diferencia de las normales, prueba muchos sitios y va admitiendo más relieve y más agua hasta encontrar uno. Una carretera la une a la ciudad.

### Red eléctrica

`Grid` une cada ciudad con la siguiente hacia el este y el sur con una línea troncal, que se construye por trozos de 768 bloques (`PowerLine.piece`; los apoyos de las juntas los ven igual los dos trozos) y tiene una subestación en cada punta. Cada central y cada estructura con corriente va a la ciudad más cercana o, si queda lejos, a una troncal; si por el camino hay un tendido que llega a una ciudad, se une a él. Ninguna pasa por Tokio-3. Los cables de campo a través van tensos para salvar carreteras y lomas; si el terreno roza los del pórtico, van a un brazo más alto y, si aun así no caben, cuelgan cortados. En mar abierto, sin fondo para una torre, la troncal intenta rodear el agua y si no puede se corta.

### Minas, refugios y casas de campo

- **`Quarry`:** como mucho una por pueblo, pequeña, mediana o gigante según lo que quepa. El suelo baja en espiral, a la vez terraza y rampa, y un camino la une al pueblo. Los refugios se apartan de ellas. `Quarry.ground2` da el suelo real de cada columna: la generación, las trampas, los mobs y la vía ajena dependen de ella.
- **Minas ocupadas:** `Quarry.bandits` decide por la semilla. Entonces `Pit` cambia los spawners por candiles y cajas y deja marcadores de `Survivors`, y `Miners` no saca infectados sueltos.
- **Trampas de las minas:** `build/Traps` elige los sitios, `gen/TrapGen` las escribe sin avisar a los vecinos y `Miners` decide si saltan: solo con un jugador a menos de 9 bloques. Hay cuatro clases: placas en el suelo, cable entre dos postes, barril con un observador debajo y veta (o barreno a la vista) con un observador detrás. `Miners` también saca los infectados sueltos.
- **Vía ajena en una mina:** con Railways Untold, las minas se anuncian como la estructura `fallencities:pit` para que la vía las rodee. Si aun así entra, la quita `Keep` ([más abajo](#cómo-llegan-las-vías-de-fuera)). Cuando ya no puede, porque el chunk se generó hace rato, `gen/RailPit`, llamado por `Lines`, quita las trampas cercanas y el relleno, y pone caballetes.
- **Estructuras de fuera:** en una mina y a 90 bloques de ella no entra ninguna, ni siquiera las permitidas en la configuración. Tampoco fósiles, geodas ni mazmorras (`ChunkGeneratorMixin`).
- **`Bunkers`:** como mucho uno por celda de `refugios_separacion`, excavado en una ladera lejos de ciudades y carreteras. La puerta la mueve un pistón mecánico de Create, con una manivela a cada lado. Las torretas son de Scorched Guns; sin ese mod hay dos dispensadores. El refugio tiene la entrada, dos plantas y cuatro niveles hondos (`Bunker.DEEP`), hasta unos 49 bloques bajo la puerta.
- **`Farms`:** como mucho una por celda de `casas_separacion`. Cada pieza se coloca a la altura de su trozo de terreno.

### Cuevas

Las dos opciones de `[cuevas]` son independientes. `Solid` rellena el mundo cuando `pocas_cuevas` está activa. `Caves` traza las galerías y los pasos desde las minas; `Cavern`, las cavernas (una por celda de 3584 como mucho). `Buried` dice qué no se puede tocar y publica `Buried.in`, que puede situar estructuras: nunca en el hilo del servidor. `DeepGen.carve` excava en la fase de cuevas: en lugar de las de Minecraft o, sin `pocas_cuevas`, después de ellas. `DeepGen.finish` añade al final escaleras, pasarelas y escalas.

### Estructuras grandes sueltas

`Landmarks` divide el mundo en celdas de `separacion` bloques, una rejilla por tipo de `Struct`. En tierra, una malla de puntos sorteados cubre la celda; una mirada rápida ordena los candidatos y los mejores se miden a fondo en los dos ejes. Cada sitio lleva hasta tres suplentes (`Spot.alt`): si una carretera pisa el primero, se prueba el siguiente. Las estructuras inferiores se apartan de todos.

`LandmarkGen` deja llano el recinto a la cota `Spot.g` y suaviza el terreno alrededor hasta `Spot.apron()`, más ancho cuanto mayor es la estructura. Cada dibujo trabaja en el plano del recinto, frente al norte, y `Spot` convierte las coordenadas.

- **`AirportGen`**: las cuatro celdas que tocan el origen lo tienen siempre que haya sitio; si en ninguna cabe, las del anillo siguiente.
- **`AbyssGen`**: vacía el tubo hasta el fondo del mundo, lecho incluido (`W.pierce`), tapa agua, lava y cuevas alrededor y coloca `Abyss`, cuya capa 0 es el fondo del mundo. Cerca no entra ninguna estructura de fuera.
- **`MilitaryGen`**: seis sectores de 62 × 38 repartidos por la semilla. Uno sale bombardeado, nunca el de mando.
- **`OilRigGen`**: las patas, los pilotes y el pozo bajan hasta el fondo real de cada columna.
- **`LaunchGen`**: cuatro piezas en sitios fijos; el resto del recinto (caminos, césped y valla) se dibuja columna a columna. El camino de la oruga une el edificio de ensamblaje con la plataforma grande.
- **`SeaBaseGen`**: la base grande en el centro y los módulos alrededor, según la semilla. Los túneles son de bloques enteros, porque el agua entraría por cualquier otro. Donde el fondo sube se draga y se deja agua. El estado (entera, dañada o en ruinas) sale de `SeaBase.state(seed)`. `dredge` rellena las cuevas de debajo y `run` evita vetas, geodas y magma sueltos en el recinto: la grava del casco caería y entraría agua. La lava del foso va siempre encerrada. `Landmarks.deep` elige la cota según la media del fondo.
- **`ColosseumGen`**: `Landmarks.desert` exige desierto en el centro del recinto y en tres de sus cuatro lados. La celda se mira en una malla de 40 × 40 puntos y, si 200 o menos caen en desierto, también en 24 puntos alrededor de cada uno (`Landmarks.glance`): donde el desierto escasea, el único llano caía entre dos puntos. El bioma se pregunta con `Terrain.scan`: con ReTerraForged, `biome` tardaba casi un minuto en tantas consultas.
- **`ObservatoryGen`**: al elegir sitio, `Landmarks.lift` compensa parte del desnivel con la altura.
- **`AntennaGen`**: todas las parabólicas miran hacia el mismo lado, salvo la caída. Los tirantes del mástil son cables de `Link`, que giran con la pieza (`Vox.facing`).
- **`SolarGen`**: los paneles son losas que suben medio bloque por fila. No se usan sensores de luz: cada uno es un bloque con entidad y cientos frenan el servidor.
- **`MillGen`**: del modelo solo se dibuja la montaña que al terreno le falta para cubrir el túnel. De la del mundo se vacían los huecos del modelo y nada más.
- **`RefineryGen`** y **`WindfarmGen`**: usan modelos de `Blueprints`. El parque se apoya en el terreno tal como es, sin allanarlo. La refinería sale de su puerto, sin separación ni probabilidad propias.
- **`CisternGen`**, **`CrystalGen`**, **`SaltMineGen`** y **`DerinkuyuGen`**: bajo tierra. La profundidad sale del terreno más bajo de encima, y `LandmarkGen.mouth` allana solo alrededor de la caseta. Derinkuyu es la excepción: no allana ni levanta nada arriba; la boca toma la cota de `Under.entry` y se adapta columna a columna.
- **`ThemeParkGen`**: lleva al mundo el plano de `Park`.
- **`LibertyGen** y **`HarborGen`**: la isla y los pilotes también llegan al fondo. En el mar y en la costa se deja de buscar al dar con un sitio bueno, porque cada candidato obliga a situar las ciudades de alrededor.

`Finish.settle` borra lo que solo se toca en diagonal. Las vigas inclinadas y las escaleras de estas piezas se dibujan unidas por las caras.

## Terreno

Planear exige miles de alturas, y `getBaseHeight` monta un `NoiseChunk` entero en cada consulta: varios milisegundos. `Terrain` evalúa solo la columna con la función de densidad del generador, unas 70 veces más rápido. Así funciona con cualquier mod que use el generador de ruido estándar, como Terralith, Tectonic o Epic Terrain.

| Vía | Cuándo | Efecto |
| --- | --- | --- |
| Rápida | Normal | Cachés propias por columna y por hilo |
| Directa | Falla la rápida | Usa la función final tal cual, algo más lenta. Avisa en el log |
| Lenta | Falla la directa, o el generador no es de ruido | `getBaseHeight`. Avisa en el log si es por un fallo |

La vía se elige una vez, al crear el plano, porque mezclarlas daría ciudades distintas tras un reinicio. Hay una excepción: si la elegida falla más tarde, pasa a la lenta y avisa.

La vía rápida pasa por `Density`. Para saber la altura basta con el signo de la densidad, roca o aire, así que primero acota el valor con las octavas mayores del ruido y solo lo calcula entero si queda en duda. **Tiene que dar las mismas alturas que la fórmula sin atajos**: si no, las ciudades cambian de sitio. Después de tocarla, pasar `alturas` y `planos`.

- **C2ME** compila las fórmulas del terreno y no admite cachés ajenas. `Terrain` pide por reflexión el cálculo original que C2ME guarda aparte (`c2me$getOriginalNoiseRouter`).
- **ReTerraForged** simula la erosión de una losa entera por consulta, lo que colgaba el servidor. `RawCells` pide por reflexión la altura sin erosionar. El error medio es de unos 2 bloques y lo absorben los taludes. Si una versión nueva cambia sus clases, avisa y usa la vía normal.

El plano usa esa altura estimada. Al construir, `CityGen` mide la real del chunk.

## Trenes de fuera de la ciudad

Las estaciones de superficie van con vía propia del mod. Las metrópolis se emparejan por casillas de 2x2: `Terminal.link` calcula las dos mitades, que se juntan en un punto común, y `Rail` iguala allí la altura. Solo la punta `Rail.head()` tiene tren. `Trains.rails` precarga la línea por tandas y la apunta en Create cada 300 piezas. Sin pareja no hay estación.

Las vías de [Railways Untold](https://modrinth.com/project/R7r9n6Wu) no se unen con ella; el mod solo hace que rodeen ciudades y estructuras. Es opcional: el mod no depende de él.

### Cómo elige Railways Untold sus paradas

Averiguado con Railways Untold 1.2.2 y 1.2.4.2 (RU, id `railwaysuntold`), mirando sus datos y su comportamiento. Su código es cerrado y no se copia nada de él.

- **Paradas.** RU lee `structure_target_tags` de los datapacks `data/<espacio>/railwaysuntold/biome_settings/*.json` y une las listas de todos; de fábrica solo está `#minecraft:village`.
- **Solo cuentan los conjuntos de estructuras con `RandomSpreadStructurePlacement`** o una clase derivada. Pregunta `spacing()`, `getPotentialStructureChunk` e `isStructureChunk`, simula la estructura sin generarla y toma su caja como «el pueblo».
- **Pone su propia estación** junto a esa caja, en una rejilla de 64 bloques y en el lado que le conviene. No hay forma de decirle que use una estación ya construida, ni de reservar un modelo para un lugar: los datapacks de estaciones se sortean por bioma, y una estación del mod saldría también en las aldeas.
- **Rodeos.** Las cajas de las demás estructuras de superficie cuestan más, pero no están prohibidas: 2000 por casilla de 64 bloques, y 4000 las de los pueblos. Solo mira conjuntos separados 8 chunks o más, y solo hasta 96 bloques del inicio, así que una única caja del tamaño de una ciudad no la vería.
- **Aldeas fantasma.** Predice las aldeas con las cuentas de Minecraft, así que contaría también las que Fallen Cities impide dentro de sus ciudades, y sus vías irían a buscarlas.
- **Versiones.** El rodeo de estructuras solo está probado con la 1.2.2. La 1.2.4 estrena el modo `PLAN`, que en mundos nuevos usa sus propios pueblos y no mira las estructuras; para que venga a la ciudad hay que poner `networkMode = "LEGACY"` en `config/railways-untold/config.toml` antes de crear el mundo.

### La estación y su vía

- `Terminal` elige el lado de la ciudad con el terreno más llano, lejos de las cuatro avenidas de salida, y desvía la vía de 8 en 8 bloques para seguir lo llano. No planea la ciudad. Trabaja en coordenadas propias: `f` hacia fuera desde la fachada y `q` a la derecha.
- `Rail` fija las alturas. Las cuatro vías (`q` = -12, -4, 4 y 12) se juntan en la de `q` = 4 con curvas de Create, y desde `f` = 100 sigue en tramos de 32 bloques hasta la estación de enfrente. Cada uno sube como mucho 4. En los cruces con carreteras queda a la altura del asfalto; si no puede cruzar, la vía acaba ahí.
- En `Cols` la vía es `RAIL` (balasto con talud) o `TRESTLE` (viaducto). La nave es una parcela más, de tipo `rail`, que dibuja `build/Depot`: el modelo `unloading_depo` si está, o una nave propia con las mismas medidas.
- Las curvas son datos (`Connections`) en los dos bloques de sus extremos. Miden 32 bloques o menos: Create pone vías falsas a lo largo de ellas y no debe tocar chunks sin cargar.

### Cómo llegan las vías de fuera

1. `compat/Untold` le da a RU, con su `TrackAvoidanceApi` y por reflexión, una zona prohibida por estructura. Salen de `plan/Zones` y se calculan en un hilo propio, en casillas de 1024 bloques, alrededor de los jugadores y del punto de aparición. Una estructura con sitio en `Landmarks` entra sola; las demás necesitan una línea en `Zones.in`. Una sola caja por estructura: RU junta las que están a menos de 16 bloques. A menos de unos 56 bloques del punto de aparición no se avisa, para no dejar el mundo sin vías.
2. `fallencities:city` cubre cada ciudad con cajas vacías de 128 bloques, una cada 8 chunks, para que las rutas la rodeen.
   `fallencities:pit` hace lo mismo con las minas y las demás estructuras grandes (`WorldPlan.bigKnown`).
3. `StructurePlacementMixin` niega las aldeas y demás estructuras que caerían dentro de una ciudad, así que tampoco las predice (ni `/locate`).

Sus vías se ponen siempre después de generarse el chunk. Como red de seguridad, `Keep` copia cada chunk recién generado dentro de una ciudad, una mina u otra estructura (`WorldPlan.enclosed`) y lo repasa durante 5 minutos. Si aparece vía ajena, la quita con el tren que hubiera encima, si va vacío, y devuelve a su estado los chunks a 2 o menos, uno por tick, repasándolos durante un minuto: un terraplén en el agua es muy ancho y llega por tandas. Donde un jugador pone o quita bloques se tira la copia, y si usa vías, también las de alrededor.

Un mod de vías puede buscar destinos a decenas de miles de bloques. `WorldPlan.far` reconoce sus hilos (`railway…`) y, lejos de todos los jugadores, contesta solo con lo ya situado: a más de 4000 bloques en minas y recintos, y a más de 8000 en ciudades y estaciones. Calcularlo todo lo tenía varios minutos sin poner una vía.

El conjunto de estructuras de 1 solo se carga si está `railwaysuntold` (`neoforge:conditions`).

En el hilo del servidor las preguntas se contestan con lo ya calculado; lo demás se encarga en segundo plano.

### Trenes del mod en la vía de otros mods

RU admite trenes por datapack (`data/<espacio>/railwaysuntold/trains/*.json`), pero solo para el tren inicial que deja en el punto de aparición: es la copia de un tren ya montado y no hay más. Tampoco pone bloques de estación. Por eso `Lines` pone los suyos:

1. Esos mods colocan la vía después de que el chunk se genere. `Lines` apunta cada chunk nuevo, espera a que esté puesta y guarda en `fallencities_lines` cuáles tienen vía ajena. Los chunks viejos no se miran nunca.
2. Una casilla de 1024 bloques da como mucho un tren, y hay 6 a la vez en todo el mundo. `LineTrains.place` recorre la red desde la vía hallada alejándose del jugador y lo deja lejos.
3. `LineTrains.Yard` monta un vagón por tick en el aire, cerca del techo del mundo y sobre un chunk cargado, y borra los bloques en ese mismo tick. En el suelo no toca nada ni hace falta estación.
4. `LineTrains.drive` mantiene la marcha. Cada 10 ticks recorre 64 bloques por delante: si se acaba la vía, hay otro tren o se sale de la vía anotada (la de un jugador, por ejemplo), frena, espera y vuelve. Si alguien toma los mandos o le da un horario, deja de llevarlo.

### Carreteras y vía ajena

`RailCross` trabaja con los chunks que rodean al de la carretera ya cargados. Según lo que separe el asfalto del balasto hace un **paso a nivel** (10 bloques o menos: la calzada queda a ras del carril, con barreras y señales), un **arco** (la vía va más alta: calzada 7 bloques por debajo, bóveda, dovelas y estribos) o un **puente** (va más baja). La carretera sube o baja con rampas de 1:8 a 1:4 según el desnivel y el sitio (`plan/Crossing`). Bajo la vía queda siempre el tablero.

### Trenes abandonados en el campo

`Convoy.spot` funciona como las torres: una celda de `trenes_perdidos_separacion` bloques, 28 puntos y el más llano, a más de 380 bloques de toda ciudad. No necesita ningún otro mod. Lleva de 1 a 6 vagones: parados sobre un resto de vía, fuera de ella o volcados (`Models.tip` los tumba con las clases de Create). Junto a las vías ajenas, `Lines.siding` pone de vez en cuando uno más corto en una vía muerta paralela, nunca sobre la línea.

## Mixins

| Mixin | Qué hace | Por qué |
| --- | --- | --- |
| `ChunkGeneratorMixin`, inicio de `applyBiomeDecoration` | Llama a `CityGen.run` | La ciudad debe existir antes que la vegetación |
| `ChunkGeneratorMixin`, cada `PlacedFeature` | Omite lagos y fuentes en lo construido, vegetación en la ciudad, y menas y estalactitas junto al metro y los túneles | Evita árboles en las calles y menas asomando en los andenes |
| `ChunkGeneratorMixin`, inicio de `tryGenerateStructure` | Impide estructuras ajenas en ciudades y carreteras | Sin aldeas dentro. Las excepciones están en `estructuras_permitidas` |
| `RandomStateMixin`, `DeepCarverMixin`, `DeepFinishMixin` | Terreno macizo, excavación propia en la fase de cuevas y remate al final | Las opciones de `[cuevas]`. Apagadas no cambian nada |
| `StructurePlacementMixin`, final de `isStructureChunk` | Niega las estructuras que caerían en una ciudad | Los mods que predicen aldeas no cuentan las que nunca se generan |
| `load/CreateMixin`, `load/CreateDecoMixin` | Create Deco espera a que Create termine de construirse | Create Deco 2.1.3 no declara ese orden y el arranque fallaba a ratos con `Found unused register callbacks` |
| `tacz/AutoGunOperatorMixin` | Los NPC de TaCZ NPCs usan el reloj de TaCZ, empuñan cada arma nueva, la enfrían y admiten clases de arma desconocidas | TaCZ NPCs 2.1.0 se escribió para una adaptación no oficial. El oficial mide los disparos con `GunTime` y rechaza los que llegan con la hora del PC |
| `tacz/StructureSpawnMixin` | Aplaza al hilo del servidor los NPC que sustituyen a mobs de estructuras | Usaba el azar del mundo mientras se generaba el terreno, y C2ME lo impide |
| `tacz/client/ClientAnimationMixin` | Sin Player Animator, omite las animaciones de recarga y golpe | Fallaban por faltar sus clases |

Los de `fallencities.mixins.json` son obligatorios. Los de carga están en `fallencities.load.mixins.json` como opcionales: si Create o Create Deco cambian esos métodos, no se aplican y el juego arranca igual, pero sin la protección. Los de `fallencities.tacz.mixins.json` también son opcionales: si TaCZ NPCs cambia, dejan de aplicarse sin avisar y hay que repetir `bandos tiro`.

`accesstransformer.cfg` abre las piezas de `DensityFunctions` y los ruidos de `BlendedNoise`, que `Density` necesita para sustituir las cachés y acotar cada fórmula.

## Metro

`MetroPlan` se calcula una vez por metrópolis, con los edificios ya colocados. Traza hasta tres líneas que avanzan de cruce en cruce bajo las avenidas y giran en otra avenida. Las dos primeras pasan por el centro y comparten transbordo.

**Una línea es una cadena de piezas.** Los tramos rectos son `Metro` y usan coordenadas `u` (avance) y `o` (distancia al eje). Los unen curvas `Bend`. `city.metro` solo lista los tramos con estación. `MetroPlan` guarda un índice por chunk (`City.metroIn`), así que un chunk nunca recorre la línea entera.

| Altura | Valor |
|---|---|
| Vestíbulo | 19 bloques bajo la calle más baja de la estación: cabe bajo la alcantarilla |
| Vía | Como poco, 15 bajo el vestíbulo más hondo de la línea |
| Líneas que se cruzan | 11 bloques entre una y otra |

**Sótanos.** `City.cellars` guarda las parcelas con cimientos de más de 12 bloques. Ninguna estación ni curva puede tocar una.

### Bocas

Cada `Halt.Mouth` ocupa una parcela con fachada a la avenida, que pasa a ser una plazoleta (`City.replace`, tipo `metro`). Nunca pisa la calzada. Solo se elige donde la acera es plana a todo lo ancho, para que el primer peldaño quede a ras.

La escalera baja alejándose de la avenida, gira en un descansillo y vuelve hasta el vestíbulo. Mide 7 o 9 bloques de ancho; el tramo de abajo puede medir uno menos para caber en la parcela. El desnivel se reparte así: hasta 10 peldaños en el primer tramo y el resto en el segundo, que se adentra en el vestíbulo si hace falta. El descansillo conserva siempre 4 bloques de fondo.

`MetroMouth` también rehace la acera de delante, porque se escribe después que la calle y los objetos.

### Estaciones

`MetroStation` monta la estación entera como un `Vox` y la guarda en `Halt.vox` con una referencia blanda: la piden unos 40 chunks seguidos. `seal` rellena la tierra que toca cualquier hueco, para que no entren cuevas ni ríos.

Alrededor de cada estación hay `Metro.HALF` bloques de vía recta a cada lado y un hueco libre de 11 de ancho y 7 de alto para el tren.

### Curvas

Una curva de 90° son dos arcos de Create de 45° con una recta en diagonal entre medias. La unión va en los datos del bloque de vía de los dos extremos (`Connections`), y la escribe la propia clase `BezierConnection`. Create añade después los bloques invisibles de la curva mirando cada bloque por el que pasa. Por eso cada arco ocupa como mucho 16 bloques por eje: así no sale de los chunks vecinos.

El tren solo circula entre dos estaciones seguidas. Se prefiere un par con una curva en medio.

### Destrozos

Los reparte `MetroTunnel` cada 28 bloques, y uno a la salida de cada estación cerrada: techo hundido, escombros, agua, socavón, raíces o un control abandonado. Se omiten en el tramo del tren y donde pasa otra línea por encima o por debajo.

## Trenes

`MetroGen` coloca vías de Create, el bloque de estación, los bogies, los mandos y una entidad de pegamento que une cada vagón. Entre dos estaciones seguidas de la línea la vía está intacta (`Metro.intact`, y `Bend.intact` si hay curva), y solo ahí circula el tren que funciona. Dos bloques sin vía la separan del resto, y `Metro.rails` da sus chunks. Los demás convoyes son decorado.

`Trains` actúa cuando un jugador se acerca a esa primera estación. Pide en segundo plano los chunks del tramo intacto y, cuando están todos, apunta sus vías en la red de Create. **Las vías no deben programar un tick al generarse:** Create recorre toda la vía unida y genera en el acto los chunks que falten, lo que paraba el servidor hasta un minuto. Por eso el tramo está cortado del resto por un hueco de 2 bloques en cada extremo. Después deja pasar unos intentos para que la estación encuentre su vía, monta el tren y guarda el resultado en `fallencities_trains`, dentro de los datos del mundo. No se repite, haya salido bien o mal. Se desactiva con `trenes`.

El mismo código monta el tren de cada estación de superficie. Create solo monta un tren si toda la vía bajo él es del mismo bloque, así que en ese andén `Depot` cambia la del modelo por la normal.

### Modelos

`Models` lee los `.nbt` de la carpeta `trains`, del jar o de `config/fallencities/`: vagones de hasta 5 de ancho y 60 de largo, tendidos a lo largo de X, con uno o dos bogies en la fila central. Los archivos no son de confianza: se tiran las entidades, los carteles, los bloques de órdenes y los datos de todo bloque que no esté en una lista corta.

- Lo que falta se cambia según `SUB`, también el material que imitan los copycats y los framed blocks. `"-"` quita la pieza. Si no hay sustituto, el modelo se descarta con un aviso.
- `Models.turn` gira con las clases de Create, porque los copycats guardan direcciones en sus datos.
- `Models.train` compone el convoy más largo que quepa: el que funciona lleva mando en los dos extremos. Los que solo tienen una cabina van en parejas, uno de cada lado, y los que no tienen van en medio. Sin modelos se usa el vagón propio.
- `TrainGen` lo pone entero, con una entidad de pegamento por vagón, o en ruinas: faltan cristales y puertas, y dentro hay barriles, telarañas o un spawner.

## Vehículos

Los esquemas `.nbt` se leen de la carpeta `vehicles`, del jar o de `config/fallencities/`, y solo si están Sable y Simulated.

1. `City` y `Road` reservan el sitio al planear, según `vehiculos_proporcion` (0.05 de serie). Si el vehículo no cabe en la calle, queda un coche de adorno. En la base militar, el aeropuerto y el puerto hay plazas fijas (`gen/Bays`), cada una con su propio sorteo y su categoría. `Bays` despeja el hueco al final.
2. Al generar el chunk solo se guarda un marcador invisible (`minecraft:marker`) con el nombre y la semilla.
3. Cuando se acerca un jugador, se coloca el esquema entero, con pintura variada, combustible y loot. De lejos son bloques quietos; al acercarse más se ensambla y empieza a tener física. Se montan **de uno en uno** para no parar el servidor.

El barco es distinto: `gen/Berth` lo escribe como bloques, chunk a chunk, y no se ensambla nunca.

El marcador desaparece al terminar, así que no se repite. Si falta el esquema o su mod, se queda esperando.

Sable y Simulated se usan por reflexión: el mod compila y arranca sin ellos, pero una versión nueva puede romper el ensamblado sin que falle la compilación.

### Immersive Vehicles

`IV` lee por reflexión las definiciones de los paquetes ya cargados y escribe el NBT de `mts:builder_existing` con todas sus piezas; IV monta el vehículo en su primer tick. `IVGen` pone como mucho uno por chunk, sobre lo ya dibujado y al raso.

Una vez montado, IV mantiene cargado su chunk para siempre. Por eso `IVIdle` no deja que se monte hasta que hay un jugador a menos de 128 bloques, y a más de 160, si está quieto, lo cambia por la misma entidad sin montar. Solo afecta a los que puso el generador.

## Loot

Los barriles guardan `LootTable` y una semilla; el contenido se decide al abrirlos. Hay 42 tablas en `loot_table/chests`, generadas por `tools/loot.py`.

- Los objetos de mods opcionales van en etiquetas (`tags/item/loot`) con `required: false`.
- Las armas de TaCZ llevan datos propios, así que están en tablas aparte (`loot_table/tacz`). Se suman con modificadores globales que solo se cargan si TaCZ está instalado.

La opción `loot` no actúa igual en todas partes: en los paquetes multiplica la probabilidad, en los edificios propios, el metro, las alcantarillas y el teleférico solo reduce (por encima de 1 no hace nada).

## Mobs

- **Spawners.** `Mobs.spawner` prepara cuatro candidatos de una de las listas de `[mobs]`: `caminantes`, `especiales`, `alcantarillas` o `laboratorios`. Aparecen con cualquier luz. La opción `spawners` reduce su número; por encima de 1 apenas se nota.
- **Errantes.** `Events` mantiene unos pocos por las calles cerca de cada jugador, también de día: uno de cada diez es especial. Respeta la dificultad pacífica y `doMobSpawning`. Los zombies vanilla reciben un casco para no arder.

**Mobs por estructura.** `gen/W` sabe qué estructura se está dibujando (`w.struct`) y, si su apartado tiene `mobs`, cambia los de cualquier spawner al escribirlo. Lo que se dibuja dentro de una ciudad como tipo propio pone `w.struct` mientras se copia y devuelve el valor anterior.

Los mobs de mods ausentes se ignoran. Si una lista queda vacía, se usa el zombie normal.

## Órdenes

Se suman al `/locate` de Minecraft, con el mismo permiso (nivel 2):

- `/locate fallencities:towns`: el pueblo más cercano.
- `/locate fallencities:metropolis`: la metrópolis más cercana.
- `/locate fallencities:towers`: la torre de comunicación más cercana, fuera de las ciudades.
- `/locate fallencities:farms`, `:mines`, `:nuclear` y `:bunkers`: la casa de campo, mina, central nuclear o refugio más cercano.

La respuesta dice a cuántos bloques está. Al pulsar las coordenadas verdes se prepara el `/tp` en el chat, sin ejecutarlo. La búsqueda va en segundo plano para no parar el servidor.

## Qué se guarda y qué no

| Dato | Dónde |
| --- | --- |
| Bloques, barriles, spawners y marcadores | En los chunks |
| Trenes ya montados | `fallencities_trains`, en los datos del mundo |
| Enlaces de vía terminados | `fallencities_links`, en los datos del mundo |
| Chunks con vía de otros mods | `fallencities_lines`, en los datos del mundo |
| Última ciudad visitada, para el cartel | Datos persistentes del jugador |
| Plano de ciudades y carreteras | No se guarda: se recalcula |
| Configuración con la que se creó el mundo | No se guarda. Cambiar `[ciudades]` a mitad de partida mueve las ciudades |

Los paquetes, los vehículos y las listas de mobs se leen una vez por arranque: para cambiarlos hay que reiniciar el juego o el servidor.
