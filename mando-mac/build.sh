#!/bin/sh
# Compila mando-mac/out/Mando.app; con "instalar", la copia también a /Aplicaciones.
# Necesita Xcode o sus herramientas (xcode-select --install) y adb.
set -e
cd "$(dirname "$0")"
REPO=$(cd .. && pwd)
APP=out/Mando.app
rm -rf "$APP"; mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
swiftc -O -swift-version 5 -parse-as-library -target "$(uname -m)-apple-macosx14.0" \
  Mando.swift -o "$APP/Contents/MacOS/Mando"

# El icono se dibuja en código (icono.swift) y se guarda en todos los tamaños. Su nombre lleva la huella
# del dibujo: con el mismo nombre, macOS seguiría enseñando el anterior, que guarda en caché.
ICON=Mando-$(md5 -q icono.swift | cut -c1-8)
SET=out/Mando.iconset
rm -rf "$SET"; mkdir -p "$SET"
swiftc -swift-version 5 -parse-as-library icono.swift -o out/icono
out/icono out/icono.png
for n in 16 32 128 256 512; do
  sips -z $n $n out/icono.png --out "$SET/icon_${n}x$n.png" >/dev/null
  sips -z $((n * 2)) $((n * 2)) out/icono.png --out "$SET/icon_${n}x$n@2x.png" >/dev/null
done
iconutil -c icns "$SET" -o "$APP/Contents/Resources/$ICON.icns"
rm -rf "$SET" out/icono out/icono.png

cat > "$APP/Contents/Info.plist" <<P
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>CFBundleName</key><string>Mando</string>
  <key>CFBundleExecutable</key><string>Mando</string>
  <key>CFBundleIdentifier</key><string>local.tvlauncher.mando</string>
  <key>CFBundleIconFile</key><string>$ICON</string>
  <key>CFBundleVersion</key><string>$(date +%Y%m%d%H%M%S)</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>1.0</string>
  <key>LSMinimumSystemVersion</key><string>14.0</string>
  <key>NSHighResolutionCapable</key><true/>
  <key>NSLocalNetworkUsageDescription</key><string>Para encontrar la tele y manejarla.</string>
  <key>TVIPFile</key><string>$REPO/.tv-ip</string>
</dict></plist>
P
codesign --force --sign - "$APP"
echo "Hecho: mando-mac/$APP"
if [ "${1:-}" = instalar ]; then
  rm -rf /Applications/Mando.app
  ditto "$APP" /Applications/Mando.app
  /System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -f /Applications/Mando.app
  echo "Instalada en /Applications/Mando.app"
fi
