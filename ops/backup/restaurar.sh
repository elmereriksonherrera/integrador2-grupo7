#!/bin/bash
# =====================================================================================
# Restauración (y prueba de restauración) de un respaldo cifrado.
#   ./restaurar.sh <archivo.sql.gz.enc> [bd_destino]
# 1) Verifica el SHA-256  2) Descifra AES-256  3) Restaura en bd_destino (por defecto "rentamax_restore",
# una BD aparte: la prueba NUNCA pisa producción)  4) Imprime los conteos por tabla.
# "Un backup sin restore verificado no existe" (Sesión 31, regla 3-2-1-1-0: 0 errores).
# =====================================================================================
set -euo pipefail
ARCHIVO=${1:?Indique el archivo .sql.gz.enc}
DESTINO_BD=${2:-rentamax_restore}
: "${BACKUP_PASSPHRASE:?Falta BACKUP_PASSPHRASE}"
M="mysql --host=${MYSQL_HOST:-localhost} --port=${MYSQL_PORT:-3306} --user=${MYSQL_USER:-root} ${MYSQL_SSL_MODE:+--ssl-mode=$MYSQL_SSL_MODE}"

if [ -f "$ARCHIVO.sha256" ]; then
  ( cd "$(dirname "$ARCHIVO")" && sha256sum -c "$(basename "$ARCHIVO").sha256" )
fi
$M -e "DROP DATABASE IF EXISTS \`$DESTINO_BD\`; CREATE DATABASE \`$DESTINO_BD\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass env:BACKUP_PASSPHRASE -in "$ARCHIVO" \
  | gunzip \
  | sed -e "s/^CREATE DATABASE .*\`rentamax\`.*;$//" -e "s/^USE \`rentamax\`;$/USE \`$DESTINO_BD\`;/" \
  | $M "$DESTINO_BD"
echo "[restore] Restaurado en $DESTINO_BD. Conteos:"
$M --table -e "
SELECT 'equipo' tabla, COUNT(*) filas FROM \`$DESTINO_BD\`.equipo
UNION ALL SELECT 'cliente', COUNT(*) FROM \`$DESTINO_BD\`.cliente
UNION ALL SELECT 'alquiler', COUNT(*) FROM \`$DESTINO_BD\`.alquiler
UNION ALL SELECT 'devolucion', COUNT(*) FROM \`$DESTINO_BD\`.devolucion
UNION ALL SELECT 'ticket', COUNT(*) FROM \`$DESTINO_BD\`.ticket
UNION ALL SELECT 'usuario', COUNT(*) FROM \`$DESTINO_BD\`.usuario;"
