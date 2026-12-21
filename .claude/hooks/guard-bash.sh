#!/bin/bash
# PreToolUse (Bash): zatrzymuje typowe pomyłki. To nie jest szczelna granica bezpieczeństwa. Wymaga jq.
cmd=$(jq -er '.tool_input.command // ""') || { echo "Zablokowano: nie można odczytać wejścia hooka (czy jest jq?)" >&2; exit 2; }
block() { echo "Zablokowano: $1" >&2; exit 2; }
has() { grep -Eq "$1" <<<"$cmd"; }

has 'git push[^;&|]* (--force|-f( |$))' && block "force push"
has 'git add ([^;&|]* )?(-A|--all|\.)( |$|[;&|])' && block "git add -A lub git add . (dodawaj pliki jawnie)"
has '\.(jks|keystore|p12)([^[:alnum:]]|$)|keystore\.properties' && block "dostęp do klucza podpisu"
has 'gh (secret|auth token)' && block "operacje na sekretach lub tokenach"
has '(^|[;&|(])[[:space:]]*(env|printenv)([[:space:]]*$|[[:space:]]*[;&|)]|[[:space:]]+[A-Z_]+[[:space:]]*$)' && block "wypisywanie zmiennych środowiskowych"
has '\$\{?(CLAUDE_CODE_OAUTH_TOKEN|GITHUB_TOKEN|GH_TOKEN)' && block "odczyt tokenów"
exit 0
