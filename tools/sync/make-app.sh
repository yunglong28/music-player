#!/bin/bash
# Crea "Sincronizza Lettore.app" in ~/Applications, collegata a questa cartella del repository.
# Da rilanciare solo se sposti il repository: gli aggiornamenti con git pull valgono subito.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$HOME/Applications/Sincronizza Lettore.app"

rm -rf "$APP"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources" "$HOME/Library/Logs"

cat > "$APP/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>CFBundleName</key><string>Sincronizza Lettore</string>
  <key>CFBundleDisplayName</key><string>Sincronizza Lettore</string>
  <key>CFBundleIdentifier</key><string>eu.alessandroylongo.lettore.sync</string>
  <key>CFBundleExecutable</key><string>lettore-sync</string>
  <key>CFBundleIconFile</key><string>AppIcon</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>1.0</string>
  <key>LSMinimumSystemVersion</key><string>11.0</string>
  <!-- Nessuna finestra propria: l'interfaccia è la pagina nel browser. -->
  <key>LSUIElement</key><true/>
</dict>
</plist>
PLIST

cat > "$APP/Contents/MacOS/lettore-sync" <<LAUNCHER
#!/bin/bash
# Si chiude da solo 45 secondi dopo la chiusura della pagina.
exec /usr/bin/python3 "$HERE/lettore_sync.py" --idle-exit 45 >> "\$HOME/Library/Logs/Sincronizza Lettore.log" 2>&1
LAUNCHER
chmod +x "$APP/Contents/MacOS/lettore-sync"

# Icona: dal PNG del repository ai formati richiesti da macOS.
ICONSET="$(mktemp -d)/AppIcon.iconset"
mkdir -p "$ICONSET"
for size in 16 32 128 256 512; do
  sips -z $size $size "$HERE/icon.png" --out "$ICONSET/icon_${size}x${size}.png" >/dev/null
  sips -z $((size * 2)) $((size * 2)) "$HERE/icon.png" --out "$ICONSET/icon_${size}x${size}@2x.png" >/dev/null
done
iconutil -c icns "$ICONSET" -o "$APP/Contents/Resources/AppIcon.icns"

touch "$APP"
echo "Creata: $APP"
echo "Aprila da Applicazioni o trascinala nel Dock."
