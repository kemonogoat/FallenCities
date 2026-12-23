# Pendientes

Lo que falta por probar y por mejorar. Sale de las notas del proyecto y de la lectura del código. Al cerrar un punto, bórralo de aquí y anótalo en el [CHANGELOG](../CHANGELOG.md).

**Prioridad.** Alta: puede estropear una partida o un mundo. Media: afecta a parte del contenido o al mantenimiento. Baja: pulido.

## Sin probar

| Prioridad | Qué | Cómo |
| --- | --- | --- |
| Alta | Partida larga con varios jugadores | Explorar varias ciudades a la vez, vigilando tick y memoria |
| Alta | El servidor donde se va a jugar, con el pack completo | Mundo nuevo y las mismas versiones que en [MODS.md](../MODS.md) |
| Alta | Rendimiento con `vehiculos_proporcion` en 0.8 | Recorrer una avenida céntrica con varios jugadores hasta que se monten muchos, vigilando el tick. `aero tiempos` y `aero mspt` ayudan a medirlo |
| Media | Conducir los cinco vehículos cuyo nombre no empieza por `ats_` | Subir, girar, marcha atrás y repostar |
| Media | Viajar en el teleférico con la llave inglesa | Ida y vuelta entre el andén y el mirador |
| Media | Juego completo con todos los mods del pack | En el equipo de desarrollo no hay memoria suficiente. Se probó sin los de contenido pesado |
| Media | Shaders | Sobre todo vehículos y tren en marcha |
| Alta | Unión de la estación con la red de Infinite Railways | La red reconoce la parada, pero en las pruebas cortas aún no había trazado ninguna línea hasta ella. Esperar a que termine los ramales y mirar `enlace` |
| Media | Trenes de fuera durante una partida larga | Con Infinite Railways, esperar en la estación y comprobar que llegan, paran y vuelven a salir |
| Media | Más estaciones de cuatro andenes | Solo se admite `unloading_depo.nbt`, por su tamaño y la posición de sus vías |
| Baja | Rendimiento de generación | Los tiempos por chunk del README son de la 1.0. Repetir con `gen` |

## Fallos y límites conocidos

### Alta

- **Con ciertos ajustes, las ciudades vecinas pueden solaparse.** Pasa con radios grandes y `separacion` pequeña, por ejemplo 800 y 1200, valores que la configuración admite. El margen de cada celda tiene un tope y deja de bastar. Con los valores de serie no ocurre. Solución posible: limitar el radio según la separación y avisar en el log.
- **La configuración no se guarda con el mundo.** Cambiar `[ciudades]`, los paquetes o los vehículos a mitad de partida corta lo que esté a medio generar. Se podría guardar una copia al crear el mundo y avisar si cambia.

### Media

- **`loot` y `spawners` no añaden por encima de 1** en los edificios propios: solo reducen.
- **Los planos no se liberan** hasta parar el servidor. En una partida larga que recorra muchas ciudades, la memoria solo crece. Medirlo antes de complicar `Memo`.
- **El ensamblado de vehículos depende de clases internas** de Simulated y Drive By Wire. Cada actualización de esos mods hay que probarla con las órdenes `aero`.
- **No hay pruebas automáticas.** Los guiones de `src/dev` imprimen resultados, pero alguien tiene que leerlos. Un primer paso sería que `todo` y `walk` terminaran con error si algo falla.

### Baja

- **La versión se escribe en dos archivos.** Gradle podría rellenar la de `neoforge.mods.toml`.
- **Contenido escrito que nunca sale:** los objetos `kiosk`, `bench` y `post` de `PropArt`, y la lista propia del distrito `ARMY`. Usarlo o borrarlo.
- **Un tipo de edificio mal escrito** sale como solar en ruinas sin avisar. Convendría un aviso en el log.
- **`tools/client.sh` necesita una biblioteca** que está en otro proyecto.

## Ideas

Ninguna está decidida.

| Prioridad | Idea | Motivo |
| --- | --- | --- |
| Media | Guiones de prueba dentro del repositorio | Ahora cada uno escribe los suyos |
| Baja | Usar el distrito `ARMY` para una base militar en las afueras | Los paquetes con uso `army` solo aparecen hoy como edificios sueltos |
| Baja | Más trenes en marcha | Solo circula uno por línea, entre las dos primeras estaciones |
| Baja | Ciudades en otras dimensiones | El plano está atado al Overworld |
