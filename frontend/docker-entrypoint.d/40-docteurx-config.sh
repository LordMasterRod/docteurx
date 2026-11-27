#!/bin/sh
# Écrit la configuration publique du frontend à partir des variables d'environnement.
set -eu
cible=/usr/share/nginx/html/config.js
api="${API_URL:-}"
# Retire une éventuelle barre finale
api="${api%/}"
if [ -n "$api" ]; then
  printf 'window.DX_API_BASE = "%s";\n' "$api" > "$cible"
  echo "docteurx: API configurée sur $api"
else
  printf '/* API_URL non définie : appels vers /api sur la même origine, ou mode démo. */\n' > "$cible"
  echo "docteurx: API_URL vide, mode démo si aucune API ne répond"
fi
