# Inicio · mi tele, a mi manera

Pantalla de inicio propia y caja de herramientas para una **Xiaomi Mi TV P1** de 2020 (Android TV 9):
rápida, sin anuncios ni recomendaciones, con la PS5 a un botón y su retraso de imagen a la mitad.
La programo a base de conversación con Claude Code, pero con un arnés que comprueba cada cambio en
la tele de verdad.

![El inicio en la tele](docs/inicio.png)

## Qué hace

- **El inicio** (`src/dev/mrtin/inicio`): fecha y hora grandes, las entradas de la tele (PS5, antena,
  Wii, USB-C) como círculos de neón en un cable que acaba en un medidor de RAM, y doce apps como
  tarjetas que se encienden con su color. Detrás, una luz del color de la app que gira despacio
  cuando no se toca el mando. Todo se dibuja una vez: mover el foco solo escala y funde.
- **Modo juego siempre activo**: la tele tiene un modo juego oculto que baja el retraso de la imagen
  de 85 a 34 ms. El inicio lo activa al abrir una entrada y lo vuelve a poner si la tele lo quita.
- **Ajustes que no se pierden**: lo que cambié en la tele (EDID de HDMI 2.0 para el 4K60 de la PS5,
  procesados de imagen apagados, sin salvapantallas) está en `ajustes.txt`. El inicio lo vuelve a
  poner al arrancar, porque las actualizaciones de Xiaomi lo deshacen.
- **`./tv`**: el control desde el Mac: `estado` (chequeo de todo), `instalar`, `test`, `latencia`,
  `rendimiento`, `limpiar`, `restaurar`, `deshacer`, `seguridad`.
- **El mando del Mac** (`mando-mac/`): una app con el aspecto de la Calculadora. Escribe las teclas
  directamente en el receptor de infrarrojos de la tele: 61 ms por pulsación frente a unos 900 por
  la vía normal de adb.

## Cómo se trabaja

- **Cada tarea es una issue** con su plan; se cierra con lo que cambió y las cifras medidas, y una
  línea en [`docs/historial.md`](docs/historial.md).
- **`./tv test`**: 53 comprobaciones en la tele en unos 3 minutos. Instala, pulsa las teclas como el
  mando y lee lo que el propio inicio cuenta de sí mismo (`dumpsys activity top`): que están todas
  las tarjetas, que ninguna se sale ni pisa a otra, que el foco va donde dice la geometría desde cada
  columna, que los menús abren y cierran, que los ajustes vuelven solos, que no hay tirones al
  moverse y que nada se cierra de golpe. Comprobado rompiendo el código a propósito.
- **Seguridad**: un guardián en cada commit (`seguridad/escanear`) para IPs, correos, MACs, claves y
  tokens en el contenido, en los nombres de archivo, en los mensajes y en el autor. El escáner tiene
  sus propias pruebas (`seguridad/probar`) y la CI lo pasa en cada push sobre todo el historial. Cada
  fallo nuevo se convierte en una regla: [`seguridad/aprendido.md`](seguridad/aprendido.md).

## Para probarlo

Hace falta una tele Android con la depuración de red activada, Java 17 y el SDK de Android
(`platforms;android-34`, `build-tools;34.0.0`). Sin Gradle: `build.sh` llama a aapt2, javac y d8.

```sh
echo LA_IP_DE_LA_TELE > .tv-ip   # no se sube: está en .gitignore
./tv instalar                    # compila, instala, da los permisos y lo pone de inicio
./tv test                        # y lo comprueba en la tele
```

Las apps del inicio salen de `apps.txt` y los nombres de las entradas de `entradas.txt`. Está hecho
para esta tele: otras pueden tener otros ajustes ocultos u otros nombres de entrada.

`./tv deshacer` devuelve la tele a como venía (ver [`docs/estado-original.md`](docs/estado-original.md)).

## Licencia

MIT, ver [`LICENSE`](LICENSE). Los logos de las apps son de sus marcas.
