#!/usr/bin/env bash
# Rimuove le app superflue da un Galaxy A6 (2018), One UI 2 / Android 10.
#
# Le app vengono tolte solo per l'utente principale (pm uninstall --user 0):
# il sistema resta integro e tools/restore.sh le rimette tutte.
# Non tocca servizi di sistema, tastiera, impostazioni né il launcher Samsung,
# che resta come riserva se Lettore non dovesse avviarsi.
#
# Uso: telefono collegato via USB con Debug USB attivo, poi
#   ./tools/debloat.sh            mostra cosa verrebbe rimosso
#   ./tools/debloat.sh --apply    rimuove davvero

set -euo pipefail

# Usa l'adb accanto allo script se c'è (cartella platform-tools), altrimenti quello nel PATH.
ADB="$(dirname "$0")/adb"
[[ -x "$ADB" ]] || ADB=adb

PACKAGES=(
  # Browser e navigazione
  com.sec.android.app.sbrowser
  com.android.chrome
  com.google.android.googlequicksearchbox
  # Store
  com.android.vending
  com.sec.android.app.samsungapps
  # Video, social, streaming
  com.google.android.youtube
  com.google.android.videos
  com.google.android.apps.youtube.music
  com.google.android.music
  com.facebook.katana
  com.facebook.system
  com.facebook.appmanager
  com.facebook.services
  com.instagram.android
  com.netflix.mediaclient
  com.spotify.music
  com.linkedin.android
  # Posta, messaggi, mappe, foto
  com.google.android.gm
  com.samsung.android.email.provider
  com.google.android.apps.maps
  com.google.android.apps.photos
  com.sec.android.gallery3d
  # Fotocamera
  com.sec.android.app.camera
  # Bixby e assistenti
  com.samsung.android.bixby.agent
  com.samsung.android.bixby.wakeup
  com.samsung.android.app.spage
  com.samsung.android.visionintelligence
  com.samsung.android.bixbyvision.framework
  # Strumenti Samsung e Microsoft
  com.samsung.android.game.gamehome
  com.samsung.android.game.gametools
  com.samsung.android.app.tips
  com.samsung.android.app.notes
  com.samsung.android.calendar
  com.sec.android.app.popupcalculator
  com.samsung.android.voc
  com.samsung.android.app.watchmanagerstub
  com.microsoft.skydrive
  com.microsoft.office.excel
  com.microsoft.office.word
  com.microsoft.office.powerpoint
  com.google.android.apps.docs
  # Lettori musicali concorrenti
  com.sec.android.app.music
  com.samsung.android.app.soundpicker
)

APPLY=false
[[ "${1:-}" == "--apply" ]] && APPLY=true

command -v "$ADB" >/dev/null || { echo "adb non trovato: installa Android Platform Tools."; exit 1; }
"$ADB" get-state >/dev/null 2>&1 || { echo "Nessun telefono collegato o Debug USB non autorizzato."; exit 1; }

model=$("$ADB" shell getprop ro.product.model | tr -d '\r')
android=$("$ADB" shell getprop ro.build.version.release | tr -d '\r')
echo "Telefono: $model, Android $android"
[[ "$model" == SM-A600* ]] || echo "Attenzione: lo script è pensato per SM-A600 (Galaxy A6 2018)."

installed=$("$ADB" shell pm list packages | tr -d '\r' | sed 's/^package://')

for pkg in "${PACKAGES[@]}"; do
  if grep -qx "$pkg" <<<"$installed"; then
    if $APPLY; then
      result=$("$ADB" shell pm uninstall -k --user 0 "$pkg" | tr -d '\r')
      echo "$pkg: $result"
    else
      echo "da rimuovere: $pkg"
    fi
  fi
done

$APPLY || echo "Simulazione. Per applicare: $0 --apply"
