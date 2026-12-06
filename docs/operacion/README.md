# Operación del servicio RentaMax (Unidad 4 · ISO/IEC 20000-1)

| Documento | Contenido | Cláusula ISO/IEC 20000-1 |
|---|---|---|
| [gestion-incidentes.md](gestion-incidentes.md) | Proceso, matriz impacto × urgencia, SLA, niveles de soporte, herramientas | 8.6.1 Gestión de incidentes |
| [monitoreo-eventos.md](monitoreo-eventos.md) | Arquitectura Prometheus/Grafana/Alertmanager, Golden Signals, umbrales | 8.6.1 / 8.7.1 |
| [plan-continuidad-drp.md](plan-continuidad-drp.md) | BIA, RTO/RPO, estrategia de recuperación, política 3-2-1-1-0 | 8.7.2 Continuidad y disponibilidad |
| [runbooks.md](runbooks.md) | Pasos de solución de cada alerta | 8.6.1 |
| [post-mortem-INC-0001.md](post-mortem-INC-0001.md) | Análisis de causa raíz del incidente real de la base de datos | 8.6.3 Gestión de problemas |
| [puesta-en-produccion.md](puesta-en-produccion.md) | Pasos para desplegar la versión 1.0.0 en Render/Aiven/Vercel | 8.5.1 Gestión del cambio |

## Ejecutar el entorno de operación en una PC (Docker Desktop)

```bash
cd ops
./scripts/preparar.sh              # genera .env y secrets/ con claves aleatorias (no se suben a Git)
docker compose up -d --build       # MySQL + 3 réplicas + Nginx + Prometheus + Alertmanager + Grafana + respaldos
```

| Servicio | URL |
|---|---|
| API por el balanceador | http://localhost:8088/api/health |
| Grafana (panel "RentaMax - Operacion del servicio") | http://localhost:3000 |
| Prometheus (alertas y targets) | http://localhost:9090/alerts |
| Alertmanager | http://localhost:9093 |

Front-end contra este entorno: `VITE_API_URL=http://localhost:8088 npm run dev` (abre http://localhost:8080).

Pruebas: `./scripts/prueba-failover.sh`, `./scripts/prueba-restore.sh`, `./scripts/prueba-api.sh` y la carga con k6 (`k6/carga.js`).
Todas se ejecutan solas en GitHub Actions con el workflow **Evidencias de operación**; los resultados y capturas quedan en la rama `evidencias`.
