#!/bin/bash
# =====================================================================================
# Prueba de RESTAURACIÓN (Sesión 31-32): respaldo -> "desastre" -> restauración verificada.
#  1) Ejecuta un respaldo cifrado (mismo script que corre cada 6 h).
#  2) Registra un dato DESPUÉS del respaldo (representa la pérdida máxima = RPO).
#  3) Restaura el respaldo en una BD aparte y compara conteos con producción.
# Salida: evidencias/restore.md con RTO de datos (tiempo de restauración) y RPO.
# =====================================================================================
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=${OUT:-evidencias}; mkdir -p "$OUT"
DC="docker compose"
SQL() { $DC exec -T mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "$0" 2>/dev/null' "$1"; }

T0=$(date +%s%3N)
$DC exec -T db-backup respaldo.sh | tee "$OUT/backup.log"
ARCH=$($DC exec -T db-backup sh -c 'ls -1t /backups/*.enc | head -1' | tr -d '\r')
T_BACKUP=$(date +%s%3N)

# Dato posterior al respaldo (se perdería en un desastre: es el RPO)
SQL "INSERT INTO rentamax.ticket_historial (ticket_id, actor, accion, detalle) VALUES (1,'prueba-restore','COMENTARIO','dato posterior al respaldo')"
sleep 5

T1=$(date +%s%3N)
$DC exec -T db-backup restaurar.sh "$ARCH" rentamax_restore | tee "$OUT/restore.log"
T2=$(date +%s%3N)

cmp_tabla() { echo "$(SQL "SELECT COUNT(*) FROM rentamax.$1") $(SQL "SELECT COUNT(*) FROM rentamax_restore.$1")"; }
{
  echo "# Prueba de respaldo y restauración"
  echo
  echo "| Métrica | Valor |"
  echo "|---|---|"
  echo "| Archivo | \`$(basename "$ARCH")\` (gzip + AES-256, con SHA-256) |"
  seg() { awk -v m="$1" 'BEGIN{printf "%.1f", m/1000}'; }
  echo "| Duración del respaldo | $(seg $((T_BACKUP - T0))) s |"
  echo "| RTO de datos (descifrar + restaurar + verificar) | $(seg $((T2 - T1))) s |"
  echo "| RPO medido en la prueba | $(seg $((T1 - T_BACKUP))) s (datos registrados después del respaldo) |"
  echo "| RPO de diseño | 6 h (frecuencia del respaldo automático) |"
  echo
  echo "| Tabla | Producción | Restaurada | Resultado |"
  echo "|---|---|---|---|"
  ERR=0
  for t in usuario equipo cliente alquiler devolucion ticket ticket_historial; do
    read -r P R <<<"$(cmp_tabla $t)"
    if [ "$t" = "ticket_historial" ]; then
      ESP=$((P - 1)); RES=$([ "$R" = "$ESP" ] && echo "OK (falta solo el dato posterior: RPO)" || { ERR=1; echo "ERROR"; })
    else
      RES=$([ "$P" = "$R" ] && echo "OK" || { ERR=1; echo "ERROR"; })
    fi
    echo "| $t | $P | $R | $RES |"
  done
  echo
  echo "Errores de verificación: $ERR (regla 3-2-1-1-**0**)"
} | tee "$OUT/restore.md"
