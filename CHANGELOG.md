# Cambios

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).

## [2.11.0] - sin publicar

**Hay que empezar un mundo nuevo.**

### Añadido

- Opción `pocas_cuevas`: mundo macizo, con las menas de siempre y muy pocas cuevas, largas, hondas y estrechas.
- Opción `cavernas_de_cristal`: las cuevas de cristales pasan a ser cavernas de unos 1.000 bloques de lado, con lagos de lava, cristales enormes de amatista y cuarzo, y vetas. Se baja por una caseta con escalera y, a veces, desde una mina o una cueva (`/locate fallencities:crystal_cave`).
- Vehículos abandonados de Immersive Vehicles en calles, carreteras, gasolineras, desguaces, aeropuertos, bases militares, puertos y áreas de camiones, con señales, semáforos y objetos en las calles (opciones `vehiculos_iv` y `senales_iv`). Solo se activan con un jugador a menos de 128 bloques: desde más lejos no se ven.
- Bloques de Create Nuclear y Power Grid en centrales, Chernóbil, campos solares, parques eólicos, refinerías, refugios y base submarina, y subestaciones eléctricas abandonadas en zonas industriales y junto a las carreteras.
- Más vehículos utilizables de Create Aeronautics por las calles y carreteras.
- Las minas gigantes tienen un pueblo minero abandonado en la entrada: del viejo oeste y con mucho oro en desiertos y badlands, y de madera, troncos o selva en los demás sitios. Se entra por una ladera, por un pozo en llano o por la pared de una mina a cielo abierto. `/locate` y los mapas ya no anuncian las de Minecraft.
- Ciudad de cabeza: un trozo de ciudad cuelga boca abajo del cielo, sobre el hoyo del que se arrancó. Se sube por una torre rota (`/locate fallencities:inverted_city`).
- Backrooms: un laberinto amarillo enterrado, sin entrada y sin mobs (`/locate fallencities:backrooms`).
- Algunas ciudades desconocidas están infectadas de sculk (`/locate fallencities:infected_city`).
- Algunas carreteras cruzan el agua honda por dentro de un tubo de cristal, a oscuras. Los túneles de la base submarina tampoco tienen ya luz.
- Algunas ciudades están invadidas por raíces enormes, con árboles gigantes que salen de los edificios (`/locate fallencities:overgrown`, opción `ciudades_invadidas`).
- De la mitad de los pozos sin fondo salen tentáculos de bedrock.
- Cabras y zorros árticos en las ciudades nevadas (opción `fauna_nevada`).
- Parques de bomberos con cocheras, camiones y torre de prácticas, y hospitales con urgencias, quirófanos y helipuerto.

### Cambiado

- Ahora son obligatorios Create Nuclear, Create: Power Grid (con Architectury API) e Immersive Vehicles con sus paquetes oficial y de automóviles.
- Las ciudades subterráneas son más grandes, de hasta 480 bloques de lado, y más de ellas tienen una ciudad antigua en el centro.
- Los puentes colgantes gigantes solo aparecen entre dos ciudades vecinas y sustituyen a la carretera que las unía. En las dos puntas, la calzada se estrecha poco a poco hasta el ancho de la carretera.
- Tuberías largas: cruzan el agua en tramos rectos y cortos, pasan por encima de las vías de tren y entran centradas en el tanque de la refinería, la depuradora y la central. Las estaciones de bombeo se asientan en el terreno, con cimientos y escaleras.
- Las vías de Railways Untold rodean las ciudades y estructuras en vez de atravesarlas.
- Las grietas de lava son dos, que se cruzan en X cerca del centro de la ciudad y se pueden cruzar por los cuatro lados.
- Centro comercial de varias manzanas, en tres medidas según el sitio: cuatro galerías de tres plantas con claraboya, plaza con cúpula y pista de hielo, más de treinta tiendas, supermercado con muelle, grandes almacenes, cine, zona de comidas y aparcamiento.
- Desguace unas cuatro veces mayor: montañas de chatarra, coches dañados de distintas maneras, dos electroimanes, zona de desarme y depósito de piezas de Create.

### Corregido

- Algunos trozos de metro quedaban a medio construir por un vagón sin suelo.
- Los vehículos perdían alfombras, raíles, cables y palancas al aparecer.

### Quitado

- Las represas, con su opción, su botín y `/locate fallencities:dams`.
- El apoyo a Infinite Railways y la opción `ocultar_aviso_vias`. De los mods de vías ajenas solo queda Railways Untold.

## [2.10.0] - 2026-12-27

**Hay que empezar un mundo nuevo.**

### Añadido

- Las minas abandonadas de Minecraft se sustituyen por minas gigantes en las montañas, con varias zonas, vías, vagonetas, menas, botín y dos salidas (`/locate fallencities:mineshaft`). Con `estructuras.mineshaft` apagada vuelven las de Minecraft.
- Tuberías larguísimas y poco frecuentes entre refinerías, depuradoras y centrales nucleares, a campo través.
- Refugios mucho más grandes: cuatro niveles hondos con 32 salas más, hasta unos 49 bloques bajo la puerta.
- La boca de Derinkuyu queda a ras del suelo, sin casas ni pozo que sobresalgan.
- Las represas solo aparecen en ríos con agua continua a los dos lados, y la carretera de la coronación sigue por ambos extremos hasta otro camino; si uno no puede enlazar, no hay represa. Cambian de sitio.
- Las carreteras de acceso buscan destino más lejos (4000 bloques).
- Ciudad costera más larga y llana, con dársena ancha, terminal con cuatro tanques, un superpetrolero y tuberías hasta la refinería.
- La refinería ya no aparece tierra adentro: va siempre pegada a un puerto (su `separacion` y `probabilidad` dejan de usarse).
- Las estaciones de tren van unidas de dos en dos con vía propia y cada línea tiene un tren; las metrópolis sin pareja no tienen estación. En el metro, todas las estaciones de una línea quedan unidas.
- Se quita la unión de las estaciones con las vías de Infinite Railways y el anuncio a Railways Untold.
- Un clic con una cubeta llena o vacía los depósitos de Create: Diesel Generators.

### Cambiado

- Las estructuras quedan bastante más separadas (ciudades, de 4200 a 6500 bloques; el resto, parecido), con más naturaleza entre ellas. Una configuración con los valores anteriores sin tocar pasa sola a los nuevos.
- Ahora son obligatorios Create Aeronautics, Sable, Copycats+, Create: Connected y Diesel Generators.
- La estación de cuatro andenes usa Copycats+.

### Corregido

- Las torres y apoyos de los tendidos eléctricos ya no quedan con la base dentro de un río, ni encima de una tubería.
- Un error al ordenar las carreteras de acceso cuando un sitio tenía posiciones de repuesto.
- La cámara secreta del refugio ya es accesible: una columna tapaba su puerta.
- `/locate fallencities:bunkers` mostraba las claves de texto sin traducir.

### Quitado

- El apoyo a Create Crafts & Additions, FramedBlocks, Drive-By-Wire, Create Big Cannons (y Ritchie's), Create: Tracks, TFMG, Create Deep Seas, Interiors, Chipped (y Athena y Resourceful Lib) y Create Encased, con los vehículos que los usaban. Quedan seis; ya no hay barco, submarino ni grúas.
- La opción `invertir` de `vehicles.json`.

## [2.9.0] - incluida en la 2.10.0

**Hay que empezar un mundo nuevo.**

### Añadido

- Tokio-3, única en cada mundo (`/locate fallencities:tokyo3`): sobre una meseta con muralla y rampas, una ciudad blanca y vacía de trazado hexagonal, con dos torres gemelas unidas por un aro de luz, mástiles y naves con maquinaria de Create en marcha. Debajo, un geofrente con cielo artificial, bosque, lago, edificios colgantes y un cuartel general con cámara acorazada. Se baja desde la plaza central por escalera o ascensor de agua. Tiene el mejor botín (`tokyo3` y `tokyo3_vault`). Cabe en los límites normales de altura del mundo.
- Caminos: las represas, las centrales nucleares, Tokio-3 y las dos puntas del Golden Gate quedan unidas a la red de carreteras.
- El jar trae dentro [Structure Layout Optimizer](https://modrinth.com/mod/structure-layout-optimizer), que acelera las estructuras de piezas (aldeas y las de otros mods) al crear el mundo, y su librería Resourceful Config.
- Red eléctrica: líneas de alta tensión entre ciudades vecinas, con sus subestaciones, a las que se enganchan las centrales que quedan lejos. Se caen menos torres.
- Puerto: muelle mucho más largo, con dos pantalanes, rompeolas con faro, grúas y contenedores, y una flota fondeada (petrolero, carguero, ferri, veleros, pesqueros, remolcadores y barcos encallados o hundidos). Con Aeronautics, barcas en los atraques que se pueden usar. Puede mover las estructuras de mar.
- Opción `ocultar_aviso_vias`: no se muestran los avisos ni las barras de Infinite Railways mientras planea sus vías.

### Cambiado

- Las tolvas decorativas salen desactivadas, para que no busquen objetos en cada tick.
- La nieve se calcula algo más rápido al generar, con el mismo resultado.

### Corregido

- Con TaCZ NPCs, cambiar un mob de una estructura ya no da error: antes podía desaparecer sin sustituto.
- Los puentes de los caminos ya no salen rotos.
- El fuerte al pie de los puentes rojos ya no excava un foso rectangular en las laderas: donde no cabe, no se construye, y los desmontes junto al puente son irregulares.

## [2.8.0] - incluida en la 2.10.0

**Hay que empezar un mundo nuevo.** Cambian las ciudades, los puertos y el subsuelo.

### Añadido

- Ciudades costeras: los puertos forman ahora parte de una ciudad de unas 200 casas escalonadas sobre el mar, con interior, calles con escalinatas, plaza con iglesia y reloj, paseo con arcos, playa, muelle de madera, acantilado y faro (`/locate fallencities:harbor`).
- Islas griegas en el océano: varias islas unidas por puentes, con montañas, casas blancas, cúpulas azules, molinos que giran, puerto y faro (`/locate fallencities:greek_isles`).
- Puentes colgantes rojos gigantes como el Golden Gate, sobre brazos de mar, valles y desiertos: unos enteros y gastados, que se cruzan a pie; otros derrumbados, y algunos sobre un cauce seco con un carguero varado. Tienen torres con escalera hasta arriba y un fuerte de ladrillo (`/locate fallencities:golden_gate`).
- Parque de diversiones abandonado: dos montañas rusas, noria, sillas voladoras, torres de caída, carrusel, coches de choque, barco pirata, tazas, casa del terror, escenario, restaurante, avenida de tiendas y un lago con un faro al que se puede subir (`/locate fallencities:theme_park`).
- Bajo tierra, cada uno con su entrada en la superficie:
  - Mina de sal: capilla con lámparas de araña, relieves y altar, sala con estatuas de mineros, lago con puente y galerías con raíles (`/locate fallencities:salt_mine`).
  - Cueva de cristales gigantes, con un campamento de exploración y una poza (`/locate fallencities:crystal_cave`).
  - Cisterna de columnas con pasarelas sobre el agua y dos cabezas de Medusa (`/locate fallencities:cistern`).
  - Ciudad excavada en la roca, de hasta diez niveles de salas y túneles, con establos, bodegas, escuela, iglesia y puertas de piedra redondas (`/locate fallencities:derinkuyu`).
- Grandes ciudades subterráneas casi desde la roca madre, con edificios en pie, caídos y apoyados unos en otros, viaducto, puentes y plaza. Se baja a pie desde un templete en la superficie. Hay tres variantes: normal, cubierta de sculk y llena de lava; muchas tienen una ciudad antigua en el centro (`/locate fallencities:undercity`).
- Grietas gigantes que cruzan algunas ciudades, con vacío o con lava (`/locate fallencities:rift`).
- La ciudad desconocida: decenas de edificios arrancados del suelo que flotan, sujetos con cadenas gigantes a la calle y a otros edificios. A algunos se puede subir, y arriba hay mejor botín (`/locate fallencities:unknown_city`).
- Las ciudades del desierto aparecen medio enterradas: dunas contra las fachadas según el viento de cada ciudad, y arena en azoteas, cornisas y plantas bajas, roja en badlands. Las de la nieve tienen montículos, picos y estacas de hielo, carámbanos, agua helada y algún edificio envuelto en hielo. Calles, puertas, vías y vehículos quedan libres.
- En las minas a cielo abierto: cables trampa de lado a lado de la rampa, barriles que estallan al abrirlos y barrenos a la vista. La opción `minas_trampas` regula la cantidad.

### Cambiado

- Los aerogeneradores enteros, el molino de velas y los ocho rotores del molino de la montaña giran de verdad, con ejes de molino de Create. Se ponen en marcha al acercarse un jugador y siguen al volver al mundo; si alguien los para, se quedan parados. La opción `molinos` los deja quietos.
- La mayoría de los coches, autobuses y camiones abandonados están enteros; en el desguace casi todos siguen rotos.
- Hay vehículos utilizables también en aparcamientos, garajes, estaciones y helipuertos, y un hidroavión en las plataformas petrolíferas. El barco del puerto ya no necesita otros mods aparte de Create Big Cannons.
- Depuradora ampliada de 96×80 a 200×170: decantadores, balsas, filtros, digestores, laboratorio, depósito elevado y galerías subterráneas de tuberías.
- Campo solar rehecho, de 300×260: bloques de paneles oscuros entre caminos de arena, dos campos redondos de espejos y dos torres solares a las que se puede subir.
- El doble de trampas en las minas.

### Corregido

- Dos vehículos ya no aparecen en el mismo hueco del aparcamiento, donde uno volcaba al otro.
- La grava y la arena sin apoyo de los edificios en ruinas ya no caen al tocarlas.
- Los helicópteros con motor diésel ya no despegan solos y los aviones ya no ruedan solos: esperan sin combustible, y en garajes, vehículos y aeropuertos puede haber cubos de combustible.

## [2.7.0] - 2026-12-25

**Hay que empezar un mundo nuevo.** Hay edificios nuevos en las ciudades y carreteras nuevas en el campo.

### Añadido

- Antena gigante orientable, a la que se sube por dentro, con su edificio y su subestación (`/locate fallencities:dish`).
- Radar ruso Duga: un muro de antenas de hasta 90 bloques de alto y 240 de largo, con los edificios de su guarnición (`/locate fallencities:duga`).
- Parque eólico con aerogeneradores en pie, rotos y caídos y un molino antiguo (`/locate fallencities:windfarm`), y molino gigante dentro de una montaña (`/locate fallencities:mountain_mill`).
- Refinería (`/locate fallencities:refinery`).
- En las afueras: área de servicio con surtidores, tienda, restaurante, habitaciones y taller; desguace con prensa y grúa; y depuradora con decantadores, digestores y laboratorio (`/locate fallencities:truckstop`, `junkyard` y `waterworks`).
- En las ciudades: estación de autobuses, juzgado, invernadero, mercado cubierto y un edificio industrial antiguo.
- Campo solar: acceso con portón, transformador de salida y paneles sobre seguidores inclinados.
- Líneas de alta tensión desde las ciudades hasta las estructuras grandes, con torres rotas o caídas y cables sueltos. La estación de lanzamiento tiene al menos cuatro torres propias.
- Nueve vehículos: coche policial, todoterreno, camión grúa, grúa torre, helicóptero, dos aeronaves, avión de pasajeros e hidroavión. El avión de pasajeros y la grúa torre son decorado fijo.
- Sitios para ellos: helipuertos en aeropuertos y bases militares, grúas en los puertos y una dársena en las bases submarinas.
- Tren de vapor abandonado en las vías perdidas del campo.
- Semáforos, luces, aspas y barreras en los pasos a nivel, también en vías de otros mods.
- Carreteras de acceso desde las estructuras grandes hasta la carretera o ciudad más cercana.
- Bases submarinas enteras, dañadas o en ruinas, con una excavación de lava y magma debajo de la principal.

### Cambiado

- Las aldeas y demás estructuras de superficie de otros mods se apartan enteras de lo que genera Fallen Cities, no solo por su centro. Vale también para Luki's Grand Capitals.
- Las carreteras cruzan las vías a su misma altura, con rampas, barreras y señales. Con mucho desnivel, pasan por debajo o por encima.
- Los trenes abandonados de las líneas de superficie están en vías muertas y no cortan la principal.
- Los ríos de Dynamic Waters pasan bajo puentes al cruzar calles, carreteras y vías.
- Velocidad, medida con ReTerraForged, Terralith y C2ME: en campo abierto se genera igual o algo más rápido que en la 2.6.0. La primera vez que se carga una ciudad tarda más, unos 10-12 segundos en vez de 8 para 169 chunks, porque hay que buscar las carreteras de acceso y las líneas de alta tensión de los alrededores. Las alturas del terreno se calculan menos veces para compensarlo.

### Corregido

- Bases submarinas: bloques de Create Deco superpuestos cuyas texturas parpadeaban, y grava del casco que caía y dejaba entrar el agua.
- Al colocar un vehículo en el agua ya no queda un hueco seco a su alrededor.
- Los barriles y generadores de los vagones ya no cortan el pasillo.
- Los arcos de túnel atravesados en una curva o en diagonal invadían la vía. Se retira todo lo que estorbe al tren: árboles, muros, postes y coches.

## [2.6.0] - incluida en la 2.7.0

En un mundo ya empezado, lo nuevo solo aparece en zonas sin explorar y puede cortar minas o casas de campo a medio generar. Mejor un mundo nuevo.

### Añadido

- Coliseo romano en ruinas, solo en el desierto y muy raro: tres pisos de arcos y un ático, graderío, galerías, foso con sus pasillos bajo la arena, arco de triunfo y un campamento de arqueólogos (`/locate fallencities:coliseum`).
- Observatorio, en lo alto si puede: una gran cúpula con su telescopio, exposición, ala de los astrónomos, dos cúpulas pequeñas y mirador (`/locate fallencities:observatory`).
- Campo de antenas gigantes: un radiotelescopio de 60 bloques de plato al que se sube por dentro, seis parabólicas sobre raíles, un mástil de cien bloques y su centro de control (`/locate fallencities:antenna`).
- Campo de paneles solares: filas de paneles, unas enteras y otras rotas o quemadas, inversores, baterías, subestación y centro de control (`/locate fallencities:solar`).
- Tablas de loot `coliseum`, `observatory` y `solar`.

### Corregido

- La vista previa de ReTerraForged de mc-server-tool fallaba con «Cannot invoke JsonElement.getAsInt()» si estaba Railways Untold: las estructuras que anuncian ciudades, minas y estaciones no escribían su `salt`.
- Una boca de incendio o una farola podía caer en la misma casilla que un árbol de la calle y dejarlo flotando.
- Con Terralith, el campo alrededor de ciudades y construcciones salía cruzado por una cuadrícula de rayas de piedra, una en cada borde de chunk.
- En zonas heladas, los taludes de centrales, torres y minas salían de hielo en escalones.

## [2.5.0] - incluida en la 2.7.0

En un mundo ya empezado, lo nuevo solo aparece en zonas sin explorar y puede cortar minas o casas de campo a medio generar. Mejor un mundo nuevo.

### Añadido

- Estación de lanzamiento de cohetes: un recinto de 240x240 con dos plataformas y sus cohetes, el edificio donde se montan, el centro de control y el camino de la oruga (`/locate fallencities:launch`).
- Base submarina: una base grande de hormigón sobre pilares, unida por túneles de cristal a varias más pequeñas: invernadero, laboratorio, camarotes, hangar, reactor, almacén y mirador. Algunas partes están inundadas. Se baja desde una boya en la superficie (`/locate fallencities:seabase`).
- Tablas de loot `launch` y `seabase`.

## [2.4.0] - incluida en la 2.7.0

**Hay que empezar un mundo nuevo.** Cambian el plano de las ciudades, las minas y varias estructuras.

### Añadido

- Prípiat, una metrópolis muy rara y con edificios propios: plaza con el palacio Energetik y el hotel Polissya, parque con la noria, piscina, escuela, hospital, cine y bloques de 5, 9 y 16 plantas (`/locate fallencities:pripyat`). Al lado está la central de Chernóbil, con cuatro bloques, el sarcófago bajo su arco y la obra parada de los reactores 5 y 6 (`/locate fallencities:chernobyl`).
- Radiación en toda Prípiat, además de en su central: débil en las calles y fuerte en algunos puntos, como el parque o el sótano del hospital.
- Doce vehículos nuevos de Create: blindados en las bases militares, aviones en los aeropuertos, coches y un camión en las calles, y un acorazado de 1888 en algunos puertos. Cada plaza tiene 5 de cada 100 posibilidades (`vehiculos_proporcion`).
- Trampas de TNT en las minas a cielo abierto, muy difíciles de ver: bajo placas de Copycats+ con el aspecto del suelo o detrás de una veta. Solo explotan con un jugador cerca.
- Pozo sin fondo: un tubo vertical de 20 bloques de radio que atraviesa la roca madre y acaba en el vacío, con una rampa en espiral por la pared, cuartos excavados y la obra abandonada arriba (`/locate fallencities:abyss`).
- Campamentos hostiles en las azoteas más altas de las metrópolis: tiendas, parapetos, botín y gente armada (`azoteas`).
- Minas a cielo abierto de dos clases: con infectados o tomadas por gente armada (`minas_ocupadas`).
- `vehicles.json` admite `categoria`, `exige`, `pasarela` y `baja`.

### Cambiado

- La central de Chernóbil sustituye a la central nuclear gigante. `/locate fallencities:nuclear_giant` desaparece.
- Minas a cielo abierto: un 25 % menos de mineral y más del doble de generadores de mobs, en socavones y nidos. También aparecen infectados sueltos cerca del jugador, más cuanto más abajo (`vagabundos`).
- Aeropuertos el doble de largos: pista de 828 bloques, y una zona militar con doce plazas para tanques y otros blindados, cuartel y restos de otros destrozados.
- Plataforma petrolífera rehecha al doble de tamaño (176x176), transitable desde el agua hasta la corona.
- Catacumbas de seis niveles y 94 bloques de profundidad: criptas, galerías inundadas, necrópolis, cantera y santuario.
- Centro comercial: escaleras mecánicas, fuente y barandillas rehechas.
- Los vagones van unidos por un fuelle del tamaño del vagón, y el hueco del tren queda libre de plantas, telarañas y faroles.

### Corregido

- Vías de otros mods que atravesaban minas, aeropuertos, bases, centrales y otras estructuras. Railways Untold tiende a rodearlas y, si alguna entra, se retira y queda todo como estaba.
- Con Infinite Railways, las primeras vías tardaban muchos minutos en aparecer: el mod situaba antes todo lo que hay a 40.000 bloques.
- Vigas metálicas de Create giradas al revés en los edificios que miran al este o al oeste, como la nave de turbinas de Chernóbil.
- Fósiles, geodas, mazmorras y otras estructuras de Minecraft flotando en el hueco de las minas o cortando el metro.
- Vehículos utilizables que no aparecían por falta de sitio: el plano les reserva el hueco y la generación lo despeja.
- Barandillas metálicas con un panel atravesado en cada bloque.
- TaCZ NPCs 2.1.0 con el TaCZ oficial (1.2.0-hotfix2): los NPC apuntaban sin llegar a disparar, dejaban de hacerlo al recoger otra arma o con el arma sobrecalentada, y podían cerrar el juego con un fusil de tirador. Sin Player Animator ya no dan errores al recargar. No hace falta la adaptación no oficial de TaCZ, que no arranca con Sodium 0.8.15.

## [2.3.0] - 2026-12-23

**Hay que empezar un mundo nuevo.** Las ciudades cambian de trazado y aparecen estructuras grandes entre ellas.

### Añadido

- Estadios, centros comerciales de tres plantas y, en algunas metrópolis, una Torre Eiffel de más de 200 bloques con catacumbas debajo. Todo se recorre a pie (`/locate fallencities:stadium`, `mall` y `eiffel`).
- Aeropuertos gigantes: terminal de tres plantas, torre de control, pista de más de 400 bloques, hangares y aviones en los que se puede entrar. Siempre hay uno cerca del origen si el terreno lo permite (`/locate fallencities:airport`).
- Bases militares amuralladas con cuarteles, hangar de vehículos, helipuertos, armería, campo de tiro y un búnker bajo el puesto de mando. Una parte aparece bombardeada (`/locate fallencities:military`).
- Puertos en la costa con grúas, contenedores, faro y barcos: un carguero de 100 bloques que se recorre por dentro, otro hundido y dos menores (`/locate fallencities:harbor`).
- Isla de la Estatua de la Libertad, con museo y escaleras hasta el mirador de la corona (`/locate fallencities:liberty`).
- Plataformas petrolíferas en el mar, con cuatro plantas, helipuerto y torre de perforación. Se sube desde el agua (`/locate fallencities:oil_rig`).
- Centrales nucleares gigantes, raras y más radiactivas (`/locate fallencities:nuclear_giant`).
- Campamentos de supervivientes aislados y, en algunas metrópolis, un edificio entero ocupado por un grupo. Pueden ser pasivos, neutrales u hostiles (`[supervivientes]`, `/locate fallencities:survivor_camp` y `survivor_base`).
- Compatibilidad opcional con TaCZ y TaCZ NPCs: munición en el loot, pocas armas, y supervivientes armados.
- Trenes dañados sobre las vías principales: las de las estaciones y las de Infinite Railways. Los aislados en el campo siguen.
- Cráter de bomba nuclear en alguna metrópolis, muy raro: edificios arrasados alrededor, metro cortado y radiación en el fondo (`/locate fallencities:crater`).
- Un apartado `[estructuras.<tipo>]` por cada tipo, con `activa` para apagarlo y `mobs` para elegir lo que sale de sus spawners.

### Cambiado

- Calles, avenidas y carreteras dos bloques más anchas por cada lado, con menos coches y barricadas. En las calles rectas siempre queda paso para un coche.
- Las represas tienen un solo muro y la central queda a un costado, a la vista.
- Las minas son mucho más grandes, algunas de hasta 300 bloques de radio y por debajo de la cota 0, con muchas más vetas a la vista, galerías, spawners y barriles.
- Los trenes son una sola pieza: vagones enganchados por un fuelle que se cruza a pie, con mandos y asiento en las dos puntas, también en los dañados.
- 5 de cada 100 vehículos de la calle son utilizables, y salen enteros.

### Corregido

- Los túneles siguen el eje y la altura de la carretera.
- Torres, postes y pilares del teleférico sobre los raíles: si otro mod pasa su vía por debajo, se retiran enteros.
- Lianas y hojas mal puestas en los trenes dañados.
- Montones de piedra que cortaban los túneles del metro: los escombros quedan junto a la pared.
- Cientos de avisos «invalid item» en el registro al montar trenes.

## [2.2.0] - 2026-12-23

**Hay que empezar un mundo nuevo.** Las ciudades cambian de sitio y de trazado.

### Añadido

- Los trenes y los vehículos van dentro del mod: ya no hay que copiar archivos en `config`. Los que se pongan ahí siguen teniendo preferencia.
- Trenes de 1 a 6 vagones en el metro, y trenes abandonados en mitad del campo (`trenes_perdidos_separacion`, `trenes_perdidos_probabilidad`).
- Trazado de ciudad con rotondas, avenidas en diagonal, manzanas unidas, calles sin salida y contornos distintos.
- Rascacielos muy altos en el centro de cada metrópolis, parques cuidados, plazas, estatuas y bibliotecas.
- Edificios volcados, inclinados y partidos.
- Casas de campo aisladas con buen botín (`casas_separacion`, `casas_probabilidad`, `/locate fallencities:farms`).
- Refugios subterráneos secretos en laderas apartadas (`refugios_separacion`, `refugios_probabilidad`, `/locate fallencities:bunkers`), con torretas si está Scorched Guns.
- Minas a cielo abierto en las afueras de los pueblos (`minas_probabilidad`, `/locate fallencities:mines`).
- Represas con central hidroeléctrica en los ríos (`represas_probabilidad`, `/locate fallencities:dams`) y líneas de alta tensión que unen las centrales con las ciudades.
- Centrales nucleares abandonadas a las afueras de alguna metrópolis: torres de refrigeración, reactores que se pueden recorrer (a veces uno reventado), turbinas, sala de control, piscina de combustible y subestación (`nucleares_probabilidad`, `/locate fallencities:nuclear`).
- Zonas contaminadas junto al núcleo (`radiacion`). Un casco reduce el daño; la escafandra de buzo de Create y la leche lo evitan.
- Cable colgante y conector, de adorno: clic en un conector y luego en otro. Se mueve con el viento, al cruzarlo y con las explosiones; se corta con tijeras o rompiendo un conector, y cae (`cables.distancia_maxima`).
- Pasos a nivel, arcos y puentes donde una carretera cruza la vía de un mod de trenes. **Experimental.**

### Cambiado

- Ciudades y pueblos un 50 % más separados, del mismo tamaño.
- Cada edificio importado sale una vez por ciudad; si se repite, lejos.
- Más lianas, hiedra, cristales rotos y muros caídos en todos los edificios.
- Más zombies en las ciudades, con un tope por jugador y una pausa si el servidor va cargado.
- Vías del metro enteras durante tramos largos, con obstáculos y maleza.
- Los tendidos eléctricos y los vientos de las torres usan el cable colgante en lugar de cadenas.

### Eliminado

- Los trenes cuadrados de serie.

## [2.1.0] - 2026-12-22

**Hay que empezar un mundo nuevo.** Las calles, el metro y las afueras se construyen de otra forma: en un mundo de la 2.0, las ciudades a medio generar quedarían cortadas.

### Añadido

- Metro con líneas largas que giran y recorren la ciudad, estaciones con vestíbulo y andenes grandes de varios estilos, y túneles derrumbados.
- Bocas de metro en plazoletas a ras de la acera, con escaleras anchas y techo.
- Trenes a partir de esquemas `.nbt` locales, en marcha y abandonados. Como los vehículos, no se incluyen.
- Estación de tren en el borde de cada metrópolis, con vía hacia el campo. Con Railways Untold o Infinite Railways se anuncia como parada y el mod intenta unir su vía a la red. **Experimental:** la llegada de trenes de fuera aún no está confirmada (ver `docs/pendientes.md`).
- Tendido eléctrico junto a carreteras y vías, con torres en pie, inclinadas, partidas o caídas (`tendido_electrico`).
- Torres de comunicación en lugares remotos y en las ciudades, y antenas en las azoteas (`torres_separacion`, `torres_probabilidad`).
- `/locate fallencities:towers`.

### Cambiado

- Curvas de calles y carreteras de ancho constante, y cuestas con medias losas en lugar de escalones.
- Las carreteras salen rectas de la ciudad y se estrechan poco a poco.
- El terreno se une a las calles con cuestas tendidas e irregulares, sin muros de tierra.

### Corregido

- Objetos y restos que flotaban medio bloque sobre las losas.
- Farolas y postes que no llegaban al suelo.
- Con Dynamic Waters, planear ciudades lejanas le hacía calcular regiones enteras de ríos y la creación del mundo se detenía. El estilo de cada ciudad se obtiene ahora del clima.

## [2.0.0] - 2026-12-22

**Hay que empezar un mundo nuevo.** Las ciudades se reparten y se construyen de otra forma: en un mundo de la 1.x, las que estén a medio generar quedarían cortadas.

### Añadido

- Dos tipos de ciudad: metrópolis de 520 a 800 bloques de radio, organizadas por distritos, y pueblos de 120 a 220. En la 1.x todas medían de 260 a 440.
- Vehículos de Create Aeronautics ya ensamblados, a partir de esquemas `.nbt` locales. De serie, 8 de cada 10 coches de la calle son utilizables si caben (`vehiculos_proporcion`). Aparecen de uno en uno al acercarse un jugador.
- Paquetes de edificios locales y opcionales, y herramientas para crearlos en `tools/pack`. Ni los paquetes ni los esquemas se incluyen: pertenecen a sus autores.
- `/locate fallencities:towns` y `/locate fallencities:metropolis`. Dicen a cuántos bloques está la ciudad más cercana y, al pulsar las coordenadas, preparan el viaje. La búsqueda no detiene el servidor.
- Opciones `metropolis`, `vehiculos` y `vehiculos_proporcion`, y radios separados para metrópolis y pueblos.
- `MODS.md`, con la lista de mods para jugar en grupo, y documentación técnica en `docs/`.

### Cambiado

- Calles llanas: la ciudad sigue el relieve general, no cada loma. Las manzanas sobre montañas o lagos se dejan naturales, y solo hay túneles y puentes donde hacen falta.
- Salidas de ciudad con cuesta suave.
- `distancia` pasa a llamarse `separacion`, con 2800 de serie en lugar de 1800. `radio_min` y `radio_max` pasan a ser `metropolis_radio_min` y `metropolis_radio_max`.
- Iglesias con portadas grandes, más pilares, escaleras que llegan a todos los pisos e interiores de tienda rehechos.
- Tablas de loot revisadas: más variedad y menos objetos fuera de lugar.
- Un edificio que falle deja un solar, no un chunk a medias.

### Eliminado

- Las órdenes `/fallencities locate`, `/fallencities tp` y `/fallencities info`. Las sustituye `/locate`.

### Corregido

- El servidor se paraba hasta un minuto al llegar a una ciudad con metro: las vías obligaban a generar chunks lejanos en el acto.
- Coches flotantes, objetos sueltos en cuesta y tierra sobre los túneles.
- Bocas de metro tapadas por árboles o mobiliario.
- Menas y estalactitas dentro del metro y los túneles.
- Teleféricos a los que no se podía subir: solo aparecen si se llega al andén.
- Aceras que cortaban la salida de la ciudad.

Incluye las correcciones de la 1.0.1.

## 1.0.1 - 2026-12-22

Sin release propia: se publica dentro de la 2.0.0.

### Corregido

- El mundo se quedaba en 0 % al crearlo con C2ME.
- La altura calculada del terreno podía depender del orden en que se generaban los chunks.
- El repositorio no compilaba, porque faltaba el paquete `build`.

## [1.0.0] - 2026-12-22

Primera versión.

### Añadido

- Ciudades abandonadas graduales, de las casas de las afueras a los rascacielos del centro, con alcantarillas y vegetación según el bioma.
- Metro con vías de Create y un tren que funciona en cada línea.
- Carreteras largas entre ciudades, con puentes, túneles y lugares junto al camino.
- Teleféricos de Create hasta la montaña más cercana.
- Loot en barriles con 31 tablas, spawners y zombies que deambulan también de día.
- Compatibilidad con Terralith, Tectonic, Epic Terrain y ReTerraForged, y alternativas vanilla para los mods opcionales.
- Arranque fiable con Create Deco, que a veces fallaba con `Found unused register callbacks`.

[2.0.0]: https://github.com/kemonogoat/FallenCities/compare/v1.0.0...v2.0.0
[1.0.0]: https://github.com/kemonogoat/FallenCities/releases/tag/v1.0.0
