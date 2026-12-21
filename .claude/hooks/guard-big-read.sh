#!/bin/bash
# PreToolUse (Read): duże pliki tekstowe tylko fragmentami (z limit).
in=$(cat)
f=$(jq -r '.tool_input.file_path // ""' <<<"$in")
[ -n "$(jq -r '.tool_input.limit // ""' <<<"$in")" ] && exit 0
[ -f "$f" ] || exit 0
case "$f" in *.kt|*.kts|*.xml|*.json|*.lua|*.md) ;; *) exit 0 ;; esac
n=$(wc -l < "$f")
if [ "$n" -gt 1200 ]; then
  echo "Plik ma $n linii. Najpierw grep -n, potem Read z offset i limit (do ok. 300 linii)." >&2
  exit 2
fi
exit 0
