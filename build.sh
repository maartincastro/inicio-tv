#!/bin/sh
# Compila el inicio en out/inicio.apk, sin Gradle: aapt2, javac y d8 del SDK de Android.
#   sh build.sh              compila y firma (la clave, inicio.jks, se crea la primera vez)
#   sh build.sh sin-firma    solo comprueba que compila (lo usa la CI, que no tiene la clave)
# Hace falta Java 17 y el SDK con platforms;android-34 y build-tools;34.0.0:
#   brew install openjdk@17 && brew install --cask android-commandlinetools
#   sdkmanager "platforms;android-34" "build-tools;34.0.0"
set -eu
cd "$(dirname "$0")"

if [ -z "${JAVA_HOME:-}" ]; then
  for j in /opt/homebrew/opt/openjdk@17 /usr/local/opt/openjdk@17 /usr/lib/jvm/java-17-openjdk-amd64; do
    [ -d "$j" ] && JAVA_HOME=$j && break
  done
fi
[ -n "${JAVA_HOME:-}" ] && PATH="$JAVA_HOME/bin:$PATH"
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [ -z "$SDK" ]; then
  for d in /opt/homebrew/share/android-commandlinetools "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
    [ -d "$d" ] && SDK=$d && break
  done
fi
TOOLS=$SDK/build-tools/34.0.0
ANDROID=$SDK/platforms/android-34/android.jar
[ -f "$ANDROID" ] && [ -d "$TOOLS" ] || { echo "No encuentro el SDK de Android (ANDROID_HOME, platform 34, build-tools 34)." >&2; exit 1; }

GEN=out/gen/dev/mrtin/inicio
rm -rf out && mkdir -p out/classes out/dex "$GEN"

# Las tres listas de texto pasan a Java: las apps (apps.txt), los ajustes de la tele que el inicio
# vuelve a poner (ajustes.txt, compartido con ./tv; el modo juego no, que va por entrada) y los
# nombres y entradas ocultas de partida (entradas.txt).
rules() { grep -vE '^[[:space:]]*(#|$)' "$1"; }
{
  echo "package dev.mrtin.inicio;"
  echo "final class AppList { static final String[] LIST = {"
  rules apps.txt | tr -d ' \t\r' | sed 's/.*/    "&",/'
  echo "}; }"
} > "$GEN/AppList.java"
{
  echo "package dev.mrtin.inicio;"
  echo "final class TvSettingsList { static final String[][] LIST = {"
  rules ajustes.txt | grep -v '^tv_picture_video_game_mode ' | while read -r name want _; do
    case "$name" in *:*) ns=${name%%:*}; name=${name#*:} ;; *) ns=global ;; esac
    echo "    {\"$ns\", \"$name\", \"$want\"},"
  done
  echo "}; }"
} > "$GEN/TvSettingsList.java"
{
  echo "package dev.mrtin.inicio;"
  echo "final class InputDefaults {"
  echo "  static final String[][] NAMES = {"
  rules entradas.txt | awk '$2 != "oculta" { id = $1; $1 = ""; sub(/^ /, ""); printf "    {\"%s\", \"%s\"},\n", id, $0 }'
  echo "  };"
  echo "  static final String[] HIDDEN = {"
  rules entradas.txt | awk '$2 == "oculta" { printf "    \"%s\",\n", $1 }'
  echo "  };"
  echo "}"
} > "$GEN/InputDefaults.java"

"$TOOLS/aapt2" compile --dir res -o out/res.zip
"$TOOLS/aapt2" link -o out/base.apk -I "$ANDROID" --manifest AndroidManifest.xml out/res.zip
find src out/gen -name '*.java' > out/sources.txt
javac -nowarn -Xlint:-options -encoding UTF-8 -source 1.8 -target 1.8 \
  -bootclasspath "$ANDROID:$TOOLS/core-lambda-stubs.jar" -d out/classes @out/sources.txt
find out/classes -name '*.class' > out/classes.txt
"$TOOLS/d8" --min-api 28 --release --lib "$ANDROID" --output out/dex @out/classes.txt
[ "${1:-}" = sin-firma ] && { echo "Compila."; exit 0; }

cp out/base.apk out/unsigned.apk
(cd out/dex && zip -q ../unsigned.apk classes.dex)
"$TOOLS/zipalign" -f 4 out/unsigned.apk out/aligned.apk

# La clave de firma: inicio.jks (no se sube nunca) y su contraseña en el llavero del Mac, que se
# inventa la primera vez. Sin esta misma clave la tele no acepta actualizaciones: guárdala.
KEY=inicio.jks
PASS=$(security find-generic-password -s inicio-firma -w 2>/dev/null || true)
if [ -z "$PASS" ]; then
  [ -f "$KEY" ] && { echo "Está $KEY pero no su contraseña en el llavero (inicio-firma)." >&2; exit 1; }
  PASS=$(openssl rand -base64 24)
  security add-generic-password -s inicio-firma -a "$USER" -w "$PASS"
fi
[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass "$PASS" -keypass "$PASS" -alias inicio \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Inicio" >/dev/null 2>&1
INICIO_PASS=$PASS "$TOOLS/apksigner" sign --ks "$KEY" --ks-pass env:INICIO_PASS --out out/inicio.apk out/aligned.apk
echo "Hecho: out/inicio.apk"
