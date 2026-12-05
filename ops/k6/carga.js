/* global __ENV */
// =====================================================================================
// Prueba de carga y escalabilidad con k6 (Sesión 30, taller paso 2).
//   docker run --rm --network host -v $PWD/k6:/k6 -e BASE_URL=http://localhost:8088 \
//     -e EMAIL=... -e PASS=... -e VUS=20 -e DURACION=60s grafana/k6 run /k6/carga.js
// Cada usuario virtual: lista equipos y alquileres (endpoints autenticados que leen MySQL).
// =====================================================================================
import http from "k6/http";
import { check, sleep } from "k6";

const BASE = __ENV.BASE_URL || "http://localhost:8088";
const VUS = Number(__ENV.VUS || 20);

export const options = {
  scenarios: {
    carga: { executor: "constant-vus", vus: VUS, duration: __ENV.DURACION || "60s" },
  },
  thresholds: {
    http_req_failed: ["rate<0.01"],      // < 1 % de errores
    http_req_duration: ["p(95)<1000"],    // SLA: p95 < 1 s
  },
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "max"],
};

export function setup() {
  const r = http.post(`${BASE}/api/auth/login`, JSON.stringify({ email: __ENV.EMAIL, password: __ENV.PASS }), {
    headers: { "Content-Type": "application/json" },
  });
  return { token: r.json("token") };
}

export default function (data) {
  const h = { headers: { Authorization: `Bearer ${data.token}` } };
  const a = http.get(`${BASE}/api/equipos`, h);
  const b = http.get(`${BASE}/api/alquileres`, h);
  check(a, { "equipos 200": (r) => r.status === 200 });
  check(b, { "alquileres 200": (r) => r.status === 200 });
  sleep(Number(__ENV.PAUSA || 0.1));
}

export function handleSummary(data) {
  const m = data.metrics;
  const fila = {
    escenario: __ENV.ESCENARIO || "carga",
    vus: VUS,
    peticiones: m.http_reqs.values.count,
    rps: Number(m.http_reqs.values.rate.toFixed(1)),
    p95_ms: Number(m.http_req_duration.values["p(95)"].toFixed(0)),
    promedio_ms: Number(m.http_req_duration.values.avg.toFixed(0)),
    errores_pct: Number((m.http_req_failed.values.rate * 100).toFixed(2)),
  };
  return {
    stdout: JSON.stringify(fila) + "\n",
    [`/k6/resultado-${fila.escenario}.json`]: JSON.stringify(fila),
  };
}
