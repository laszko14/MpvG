#!/bin/bash
# PreToolUse (Edit|Write): blokuje edycję kluczy, sekretów i binariów. Wymaga jq.
f=$(jq -er '.tool_input.file_path // ""') || { echo "Zablokowano: nie można odczytać wejścia hooka (czy jest jq?)" >&2; exit 2; }
case "${f##*/}" in
  *.jks|*.keystore|*.p12|*.pem|*.aar|keystore.properties|local.properties|.env|.env.*|gradle-wrapper.jar)
    echo "Zablokowano edycję chronionego pliku: $f" >&2
    exit 2 ;;
esac
exit 0
