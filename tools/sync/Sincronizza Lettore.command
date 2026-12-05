#!/bin/bash
# Doppio clic dal Finder: apre lo strumento di sincronizzazione nel browser.
cd "$(dirname "$0")" || exit 1
exec /usr/bin/python3 lettore_sync.py
