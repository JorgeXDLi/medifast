#!/usr/bin/env bash
# =============================================================================
# MEDIFAST — backup.sh
# Respaldo lógico de la BD (mysqldump) comprimido, verificado y con rotación.
# Lo ejecuta a diario .github/workflows/backup-bd.yml; también sirve a mano.
# Procedimiento completo: docs/plan-mantenimiento.md
#
# Variables de entorno (las credenciales nunca van en el repositorio):
#   MEDIFAST_BACKUP_HOST      host de MySQL (Enzonic en producción)   [obligatoria]
#   MEDIFAST_BACKUP_PORT      puerto                                  [3306]
#   MEDIFAST_BACKUP_USER      usuario con SELECT, SHOW VIEW, EVENT, TRIGGER [obligatoria]
#   MEDIFAST_BACKUP_PASSWORD  contraseña                              [obligatoria]
#   MEDIFAST_BACKUP_DB        esquema                                 [medifast]
#   MEDIFAST_BACKUP_DIR       carpeta destino                         [backups]
#   MEDIFAST_BACKUP_RETENCION días que se conservan los respaldos     [7]
#
# Uso:  MEDIFAST_BACKUP_HOST=... MEDIFAST_BACKUP_USER=... MEDIFAST_BACKUP_PASSWORD=... scripts/backup.sh
# =============================================================================
set -euo pipefail

HOST="${MEDIFAST_BACKUP_HOST:?Falta MEDIFAST_BACKUP_HOST}"
USUARIO="${MEDIFAST_BACKUP_USER:?Falta MEDIFAST_BACKUP_USER}"
: "${MEDIFAST_BACKUP_PASSWORD:?Falta MEDIFAST_BACKUP_PASSWORD}"
PUERTO="${MEDIFAST_BACKUP_PORT:-3306}"
BD="${MEDIFAST_BACKUP_DB:-medifast}"
DESTINO="${MEDIFAST_BACKUP_DIR:-backups}"
RETENCION="${MEDIFAST_BACKUP_RETENCION:-7}"

# La contraseña va por variable de entorno, no por argumento (no aparece en `ps`)
export MYSQL_PWD="$MEDIFAST_BACKUP_PASSWORD"

mkdir -p "$DESTINO"
MARCA="$(date +%Y%m%d_%H%M%S)"
ARCHIVO="$DESTINO/medifast_${MARCA}.sql.gz"

log() { echo "$(date '+%Y-%m-%d %H:%M:%S') [backup] $*"; }

log "Iniciando respaldo de '$BD' en $HOST:$PUERTO"
# --single-transaction: copia consistente sin bloquear tablas InnoDB
# --routines --events --triggers: incluye el evento ev_vencer_reservas (RF16)
# --no-tablespaces: no requiere el privilegio PROCESS (usuarios de hosting compartido)
mysqldump \
  --host="$HOST" --port="$PUERTO" --user="$USUARIO" \
  --single-transaction --routines --events --triggers \
  --no-tablespaces --set-gtid-purged=OFF --default-character-set=utf8mb4 \
  --databases "$BD" \
  | gzip -9 > "$ARCHIVO"

# Verificación: el gzip es íntegro y mysqldump terminó el volcado completo
gzip -t "$ARCHIVO"
if ! gzip -dc "$ARCHIVO" | tail -n 1 | grep -q "Dump completed"; then
  log "ERROR: el respaldo está incompleto ($ARCHIVO)"
  rm -f "$ARCHIVO"
  exit 1
fi

TABLAS=$(gzip -dc "$ARCHIVO" | grep -c "^CREATE TABLE" || true)
log "Respaldo OK: $ARCHIVO ($(du -h "$ARCHIVO" | cut -f1), $TABLAS tablas)"

# Rotación: borra respaldos más antiguos que la retención
BORRADOS=$(find "$DESTINO" -name 'medifast_*.sql.gz' -type f -mtime +"$RETENCION" -print -delete | wc -l)
log "Rotación: $BORRADOS respaldo(s) con más de $RETENCION días eliminados"
