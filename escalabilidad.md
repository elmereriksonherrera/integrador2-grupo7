# Escalabilidad horizontal (k6, 60 usuarios virtuales, 60 s, réplicas de 0.5 CPU)

| Escenario | Peticiones | RPS | Promedio (ms) | p95 (ms) | Errores |
|---|---|---|---|---|---|
| 1-replica | 16229 | 252.2 | 172 | 396 | 0 % |
| 3-replicas | 31825 | 524.1 | 63 | 276 | 0 % |

Mejora de throughput: x2.08 · p95: 396 ms -> 276 ms
