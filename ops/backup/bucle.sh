#!/bin/bash
# Programador del respaldo (equivalente a un cron): un respaldo al iniciar y luego cada BACKUP_INTERVAL_SECONDS.
set -u
INTERVALO=${BACKUP_INTERVAL_SECONDS:-21600}
echo "[backup] programado cada ${INTERVALO}s (RPO objetivo = intervalo)"
while true; do
  /usr/local/bin/respaldo.sh || echo "[backup] ERROR: el respaldo falló (revisar runbook RespaldoFallido)"
  sleep "$INTERVALO"
done
