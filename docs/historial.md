# Historial

Lo que se ha hecho, de lo más reciente a lo más antiguo. Desde el 29/10/2026 cada entrada sale de
una issue cerrada (número, título y una línea de resumen); lo anterior se hizo antes de trabajar con
issues y se resume aquí para no perder el contexto. El detalle técnico vive en las issues y en
`git log`; cómo estaba la tele al principio, en `docs/estado-original.md`.

## Issues

| Fecha | Issue | Título | Resumen |
|---|---|---|---|
| 04/11/2026 | #10 | Salvapantallas: que no aparezca nunca | Salvapantallas desactivado y la tele ya no se duerme sola a los 5 min; en la lista de ajustes de `./tv`, que ahora admite `secure:` y `system:`. |
| 04/11/2026 | #3 | «Añadir app» debería ser «Abrir app» | Un solo botón «Apps», siempre visible, con todo lo que no está en el inicio; OK la abre. Fuera «Añadir app». |
| 04/11/2026 | #4 | Botón de brillo arriba a la derecha y quitar «Brillo» del menú de Ajustes | Un sol junto a Ajustes abre el menú Imagen de la tele; «Brillo» sale de Ajustes. |
| 04/11/2026 | #1 | Entradas: con más de 4 se descarta la Wii; «Entradas ocultas» debería abrir la entrada | Se ordena antes de recortar; Ajustes → Entradas ocultas abre la entrada sin volver a mostrarla. |
| 04/11/2026 | #6 | Al reiniciar la tele desaparecen las entradas del inicio | El inicio se entera cuando la tele registra sus entradas y rehace los círculos si cambian. |
| 04/11/2026 | #9 | Al reiniciar, la tele vuelve el EDID a HDMI 1.4 | El inicio pone el EDID a HDMI 2.0 al arrancar y lo repone si la tele lo cambia, solo si no está ya en 2.0. |
| 04/11/2026 | #2 | Glitch y parpadeo: intervalo aleatorio entre 8 y 16 segundos | El glitch salta al azar entre 8 y 16 s de reposo, también el primero. |
| 04/11/2026 | #5 | Botones Modo juego y Modo cine globales | Sin botones: modo juego siempre activado (inicio, apps y entradas) y repuesto si la tele lo apaga; consolas en Personalizado. `./tv` ya no muestra la IP. |

## Antes de las issues (28–29/10/2026)

### La tele
- **Limpieza:** 22 apps del sistema desactivadas (telemetría, PatchWall, Mi TV+, Chromecast, apps de
  USB, Prime Video, el inicio de Android TV…) y 5 desinstaladas (DixMax ×2, SpainTV, MGSTV,
  MSAndroid). Animaciones del sistema a 0. RAM libre en reposo: ~300 MB → ~850 MB.
- **Caché:** `pm trim-caches`, almacenamiento 77 % → 65 %.
- **PS5:** imagen sin procesados (suavizado, reducción de ruido, luma y contraste local apagados),
  HDR apagado en la consola.
- **Pantalla negra en la PS5:** era el HDMI en modo 1.4 con la PS5 a 4K60; se forzó el EDID 2.0
  oculto (`tv_input_hdmi_edid_version=1`).
- **Modo juego oculto:** `tv_picture_video_game_mode=1`, retraso de imagen 85 → 34 ms según el chip.
  Probados sin mejora: modo PC, 1080p y apagar procesados ocultos. El modo de imagen Personalizado
  deja el chip de movimiento externo en el nivel 0, que se notó más rápido que el modo Juego.
- **Spotify:** restringido en segundo plano; solo suena con la app abierta.
- **HbbTV:** ya estaba desactivado (el ajuste global engaña).

### El inicio
- Rediseño neón: tarjetas oscuras con contorno y halo del color de la marca, apagadas hasta que se
  seleccionan (se encienden por dentro), logos de un solo color, colores sin repetir.
- Disposición final: fecha y hora (Roboto Thin, «01:20») arriba; abajo, en bloque, los círculos de
  entradas (PS5, TV, Wii, USB-C) unidos por un cable de neón con el botón de RAM, y dos filas de 6
  apps. Netflix seleccionado al encender; el botón Inicio vuelve a la última app abierta.
- Fondo: resplandor del color de la app que gira despacio en reposo; glitch de la fecha y la hora
  cada 8 s en reposo con parpadeo del neón encendido.
- Botón de RAM: verde/amarillo/rojo al seleccionarlo (60 % y 70 %), libera memoria con animación de
  cisterna. La música se pausa al volver al inicio.
- Modo juego automático al abrir la PS5 o la Wii. Abrir una entrada arranca de cero la app de TV
  (antes la segunda vez salía negro).
- Icono `</>` de Opciones para desarrolladores, rojo mientras la Depuración USB está activada.
- Probado y descartado: modo claro, escaparate con estanterías, logo grande junto a la hora, tinte
  de color en todo el fondo, estrellas fugaces, circuitos.

### El harness
- `./tv` (estado, instalar, restaurar, latencia, limpiar, rendimiento, captura, seguridad, deshacer).
- Seguridad: patrones prohibidos, guardián en cada commit, `./tv seguridad`, diario
  `seguridad/aprendido.md`. La IP de la tele salió del repo y del historial.
- Reglas de trabajo en `CLAUDE.md`: plan antes de cualquier cambio, preguntar antes de cada commit.
- #14: Xiaomi reactivó su inicio y Mi TV+ al actualizarlos (8/11). Vuelven a estar desactivadas y la Play Store ya no actualiza sola. RAM a los 3 min de arrancar: 64 % con el swap lleno → 59 % con 68 MB de swap. Queda #15.
- #16: el GTA 6 se veía con poco color en la PS5. Saturación 40 → 80 y contraste 40 → 55 (equilibrio pedido tras probar el máximo); contra el aspecto «nublado», brillo 52 → 48 y gamma 2 → 1. Retraso igual, 34 ms. Con HDR en la PS5 la tele se pasa al modo HDR y apaga el modo juego (51 ms), así que el HDR sigue apagado.
- #18: el escáner de seguridad mira también json, svg, nombres de archivo, renombrados, mensajes y autor; sus propias pruebas (`seguridad/probar`, 14 casos) y la CI en cada push.
- #19: `./tv test`, 53 comprobaciones del inicio en la tele en unos 3 minutos (tarjetas, foco desde cada columna, menús, ajustes, fluidez, cierres).
- #20: el inicio reescrito entero como `dev.mrtin.inicio`, en ocho clases, sin código de partida: los 53 tests pasan igual y la pantalla se ve igual (solo cambian los iconos de Apps y Ajustes). Fuera lo que no usaba esta tele (fondos, atajos, otras marcas, Google TV). Repo nuevo, limpio, con un solo commit.
- #17: mando para Mac con el aspecto de la Calculadora (`mando-mac/`). Escribe las teclas en el receptor de infrarrojos: 61 ms por pulsación contra unos 900 de `input keyevent`. Si la tele cambia de IP, la busca y corrige `.tv-ip`. Avanzar es el código 159 (el 208 no hace nada). Icono propio y colores «Bosque» (verdes y mostaza claro); se instala en Aplicaciones con `build.sh instalar`. Sin probar: apagar y encender.
