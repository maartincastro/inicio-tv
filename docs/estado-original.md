# Estado original de la tele (antes del 28/10/2026)

Xiaomi Mi TV P1 (`MiTV-MSSP3`, nombre interno `machuca`), Android TV 9 (`PI.4663`), 1,8 GB de RAM,
4,1 GB de almacenamiento para apps. Su IP en casa va en `.tv-ip` (fuera de git).

Este documento recoge cómo estaba la tele antes de tocarla, para poder volver atrás pieza a pieza.
`./tv deshacer` lo aplica entero.

## Memoria y almacenamiento

| | Antes | Después |
|---|---|---|
| RAM disponible (en reposo) | ~295–330 MB | ~800–900 MB |
| Almacenamiento usado | 77 % (943 MB libres) | 65 % (1,4 GB libres) tras `pm trim-caches` |

## Pantalla de inicio

- Inicio por defecto: **Android TV** (`com.google.android.tvlauncher`). Ahora está **desactivado** y el
  inicio es este (`dev.mrtin.inicio`).
- **PatchWall** (`com.mitv.tvhome.atv`) y **Mi TV+** (`com.mitv.tvhome.mitvplus`) se ejecutaban a la vez
  y ocupaban ~160 MB entre las dos. El mando tiene un botón propio para PatchWall.

## Apps desactivadas (se pueden reactivar con `pm enable`)

Telemetría y servicios sin uso:
`com.miui.tv.analytics`, `com.xiaomi.statistic`, `com.google.android.feedback`,
`com.google.android.tv.bugreportsender`, `com.google.android.music`, `com.google.android.play.games`,
`com.google.android.videos`, `com.google.android.leanbacklauncher`,
`com.google.android.leanbacklauncher.recommendations`, `com.google.android.tvrecommendations`,
`com.google.android.marvin.talkback`, `com.android.printspooler`, `org.chromium.webview_shell`.

Inicio de Xiaomi y extras:
`com.mitv.tvhome.atv` (PatchWall), `com.mitv.tvhome.mitvplus` (Mi TV+),
`com.google.android.apps.mediashell` (Chromecast), `com.mitv.gallery`, `com.mitv.videoplayer`,
`com.xiaomi.mimusic2`, `com.xiaomi.mitv.mediaexplorer` (apps de USB).
Prime Video (`com.amazon.amazonvideo.livingroom`) se desactivó al principio y luego se dejó activada, a petición (#15).

Y el inicio de Android TV: `com.google.android.tvlauncher`.

Se dejó activo a propósito: el Asistente de Google (`com.google.android.katniss`), porque se usa el
micrófono del mando.

## Apps desinstaladas (no se pueden reactivar, hay que reinstalarlas)

`com.dixmaxteam.dixmax.android`, `com.dixmaxteam.dixmax.androidtv` (DixMax),
`com.mcdstore.spaintv` (SpainTV), `com.android.mgstv` (MGSTV, IPTV brasileña instalada desde APK),
`com.msandroid.mobile` (MSAndroid, IPTV brasileña, versión de móvil).

## Ajustes del sistema

| Ajuste | Antes | Ahora |
|---|---|---|
| `global window_animation_scale` | 1.0 | 0 |
| `global transition_animation_scale` | 1.0 | 0 |
| `global animator_duration_scale` | (sin valor) | 0 |
| `secure sleep_timeout` | -1 (nunca) | -1 (sin cambios, a petición) |
| `system screen_off_timeout` | 300000 | **2147483647** (nunca): sin salvapantallas, a los 5 min la tele se dormía sola (#10) |
| Salvapantallas (`secure screensaver_enabled`, `screensaver_activate_on_sleep`) | activado (1, 1), Modo ambiente de Google | **desactivado (0, 0)**, a petición (#10) |
| HbbTV | desactivado | sin cambios (`global hbbtv_support=1` no refleja el interruptor real) |
| Encendido automático por HDMI-CEC | desactivado | sin cambios |

## Imagen y entradas

| Ajuste (`settings global`) | Antes | Ahora |
|---|---|---|
| `tv_input_hdmi_edid_version` | 0 (HDMI 1.4) | **1 (HDMI 2.0)**: con 1.4 la PS5 a 4K60 daba negro a ratos |
| `tv_picture_video_game_mode` | 0 | **1** (85 → 34 ms); el inicio lo reaplica al abrir una consola |
| `tv_picture_video_pc_mode` | 0 | 0 (probado, sin mejora) |
| `tv_picture_advance_video_mpeg_nr` | 2 | 0 |
| `tv_picture_video_di_film_mode` | 1 | 0 |
| `tv_picture_video_flesh_tone` | 2 | 0 |
| `picture_mode` (en la PS5) | 4 (HDR) | 0 (Personalizado) |

Entrada de la PS5 (HDMI 2), ajustada desde el menú Imagen: Suavizado de vídeo **Estándar → Desactivado**,
Reducción de ruido **Medio → Desactivado**, Control luma adaptativo **Activado → Desactivado**, Control de
contraste local **Activado → Desactivado**, Temperatura de color → **Cálido**, Nitidez → 15,
Saturación (`picture_saturation`) **40 → 80** y contraste (`picture_contrast`) **40 → 55**, brillo (nivel de negro, `picture_brightness`) **52 → 48** y gamma (`picture_gamma`, en el chip `g_disp__disp_gamma`) **2 → 1** (#16: el GTA 6 se veía con poco color y como nublado). Con HDR encendido en la PS5 la tele pasa sola al modo HDR (4) y apaga el modo juego (51 ms): el HDR sigue desactivado en la consola.
Chip de movimiento externo: `MfcLevel` 1 → 0.

En la PS5 (no en la tele): HDR desactivado.

## Permisos y restricciones

| | Antes | Ahora |
|---|---|---|
| Spotify `RUN_ANY_IN_BACKGROUND` / `RUN_IN_BACKGROUND` | allow | **ignore** (solo suena con la app abierta) |
| Inicio `WRITE_SECURE_SETTINGS` | (no existía) | concedido, para el modo juego automático |
| Depuración USB | desactivada | **activada** (necesaria para `./tv`; desactívala cuando no la uses) |

## Entradas ocultas

`HDMI 1` (`com.mediatek.tvinput/.hdmi.HDMIInputService/HW2`) está oculta en este inicio (no en la tele).
Se recupera desde Ajustes → Mostrar entradas ocultas.
