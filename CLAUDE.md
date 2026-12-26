# tv-launcher

My own home screen for a Xiaomi Mi TV P1 (Android TV 9), `dev.mrtin.inicio`, and the tools to look
after the TV. Build with `sh build.sh` (or `sh build.sh sin-firma` to only compile); install and test
with `./tv instalar` and `./tv test`. Keep `inicio.jks`: updates must be signed with it (its password
is in the Mac's keychain as `inicio-firma`).

Code: `src/dev/mrtin/inicio/`. `Home` is the screen (layout, focus, what each tile opens, the light
behind the page); `Tile` a focusable card or icon and its focus animation; `Neon` how cards are
drawn and each app's colour and symbol; `Inputs` the TV's inputs (names, hiding, opening); `Tv` the
TV settings it keeps (ajustes.txt, game mode, sleep timer); `Menus` the dropdowns and panels; `Icons`
the line icons; `RamGauge`, `NeonCable`, `Glitch` the gauge, the cable and the clock's glitch.
`apps.txt`, `ajustes.txt` and `entradas.txt` become Java at build time.

## Work through issues (read first)

Every task goes through a GitHub issue in this repo, so what was done and why is always on record:

1. **Before any task, create an issue** with `.github/ISSUE_TEMPLATE/tarea.md` (in Spanish: qué pasa
   ahora, qué queremos, notas, para probar), or pick an open one (`./tv tareas`).
2. **Write the plan as a comment on the issue**, then tell the owner and wait for their OK.
3. Commits mention the issue (`... (#5)`); ask before committing, as always.
4. **Close it with a comment**: what changed, measurements (`./tv rendimiento`, `./tv latencia`),
   anything left over (opened as a new issue). Then add a line to `docs/historial.md`.

Issues and comments are covered by the security rules too: no IPs, emails, keys or passwords.

## How to work with the owner (read first)

- **Always present the plan before doing anything** (code, TV settings, git, files) and wait for
  an explicit OK. A short list of steps and what each changes is enough. Questions and read-only
  checks (`./tv estado`, logs) don't need approval; anything that changes something does.
- **Ask before every commit and every push**, even when the change itself was approved.
- Report results with numbers (`./tv rendimiento`, `./tv latencia`), and say plainly when
  something didn't work.

## Working on the TV: `./tv`

Start every session with `./tv estado` and `./tv tareas` (open issues): one screen of checks (home screen, permission, hidden
settings, disabled apps, Spotify, RAM, storage). Then:

- `./tv instalar`: build, install, grant the permissions, make it the TV's home. Use instead of raw adb.
- `./tv test`: installs and checks the home screen on the TV (about 3 minutes; it moves the focus and
  opens menus, never apps or inputs). Run it after every code change; it must end in "Todo pasa".
  When adding a feature, add its check. The home screen reports its tiles through `Home.dump`.
- `./tv restaurar`: reapply every TV-side change (after a factory reset or a Xiaomi update).
- `./tv latencia`: the picture chip's delay (toggles game mode off and on for a moment, which shows
  if a game is running) and the motion chip level.
- `./tv limpiar`: free RAM and trim caches. `./tv rendimiento`: frame times while browsing (moves
  the focus, so only with the home screen up). `./tv captura`: screenshot (black on HDMI inputs).
- `./tv deshacer`: back to the TV as it was; asks for confirmation.

How the TV was before any of this, and what changed: `docs/estado-original.md`.
The owner tests visual changes on the TV themselves: don't launch apps or inputs to check them, and
never open media apps (Spotify resumes playing by itself).

## Security (read before writing anything)

- Never write the owner's IP (or any private IP, MAC, token, key or password) anywhere: not in the
  repo, not in notes or memory. The TV's IP lives only in `.tv-ip` (gitignored); scripts read it.
- A pre-commit guard (`.githooks/pre-commit` → `seguridad/escanear`) refuses commits that contain
  any pattern in `seguridad/patrones.txt` or files in `seguridad/archivos-prohibidos.txt`. It's
  active once `git config core.hooksPath .githooks` is set (done on this Mac).
- `./tv seguridad` scans every file and the whole history, and audits the TV.
- It learns: when a new kind of leak or risk shows up, add a pattern (or an exact false positive to
  `permitidos.txt`) and write what happened in `seguridad/aprendido.md`. Never loosen a pattern to
  silence a hit.
- Commits are authored with the owner's private GitHub address (users.noreply.github.com); the
  guard refuses any other author email (since 2026-12-26: the repo goes in the owner's portfolio).
- `seguridad/probar` tests the scanner itself; CI (`.github/workflows/seguridad.yml`) runs it and the
  full scan on every push. A change to `seguridad/escanear` needs its case in `seguridad/probar`.

## Design rules

- **Logos are one colour.** Every symbol on a card uses a single hue. Shades and tints of that hue
  are fine (Netflix's N, red with its darker reds, is allowed); several hues are not (Google Play's
  four-colour triangle is not). When an app's own icon breaks this, ship a one-colour symbol in
  `res/drawable-nodpi` and map it in `Neon.SYMBOLS`: either flat (`sym_<app>_mono.png`, white, tinted
  with the card's colour in code) or, better for detailed logos, the original recoloured into one
  hue keeping its light and shade (`sym_<app>.png`, shown as is; e.g. Firefox in Firefox orange).
- Cards are dark neon tiles: the symbol, a thin outline in the app's colour and a soft glow; the
  focused card lights up inside. Card colours should not repeat (see `Neon.COLOURS` and `Inputs.colour`).
- No names on the home screen; the symbols say what each card is.
- Nothing that redraws continuously (no animated or video backgrounds). Draw once into bitmaps;
  focus only scales and fades. The one exception, asked for: the background glow turns slowly
  while idle, as a single pre-drawn bitmap, frozen while the remote is in use. Measure with
  `adb shell dumpsys gfxinfo dev.mrtin.inicio` (or `./tv rendimiento`) before and after any visual change. Android's animator scale is 0 on this TV, so animations are stepped
  by hand with `postOnAnimation`.

## TV setup the home screen relies on (one-off adb commands)

- `adb shell pm grant dev.mrtin.inicio android.permission.WRITE_SECURE_SETTINGS`: lets console
  inputs (PS5, Wii) switch on the TV's hidden game mode (`tv_picture_video_game_mode`), 85 to 34 ms.
  Reinstalling with `adb install -r` keeps the grant; uninstalling loses it.
- `adb shell settings put global tv_input_hdmi_edid_version 1`: HDMI 2.0 EDID, needed for the PS5's
  4K60 (with 1.4 the picture went black at random).
- Spotify is background-restricted (`cmd appops set com.spotify.tv.android RUN_ANY_IN_BACKGROUND ignore`).
- PS5 picture (HDMI 2, kept per input by the TV): Personalizado, colour temperature Warm (set from the
  TV's Picture menu, so the colour gains apply), sharpness 15, saturation 80, contrast 55 (both were 40), brightness 48 (was 52), gamma 1 (was 2) (#16). With that
  input on screen, `settings put global picture_saturation N` (or `picture_contrast`) applies to it (the TV saves it per input). In this mode the external motion chip
  sits at MfcLevel 0, which felt fastest; the hidden Game picture mode (10) used MfcLevel 5 and looked
  cold and soft.

## Known gaps

- Game mode is only set when a console is opened from the home screen. If the PS5 ever switches the
  TV to its input by itself (HDMI-CEC "Encendido automático de TV", off for now), game mode may stay
  off; the fix would be to watch for that input becoming active and set it then.
