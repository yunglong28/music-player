#!/usr/bin/env bash
# Rimette le app tolte da debloat.sh. Gli APK sono ancora sul telefono:
# install-existing li riattiva per l'utente principale.

set -euo pipefail

# Usa l'adb accanto allo script se c'è (cartella platform-tools), altrimenti quello nel PATH.
ADB="$(dirname "$0")/adb"
[[ -x "$ADB" ]] || ADB=adb

# Stesso elenco di debloat.sh (compatibile con la bash 3 di macOS).
sed -n '/^PACKAGES=(/,/^)/p' "$(dirname "$0")/debloat.sh" \
  | grep -E '^[[:space:]]+[a-z]' | awk '{print $1}' \
  | while read -r pkg; do
      result=$("$ADB" shell cmd package install-existing "$pkg" < /dev/null 2>&1 | tr -d '\r') || true
      echo "$pkg: $result"
    done
