# Monitoreo y gestión de eventos

## 1. Arquitectura (modelo pull)

```
App (Spring Boot)          Prometheus              Grafana                 Alertmanager            RentaMax
/actuator/prometheus  -->  scrape cada 15 s  -->   panel en tiempo real
(Micrometer)               reglas de alerta  ------------------------->   agrupa, deduplica -->   POST /api/monitoreo/alertas
blackbox-exporter     -->  sondas sintéticas                               inhibe                   ticket P1/P2 automático
```

- **Métricas** (números): Micrometer publica latencia, tráfico, errores, CPU, memoria y pool HikariCP; más métricas de negocio (`rentamax_alquileres_creados_total`, `rentamax_devoluciones_total`, `rentamax_incidentes_creados_total`, `rentamax_incidentes_abiertos`).
- **Logs** (bitácoras): en producción, JSON estructurado (formato ECS) con `requestId`; Nginx registra la réplica que atendió (`upstream=`).
- **Trazas** (recorrido): cada petición lleva `X-Request-Id` (Nginx → API → log), que el usuario puede citar en su ticket.
- Las métricas se publican en el puerto de gestión 9091, **solo en la red interna de Docker**. En Render solo se expone `/actuator/health`.

## 2. Clasificación de eventos

| Tipo | Ejemplo | Acción |
|---|---|---|
| Informativo | Respaldo completado, réplica iniciada | Solo log |
| Advertencia (warning) | CPU > 85 % 5 min, p95 > 1 s, pool de conexiones saturado | Ticket P2 automático |
| Crítico (error) | Réplica caída, errores 5xx > 5 %, servicio o producción sin respuesta | Ticket P1 automático |

## 3. Reglas de alerta (`ops/prometheus/alertas.yml`)

| Alerta | Señal dorada | Condición | Ventana | Severidad |
|---|---|---|---|---|
| InstanciaApiCaida | Disponibilidad | `up == 0` | 30 s | critical |
| ServicioNoDisponible | Disponibilidad | sonda por Nginx falla | 1 min | critical |
| ProduccionNoDisponible | Disponibilidad | sonda a Render/Vercel falla | 3 min | critical |
| ErroresHttp5xxAltos | Errores | `5xx / total > 5 %` | 5 min | critical |
| LatenciaP95Alta | Latencia | `p95 > 1 s` (SLA) | 5 min | warning |
| CpuAlta | Saturación | `process_cpu_usage > 85 %` | 5 min | warning |
| MemoriaHeapAlta | Saturación | `heap > 90 %` | 5 min | warning |
| PoolConexionesSaturado | Saturación | `hikaricp_connections_pending > 0` | 2 min | warning |

Contra la fatiga de alertas: ventanas sostenidas (`for`), agrupación por `alertname + instance`, `repeat_interval` de 1 h, deduplicación en el backend (una alerta repetida agrega historial y no abre otro ticket), inhibición de warnings cuando el servicio completo está caído y runbook en cada alerta.

## 4. Panel de Grafana "RentaMax - Operacion del servicio"

Provisionado automáticamente (`ops/grafana/dashboards/rentamax.json`). Incluye los 4 paneles mínimos pedidos en la Sesión 30:
1. **Gauge CPU / RAM** por réplica con semáforo verde (< 70 %), ámbar y rojo (≥ 85 %).
2. **Serie temporal de peticiones por minuto** por réplica (evidencia el balanceo).
3. **Latencia p95** por réplica con la línea del SLA (1 s).
4. **Historial de alertas** (disparos y resoluciones).

Además: réplicas activas, disponibilidad de la última hora, estado de producción, tasa de errores 5xx, incidentes abiertos, errores por código HTTP, pool de conexiones, operaciones del negocio e incidentes por origen.

## 5. Monitoreo de producción

- Prometheus sondea `https://rentamax-backend.onrender.com/api/health` y el front de Vercel con blackbox-exporter.
- El workflow `monitoreo-uptime.yml` (cada 10 min) abre un Issue P1 "[Monitoreo] Producción no disponible" si falla y lo cierra al recuperarse.
