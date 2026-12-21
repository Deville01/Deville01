#!/usr/bin/env bash
# Downloads Beta's offline voice models from the official Vosk site into app/src/main/assets.
set -euo pipefail
cd "$(dirname "$0")"
A=app/src/main/assets
mkdir -p "$A"
get() { # <zip name> <asset folder>
  [ -f "$A/$2/uuid" ] && { echo "$2 already present"; return; }
  tmp=$(mktemp -d)
  curl -fL --retry 3 -o "$tmp/m.zip" "https://alphacephei.com/vosk/models/$1.zip"
  unzip -q "$tmp/m.zip" -d "$tmp"
  rm -rf "$A/$2"; mv "$tmp/$1" "$A/$2"; rm -f "$A/$2/README"
  echo "$1" > "$A/$2/uuid"   # Vosk's StorageService re-unpacks when this changes
  rm -rf "$tmp"; echo "$2 ready"
}
get vosk-model-small-en-in-0.4 model-wake   # "Hey Beta" wake word
get vosk-model-small-hi-0.22   model-hi     # Hindi commands (fallback engine)
