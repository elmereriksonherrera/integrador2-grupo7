#!/bin/bash
# Programador del respaldo (equivalente a un cron): un respaldo al iniciar y luego cada BACKUP_INTERVAL_SECONDS.
set -u
INTERVALO=${BACKUP_INTERVAL_SECONDS:-21600}
echo "[backup] programado cada ${INTERVALO}s (RPO objetivo = intervalo)"
while true; do
  ok=0
  for intento in 1 2 3 4 5; do
    if /usr/local/bin/respaldo.sh; then ok=1; break; fi
    echo "[backup] intento $intento fallido; reintento en 30 s"; sleep 30
  done
  [ "$ok" = 1 ] || echo "[backup] ERROR: el respaldo falló 5 veces (revisar runbook RespaldoFallido)"
  sleep "$INTERVALO"
done
