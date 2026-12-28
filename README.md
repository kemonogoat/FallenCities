# Fallen Cities

Generador de ciudades abandonadas para Minecraft 1.21.1 (NeoForge). Crea metrópolis en ruinas, con rascacielos, metro y barrios, y pueblos pequeños, unidos por carreteras largas que a veces se vuelven caminos de tierra o se cortan.

![Avenida del centro de una metrópolis](docs/centro.jpg)

## Qué genera

- **Metrópolis.** De 520 a 800 bloques de radio: un centro con varios rascacielos de más de 130 bloques, zona de oficinas y pisos, calles comerciales, barrios de casas, un sector industrial y una autopista elevada con tramos caídos.
- **Pueblos.** De 120 a 220 bloques de radio, con casas, tiendas y edificios bajos. No tienen metro ni rascacielos.
- **Calles llanas.** La ciudad sigue el relieve general, no cada loma. Las pocas cuestas suben con medias losas y las curvas mantienen el ancho.
- **Cerca de 40 tipos de edificio y lugar** propios, con interiores amueblados: oficinas, pisos, hoteles, tiendas, casas, hospital, comisaría, escuela, iglesia, biblioteca, cine, centro comercial, fábricas, gasolineras, moteles, granjas... Unos enteros, otros quemados, cortados, inclinados o caídos.
- **Metro** en las metrópolis: líneas largas con curvas, estaciones con vestíbulo, bocas con techo en las aceras, túneles derrumbados y vías de Create. Cada línea conserva un **tren que funciona**; los demás son restos.
- **Estaciones de tren** en el borde de las metrópolis, unidas de dos en dos por vía propia, con un tren en una de las dos puntas ([más abajo](#trenes)). Los pasos a nivel tienen semáforos, aspas y barreras.
- **Alcantarillas** bajo las calles, con bocas de acceso.
- **Carreteras entre ciudades** con puentes y túneles donde hacen falta, coches abandonados, controles militares, gasolineras, moteles y aviones estrellados.
- **Tendido eléctrico** junto a carreteras y vías, con torres oxidadas, partidas o caídas.
- **Torres de comunicación** en lugares remotos y en las ciudades, y antenas en las azoteas.
- **Casas de campo** aisladas, con buen botín, y **trenes abandonados** en mitad de la nada.
- **Centrales nucleares** cerca de algunas metrópolis, unidas a las ciudades por líneas de alta tensión.
- **Minas a cielo abierto** en las afueras de los pueblos, de 80 a 300 bloques de radio, con vetas a la vista, galerías, trampas de TNT (placas, cables, barriles y vetas) e infectados o gente armada, según la mina.
- **Minas gigantes** en lugar de las de Minecraft, con un pueblo minero abandonado en la entrada: del viejo oeste y con mucho oro en desiertos y badlands; de madera, troncos o selva en los demás sitios. Se entra por una ladera, por un pozo en llano o por la pared de una mina a cielo abierto. Dentro hay tres niveles de galerías anchas con vías y vagonetas, pozos con escalera, comedor, barracones, sala de máquinas, derrumbes, zonas inundadas, menas a la vista y, si el terreno lo permite, una segunda salida por una gruta.
- **Tuberías larguísimas**, poco frecuentes, entre refinerías, depuradoras y centrales nucleares: sobre pilotes, por galerías en los montes, con estaciones de bombeo y tramos reventados.
- **Pozos sin fondo:** un tubo de 20 bloques de radio con una rampa en espiral que atraviesa la roca madre hasta el vacío.
- **Prípiat y la central de Chernóbil:** una metrópolis muy rara, abandonada entera y radiactiva, con sus edificios y su central.
- **Cráter nuclear:** muy de vez en cuando, una metrópolis con el centro arrasado por una bomba.
- **Grietas gigantes** que cruzan algunas ciudades casi de lado a lado: unas dan al vacío y otras a un río de lava.
- **Ciudades según el clima:** en el desierto, con arena acumulada en calles, casas y azoteas; en la nieve, con montículos, picos de hielo y estacas.
- **La ciudad desconocida:** edificios grandes y pequeños que flotan, sujetos con cadenas enormes al suelo o a otros edificios.
- **Ciudades subterráneas** de hasta 480 bloques de lado, en cavernas que empiezan casi en la roca madre, con edificios en pie, inclinados y caídos. Unas están cubiertas de sculk, casi siempre con una ciudad antigua en medio, y otras llenas de lava.
- **Backrooms:** un laberinto de salas amarillas enterrado, sin entrada, sin nada en la superficie y sin mobs. Solo se llega picando.
- **Ciudades infectadas:** el sculk cubre calles y fachadas de algunas ciudades desconocidas.
- **Otros lugares bajo tierra:** mina de sal con su capilla, cueva de cristales gigantes, cisterna de columnas y una ciudad excavada en la roca.
- **Refugios secretos** en laderas apartadas.
- **Mar:** bases submarinas, unas enteras y otras en ruinas, sobre una excavación con lava; plataformas petrolíferas y la Estatua de la Libertad.
- **Costa e islas:** ciudades costeras largas y llanas, con playa y un puerto de dársena ancha donde un superpetrolero descarga en su refinería; islas griegas de casas blancas y cúpulas azules, con montañas y unidas por puentes; y puentes colgantes rojos entre dos ciudades vecinas, unos enteros y envejecidos y otros rotos.
- **Recintos grandes en el campo:** parque de diversiones, aeropuertos, bases militares, estación de lanzamiento de cohetes, depuradora, desguace, áreas de servicio, observatorio y coliseo.
- **Ciudad de cabeza:** un trozo de ciudad que cuelga boca abajo del cielo sobre el hoyo del que se arrancó. Se sube por una torre rota.
- **Cuevas a elegir** al crear el mundo: subsuelo macizo con muy pocas cuevas, largas y estrechas, y cavernas de cristal gigantescas con lagos de lava ([`[cuevas]`](#configuración)).
- **Carreteras submarinas:** algunas cruzan el agua honda por dentro de un tubo de cristal, sin luz.
- **Ciudades invadidas** por raíces enormes, con árboles gigantes que salen de los edificios.
- **Antenas y energía:** antena gigante a la que se sube, radar ruso Duga, campos de antenas y de paneles solares, parque eólico con aspas de Create que giran y un molino gigante dentro de una montaña.
- **Vehículos de Immersive Vehicles** abandonados en calles, gasolineras, desguaces, aeropuertos, bases y puertos, y sus señales y semáforos. Aparecen al acercarse a 128 bloques.
- **Subestaciones eléctricas** abandonadas en las zonas industriales y junto a las carreteras, con piezas de Power Grid.
- **Accesos y alta tensión:** las estructuras grandes se unen por carretera y por cable con la ciudad o carretera más cercana. Algunas torres han caído.
- **Cable colgante** de adorno entre dos conectores, que también se puede fabricar: se mueve con el viento y cae al cortarlo.
- **Teleféricos de Create** hasta la montaña más cercana, si hay una. Se viaja colgándose del cable con una llave inglesa.
- **Vehículos de Create Aeronautics** ya ensamblados y con alguna avería, si están sus mods ([más abajo](#vehículos)).
- **Naturaleza** que invade calles, fachadas y azoteas según el bioma.
- **Loot en barriles** con 42 tablas distintas según el lugar, y spawners de zombies.

Dentro de las ciudades no aparecen aldeas ni otras estructuras.

![Barrio de las afueras](docs/barrio.jpg)

| Rascacielos y calles | Puente entre ciudades |
| --- | --- |
| ![Rascacielos](docs/rascacielos.jpg) | ![Puente](docs/puente.jpg) |
| **Camino de tierra con un campamento** | **Interior del tren que funciona** |
| ![Camino](docs/camino.jpg) | ![Tren](docs/tren.jpg) |
| **Torre de comunicación** | **Túnel de metro derrumbado** |
| ![Torre](docs/torre.jpg) | ![Túnel](docs/tunel.jpg) |

Las ciudades de las imágenes solo usan los edificios incluidos en el mod. Todas salen del visor de `src/dev`, salvo la del tren, que es del juego y de la versión 1.0. La del barrio también es de la 1.0.

## Requisitos

| Mod | Versión |
| --- | --- |
| Minecraft / NeoForge | 1.21.1 / 21.1.209 o posterior |
| [Create](https://modrinth.com/mod/create) | 6.0.7 o posterior (serie 6.0) |
| [Create Deco](https://modrinth.com/mod/create-deco) | 2.1 o posterior |
| [Another Furniture](https://modrinth.com/mod/another-furniture) | 4.0 o posterior |
| [Create Aeronautics](https://modrinth.com/mod/create-aeronautics) | 1.3.3 o posterior |
| [Sable](https://modrinth.com/mod/sable) | 2.0.7 o posterior |
| [Create: Copycats+](https://modrinth.com/mod/copycats) | 3.0 o posterior |
| [Create: Connected](https://modrinth.com/mod/create-connected) | 1.3 o posterior |
| [Create: Diesel Generators](https://modrinth.com/mod/create-diesel-generators) | 1.3.16 o posterior |
| [Create Nuclear](https://modrinth.com/mod/createnuclear) | 2.0.2 o posterior |
| [Create: Power Grid](https://modrinth.com/mod/power-grid) y [Architectury API](https://modrinth.com/mod/architectury-api), que la pide | 0.6.2 o posterior / 13.0 |
| [Immersive Vehicles](https://modrinth.com/mod/immersive-vehicles) | 23 o posterior |
| Sus paquetes [oficial](https://modrinth.com/mod/immersive-vehicles-official-content-pack) y de [automóviles](https://modrinth.com/mod/immersive-vehicles-official-automobile-pack) | V29 / V4 o posterior |

Create Aeronautics 1.3.3 pide además NeoForge 21.1.247 y Create 6.0.10.

Va instalado en el servidor y en los clientes.

La lista completa, con versiones y qué va en el servidor, está en [MODS.md](MODS.md).

### Mods opcionales

Si están, el mod los aprovecha; si faltan, usa bloques y objetos vanilla.

- **Create Aeronautics** y sus complementos: vehículos utilizables.
- **Steam 'n' Rails** y **Create: Copycats+**: trenes y estación a partir de esquemas.
- **Legendary Survival Overhaul**: vendas, botiquines, morfina, cantimploras y plantas medicinales en el loot.
- **Undead Revamped** y **Fungal Infection: Spore**: zombies especiales en spawners y calles.
- **TaCZ**: armas y munición en comisarías, armerías y puestos militares.
- **TaCZ NPCs**: supervivientes armados. Fallen Cities lo adapta al TaCZ oficial; no uses la adaptación no oficial (1.1.8), que no arranca con Sodium 0.8.15.
- **Farmer's Delight**, **Immersive Engineering**, **Sophisticated Backpacks**: comida, piezas y mochilas.
- **EmbellishCraft**: decoración.

## Actualizar

**Empieza un mundo nuevo**, también si vienes de la 2.1. La 2.2 separa más las ciudades y cambia su trazado, así que las ciudades a medio generar quedarían cortadas.

Desde la 1.x, en `fallencities-common.toml` cambian de nombre la separación y los radios. Las opciones nuevas se añaden solas con su valor normal, y las que conservan el nombre mantienen el valor que tuvieras.

## Configuración

`config/fallencities-common.toml`. En multijugador cuenta la del servidor.

| Opción | Normal | Rango | Qué hace |
| --- | --- | --- | --- |
| **`[ciudades]`** | | | |
| `separacion` | 6500 | 1200 – 12000 | Bloques entre ciudades vecinas, de media |
| `probabilidad` | 0.9 | 0 – 1 | Probabilidad de ciudad en cada zona con terreno apto |
| `metropolis` | 0.6 | 0 – 1 | Qué parte de las ciudades intenta ser metrópolis; el resto son pueblos |
| `metropolis_radio_min` | 520 | 300 – 1000 | Radio mínimo de las metrópolis, con los suburbios |
| `metropolis_radio_max` | 800 | 300 – 1200 | Radio máximo de las metrópolis |
| `pueblo_radio_min` | 120 | 90 – 300 | Radio mínimo de los pueblos |
| `pueblo_radio_max` | 220 | 90 – 300 | Radio máximo de los pueblos |
| `carreteras` | true | | Carreteras largas entre ciudades |
| `estructuras_permitidas` | `minecraft:stronghold` | | Estructuras que sí pueden generarse bajo una ciudad |
| **`[afueras]`** | | | |
| `tendido_electrico` | true | | Tendido eléctrico abandonado junto a las carreteras y las vías |
| `torres_separacion` | 2000 | 400 – 12000 | Bloques entre torres de comunicación vecinas, de media |
| `nucleares_probabilidad` | 0.45 | 0 – 1 | Parte de las metrópolis que buscan sitio para una central nuclear. Sin un llano cerca no hay central |
| `radiacion` | true | | Efectos de las zonas contaminadas: centrales, Prípiat y cráteres |
| `torres_probabilidad` | 0.75 | 0 – 1 | Probabilidad de torre en cada zona con terreno apto. 0 = ninguna |
| `casas_separacion` | 1600 | 300 – 12000 | Bloques entre casas de campo, de media |
| `casas_probabilidad` | 0.8 | 0 – 1 | Probabilidad de casa de campo en cada zona con terreno apto |
| `trenes_perdidos_separacion` | 2600 | 600 – 12000 | Bloques entre trenes abandonados en el campo, de media |
| `trenes_perdidos_probabilidad` | 0.7 | 0 – 1 | Probabilidad de tren abandonado en cada zona con terreno apto |
| `minas_probabilidad` | 0.8 | 0 – 1 | Parte de los pueblos que buscan sitio para una mina |
| `minas_trampas` | 1.0 | 0 – 3 | Cantidad de trampas de TNT en las minas. 0 = ninguna |
| `refugios_separacion` | 5600 | 1000 – 20000 | Bloques entre refugios secretos, de media |
| `refugios_probabilidad` | 0.7 | 0 – 1 | Probabilidad de refugio en cada zona con una ladera apta |
| `galerias_separacion` | 1100 | 700 – 20000 | Bloques entre minas gigantes (media) |
| `galerias_probabilidad` | 0.85 | 0 – 1 | Probabilidad de mina en cada celda con sitio apto. Las de oro (desierto y badlands) y las de una mina a cielo abierto no se sortean |
| `galerias_vagonetas` | 40 | 0 – 120 | Vagonetas en cada mina, como mucho |
| `tuberias_probabilidad` | 0.7 | 0 – 1 | Probabilidad de que una refinería, depuradora o central nuclear saque una tubería hacia otra |
| `tuberias_largo` | 5000 | 600 – 12000 | Distancia máxima, en bloques, entre las dos plantas |
| **`[cuevas]`** | | | Elegir antes de crear el mundo |
| `pocas_cuevas` | false | | Quita las cuevas de Minecraft y deja unas pocas, largas y estrechas. Las menas siguen |
| `cavernas_de_cristal` | false | | Cavernas gigantescas de cristal en lo hondo, en lugar de las cuevas de cristales |
| **`[aspecto]`** | | | |
| `destruccion` | 1.0 | 0 – 2 | 0 = casi intacta, 2 = arrasada |
| `vegetacion` | 1.0 | 0 – 2 | Cuánta vegetación invade la ciudad |
| `ciudades_invadidas` | 0.16 | 0 – 1 | Parte de las ciudades cubiertas por raíces y árboles gigantes. 0 = ninguna |
| **`[contenido]`** | | | |
| `loot` | 1.0 | 0 – 3 | Cantidad de barriles con loot. Por encima de 1 solo hay más en los edificios importados |
| `spawners` | 1.0 | 0 – 3 | Parte de los spawners de zombies que se ponen. Por encima de 1 apenas cambia |
| `vehiculos` | true | | Vehículos de Create Aeronautics ya ensamblados |
| `vehiculos_proporcion` | 0.05 | 0 – 1 | Parte de los coches de la calle y de las plazas de bases, aeropuertos y puertos que son vehículos utilizables |
| `vehiculos_iv` | 1.0 | 0 – 3 | Cantidad de vehículos abandonados de Immersive Vehicles. 0 = ninguno |
| `senales_iv` | 1.0 | 0 – 3 | Cantidad de señales, semáforos y objetos de Immersive Vehicles. 0 = ninguno |
| `trenes` | true | | Monta los trenes que funcionan al acercarse un jugador |
| `molinos` | true | | Pone a girar los molinos y aerogeneradores enteros al acercarse un jugador |
| `vagabundos` | 16 | 0 – 40 | Zombies que deambulan cerca de cada jugador en la ciudad, también de día |
| `fauna_nevada` | 6 | 0 – 40 | Cabras y zorros árticos que puede haber cerca de un jugador en las ciudades nevadas. 0 = ninguno |

En `[mobs]` se elige qué aparece en cada sitio (`caminantes`, `especiales`, `alcantarillas` y `laboratorios`), con el formato `"mod:mob*peso"`. Los mobs de mods ausentes se ignoran.

Si el terreno es difícil, una metrópolis puede salir más pequeña que el mínimo o quedarse en pueblo. Si todo es montaña o mar, no hay ciudad.

Los cambios solo afectan a chunks nuevos. Las secciones `[ciudades]` y `[cuevas]` conviene fijarlas antes de crear el mundo: cambiarlas después mueve las ciudades y corta lo que esté a medio generar.

### Estructuras

Cada tipo tiene su apartado `[estructuras.<clave>]`:

| Opción | Normal | Efecto |
| --- | --- | --- |
| `activa` | true | Con `false` no se genera |
| `mobs` | vacío | Mobs de sus spawners, como `"mod:mob*peso"`. Vacío usa los de `[mobs]` |
| `separacion` | según el tipo | Bloques entre una y otra, de media. Solo en las marcadas con * |
| `probabilidad` | según el tipo | Probabilidad en cada zona con sitio. Solo en las marcadas con * |

Claves: `town`, `metropolis`, `metro`, `stadium`, `mall`, `eiffel`, `crater`, `survivor_base`, `nuclear`, `pripyat`, `airport`*, `military`*, `harbor`*, `liberty`*, `oil_rig`*, `launch`*, `seabase`*, `coliseum`*, `observatory`*, `antenna`*, `solar`*, `dish`*, `duga`*, `windfarm`*, `mountain_mill`*, `refinery`, `truckstop`*, `junkyard`*, `waterworks`*, `abyss`*, `greek_isles`*, `golden_gate`*, `theme_park`*, `salt_mine`*, `crystal_cave`*, `cistern`*, `derinkuyu`*, `undercity`*, `backrooms`*, `inverted_city`*, `tokyo3`, `rift`, `unknown_city`, `mineshaft`, `pipeline`, `mine`, `bunker`, `survivor_camp`*, `tower`, `lost_train` y `farm`.

```toml
[estructuras.nuclear]
activa = true
mobs = ["minecraft:husk*3", "minecraft:zombie"]
```

### Supervivientes

Campamentos aislados en el campo y, en algunas metrópolis, un grupo grande que ocupa un edificio entero. Se distinguen por el color de la ropa y del nombre: verde pasivos, amarillo neutrales, rojo hostiles. Con TaCZ y TaCZ NPCs llevan armas de fuego; sin ellos son aldeanos, comerciantes y saqueadores.

| Opción de `[supervivientes]` | Normal | Efecto |
| --- | --- | --- |
| `pasivos` | 0.4 | Proporción de grupos que nunca atacan a un jugador |
| `neutrales` | 0.3 | Proporción de grupos que responden todos si se ataca a uno |
| `hostiles` | 0.3 | Proporción de grupos que atacan al ver a un jugador |
| `base_probabilidad` | 0.5 | Parte de las metrópolis con un edificio ocupado; nunca más de uno |
| `azoteas` | 6 | Campamentos hostiles por metrópolis, en las azoteas más altas con sitio; 0 = ninguno |
| `minas_ocupadas` | 0.5 | Parte de las minas tomadas por gente armada en vez de infectados |
| `mobs` | `tacznpcs:npc` | Mobs de los tres bandos, si su mod está |
| `mobs_pasivos` | aldeano y comerciante | Pasivos cuando no está ninguno de `mobs` |
| `mobs_armados` | saqueador | Neutrales y hostiles cuando no está ninguno de `mobs` |

## Órdenes

Amplían el `/locate` de Minecraft y piden los mismos permisos (trucos activados u operador).

| Orden | Qué hace |
| --- | --- |
| `/locate fallencities:towns` | Busca el pueblo más cercano |
| `/locate fallencities:tokyo3` | Busca Tokio-3. Solo hay una por mundo |
| `/locate fallencities:metropolis` | Busca la metrópolis más cercana |
| `/locate fallencities:towers` | Busca la torre de comunicación más cercana, lejos de las ciudades |
| `/locate fallencities:farms` | Busca la casa de campo más cercana |
| `/locate fallencities:crater` | Busca la metrópolis con cráter nuclear más cercana |
| `/locate fallencities:mines` | Busca la mina a cielo abierto más cercana |
| `/locate fallencities:mineshaft` | Busca la mina gigante más cercana |
| `/locate fallencities:nuclear` | Busca la central nuclear más cercana |
| `/locate fallencities:bunkers` | Busca el refugio secreto más cercano |
| `/locate fallencities:pripyat` o `chernobyl` | Busca la ciudad de Prípiat o su central más cercanas |
| `/locate fallencities:stadium`, `mall` o `eiffel` | Busca el estadio, el centro comercial o la Torre Eiffel más cercanos |
| `/locate fallencities:airport` | Busca el aeropuerto más cercano |
| `/locate fallencities:military` | Busca la base militar más cercana |
| `/locate fallencities:harbor` | Busca la ciudad costera con puerto más cercana |
| `/locate fallencities:liberty` | Busca la Estatua de la Libertad más cercana. Puede tardar medio minuto |
| `/locate fallencities:abyss` | Busca el pozo sin fondo más cercano |
| `/locate fallencities:oil_rig` | Busca la plataforma petrolífera más cercana |
| `/locate fallencities:launch` | Busca la estación de lanzamiento de cohetes más cercana |
| `/locate fallencities:seabase` | Busca la base submarina más cercana. Se llega a la boya de la superficie |
| `/locate fallencities:coliseum` | Busca el coliseo más cercano. Solo hay en desiertos, suele estar lejos y puede tardar medio minuto |
| `/locate fallencities:observatory` | Busca el observatorio más cercano |
| `/locate fallencities:antenna` | Busca el campo de antenas gigantes más cercano |
| `/locate fallencities:solar` | Busca el campo de paneles solares más cercano |
| `/locate fallencities:dish` | Busca la antena gigante más cercana |
| `/locate fallencities:duga` | Busca el radar ruso (Duga) más cercano |
| `/locate fallencities:windfarm` | Busca el parque eólico más cercano |
| `/locate fallencities:mountain_mill` | Busca el molino dentro de la montaña más cercano |
| `/locate fallencities:refinery` | Busca la refinería más cercana (siempre junto a un puerto) |
| `/locate fallencities:truckstop` | Busca el área de servicio más cercana |
| `/locate fallencities:junkyard` | Busca el desguace más cercano |
| `/locate fallencities:waterworks` | Busca la depuradora más cercana |
| `/locate fallencities:greek_isles` | Busca las islas griegas más cercanas |
| `/locate fallencities:golden_gate` | Busca el puente colgante rojo más cercano |
| `/locate fallencities:theme_park` | Busca el parque de diversiones más cercano |
| `/locate fallencities:salt_mine`, `crystal_cave`, `cistern` o `derinkuyu` | Busca la mina de sal, la cueva de cristales, la cisterna o la ciudad excavada más cercanas. Se llega a la entrada |
| `/locate fallencities:undercity` | Busca la ciudad subterránea más cercana. Se llega a la entrada |
| `/locate fallencities:backrooms` | Busca las backrooms más cercanas. Se llega dentro: no tienen salida |
| `/locate fallencities:infected_city` | Busca la ciudad infectada de sculk más cercana |
| `/locate fallencities:rift` | Busca la ciudad con una grieta gigante más cercana |
| `/locate fallencities:overgrown` | Busca la ciudad invadida por raíces y árboles gigantes más cercana |
| `/locate fallencities:inverted_city` | Busca la ciudad de cabeza más cercana |
| `/locate fallencities:unknown_city` | Busca la ciudad desconocida más cercana |
| `/locate fallencities:survivor_camp` | Busca el campamento de supervivientes más cercano |
| `/locate fallencities:survivor_base` | Busca la metrópolis más cercana con un edificio ocupado |

La respuesta dice el nombre, las coordenadas y a cuántos bloques está. Al pulsar las coordenadas verdes se escribe el `/tp` en el chat, y tú decides si viajas. Se llega al primer cruce de la avenida principal.

La búsqueda va en segundo plano y no para el servidor. En terreno sin explorar puede tardar unos segundos.

## Paquetes de edificios

El mod mezcla sus edificios con otros importados de mapas. Unos vienen dentro del jar y otros se pueden añadir como `.zip` en `config/fallencities/packs/`; si se llaman igual, manda el de la carpeta.

- Los añadidos son **opcionales**.
- Los incluidos son de otros autores: ver [CREDITOS.md](CREDITOS.md).
- **Los de DeceasedCraft no se distribuyen con el mod**, porque su licencia no lo permite. Cada persona los genera en su equipo a partir de su propia descarga y no debe publicarlos.
- **Solo hacen falta en el servidor**, o en tu juego si juegas solo. Los clientes no los necesitan.
- Si un edificio usa bloques de un mod ausente, se cambian por alternativas.
- Hay que ponerlos **antes de crear el mundo**. Añadir o quitar uno cambia qué se construye en cada parcela y deja cortados los edificios a medio generar.

Al generar la primera ciudad, el log dice cuántos se han cargado: `edificios importados`.

Las herramientas para crearlos están en `tools/pack`:

```bash
python3 tools/pack/bake_dc.py <carpeta de la instancia de DeceasedCraft> <carpeta de Minecraft o del servidor>
python3 -I tools/pack/bake_bedrock.py <mapa/db> <lista.txt> <salida.zip>
```

La primera convierte los edificios de tu copia de DeceasedCraft y los deja en `config/fallencities/packs/` (en Windows, `py` en lugar de `python3`). Solo necesita Python 3 y es para uso personal: no repartas el resultado; la segunda recorta los de un mapa de Bedrock según una lista de coordenadas.

## Vehículos

Unos 5 de cada 100 vehículos de la calle son de Create Aeronautics (`vehiculos_proporcion`). Con la misma proporción hay camiones y todoterrenos en las bases militares, y aviones y helicópteros en los aeropuertos. Llevan pintura variada, combustible y loot en sus barriles, y salen enteros; los demás son restos de adorno.

Para no cargar el servidor, aparecen de uno en uno a unos 80 bloques del jugador, como bloques quietos, y la física solo se activa al acercarse a unos 24.

Vienen dentro del mod. Para añadir otros o cambiar uno, pon su esquema `.nbt` en `config/fallencities/vehicles/` del servidor: si el nombre coincide, manda el tuyo. Los mods de los vehículos van en el servidor y en los clientes:

- **Create Aeronautics** (incluye Simulated y Offroad) y **Sable**. Con las versiones probadas (1.3.3 y 2.0.7) hacen falta NeoForge 21.1.247 y Create 6.0.10, o posteriores.
- Los que use cada esquema, por ejemplo Create: Copycats+ o Create: Connected.

Sable 2.0.7 no admite versiones de **Sodium** anteriores a la 0.8.14-beta.3: con una más antigua el juego no arranca. Con Sodium 0.8.15 hacen falta **TaCZ** 1.2.0-hotfix2 y **Flerovium** 1.2.1, o posteriores, si los usas.

Los mods solo de cliente, como Sodium, no van en un servidor dedicado: con Sodium no arranca.

Si a un esquema le falta un bloque decorativo conocido, se quita o se cambia por otro. Si le falta uno imprescindible, ese vehículo se descarta y el log dice cuál es.

### `vehicles.json`

Opcional, en la misma carpeta. Ajusta cada vehículo por el nombre de su archivo, **en minúsculas** y sin `.nbt`:

```json
{
  "mi_coche": {"peso": 10},
  "mi_camion": {"peso": 2, "altura": 1}
}
```

| Clave | Normal | Qué hace |
| --- | --- | --- |
| `peso` | 10, o 2 si ocupa más de 90 bloques de planta | Frecuencia respecto a los demás |
| `altura` | 1 | Altura a la que se coloca; 1 es sobre la calzada. En un barco, cuántas capas van bajo el agua |
| `categoria` | `calle` | Dónde aparece: `calle`, `ejercito`, `avion` o `barco`. Una o una lista |
| `exige` | | Mods sin los que se descarta. Uno o una lista |
| `baja` | | Baja una parte que el esquema trae en el aire, como una torreta: `[desde qué capa, cuántos bloques]` |
| `pasarela` | | Solo barcos: columna y capa por las que se sube, `[columna, capa]` |

Los cambios se leen al reiniciar el juego o el servidor. El archivo de `config` se combina con el del mod clave a clave. Un vehículo solo aparece donde cabe.

## Trenes

El metro, la estación y los trenes abandonados usan modelos de Create que vienen dentro del mod. Para añadir otros o cambiarlos, pon sus esquemas `.nbt` en el servidor; si el nombre coincide, manda el tuyo.

| Carpeta | Qué va |
| --- | --- |
| `config/fallencities/trains/` | Un tren por archivo |
| `config/fallencities/stations/` | La estación de cuatro andenes, con el nombre `unloading_depo.nbt` |

Los mods de sus bloques van en el servidor y en los clientes; están en [MODS.md](MODS.md#trenes-y-estación).

Las metrópolis sin pareja cercana no tienen estación. Las vías de otros mods (**Railways Untold**) no se unen con las estaciones del mod.

## Terreno

La ciudad pregunta la altura al generador del mundo y elige el sitio más llano y seco de cada zona. Las manzanas que caen sobre una montaña o un lago se dejan naturales, y las avenidas las cruzan con túneles o puentes.

Funciona con los mundos normal, plano, de biomas grandes y amplificado, y con Terralith, Tectonic, Epic Terrain y ReTerraForged. En un mundo amplificado las ciudades quedan muy lejos unas de otras, porque casi todo es montaña. En terrenos muy montañosos algunas ciudades tienen pocas manzanas construidas.

Con ReTerraForged la ciudad se planea sobre el terreno sin erosionar, porque simular la erosión solo para decidir dónde va cada calle bloquearía el servidor. La diferencia es de unos 2 bloques de media y se corrige con taludes. Si se quita Terralith de un mundo cuyo preset de ReTerraForged se exportó con él, el mundo no llega a crearse: hay que exportar el preset otra vez.

### Rendimiento

Medido con la 1.0 en un equipo de 4 hilos: construir la ciudad añade de 9 a 22 ms por chunk en el centro y de 1 a 4 en las afueras. La generación completa, con el terreno, tardó de 40 a 290 ms por chunk según el mod de terreno.

En la 2.0, planear una ciudad cuesta entre 0,1 y 1,2 s según su tamaño y el terreno, y se hace una vez por sesión.

### Arranque con Create Deco

Create Deco 2.1.3 no pide cargarse después de Create y a veces el juego se cierra al arrancar con `Found unused register callbacks`, con o sin este mod. Fallen Cities lo evita haciendo que Create Deco espere a Create.

## Compilar

```bash
./gradlew build
```

El jar queda en `build/libs/`. Un clon del repositorio no trae los trenes, vehículos ni edificios de otros autores: ver [modelos incluidos](docs/desarrollo.md#modelos-incluidos). Las tablas de loot se generan con `python3 tools/loot.py`.

La documentación para modificar el mod empieza en [AGENTS.md](AGENTS.md).

En `src/dev` hay un visor que dibuja edificios y ciudades a PNG sin abrir el juego (`tools/run.sh`). No entra en el jar.

## Créditos

De kemonogoat y Alined-henaid. Inspirado en The Lost Cities y en el modpack DeceasedCraft. Los edificios propios del mod son originales; los importados, los trenes y los vehículos son de otros autores, y su lista está en [CREDITOS.md](CREDITOS.md).

Licencia Apache 2.0. No cubre los edificios importados, los trenes ni los vehículos, que pertenecen a sus autores.
