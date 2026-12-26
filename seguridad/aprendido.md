# Lo aprendido sobre seguridad

Cada entrada: qué pasó, por qué importa y qué regla o comprobación salió de ello. Las reglas viven en
`patrones.txt` y `archivos-prohibidos.txt`; `./tv seguridad` y el guardián de commits las aplican.

## 2026-10-29 · La IP de la tele llegó a GitHub
- **Qué pasó:** `./tv` y `docs/estado-original.md` llevaban la IP local de la tele y se subieron.
- **Por qué importa:** es una IP privada (no accesible desde internet), pero dice cómo es la red de
  casa y, junto a la Depuración USB activada, a qué aparato atacar desde dentro de ella. El dueño no
  quiere su IP en ningún sitio.
- **Regla:** ninguna IP privada en archivos ni en el historial. La IP va en `.tv-ip` (ignorado por git).
  Se reescribió el historial para borrarla y se subió forzado.

## 2026-10-29 · El email en los commits
- El dueño aceptaba su email como autor de los commits. Cambió el 2026-12-26 (ver abajo): ahora solo
  el privado de GitHub.
- Los emails personales **dentro de los archivos** siguen prohibidos (patrones.txt).

## 2026-10-29 · Falsos positivos
- Un README de ejemplo usaba una IP privada inventada. Las excepciones exactas van en
  `permitidos.txt`, nunca relajando un patrón.
- Al reescribir el historial, git guarda las versiones viejas en `refs/original` y en el reflog:
  hay que borrarlas (`git for-each-ref refs/original` + `git reflog expire` + `git gc --prune=now`)
  o el escáner las seguirá encontrando y podrían volver a subirse.

## 2026-10-29 · Cosas que nunca se suben
- La clave de firma (`inicio.jks`; antes `key.jks`; sin ella no se puede actualizar el inicio): fuera de git, con copia aparte.
- Capturas de pantalla de la tele: pueden mostrar cuentas o nombres.

## 2026-10-28 · La tele
- **Depuración USB activada** = cualquiera en la red de casa puede pedir controlar la tele. Desactívala
  cuando no estés trabajando con `./tv`.
- **Apps instaladas desde APK** (fuera de Play Store) con permiso para instalar otras apps o para ver
  todas las apps instaladas: revisarlas. Se borraron MGSTV y MSAndroid (IPTV con nombres engañosos).
- **No abrir apps de música en pruebas:** Spotify retoma solo la última canción.

## 2026-10-29 · La IP también en pantalla
- **Qué pasó:** `./tv estado` mostraba la IP de la tele en su primera línea, y un mensaje de error la
  repetía. No quedaba en ningún archivo, pero sí en pantalla y en la conversación.
- **Regla:** ninguna salida de `./tv` muestra la IP. Al añadir mensajes, nunca imprimir `$TV` ni `$IP`.

## 2026-12-26 · Reescribir el historial no borra lo que ya está en GitHub
- **Qué pasó:** la IP del 29/10 se borró reescribiendo el historial y subiendo forzado, pero dos
  ejecuciones del CI de ese día apuntaban a commits viejos. GitHub conserva esos commits aunque ya
  no estén en ninguna rama, y se pueden abrir con su identificador; uno aún tenía la IP.
- **Por qué importa:** en un repo privado solo lo ve el dueño, pero si el repo se hace público, esos
  commits quedan a la vista.
- **Regla:** tras quitar un dato del historial, también hay que borrar las ejecuciones del CI que
  apunten a commits viejos (`gh run list --json headSha`), revisar `gh api repos/<repo>/commits/<id>`
  y pedir al soporte de GitHub que elimine los commits huérfanos. Para enseñar el código, mejor un
  repo nuevo con el historial limpio que hacer público el viejo.
- **Hecho:** las dos ejecuciones están borradas. Los commits huérfanos siguen accesibles hasta que
  GitHub los limpie; la solicitud al soporte la tiene que enviar el dueño.

## 2026-12-26 · Repo nuevo para el portfolio
- **Qué pasó:** la revisión encontró huecos en el escáner (no miraba json ni svg, ni renombrados, ni
  mensajes, ni el autor; un texto permitido tapaba la línea entera; no corría en CI) y el historial
  viejo arrastraba el correo personal en los commits y commits huérfanos con datos de casa.
- **Por qué importa:** el repo va a ser público en el portfolio: lo que esté en el historial lo puede
  leer cualquiera, y reescribirlo no basta (lección anterior).
- **Regla:** autor solo con el correo privado de GitHub (el guardián lo para); guardián también en el
  mensaje del commit; el escáner con sus propias pruebas (`seguridad/probar`) y la CI revisando todo
  el historial en cada push. El repo empezó de cero, con un solo commit; el viejo se borra aparte, con confirmación.
