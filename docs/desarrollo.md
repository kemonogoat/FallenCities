# Desarrollo

Compilar, probar, ampliar y publicar. Conviene leer antes las [reglas de la arquitectura](arquitectura.md#reglas-que-no-se-pueden-romper).

## Preparar el equipo

- **JDK 17** para lanzar Gradle. El 21 con el que se compila lo descarga Gradle solo.
- **Python 3** para las tablas de loot y los paquetes. No usan bibliotecas externas.
- Los scripts de `tools/` son para Linux. `tools/build.sh` espera el JDK 17 en `/usr/lib/jvm/java-17-openjdk`; si está en otro sitio, hay que cambiar esa línea.
- `run.sh` y `client.sh` usan el Java 21 que descarga Gradle, en `~/.gradle/jdks/eclipse_adoptium-21*`. Si ya hay otro JDK 21 instalado, Gradle puede no descargarlo y los scripts no lo encontrarán.

El servidor y el juego de desarrollo no incluyen los mods obligatorios. Hay que preparar dos carpetas:

| Carpeta | Qué lleva |
| --- | --- |
| `run/mods/` | Los jars de Create, Create Deco y Another Furniture. El mod se carga desde las clases compiladas, sin copiar su jar |
| `../devmods/` (junto al repositorio) | Jars de los que el visor saca las texturas. Puede estar vacía; `tools/run.sh` la crea si falta |

### Modelos incluidos

El jar lleva trenes, vehículos, una estación y edificios de otros autores. Salen de `incluido/`, una carpeta local que git ignora:

| Carpeta | Contenido |
| --- | --- |
| `incluido/trains/` | Un `.nbt` por tren |
| `incluido/stations/` | `unloading_depo.nbt` |
| `incluido/vehicles/` | Un `.nbt` por vehículo y `vehicles.json` |
| `incluido/packs/` | Un `.zip` por paquete de edificios |

**Un clon nuevo no la trae.** Se recupera del jar publicado, desde la raíz del repositorio:

```bash
unzip FallenCities-1.21.1-<versión>.jar 'incluido/*' -d .
```

Sin ella el mod compila y funciona, pero solo usa sus propios edificios y vagones, y no aparecen vehículos. **No se debe publicar un jar compilado así.**

## Compilar

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk ./gradlew build --no-daemon
```

El jar queda en `build/libs/FallenCities-1.21.1-<versión>.jar`.

`tools/build.sh` es distinto: compila las clases del mod y de `src/dev` y prepara los argumentos de arranque, pero **no crea el jar**. Hay que ejecutarlo antes de `run.sh` o `client.sh` cada vez que cambie el código.

Gradle, el servidor y el juego gastan mucha memoria. Con poca RAM, un solo proceso Java grande a la vez.

## Servidor de desarrollo

```bash
tools/build.sh
tools/run.sh /ruta/absoluta/guion.txt [carpeta] [memoria]
```

El guion es un texto con una orden por línea. Se ejecuta una por tick y, al acabar, el servidor se cierra. Las líneas con `#` se ignoran y `wait n` deja pasar `n` ticks.

- **La ruta del guion debe ser absoluta**, porque el script entra antes en la carpeta de ejecución. Las imágenes con ruta relativa se guardan en esa carpeta.
- Para ver un edificio suelto sin arrancar un servidor: `tools/suelto.sh guion.txt`, con las órdenes `mar`, `grande` y `pripiat suelto`. `mar pie` dice si se llega andando a todo y si algo flota. `mar suelto` admite también las piezas de la estación de lanzamiento y de la base submarina (`LaunchHeavy`, `SeaBase`, `SeaPods/LAB/1010`: tipo y bocas norte, este, sur y oeste) y las del coliseo, el observatorio, las antenas y el campo solar (`Colosseum/arch`, `Observatory`, `Antennas/mast`, `SolarField/control`), además de `Dish`, `Duga` y cualquier edificio de ciudad: `mar suelto Buildings/tipo/ancho/fondo[/plantas] semilla`. En `SolarField`, la última cifra de la semilla elige la pieza: 0 y 1 subestación, 2 control, 3 transformador, de 4 a 9 seguidores. Con ellas, `mar desde u alto v` fija dónde empieza el recorrido y `mar estanco` cuenta el agua que toca aire.
- Sin carpeta se usa `run/`. La memoria normal es `1800m`.
- El proceso se corta a los 170 segundos. Para pruebas largas: `T=600 tools/run.sh …`.
- `JOPT` añade opciones de Java, por ejemplo `JOPT="-Dfc.w=1600 -Dfc.h=900"`.
- Los resultados salen por consola con el prefijo `DEV`. Un `DEV FALLO` no detiene el guion.

Ejemplo: elegir la mayor ciudad de los alrededores, dibujar su plano y ver dos distritos.

```
big
map plano.png c c 1800 2
zone centro CORE 0
zone barrio HOME 3
```

| Propiedad | Normal | Qué hace |
| --- | --- | --- |
| `fc.w`, `fc.h` | 900, 560 | Tamaño de las vistas del mundo |
| `fc.decay` | 0.4 | Desgaste de los edificios de `cat` |

### Edificios sueltos

No necesitan generar mundo.

| Orden | Qué hace |
| --- | --- |
| `b salida tipo ancho fondo plantas semilla desgaste clima yaw pitch [corteY]` | Dibuja un edificio. `corteY` lo corta a esa altura sobre el suelo para ver el interior. Climas: `TEMPERATE`, `LUSH`, `DRY`, `COLD` |
| `cat salida columnas yaw pitch tipo/ancho/fondo/plantas …` | Lámina con varios. Un nombre sin medidas se busca en los paquetes |
| `walk tipo ancho fondo plantas semillas` | Comprueba si se llega andando a cada planta, con tantas semillas como se pida |
| `capa tipo ancho fondo plantas semilla y…` | Plano en texto de cada altura, con lo accesible y lo que no |
| `b`/`capa` con `refugio` o `mina0` … `mina5` | El refugio secreto o una pieza suelta de la mina (oficina, trituradora, cartel, grúa, excavadora, galería) |
| `secretos [n]` | Cuenta minas y refugios en `n` celdas a la redonda y dice dónde están |
| `minas [n]` | Lo mismo, solo minas, con su tamaño y lo que tarda cada búsqueda |
| `crater salida x z [radios] [jugador]` | Genera el cráter más cercano: tiempos, trozos sueltos y vistas. Con `jugador`, prueba la radiación |
| `mina salida x z [0-2] [cuarto]` | Genera la mina más cercana, de ese tamaño si se indica, entera o solo un cuarto: tiempos por chunk, vetas a la vista, agua que entra y cinco vistas |
| `pozo cuenta`, `pozo mobs`, `pozo jugador v` | En la mina elegida con `mina`: mineral, trampas, TNT encendida y restos de fuera; hostiles; pone al jugador tras `v` vueltas de rampa |
| `molino cerca u alto v`, `molino lista\|tiempo\|si\|no\|para n\|aspas\|coste\|guarda` | Molinos de la estructura elegida con `hito ir`: acerca un jugador, y su estado, giro y coste |
| `pozo vista salida suelo\|veta\|cable\|barril k`, `pozo dispara suelo\|veta\|cable\|barril k [solo]`, `pozo mira suelo\|veta\|cable\|barril k` | Dibuja una trampa, la dispara con el jugador al lado o lejos, y dice cómo ha quedado |
| `refugio salida x z` | Genera el refugio más cercano: por fuera, plantas, corte y salas. Después, `refugio gira 0/1 0/1` da un toque a la manivela (dentro, atrás), `refugio palanca` baja la de las torretas, `refugio jugador lz` pone al jugador en la explanada y `refugio estado` cuenta puerta y torretas. `refugio suelto north x` pone solo la puerta en un mundo plano |
| `refugio anda` | Tras `refugio salida`, recorre a pie lo generado. Sin servidor: `clase com.fallencities.dev.Secret$Anda` |
| `crono n tipo/ancho/fondo/plantas …` | Tiempo de procesador por edificio, tras calentar. Un nombre sin medidas es de los paquetes |
| `packs salida.txt` | Lista los edificios de los paquetes instalados |
| `monta prefijo` | Construye todos los de un paquete: fallos y tiempo medio y peor |

### Ciudades y mundo

Casi todas necesitan elegir antes una ciudad. Las coordenadas admiten `c`, `c+100` o `c-100`, relativas a su centro.

| Orden | Qué hace |
| --- | --- |
| `city x z` | Elige la más cercana y muestra sus datos |
| `big [clima]`, `town k` | Elige la mayor de las celdas cercanas, o el pueblo número `k` |
| `busca x z TOWN\|METROPOLIS` | Prueba la búsqueda de `/locate`: tiempo, punto de llegada y vehículos de esa ciudad |
| `sitios [n] [max]` | Cuenta metrópolis, pueblos y celdas vacías, y cuánto se llena cada metrópolis |
| `variedad [n]` | En `n` metrópolis: modelos distintos, copias, distancia mínima entre ellas, tiempo del plano y memoria |
| `todo [segundos] [propios]` | Construye todos los edificios de las ciudades y carreteras cercanas y cuenta los fallos |
| `map salida x z lado paso` | Plano de calles y parcelas |
| `wmap salida lado` | Relieve, ciudades y carreteras de una zona grande |
| `gen x z radio` | Genera chunks reales. Da tiempos, memoria y estructuras coladas en la ciudad |
| `apoyo [detalle]` | Recorre lo generado con `gen` (y con las órdenes que generan) y cuenta, en calles y carreteras, bloques sobre una losa baja, bloques en el aire, muros y rejas mal unidos y escalones de bloque entero. En las parcelas separa edificios propios y de paquetes. Con cualquier argumento da ejemplos con coordenadas. Debe quedar cerca de cero |
| `olvida` | Suelta los chunks de `gen`, también en el servidor: la siguiente vista o cuenta empieza de nuevo. Dar unos ticks (`wait 200`) para que se descarguen |
| `codo salida k`, `cuesta salida k` | Genera y dibuja la calle en curva número `k`, o la calle número `k` por desnivel |
| `objeto salida tipo k` | El objeto número `k` de ese tipo (`lamp`, `busstop`, `tree`…) desde el centro, a la altura de los ojos |
| `columnas [n]` | Tiempo de procesador por chunk de consultar el plano (`WorldPlan.cols`) |
| `curva salida k` | Curva número `k` de las carreteras de la ciudad, de más cerrada a más abierta, con su radio |
| `shot salida x y z yaw pitch [fov]` | Vista de lo generado. `~N` en `y` cuenta desde la calle |
| `zone salida distrito k [altura]` | Genera y dibuja una manzana: `CORE`, `CITY`, `SHOP`, `HOME`, `IND`, o `EDGE` para las más alejadas |
| `traza salida 0\|1\|2 k` | Rotonda, diagonal o calle cortada número `k`: vista en picado y a la altura de los ojos. Dice también cuántas hay y dónde están los rascacielos |
| `lot salida tipo` | Genera y dibuja la primera parcela de ese tipo |
| `metro lista`, `metro plano salida lado paso` | Líneas, estaciones, bocas y curvas de la ciudad; las líneas sobre el plano de calles |
| `metro est salida k [abcde]`, `metro boca salida k [j]`, `metro bocas salida [estilos]` | Vistas de una estación, de una boca y de una boca de cada estilo |
| `metro roto salida`, `metro tunel salida tramo u`, `metro curva salida k` | Vistas del derrumbe junto a una estación, de un punto del túnel y de una curva |
| `metro todas [s]` | Monta las estaciones de las metrópolis cercanas y comprueba el recorrido y los huecos hacia la tierra |
| `metro baja desde hasta` | Baja andando de la acera al andén por todas las bocas en el mundo generado: 4 de ancho, 3 de alto, macizo bajo los peldaños, nada flotando ni sobre la calzada |
| `metro resumen` | Vagones del tren de cada estación, largo de los tramos de vía unida y reparto en las metrópolis cercanas |
| `metro perdidos salida [n]` | Trenes abandonados en los túneles y vistas de los `n` primeros |
| `metro tren n`, `metro foto salida`, `metro ms` | Lleva un jugador de mentira a la estación cuyo tren tiene `n` vagones; vistas de ese tren; ms por tick |
| `metro fuerza k`, `metro monta k`, `metro viaja`, `metro donde` | Prueba el tren k: carga sus chunks, lo monta, lo manda a la otra estación y dice dónde va. Con un `wait` entre cada una |
| `metro anchos`, `metro falsas` | Bocas según el ancho de su escalera; bloques de curva de Create en el tramo intacto |
| `sewer salida` | Alcantarilla del centro |
| `road salida qué` | Busca un tramo `bridge`, `tunnel`, `dirt`, `asphalt` o `lost`, o un tipo de parcela |
| `puerta salida k` | Salida `k` (0 a 3) de la ciudad y cuesta máxima de sus carreteras |
| `cable salida [k]` | Pilar `k` del teleférico; -1 es el mirador |
| `torre salida MODELO` | Tres vistas de una torre remota (`LATTICE`, `GUYED`, `POLE`, `SNAPPED`, `FALLEN`), qué pisos se alcanzan a pie desde la entrada y cuántos cables quedan sin unión |
| `finca salida TIPO clima yaw pitch [corteY]` | Las piezas de una casa de campo sobre un llano, sin generar mundo |
| `granja salida TIPO [k]` | Dos vistas de la casa de campo más cercana (`FARM`, `CABIN`, `BURNT`, `FORT`), desde el aire y desde la entrada |
| `granjas [n]` | Cuántas casas de campo hay en `n` celdas a la redonda y su distancia a ciudades y carreteras |
| `tendido salida MODELO ESTADO [k]` | Tres vistas de un apoyo (`LATTICE`, `H`, `POLE`; `UP`, `LEAN`, `SNAPPED`, `FALLEN`), recuento de todos y cables sin unión |
| `conectores` | En los chunks de `gen`: cables en sus dos extremos, sueltos y conectores sin apoyo |
| `azoteas salida [n]` | Antenas de los edificios altos de la ciudad elegida: cuántas piezas quedan sin apoyo y `n` vistas |
| `libres [n]` | Apoyos de carretera y torres que pisan una estación de tren o su vía, en `n` celdas a la redonda. Tiene que dar 0 |
| `centrales n [si]` | Reparto de las centrales nucleares en `n` celdas a la redonda; con `si`, confirma que no las pisa una carretera |
| `central [x z] [radio]` | Va a la más cercana, la genera entera y da tiempos |
| `cshot salida x alto z giro cabeceo [fov]`, `cjugador x alto z`, `cefectos` | Vista, jugador de mentira y efectos, en el plano de la central (frente al norte) |
| `pieza salida TIPO estado semilla yaw pitch [corteY] [corteZ]` | Un edificio de la central suelto; no necesita mundo |
| `red nuclear [prefijo] [x z]`, `red troncal …` | Líneas de alta tensión de la primera central nuclear, o de la gigante más cercana a un punto; líneas troncales de la zona, con mapa y vistas |
| `pripiat ir`, `pripiat gen QUÉ…`, `pripiat ver QUÉ salida u alto v u alto v [fov]` | Elige la Prípiat más cercana; genera y dibuja `plaza`, `parque` o un tipo `pri_…` |
| `cherno busca`, `cherno dosis`, `cherno ve SITIO` | Prípiat y su central más cercanas; dosis en varios puntos; lleva al jugador a uno de ellos |
| `cherno genera [radio]`, `cherno foto salida u alto v u alto v [fov]`, `cherno mundos` | Genera y dibuja la central; reparto y tiempos en varias semillas, sin generar mundo |
| `hito ir TIPO [x z]` | Elige la estructura suelta más cercana de ese tipo de `Struct` (`AIRPORT`, `MILITARY`, `OIL_RIG`…). Las siguientes actúan sobre ella |
| `hito gen [margen]`, `hito ver salida u alto v u alto v [fov]` | La genera y da ms por chunk; vista entre dos puntos en coordenadas de su plano |
| `hito seco [0]` | Las vistas siguientes salen sin agua, para mirar el fondo del mar; con `0`, vuelve |
| `hito estanco` | En la base submarina generada, aire con agua al lado o encima. Debe dar 0 |
| `hito macizo` | Compara lo generado con las piezas del sitio: bloques que faltan, agua, celdas tapadas y huecos sin pared. Todo debe dar 0 |
| `hito puente WHOLE\|BROKEN\|DRY [n] [ladera]`, `hito puente pie` | Lista los puentes gigantes a `n` celdas, elige el más cercano de ese estado (con `ladera`, el más cercano que se quedó sin fuerte) y genera su franja; comprueba si se cruza andando. `hito puente vistas` fotografía las cabezas, la unión y las dos ciudades |
| `ducto PREFIJO x z red\|fin\|est ZONAS` | Tuberías: `red` mide las líneas y dibuja sus planos; `fin` fotografía las uniones con cada planta y los cruces de agua y de vía; `est`, una estación en cada tipo de terreno |
| `br que\|mapa\|ver\|comprobar`, `br sculk prefijo`, `br choques n` | Backrooms, tras `hito ir BACKROOMS` y `hito gen`; dos focos de la ciudad infectada más cercana; estructuras enterradas que se pisan (debe dar `{}`) |
| `energia`, `solar salida TIPO ancho fondo semilla yaw pitch`, `lot salida tipo [k] [lejos]` | Cuenta los bloques de energía y sus piezas sueltas (debe dar 0); un campo solar suelto; una parcela de ese tipo |
| `cielo tubo [n]`, `cielo estanco`, `pie`, `agua`, `cuantos`, `foto` | Tubo de cristal bajo el agua: lo busca, mira si tiene huecos, lo recorre y lo fotografía |
| `cielo sube`, `cielo ajeno`, `cielo vida` | Tras `hito ir INVERTED_CITY` y `hito gen`: sube a pie a la ciudad de cabeza, busca cosas ajenas en su hoyo y cuenta barriles y generadores |
| `hito derinkuyu [fotos]` | Tras `hito gen`: compara la ciudad excavada con su plano, busca agua y la recorre a pie desde la plaza |
| `hito cuenta TIPO n`, `hito sitio TIPO n` | Cuántas hay en `n` celdas a la redonda; cuánto cuesta buscar sitio y en cuántas celdas cabe |
| `destino ir QUÉ [x z]`, `destino cuenta n` | Elige la ciudad más cercana a la que le tocó algo (`RIFT_VOID`, `RIFT_LAVA`, `UNKNOWN`, `CRATER`…) o de un clima (`DRY`, `COLD`…); reparto en `n` celdas |
| `destino ir RAICES`, `destino arbol\|raiz k PREFIJO`, `destino raices si\|no` | Ciudad invadida: la busca, fotografía un árbol o una raíz, y las apaga para comparar |
| `grieta brazo N`, `grieta cuartos n` | Elige con qué brazo de la grieta de lava trabajan las demás órdenes, y si alguna mitad queda sin paso en n ciudades |
| `hito tentaculos k` | Busca un pozo con tentáculos |
| `clima [detalle]`, `clima si\|no`, `clima busca arena\|roja\|nieve\|mezcla` | Arena y nieve de la ciudad generada con `destino gen`: tiempo, bloques sin apoyo, calzada pisable y puertas a las que se llega; la enciende o apaga; elige una ciudad |
| `destino gen dx dz radio`, `destino ver salida dx alto dz dx alto dz [fov]` | Genera chunks y mira entre dos puntos, en bloques desde el centro de esa ciudad y sobre la calle |
| `bajo lista n`, `bajo ir NORMAL\|SCULK\|LAVA [ancestral\|sin] [n]`, `bajo que` | Ciudades subterráneas: qué variante sale en cada sitio y elegir una |
| `bajo obras`, `bajo estanco`, `bajo camino`, `bajo bloques [n]` | Edificios caídos y puentes de la elegida; fluidos abiertos al aire; recorrido a pie de la entrada a la plaza; bloques que hay dentro |
| `hondo cueva`, `caverna`, `bajada`, `enlace`, `sobre`, `en x z` | Busca una cueva larga, una caverna, su caseta, una mina que baje a ella o algo construido encima. Después: `hondo gen`, `corte`, `planta`, `mapa`, `anda`, `mojado`, `menas`, `foto` |
| `iv lotes n`, `cuenta nombre`, `plano png`, `zona png x z lado`, `ve png n`, `bloques` | Immersive Vehicles: genera recintos con vehículos; cuenta los que hay, con su apoyo y sus choques; los dibuja desde arriba; cuenta señales y objetos |
| `iv fuerza`, `duerme`, `suelta`, `cargados`, `quita` | Despertarlos y dormirlos, comprobar la carga y descarga, y borrarlos para comparar el rendimiento |
| `bajo vista salida x alto z x alto z [fov]`, `bajo mapa salida`, `bajo corte x z` | Imagen, plano y corte. Coordenadas desde el centro y alturas sobre el suelo. `dev.Cueva` la dibuja sin servidor, con las órdenes del archivo de `-Dfc.bajo` |
| `fondo`, `rampa` | Pozo elegido con `hito ir ABYSS`: que esté vacío hasta el final y sin líquidos. En cuatro pozos sueltos, que se baje a pie |
| `campamentos x z`, `azotea salida k [jugador]` | Azoteas ocupadas de la metrópolis más cercana; genera y dibuja una |
| `ocupadas p`, `gente [radio]` | Proporción de minas con gente; mobs alrededor del jugador, por tipo |
| `red resto salida x z` | Bloques cambiados en los recintos vigilados, y vistas de ese punto |
| `cruza salida`, `cruza mira` | Atraviesa con una vía la estructura elegida con `hito ir`; después, qué vía queda y qué bloques han cambiado |
| `red zonas empieza [sin]`, `red zonas sigue\|cuenta`, `red zonas plano salida`, `red zonas foto salida [TIPO]` | Sigue las líneas de Railways Untold y cuenta las que entran en una estructura; `sin` apaga el aviso |
| `giros` | Bloques que no vuelven a su estado tras cuatro cuartos de vuelta |
| `puerto mundo celdas` | Con `tools/suelto.sh`: plano de cada ciudad costera en PNG y recorrido a pie |
| `obra ir HARBOR mundo x z`, `obra gen 40`, `obra pie u alto v`, `obra vuelo n`, `obra ver salida …` | Con `tools/suelto.sh`: genera la ciudad costera sin servidor, dice adónde se llega andando y qué queda en el aire, y la dibuja |
| `egeo haz semilla`, `egeo cuenta n`, `egeo foto salida …` | Con `tools/suelto.sh`: las islas griegas sin generar mundo. En servidor, tras `hito ir GREEK_ISLES`: `egeo anda`, `egeo vistas prefijo` y `egeo molino prefijo` |
| `clase com.fallencities.dev.Ingravida` | Con `tools/suelto.sh`: la ciudad desconocida sin servidor. Las órdenes se leen del archivo de `-Dfc.orden` |
| `sitios TIPO mundo celdas` | Con `tools/suelto.sh`: en cuántas celdas cabe una estructura, sin generar mundo |
| `recinto n` | Comprueba en `n` semillas que las piezas del aeropuerto no se pisan |
| `grande cuenta n`, `grande ir TIPO [x z]`, `grande gen` | Recintos grandes (`STADIUM`, `MALL`, `EIFFEL`): cuántos hay, elegir uno y generarlo con sus tiempos |
| `grande ver salida u alto v u alto v [fov]` | Vista entre dos puntos en coordenadas de su plano |
| `grande suelto TIPO [semilla] [desgaste] [clima] [medida]`, `grande foto …`, `grande anda`, `grande capa y…` | El edificio sin generar mundo: vista, recorrido a pie y plano de cada altura |
| `alba info`, `alba gen r`, `alba ver salida du dy dv hacia du dy dv`, `alba luz` | La ciudad de Tokio-3, con medidas respecto a su centro y su calle; `jugador TIPO k` y `giro TIPO k` prueban a pie y la maquinaria |
| `geo ...` | Meseta y geofrente de Tokio-3: recorrido a pie, luz y ascensor (`dev.TokyoGeoDev`) |
| `rend empieza`, `rend informe NOMBRE` | Mide los ticks, lo cargado y el procesador del hilo del servidor |
| `rend vuela x1 z1 x2 z2 ticks y`, `rend clima R archivo` | El jugador de prueba cruza en línea recta; coste del grosor de nieve y columnas que cambian |
| `rend jfr empieza`, `rend jfr para archivo [clase]` | Perfil: muestras del hilo del servidor, o de lo que pase por esa clase, y esperas entre hilos |
| `conexion via x z prefijo` | El camino que llega a ese punto, dibujado |
| `tuneles [n] [salida k]` | Túneles que no siguen bien su carretera, y vistas de uno |
| `paso [salida]` | Calles de la ciudad por las que cabe un coche entre los objetos |
| `pisa salida apoyo\|torre\|pilar …`, `limpia [n]` | Pone una vía ajena sobre una torre nuestra y mira si se retira; qué queda encima de las vías de `n` estaciones |
| `enganche salida`, `metro libre [n]` | Formaciones de tren unidas, con sus mandos; estorbos en el hueco del tren en `n` túneles |
| `rmuertos [n] [salida]`, `rpaso salida [k]` | Trenes dañados en las vías de estación y si estorban; vista de un paso a nivel |
| `red falsa n` | Pone una vía recta ajena |
| `cruce salida k alto [terraplen\|puente] [0\|45\|curva] [acceso\|bocas]` | Pone una vía ajena sobre una carretera, recta, en diagonal o en curva, y dibuja el paso. `acceso`: sobre una carretera de acceso; `bocas`: con una portada de túnel atravesada |
| `red galibo [salida]` | Bloques que estorban a un tren, en la vía ajena y en la propia, con vistas de los peores sitios |
| `red rincones` | Barriles y generadores que quedan en el pasillo de cada vagón |
| `conexion todas radio [mapa.png]`, `conexion lineas radio` | Cómo acaban el acceso y la línea eléctrica de cada estructura grande |
| `conexion gen`, `conexion calzada`, `conexion vistas prefijo`, `conexion linea prefijo largo` | Con la estructura de `hito ir`: genera su acceso, busca escalones y estorbos, y lo dibuja; con `linea`, el principio de su línea eléctrica |
| `mar busca 0\|1\|2`, `mar vivo` | Elige una base submarina entera, dañada o en ruinas; cuenta en la elegida la lava sin encerrar, las burbujas y el agua en movimiento |
| `aldeas lado [real]`, `rios radio [k]` | Aldeas que se quedan o se apartan; ríos de Dynamic Waters en ciudades y carreteras |
| `accesos [n]` | Calle de cada estación de tren en `n` celdas a la redonda: largo, bloques en puente o túnel y separación máxima del suelo |
| `cmp` | Compara la altura rápida con la del generador: error y tiempo |
| `alturas n radio` | Compara `n` alturas del plano con la misma cuenta sin atajos: puntos distintos, que deben ser 0, y tiempo de cada una |
| `planos veces` | Lo que cuesta planear desde cero una metrópolis, un pueblo y 25 chunks de campo, carretera y ciudad, con una huella del plano para ver si un cambio lo altera |
| `at x y z` | Bloque en esa posición |

### Contenido

| Orden | Qué hace |
| --- | --- |
| `vagones salida` | Cada modelo de tren por los dos lados, con el material de sus copycats |
| `loot` | Tira cada tabla 200 veces: media de objetos y los que no son vanilla |
| `mobs` | Crea uno de cada mob configurado y dice cuáles faltan |
| `fmetro línea`, `train línea` | Mantiene cargada la primera estación; monta su tren y explica el fallo si lo hay. Entre ambas hace falta un `wait` |
| `terminal [k]` | Va a la estación de superficie `k`, de cerca a lejos del origen, y dice su altura y su vía |
| `rmap salida f lado paso`, `rgen f radio`, `rforce f0 f1 radio` | `map`, `gen` y `force` en coordenadas de esa estación |
| `rshot salida f alto q giro cabeceo` | Vista desde ella. Giro 0 mira hacia fuera. Las curvas se marcan con raíles |
| `rtrain`, `drive ticks sentido`, `trains` | Monta su tren, conduce todos los trenes (1 o -1) y dice dónde están |
| `vias` | Coloca, monta y conduce cada modelo de tren en el metro. Una línea `TREN` por modelo |
| `player x z [y]`, `rplayer f alto`, `cmd orden` | Pone un jugador de mentira y ejecuta una orden en su nombre |
| `red orden`, `red mira`, `red hecho` | Vía de otros mods: apunta cuándo aparece en cada chunk; redes de Create y vías cargadas; cruces, apartaderos, trenes y peores tiempos |
| `perdido salida k [vagones] [modelo]` | Tres vistas del tren abandonado número `k` con al menos esos vagones, y de ese modelo si se indica, y cuántos hay |
| `linea`, `linea metro`, `lvista`, `lcuenta`, `grafo`, `radd`, `otra` | Comprueban y dibujan la vía propia entre estaciones y las del metro, y su red en Create |
| `zombis` | Hostiles cerca del jugador de mentira y duración media del tick |
| `rotulo` | Texto del cartel de la estación de superficie, que el visor no dibuja |
| `force x z radio` | Mantiene chunks cargados |
| `red mina pon x z`, `red mina ver salida` | Cruza una mina con una vía ajena sobre un muro; después dice cuánto muro queda y saca vistas |
| `vehiculo lista`, `vehiculo siempre [p]`, `vehiculo plazas [pon]`, `vehiculo calles n`, `vehiculo barco muelle\|fondeado n` | Vehículos por categoría; cambia la proporción; plazas de la estructura elegida con `hito ir`; los primeros de la ciudad; busca un puerto con barco |
| `vehiculo pon NOMBRE x y z`, `vehiculo ver salida k`, `vehiculo monta`, `vehiculo reparto TIPO n` | Coloca uno sobre una losa, lo dibuja y ensambla todos, con los bloques que queden sueltos; qué modelo toca en cada plaza de ese tipo de estructura, en n celdas. Lo que falle lleva `DEV FALLO` |
| `vehiculo ciudad k`, `vehiculo plano` | Elige la k-ésima metrópolis que no es Prípiat; vehículos por tipo en su plano, sin generar |
| `vehiculo censo NOMBRE [vistas]`, `vehiculo danos NOMBRE` | Monta los vehículos de lo generado, los compara con su esquema y saca fotos; coches de adorno enteros y con piezas de menos |
| `vehiculo muestra n` | Coches de adorno de edificios sueltos y del desguace. Con `tools/suelto.sh`: `clase com.fallencities.dev.Danos` |
| `vehiculo busca TIPO CATEGORIA`, `vehiculo marcadores [pon]` | Elige la estructura más cercana con una plaza ocupada de esa categoría; marcadores de vehículo que hay en ella |
| `aero pista`, `aero pon [semilla]`, `aero monta` | Crea una pista, coloca todos los vehículos y los ensambla |
| `aero tiempos [z]`, `aero mspt` | Lo que tarda cada vehículo en colocarse y ensamblarse; duración media del tick |
| `aero piezas` | Piezas móviles de Create, con sus bloques, y objetos sueltos en el suelo |
| `aero solo_estos REGEX` | Las órdenes `aero` siguientes solo ven los modelos cuyo nombre case |
| `aero solo k`, `aero cpu` | Ensambla solo el k-ésimo; procesador por tick desde la última vez, que no depende de lo cargado que esté el equipo |
| `aero faltan` | Compara lo colocado con el esquema, antes de ensamblar |
| `aero info`, `aero bloques` | Posición e inclinación; estado de motores, ruedas y depósitos |
| `galerias cuenta\|ir\|gen\|menas\|vagonetas\|anda\|sala\|galeria\|pozo\|ver\|gruta\|planta` | Minas gigantes: situarlas, generarlas, contar menas y vagonetas, recorrerlas a pie y sacar vistas (`pueblo`: las de su calle) |

### NPC de TaCZ

| Orden | Qué hace |
| --- | --- |
| `bandos pista` | Losa vacía en 0 200 0. Va antes que las demás |
| `bandos tiro arma/MODO/balas…` | Un NPC por arma, cada uno frente a un blanco quieto. Ejemplo: `ak47/AUTO/30` |
| `bandos cambia arma/MODO/balas` | Todos pasan a llevar esa arma |
| `bandos balas` | Daño hecho, balas, último resultado y calor. Sin daño escribe `FALLO` |
| `bandos hilo` | Aparición en una estructura desde otro hilo, como al generar el terreno |

### Paquetes y mapas

| Orden | Qué hace |
| --- | --- |
| `mapa abre carpeta` | Abre la carpeta de regiones (`.mca`) de un mapa de Java, de cualquier versión, sin modificarlo |
| `mapa plano salida x0 z0 x1 z1 paso [píxeles] [yMáx]` | Plano del mapa con coordenadas |
| `mapa vista salida x0 y0 z0 x1 y1 z1 yaw pitch` | Vista de una zona |
| `mapa laminas salida lista` | Láminas con todos los recortes de una lista |
| `mapa saca salida.zip origen lista` | Crea el paquete |
| `arregla entrada.zip salida.zip [nombre1,nombre2…]` | Quita lo que flota y abre paso a las plantas aisladas. Con nombres, el zip de salida lleva solo esos edificios |
| `rtfpack salida.zip [preset]` | Exporta un preset de ReTerraForged como datapack |

## Juego de desarrollo

`tools/client.sh` abre el juego real sin ventana, crea un mundo creativo con semilla fija y sigue otro guion. Las órdenes son distintas y están en `src/dev/java/com/fallencities/dev/Client.java`.

```bash
SHIM=/ruta/shim.so tools/client.sh /ruta/absoluta/guion.txt [carpeta] [memoria]
```

- `SHIM` es una biblioteca que permite dibujar sin pantalla. **Su código no está en este repositorio ni es público.** Sin ella se puede usar `./gradlew runClient`, que abre una ventana normal.
- `RD` es la distancia de dibujado (9) y `T` el límite de tiempo (200 segundos).
- Borra `saves/prueba` de la carpeta de ejecución cada vez.

| Orden | Qué hace |
| --- | --- |
| `wait n`, `hud 0\|1`, `redraw` | Espera; oculta o muestra la interfaz; redibuja todo |
| `shot salida` | Captura, con FPS y posición |
| `cmd orden` | Ejecuta una orden de Minecraft |
| `city x z` | Cambia de ciudad |
| `at x y z yaw pitch` | Mueve al jugador. Admite `c+N` y `~N` |
| `lot tipo dx dy dz yaw pitch` | Va a una parcela de ese tipo |
| `prop prefijo k dx dy dz yaw pitch` | Va a un objeto. Con `aero:`, a un vehículo |
| `tostation línea estación`, `drive ticks` | Va a una estación; conduce el tren |
| `tocable base\|top`, `spin` | Va al teleférico; velocidad de sus transportadores |
| `info`, `chunks`, `holes` | Mobs, tick y memoria; chunks que faltan; diferencias entre servidor y cliente |
| `linea MODELO k dx dy dz yaw pitch`, `vientos dx dy dz yaw pitch` | Junto a un apoyo de un tendido o a una torre con vientos |
| `mide n`, `cuadros n` | Coste de preparar los cables a la vista; milisegundos por cuadro |
| `usa atacar\|usar`, `vuela` | Pulsa esa tecla; vuelo creativo |
| `iris on\|off` | Enciende o apaga los shaders de Iris |

Tras un salto puede dejar secciones sin dibujar, también donde no hay ciudades. Es del arnés, no del mod: usa `redraw`.

También existen las tareas `runClient` y `runServer` de Gradle, declaradas en `build.gradle`.

## Probar con otros mods

Cada combinación va en su carpeta `run_<nombre>/`, que git ignora:

```bash
mkdir -p run_terralith/mods      # los tres obligatorios y los que se prueban
tools/run.sh /ruta/guion.txt "$PWD/run_terralith" 2500m
```

Antes de publicar conviene cubrir:

| Combinación | Por qué |
| --- | --- |
| Solo los obligatorios | Comprueba las alternativas vanilla |
| Terralith, Tectonic, Epic Terrain | Relieve muy distinto |
| ReTerraForged | Altura propia. En un servidor no actúa sin su datapack: expórtalo con `rtfpack` y ponlo en `world/datapacks` de un mundo nuevo |
| C2ME | Compila el cálculo del terreno. La 1.0.0 se quedaba en 0 % al crear el mundo |
| Aeronautics, Sable y los mods de los vehículos | Se usan por reflexión: compilar no garantiza nada |
| Legendary Survival Overhaul, Undead Revamped, Spore y TaCZ | Loot y mobs opcionales |

Guion mínimo para el terreno:

```
cmp
sitios 4 10
city 0 0
gen c c 6
todo 60
```

Hay que mirar el error medio de `cmp`, que `todo` diga `fallos {}`, que ninguna estructura salga con `EN CIUDAD` y que el log no tenga avisos de `[FallenCities]`.

Con un pack grande hace falta además un servidor NeoForge real. Los mods solo de cliente, como Sodium o Figura, tumban un servidor dedicado.

## Cómo añadir cosas

### Un edificio

Ejemplo: un `museum` de 32 × 32.

1. **Dibújalo** en `build/Civic.java` (o `Urban`, `Homes`, `Wrecks`) con un método `static Vox museum(Rand r, int w, int d, double decay)`. El frente va al norte (`z = 0`) y la capa `v.g` es el suelo. `Arch` y `Rooms` tienen fachadas, escaleras y muebles; `Civic.library` es un ejemplo corto.
2. **Regístralo en `build/Buildings.java`:**
   - `ALL`, la lista de tipos.
   - El `switch` de `make`. Si se olvida, sale un solar en ruinas **sin ningún aviso**.
   - `OPEN`, solo si no tiene techos que sostener.
   - `min`, si puede salir en carreteras.
3. **Dale un sitio en `plan/Pool.java`.** Las medidas, en múltiplos de 16:
   - Corriente: una entrada `own(tipo, ancho, fondo, peso, plantasMín, plantasMáx)` en los distritos que toquen.
   - Uno o pocos por ciudad: una fila en la tabla final, `{"museum", 32, 32, .1, .5, 1.}`. Son tipo, ancho, fondo, distancia mínima y máxima al centro (0 es el centro y 1 el borde) y cuántos en una metrópolis de radio 700.
4. **Pruébalo:**

   ```
   b museo.png museum 32 32 1 7 0.4 TEMPERATE -30 25
   b planta.png museum 32 32 1 7 0.4 TEMPERATE -30 60 4
   walk museum 32 32 1 20
   big
   lot colocado.png museum
   ```

Añadir un tipo cambia el reparto en los mundos nuevos y corta las ciudades a medio generar de los antiguos.

### Un tipo de lugar

- **Junto a la carretera** (gasolinera, campamento…): registra el edificio como arriba, con sus medidas en `Buildings.min`, y dale un tramo de probabilidad en `Road.dress`. Compruébalo con `road salida.png <tipo>`.
- **Sala interior**: añade un `case` en `Rooms.furnish` y usa el nombre en las listas de `Urban` (`OFFICE`, `FLAT`, `HOTEL`, `HOSPITAL`) o donde se llame a `furnish`. Un nombre desconocido deja la sala casi vacía, sin avisar.
- **Tienda**: una sala nueva y una entrada en `Urban.SHOPS` con sala, rótulo y color.
- **Distrito**: valor nuevo **al final** de `Pool.Zone`, y después:
  - su lista en el constructor de `Pool`;
  - su posición en `share`, que va por orden;
  - su fila en la tabla de distancias de los edificios enormes;
  - `City.zone`, que decide dónde aparece. Sin esto no sale nunca;
  - `City.fill` (proporción de huecos) y `City.inside` (patio verde o plaza), si no valen los valores normales.

  En los paquetes, el uso se llama igual que el distrito, en minúsculas.
- **Objeto de calle**: un `case` en `PropArt.make`, su margen en `PropArt.pad` si sobresale y la colocación en `City.segment` o `Road.dress`.

### Una construcción fuera de la ciudad

`plan/Farms` y `gen/FarmGen` son el ejemplo más corto.

1. **Plano**, en `plan/`: una clase con dos `Memo`, `spot` (elige el sitio) y otro que lo confirma con `clear`. El azar sale de la semilla del mundo y de la celda.
2. **Prioridad**: decidir su puesto en el [orden entre estructuras](arquitectura.md#orden-entre-estructuras) y consultar solo a las superiores. Las inferiores deben pasar a evitarla.
3. **`WorldPlan`**: un campo público para la clase nueva y, si no debe haber estructuras ajenas encima, una línea en `reserved`.
4. **Dibujo**, en `gen/`: un método `run` que solo escriba con `W`, llamado desde `Outskirts.run`.
5. **Edificios**, en `build/`, como `Vox` con el frente al norte. Terminan en `Finish.last`.
6. **Opciones** en `FCConfig`: separación y probabilidad, donde 0 significa ninguna.
7. **`/locate`** en `Events`, con sus textos en todos los archivos de `lang/`.
8. **Prueba** en `src/dev`: contar cuántas salen, medir el tiempo por chunk y sacar vistas.

### Una opción de configuración

1. Añadirla en `FCConfig`, en su sección, con comentario, valor normal y rango.
2. Documentarla en la tabla del [README](../README.md#configuración).
3. Si cambia el valor normal de una opción existente, los archivos ya creados conservan el antiguo. `FCConfig.loaded` es el sitio para actualizarlos: solo si siguen con el valor normal anterior, y subiendo `revision`.

### Una tabla de loot

**No edites los JSON a mano.** `tools/loot.py` borra y vuelve a crear `chests`, `tacz`, las etiquetas y los modificadores.

1. Añade una línea en `tools/loot.py`. Cada grupo es `(tiradas mínimas, máximas, 'objetos')`:

   ```python
   table('museum', (2, 4, 'paper*6@1-3 gold_nugget*4@2-6 clock*2'), (1, 1, '#relics*1 book*2! -*6'))
   ```

   | Forma | Significado |
   | --- | --- |
   | `objeto*peso@min-max` | Cantidad entre mínimo y máximo. Sin espacio de nombres es de Minecraft |
   | `#etiqueta*peso` | Uno al azar de la etiqueta |
   | `potion~healing*3` | Poción de ese tipo |
   | `objeto*peso!` | Encantado |
   | `-*peso` | Nada |

2. Los objetos de un mod opcional van en `TAGS`, nunca sueltos: un objeto inexistente invalida la tabla entera.
3. Para sumar armas de TaCZ, añade el nombre a `WHERE`.
4. Ejecuta `python3 tools/loot.py`.
5. Úsala: `rooms.loot(x, y, z, "museum")` en un edificio o `SewerGen.barrel` en el subsuelo. En los paquetes, el nombre va en la columna `botin` de las listas o en `LOOT` de `bake_dc.py`.
6. Compruébala con `loot`. Un nombre mal escrito deja el barril vacío.

### Un mob

- **En una lista existente**: añade `"mod:mob*peso"` a su valor normal en `FCConfig`. No hace falta comprobar si el mod está. Los archivos de configuración ya creados conservan la lista antigua.
- **Una lista nueva**: opción en `FCConfig`, valor en `Mobs.Kind`, su línea en `Mobs.table`, y después `rooms.spawner(x, y, z, Mobs.Kind.X)`.

Compruébalo con `mobs`. Los errantes salen de `caminantes` y, uno de cada diez, de `especiales`. El casco contra el sol solo se da a los que empiezan por `minecraft:zombie`.

### Un vehículo

No requiere código si sus mods están instalados.

1. Guarda el esquema `.nbt` **sin ensamblar** en `config/fallencities/vehicles/` de la carpeta de ejecución. No se gira: aparece con la orientación guardada, y su lado largo decide en qué calles cabe. Si `vehicles.json` dice hacia dónde mira (`morro`), sí se gira hacia la salida.
2. Ajústalo si hace falta en `vehicles.json` (peso, sentido de la marcha, altura, categoría y mods que exige). `tools/pack/vehicles.json` es la copia de referencia. Con `fijo` se dibuja con el terreno y no se monta; `quita` elimina del esquema los bloques indicados.
3. Arranca y busca en el log `vehículos ensamblables`. Si pone `descartado: falta …`, instala ese mod o añade un sustituto en `SUB`, en `Vehicles.java`. Con `"-"` la pieza se quita. Solo para piezas decorativas.
4. Pruébalo:

   ```
   aero pista
   aero pon
   wait 60
   aero monta
   wait 40
   aero info
   ```

   `sueltos` debe salir vacío, y `aero info` no debe mostrarlo volcado.
5. Condúcelo en el juego.

Añadir o quitar vehículos cambia el plano, así que conviene hacerlo antes de crear el mundo.

### Un paquete de edificios

| Origen | Herramienta |
| --- | --- |
| DeceasedCraft: carpeta de la instancia, `DCTweaks*.jar` o su contenido extraído | `python3 tools/pack/bake_dc.py <origen> <salida.zip o carpeta de Minecraft>` |
| Mapa de Bedrock | `python3 -I tools/pack/bake_bedrock.py <mapa/db> <lista.txt> <salida.zip>` |
| Mapa de Java anterior a 1.18 | `mapa abre` y `mapa saca` |
| Mapa de Java 1.18 o posterior, también más nuevo que 1.21.1 | `python -I tools/pack/bake_java.py laminas` y `saca` (numpy, scipy y pillow) |

1. **Lista**, con un edificio por línea: `nombre x0 z0 x1 z1 frente usos botin`.
   - `frente` es el lado de la entrada: `N`, `S`, `E` u `W`.
   - `usos` son distritos con peso, por ejemplo `shop:7,wild:3`. Valen `core`, `city`, `shop`, `home`, `ind`, `army`, `park` y `wild` (carretera).
   - `botin` es una tabla de loot.
   - En Java se puede añadir una zona que borrar: `x0,z0,x1,z1,y`. En Bedrock hace falta `suelo=Y` y son opcionales `techo=Y` y `mella=lado`.
   - `bake_java.py` admite `suelo=Y`, `techo=Y`, `sotano=N`, `borrar=x0,z0,x1,z1,y`, `arboles=no`, `tierra=no` y `lana=no` (cambia la lana de marcar por materiales de obra). La parcela mide lo mismo que el recorte (16 como mínimo).
   - Ejemplos: `tools/pack/meikarta.txt`, `mcza.txt`, `phobos.txt` y `bedrock.txt`.
2. **Repaso** con `mapa laminas` antes de recortar y con `arregla` después.
3. **Prueba**: copia el zip en `config/fallencities/packs/` de la carpeta de ejecución y usa `packs`, `cat` y `walk pack:<nombre> 16 16 1 3`.

Los que miden más de 48 bloques de lado solo salen en metrópolis. Entre los demás, el uso `park` solo cuenta en piezas de 16 × 16. El relleno de los pueblos descarta los de más de 24 bloques de alto.

Los bloques de otros mods se escriben con alternativas (`mod:bloque|minecraft:bloque`), que se eligen al cargar. Para DeceasedCraft las pone `tools/pack/subst.py`.

## Trampas conocidas

**Código**

- `B.s` devuelve aire si no existe ninguna alternativa. Solo avisa en el log: termina siempre con un bloque vanilla.
- Las lámparas de Create Deco nacen apagadas: hay que poner `lit=true`.
- Las alturas de calles y carreteras van en medios bloques. Dividir con `/` falla en alturas negativas: usa `Math.floorDiv`.
- Los carteles, barriles y spawners se guardan como datos (`v.tag`). Un `v.set` posterior en la misma celda los borra.
- Los paquetes, los vehículos y las listas de mobs se leen una vez por arranque.

**Configuración**

- Un archivo ya creado conserva sus valores aunque cambie el valor normal en el código. `FCConfig.loaded` actualiza una sola vez los que seguían siendo los normales de antes (`revision` dice cuándo). Al probar un cambio, borra la opción o el archivo.
- `[ciudades]`, los paquetes y los vehículos forman parte del plano. Cambiarlos en un mundo empezado corta lo que esté a medio generar.

**Otros mods**

- Sable 2.0.7 exige Sodium 0.8.14-beta.3 o posterior. Con Sodium 0.8.15 hacen falta TaCZ 1.2.0-hotfix2 y Flerovium 1.2.1.
- Con Sodium 0.8.15 no arranca la adaptación no oficial de TaCZ (1.1.8): lleva dentro una biblioteca que Sodium rechaza.
- El error `Found unused register callbacks` al arrancar viene de Create Deco. Si reaparece, sus clases han cambiado y `mixin/load` ya no se aplica.

**Repositorio**

- El código de la etiqueta `v1.0.0` **no compila**: el `.gitignore` de entonces dejó fuera el paquete `build` de Java. Por eso la regla actual es `/build/`, con la barra inicial.

## Publicar una versión

1. Cambia la versión en **los dos sitios**: `version` en `build.gradle` y `version` en `src/main/resources/META-INF/neoforge.mods.toml`.
2. Actualiza `CHANGELOG.md`, y si hace falta `README.md` y `MODS.md` (opciones, órdenes, requisitos). Di si hay que empezar un mundo nuevo.
3. Si tocaste `tools/loot.py`, ejecútalo y revisa los JSON.
4. Pasa las pruebas de [otros mods](#probar-con-otros-mods).
5. Compila con `incluido/` completa y revisa el jar:

   ```bash
   J=build/libs/FallenCities-1.21.1-<versión>.jar
   unzip -l "$J" | grep -E 'deceasedcraft|fallencities/dev/'   # no debe mostrar nada
   unzip -l "$J" | grep -E 'incluido/.*\.(nbt|zip)'            # todo debe figurar en CREDITOS.md
   ```

6. Revisa `git status`: que no entre nada de la sección siguiente ni falte ningún archivo.
7. Haz el commit y la etiqueta, y crea la release con el jar y las notas:

   ```bash
   git tag v<versión>
   git push && git push origin v<versión>
   gh release create v<versión> build/libs/FallenCities-1.21.1-<versión>.jar --title "Fallen Cities <versión>" --notes-file <notas.md>
   ```

8. Instálala en el servidor y en todos los clientes. Los archivos añadidos en `config/fallencities/` solo van en el servidor.

## Contenido de otros autores

| Contenido | Repositorio | Jar publicado |
| --- | --- | --- |
| Trenes, estación, vehículos y edificios de `CREDITOS.md` | No | Sí, con sus créditos |
| Edificios de DeceasedCraft | No | **No.** DCTweaks es «All rights reserved» |
| Mapas y modpacks de origen | No | No |
| Jars de otros mods | No | No |
| Herramientas, listas de coordenadas (`tools/pack/*.txt`) y `vehicles.json` | Sí | No hace falta |

- **Licencias.** La mayoría están sin confirmar: [CREDITOS.md](../CREDITOS.md) dice cuáles. No se inventan autores ni licencias.
- **Retirada.** Si un autor lo pide, su modelo se quita de `incluido/` y de `CREDITOS.md`, o se rehace desde cero, y se publica una versión nueva.
- **DeceasedCraft.** La tarea `jar` de `build.gradle` excluye `deceasedcraft.zip` aunque esté en `incluido/packs/`. Cada persona puede generarlo para su uso con `bake_dc.py`.
- **Archivos descargados.** No son de confianza. Los scripts que los leen se ejecutan con `python3 -I`.

`.gitignore` excluye `incluido/`, `run/`, `run_*/`, `.nbt`, `.zip`, `.schem` y `.litematic`.
