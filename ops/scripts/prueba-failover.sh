#!/bin/bash
# =====================================================================================
# Prueba de ALTA DISPONIBILIDAD (Sesión 32, taller paso 3): simula la caída de una réplica
# mientras llegan peticiones y mide el impacto real.
#   1) Envía peticiones continuas a /api/health por el balanceador (5 por segundo).
#   2) A los 15 s "mata" api1 (docker kill = caída abrupta, como un fallo de nodo).
#   3) Espera a que Prometheus dispare InstanciaApiCaida y Alertmanager cree el ticket P1.
#   4) Levanta api1 de nuevo y mide cuánto tarda en volver al pool.
# Salida: evidencias/failover.csv y evidencias/failover.md (RTO, errores, reparto por réplica).
# =====================================================================================
set -uo pipefail
cd "$(dirname "$0")/.."
URL=${URL:-http://localhost:8088/api/health}
OUT=${OUT:-evidencias}
ESPERA_ALERTA=${ESPERA_ALERTA:-75}
mkdir -p "$OUT"
CSV="$OUT/failover.csv"
echo "epoch_ms,http,instancia" > "$CSV"

carga() {
  while [ -f /tmp/failover.run ]; do
    local t; t=$(date +%s%3N)
    local r; r=$(curl -s -o /dev/null -m 5 -D - -w '%{http_code}' "$URL" 2>/dev/null | tr -d '\r')
    local code="${r: -3}"
    local inst; inst=$(echo "$r" | grep -i '^x-instancia:' | awk '{print $2}')
    echo "$t,${code:-000},${inst:-ninguna}" >> "$CSV"
    sleep 0.2
  done
}

touch /tmp/failover.run
carga &
PID=$!
sleep 15
T_CAIDA=$(date +%s%3N)
echo "[failover] $(date +%T) docker kill api1 (caída abrupta)"
docker compose kill api1 >/dev/null
echo "[failover] esperando ${ESPERA_ALERTA}s para que el monitoreo detecte y abra el ticket..."
sleep "$ESPERA_ALERTA"
ALERTAS=$(curl -s http://localhost:9090/api/v1/alerts | jq -c '[.data.alerts[]|select(.labels.alertname=="InstanciaApiCaida")|{estado:.state,instancia:.labels.instance}]')
echo "[failover] alertas activas: $ALERTAS"
T_INICIO=$(date +%s%3N)
echo "[failover] $(date +%T) docker start api1"
docker compose start api1 >/dev/null
# Espera a que api1 vuelva a atender peticiones a través de Nginx
VUELTA=""
for i in $(seq 1 120); do
  if tail -n 15 "$CSV" | grep -q ',api1$'; then VUELTA=$(date +%s%3N); break; fi
  sleep 1
done
sleep 10
rm -f /tmp/failover.run; wait $PID 2>/dev/null

python3 - "$CSV" "$T_CAIDA" "$T_INICIO" "${VUELTA:-0}" "$ALERTAS" > "$OUT/failover.md" <<'PY'
import csv, sys, collections, json
csvf, caida, inicio, vuelta, alertas = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
rows = [(int(r["epoch_ms"]), r["http"], r["instancia"]) for r in csv.DictReader(open(csvf))]
tot = len(rows); err = [r for r in rows if r[1] != "200"]
antes = collections.Counter(r[2] for r in rows if r[0] < caida)
durante = collections.Counter(r[2] for r in rows if caida <= r[0] < inicio)
despues = collections.Counter(r[2] for r in rows if vuelta and r[0] >= vuelta)
# RTO percibido: ventana más larga de errores consecutivos
maxv, cur, ini = 0, 0, None
for t, c, _ in rows:
    if c != "200":
        ini = ini or t; cur = t - ini
        maxv = max(maxv, cur)
    else:
        ini = None
fmt = lambda c: ", ".join(f"{k}: {v}" for k, v in sorted(c.items())) or "—"
print("# Prueba de failover (alta disponibilidad)\n")
print("| Métrica | Valor |\n|---|---|")
print(f"| Peticiones enviadas | {tot} |")
print(f"| Peticiones fallidas | {len(err)} ({(len(err)/tot*100 if tot else 0):.2f} %) |")
print(f"| Disponibilidad durante la prueba | {((tot-len(err))/tot*100 if tot else 0):.2f} % |")
print(f"| RTO percibido por el usuario (mayor ventana de errores) | {maxv/1000:.1f} s |")
print(f"| Tiempo de reincorporación de api1 al pool tras reiniciarla | {((vuelta-inicio)/1000 if vuelta else float('nan')):.1f} s |")
print(f"| Reparto antes de la caída | {fmt(antes)} |")
print(f"| Reparto con api1 caída | {fmt(durante)} |")
print(f"| Reparto tras la recuperación | {fmt(despues)} |")
print(f"| Alerta en Prometheus | {alertas} |")
PY
cat "$OUT/failover.md"
