#!/usr/bin/env bash
# =============================================================================
# MEDIFAST — restore.sh
# Restaura un respaldo generado por backup.sh y verifica las tablas principales.
# ¡Reemplaza las tablas existentes del esquema medifast! (DROP TABLE + CREATE)
#
# Variables de entorno:
#   MEDIFAST_RESTORE_HOST      [127.0.0.1]  (por defecto el MySQL de docker-compose)
#   MEDIFAST_RESTORE_PORT      [3306]
#   MEDIFAST_RESTORE_USER      [root]
#   MEDIFAST_RESTORE_PASSWORD  [root]
#   MEDIFAST_RESTORE_DB        [medifast]
#
# Uso:  scripts/restore.sh backups/medifast_20261128_070000.sql.gz [--si]
#       --si  no pide confirmación (lo usa el workflow de prueba de restauración)
# =============================================================================
set -euo pipefail

ARCHIVO="${1:?Uso: scripts/restore.sh <respaldo.sql.gz> [--si]}"
CONFIRMADO="${2:-}"
HOST="${MEDIFAST_RESTORE_HOST:-127.0.0.1}"
PUERTO="${MEDIFAST_RESTORE_PORT:-3306}"
USUARIO="${MEDIFAST_RESTORE_USER:-root}"
BD="${MEDIFAST_RESTORE_DB:-medifast}"
export MYSQL_PWD="${MEDIFAST_RESTORE_PASSWORD:-root}"

log() { echo "$(date '+%Y-%m-%d %H:%M:%S') [restore] $*"; }

[ -f "$ARCHIVO" ] || { log "ERROR: no existe $ARCHIVO"; exit 1; }
gzip -t "$ARCHIVO"

if [ "$CONFIRMADO" != "--si" ]; then
  read -r -p "Se reemplazará '$BD' en $HOST:$PUERTO con $ARCHIVO. ¿Continuar? (s/N) " RESPUESTA
  [ "$RESPUESTA" = "s" ] || { log "Cancelado"; exit 0; }
fi

log "Restaurando $ARCHIVO en $HOST:$PUERTO"
gzip -dc "$ARCHIVO" | mysql --host="$HOST" --port="$PUERTO" --user="$USUARIO" --default-character-set=utf8mb4

# Verificación: conteo de filas de las tablas clave
for TABLA in usuario paciente medico cita pago horario; do
  FILAS=$(mysql --host="$HOST" --port="$PUERTO" --user="$USUARIO" -N -e "SELECT COUNT(*) FROM $BD.$TABLA")
  log "  $TABLA: $FILAS filas"
done
EVENTOS=$(mysql --host="$HOST" --port="$PUERTO" --user="$USUARIO" -N \
  -e "SELECT COUNT(*) FROM information_schema.events WHERE event_schema='$BD'")
log "  eventos programados: $EVENTOS (se espera ev_vencer_reservas)"
log "Restauración completada"
