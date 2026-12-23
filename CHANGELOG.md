# Cambios

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).

## [Sin publicar]

### Añadido

- Cable colgante y conector, de adorno: clic en un conector y luego en otro. Se mueve con el viento, al cruzarlo y con las explosiones; se corta con tijeras o rompiendo un conector, y cae (`cables.distancia_maxima`).

### Cambiado

- Los tendidos eléctricos y los vientos de las torres usan esos cables en lugar de cadenas.
## [2.2.0] - sin publicar

### Añadido

- Centrales nucleares abandonadas a las afueras de alguna metrópolis: torres de refrigeración, reactores que se pueden recorrer (a veces uno reventado), turbinas, sala de control, piscina de combustible y subestación (`nucleares_probabilidad`, `/locate fallencities:nuclear`).
- Zonas contaminadas junto al núcleo (`radiacion`). Un casco reduce el daño; la escafandra de buzo de Create y la leche lo evitan.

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
