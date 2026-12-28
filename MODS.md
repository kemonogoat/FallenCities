# Lista de mods

Mods para jugar con todo el contenido de Fallen Cities 2.11.0, solo o en un servidor. Son versiones para Minecraft 1.21.1 con **NeoForge 21.1.265**. En servidor también arranca y genera con NeoForge 21.1.268 y Create Deco 2.2.0, que exige esa versión.

**Dónde va cada uno:** los de las tablas 1 a 4 van en el servidor y en todos los jugadores, con la misma versión. Los de la tabla 5 van solo en los jugadores.

## 1. Obligatorios

Sin ellos el juego no arranca.

| Mod | Versión |
| --- | --- |
| Fallen Cities | 2.11.0 |
| [Create](https://modrinth.com/mod/create) | 6.0.10 |
| [Create Deco](https://modrinth.com/mod/create-deco) | 2.1.3 |
| [Another Furniture](https://modrinth.com/mod/another-furniture) | 4.0.3 |

## 2. Vehículos (obligatorios)

Los cinco primeros son **obligatorios**: sin ellos el juego no arranca. Van aparte, no dentro del jar.

| Mod | Versión | Para qué |
| --- | --- | --- |
| [Create Aeronautics](https://modrinth.com/mod/create-aeronautics) | 1.3.3 | Motores, dirección y ruedas (incluye Simulated y Offroad) |
| [Sable](https://modrinth.com/mod/sable) | 2.0.7 | Física |
| [Create: Copycats+](https://modrinth.com/mod/copycats) | 3.0.11 | Carrocería |
| [Create: Connected](https://modrinth.com/mod/create-connected) | 1.3.4 | Transmisión del camión y del avión |
| [Create: Diesel Generators](https://modrinth.com/mod/create-diesel-generators) | 1.3.16 | Motor del avión; sus depósitos se llenan con cubetas |

Los vehículos vienen dentro del mod. Los esquemas `.nbt` de `config/fallencities/vehicles/` son opcionales, solo hacen falta en el servidor y tienen preferencia.

### Trenes y estación

Opcionales. Sin ellos, el metro usa los vagones propios del mod y la estación de superficie es más sencilla.

| Mod | Versión | Para qué |
| --- | --- | --- |
| [Steam 'n' Rails](https://modrinth.com/mod/create-steam-n-rails-1.21.1) | 0.3.0-beta.2 | Bogies y chapa de los trenes. A la 0.2.1 le faltan piezas |
| Create: Copycats+ | el de arriba | Carrocería de los trenes y estación de cuatro andenes |
| [Railways Untold](https://modrinth.com/project/R7r9n6Wu) | 1.2.2 | Red de trenes en el campo. No se une con sus estaciones, que tienen línea propia |

Los trenes y la estación también vienen dentro del mod. Para cambiarlos, `config/fallencities/trains/` y `config/fallencities/stations/`, solo en el servidor.

### Energía y vehículos de Immersive Vehicles

También **obligatorios**.

| Mod | Versión | Para qué |
| --- | --- | --- |
| [Create Nuclear](https://modrinth.com/mod/createnuclear) | 2.0.2 | Reactores de las centrales nucleares |
| [Create: Power Grid](https://modrinth.com/mod/power-grid) | 0.6.2 | Subestaciones y equipos eléctricos |
| [Architectury API](https://modrinth.com/mod/architectury-api) | 13.0.12 | La pide Power Grid |
| [Immersive Vehicles](https://modrinth.com/mod/immersive-vehicles) | 25.0.0 | Coches, camiones, aviones y helicópteros |
| [Paquete oficial](https://modrinth.com/mod/immersive-vehicles-official-content-pack) | V30 | Vehículos y objetos de calle |
| [Paquete de automóviles](https://modrinth.com/mod/immersive-vehicles-official-automobile-pack) | V4 | Más coches |

## 3. Zombies, supervivencia y armas

Opcionales. Aportan zombies especiales y botín.

| Mod | Versión | Para qué |
| --- | --- | --- |
| [Legendary Survival Overhaul](https://modrinth.com/mod/legendary-survival-overhaul) | 2.4.7.2 | Sed, temperatura, vendas, botiquines y morfina |
| [The Undead Revamped](https://modrinth.com/mod/the-undead-revamped) | 1.8f | Zombies especiales |
| [Fungal Infection: Spore](https://modrinth.com/mod/fungal-infectionspore) | 2.2.0j | Infectados |
| [GeckoLib](https://modrinth.com/mod/geckolib) | 4.9.3 | Lo pide The Undead Revamped |
| [TaCZ](https://modrinth.com/mod/timeless-and-classics-zero) | 1.2.0-hotfix2 | Armas y munición. El oficial, no la adaptación 1.1.8 |
| [TaCZ NPCs](https://modrinth.com/mod/tacz-npcs) | 2.1.0 | Supervivientes con armas de fuego. Pide TaCZ; Fallen Cities lo adapta al oficial |
| [Player Animator](https://modrinth.com/mod/playeranimator) | 2.0.4 | Posturas y recarga de jugadores y NPC con armas de TaCZ |

## 4. Generación del mundo

Opcionales. Hay que ponerlos antes de crear el mundo.

| Mod | Versión | Qué hace Fallen Cities con él |
| --- | --- | --- |
| Dynamic Waters | 15.0.1 | Pasa sus ríos bajo puentes |
| Luki's Grand Capitals | 1.1.3 | Deja sus aldeas solo donde caben enteras fuera de ciudades y carreteras |

Terralith, Tectonic, Epic Terrain y ReTerraForged: ver [Terreno](README.md#terreno).

## 5. Complementos de los mismos autores

Opcionales.

| Mod | Versión | Para qué |
| --- | --- | --- |
| QoL & Skills | 2.16.0 | Interfaz, habilidades y segunda armadura; adapta la sed y la temperatura |
| Hordes Unleashed | 2.8.1 | Hordas |
| [Curios API](https://modrinth.com/mod/curios) | 9.5.1 | Casillas de accesorios para la linterna y el respirador de QoL & Skills |

## 6. Solo en los jugadores

Opcionales. **No van en el servidor:** con Sodium no arranca.

| Mod | Versión | Para qué |
| --- | --- | --- |
| [Sodium](https://modrinth.com/mod/sodium) | 0.8.15 | Rendimiento. Sable no admite versiones anteriores a la 0.8.14-beta.3 |
| [Flerovium](https://modrinth.com/mod/flerovium) | 1.2.1 | Rendimiento. La 1.2.0 cierra el juego con este Sodium |

## Archivos del servidor

- `config/fallencities/packs/` (edificios importados) y `config/fallencities/vehicles/` (vehículos): solo en el servidor y **antes de crear el mundo**.
- Son de otros autores: no se pueden publicar ni repartir sin permiso de sus autores.
- `config/fallencities-common.toml`: cuenta la del servidor. Con `vehiculos_proporcion` se decide con qué probabilidad hay un vehículo utilizable en cada sitio previsto: calles, bases militares, aeropuertos y puertos (0.05 de serie, 5 de cada 100).
