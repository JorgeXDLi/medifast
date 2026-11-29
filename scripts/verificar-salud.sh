#!/usr/bin/env bash
# =============================================================================
# MEDIFAST — verificar-salud.sh
# Comprobación manual del estado de la aplicación desplegada (complementa a
# UptimeRobot). Sale con código 1 si la app o la BD no responden.
#
# Uso:  scripts/verificar-salud.sh [URL_BASE]
#       URL_BASE por defecto: https://medifast-phrl.onrender.com
# =============================================================================
set -euo pipefail

URL="${1:-https://medifast-phrl.onrender.com}"
log() { echo "$(date '+%Y-%m-%d %H:%M:%S') [salud] $*"; }

# Render gratuito puede tardar ~1 min en despertar la instancia
RESPUESTA=$(curl -s -m 90 -w ' %{http_code} %{time_total}' "$URL/actuator/health" || true)
CODIGO=$(echo "$RESPUESTA" | awk '{print $(NF-1)}')
TIEMPO=$(echo "$RESPUESTA" | awk '{print $NF}')

if [ "$CODIGO" = "200" ] && echo "$RESPUESTA" | grep -q '"UP"'; then
  log "OK: $URL/actuator/health respondió UP en ${TIEMPO}s"
else
  log "ALERTA: health respondió HTTP $CODIGO -> $RESPUESTA"
  exit 1
fi

LOGIN=$(curl -s -o /dev/null -m 30 -w '%{http_code} %{time_total}' "$URL/login")
log "Página de login: HTTP ${LOGIN% *} en ${LOGIN#* }s"
