# Escalabilidad horizontal (k6, 60 usuarios virtuales, 60 s, réplicas de 0.5 CPU)

| Escenario | Peticiones | RPS | Promedio (ms) | p95 (ms) | Errores |
|---|---|---|---|---|---|
| 1-replica | 8687 | 138.7 | 366 | 904 | 0 % |
| 3-replicas | 20833 | 341.4 | 123 | 516 | 0 % |

Mejora de throughput: x2.46 · p95: 904 ms -> 516 ms
