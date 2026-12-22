# Fallen Cities

Generador de ciudades abandonadas para Minecraft 1.21.1 (NeoForge). Ciudades grandes que empiezan en granjas y casas sueltas, siguen con barrios y tiendas y acaban en rascacielos en ruinas, unidas por carreteras largas que a veces se vuelven caminos de tierra o se cortan.

![Centro de una ciudad](docs/centro.jpg)

## Qué genera

- **Ciudades graduales.** Afueras, barrios, zona urbana y centro, con avenidas, calles, aceras, pasos de cebra, parques y solares. Cada una tiene nombre, tamaño y plano propios.
- **Unos 40 tipos de edificio y lugar**, con interiores amueblados: oficinas, bloques de pisos, hoteles, tiendas, casas, hospital, comisaría, escuela, iglesia, biblioteca, cine, centro comercial, fábricas, almacenes, central eléctrica, gasolineras, moteles, granjas... Unos enteros, otros quemados, cortados, inclinados o caídos sobre la calle.
- **Metro** con estaciones, andenes y vías de Create. La primera estación de cada línea conserva un **tren que funciona de verdad**; los demás son restos.
- **Alcantarillas** bajo las calles, con bocas de acceso.
- **Carreteras entre ciudades** con puentes y túneles solo donde hacen falta, coches abandonados, controles militares, gasolineras, moteles y aviones estrellados.
- **Teleféricos de Create** desde la ciudad hasta la montaña más cercana. Se viaja colgándose del cable con una llave inglesa.
- **Naturaleza** que invade calles, fachadas y azoteas según el bioma: selva, bosque, desierto o nieve.
- **Loot en barriles** con 31 tablas distintas según el lugar, y spawners de zombies.
- Dentro de las ciudades no aparecen aldeas ni otras estructuras.

![Barrio de las afueras](docs/barrio.jpg)

| Interior del tren que funciona | Mirador del teleférico |
| --- | --- |
| ![Tren](docs/tren.jpg) | ![Teleférico](docs/teleferico.jpg) |

Las dos primeras imágenes son del visor de `src/dev`; las otras, del juego.

## Requisitos

| Mod | Versión |
| --- | --- |
| Minecraft / NeoForge | 1.21.1 / 21.1.209 o posterior |
| [Create](https://modrinth.com/mod/create) | 6.0.7 o posterior |
| [Create Deco](https://modrinth.com/mod/create-deco) | 2.1 o posterior |
| [Another Furniture](https://modrinth.com/mod/another-furniture) | 4.0 o posterior |

Va instalado en el servidor y en los clientes.

### Mods opcionales

Si están, el mod los aprovecha; si faltan, usa bloques y objetos vanilla.

- **Legendary Survival Overhaul**: vendas, botiquines, morfina, cantimploras y plantas medicinales en el loot.
- **Undead Revamped** y **Fungal Infection: Spore**: zombies especiales en spawners y calles.
- **TaCZ**: armas y munición en comisarías, armerías y puestos militares.
- **Farmer's Delight**, **Immersive Engineering**, **Sophisticated Backpacks**: comida, piezas y mochilas.
- **EmbellishCraft**: decoración.

## Terreno

La ciudad pregunta la altura al generador del mundo, elige el sitio más llano y seco de cada zona y sigue sus pendientes. Las manzanas que caen sobre una montaña o un lago se dejan naturales, y las avenidas las cruzan con túneles o puentes.

Probado con el terreno vanilla, Terralith, Tectonic, Epic Terrain y ReTerraForged. Con ReTerraForged la ciudad se planea sobre el terreno sin erosionar, porque simular la erosión solo para decidir dónde va cada calle bloquearía el servidor; la diferencia es de unos 2 bloques de media y se corrige con taludes.

### Rendimiento

En un equipo de 4 hilos, construir la ciudad añade de 9 a 22 ms por chunk en el centro y de 1 a 4 en las afueras. La generación completa, con el terreno, tardó de 40 a 290 ms por chunk según el mod de terreno. Planear una ciudad entera cuesta alrededor de 0,1 s y se hace una sola vez.

Solo afecta a los chunks nuevos.

### Arranque con Create Deco

Create Deco 2.1.3 no pide cargarse después de Create y a veces el juego se cierra al arrancar con `Found unused register callbacks`, con o sin este mod. Fallen Cities lo evita haciendo que Create Deco espere a Create.

## Órdenes

Requieren permisos de operador.

| Orden | Qué hace |
| --- | --- |
| `/fallencities locate` | Busca la ciudad más cercana |
| `/fallencities tp` | Lleva a la entrada de esa ciudad |
| `/fallencities info` | Datos de la ciudad actual: edificios, estaciones de metro y tiempo de generación |

## Configuración

`config/fallencities-common.toml`: distancia entre ciudades, tamaño, carreteras, destrucción, vegetación, cantidad de loot y de spawners, trenes, zombies que deambulan y qué mobs aparecen en cada sitio.

La distancia y el tamaño deciden dónde cae cada ciudad: conviene fijarlos antes de crear el mundo.

## Compilar

```bash
./gradlew build
```

El jar queda en `build/libs/`. Las tablas de loot se generan con `python3 tools/loot.py`.

En `src/dev` hay un visor que dibuja edificios y ciudades a PNG sin abrir el juego (`tools/run.sh`). No entra en el jar.

## Créditos

De kemonogoat y Alined-henaid. Inspirado en The Lost Cities y en el modpack DeceasedCraft; los edificios son originales.

Licencia Apache 2.0.
