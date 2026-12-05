#!/bin/bash
# =====================================================================================
# Respaldo FULL lógico de la BD RentaMax (Pipeline de la Sesión 32):
#   1) Dump consistente  : mysqldump --single-transaction (sin bloquear la operación, InnoDB)
#   2) Compresión        : gzip -9
#   3) Cifrado           : AES-256-CBC con PBKDF2 (200 000 iteraciones) y sal aleatoria
#   4) Integridad        : SHA-256 del archivo cifrado (.sha256)
#   5) Retención         : borra respaldos con más de BACKUP_KEEP_DAYS días (rotación limpia)
# Variables: MYSQL_HOST, MYSQL_USER, MYSQL_PWD, MYSQL_DATABASE, BACKUP_PASSPHRASE, BACKUP_KEEP_DAYS
# Uso también fuera de Docker (GitHub Actions o la PC): DESTINO=/ruta ./respaldo.sh
# =====================================================================================
set -euo pipefail
DESTINO=${DESTINO:-/backups}
BD=${MYSQL_DATABASE:-rentamax}
: "${BACKUP_PASSPHRASE:?Falta BACKUP_PASSPHRASE}"
mkdir -p "$DESTINO"
SELLO=$(date +%Y%m%d-%H%M%S)
ARCHIVO="$DESTINO/rentamax-$SELLO.sql.gz.enc"
INICIO=$(date +%s)

mysqldump --host="${MYSQL_HOST:-localhost}" --port="${MYSQL_PORT:-3306}" --user="${MYSQL_USER:-root}" \
  ${MYSQL_SSL_MODE:+--ssl-mode=$MYSQL_SSL_MODE} \
  --single-transaction --routines --triggers --no-tablespaces --set-gtid-purged=OFF \
  --databases "$BD" \
  | gzip -9 \
  | openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -pass env:BACKUP_PASSPHRASE -out "$ARCHIVO"

( cd "$DESTINO" && sha256sum "$(basename "$ARCHIVO")" > "$(basename "$ARCHIVO").sha256" )
TAM=$(du -h "$ARCHIVO" | cut -f1)
DUR=$(( $(date +%s) - INICIO ))
echo "[backup] OK $(basename "$ARCHIVO") tamaño=$TAM duración=${DUR}s"

# Retención
find "$DESTINO" -name 'rentamax-*.sql.gz.enc*' -mtime +"${BACKUP_KEEP_DAYS:-14}" -print -delete \
  | sed 's/^/[backup] retención: eliminado /' || true
