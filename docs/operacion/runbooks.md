# Runbooks de alertas

Cada alerta de Prometheus enlaza aquí. Formato: qué significa → cómo confirmar → cómo resolver → cuándo escalar.

## InstanciaApiCaida
- **Significa:** una réplica no responde a Prometheus desde hace 30 s. El usuario no lo nota: Nginx reparte entre las otras.
- **Confirmar:** Grafana → "Réplicas activas" < 3; `docker compose ps`.
- **Resolver:** `docker compose logs --tail=200 apiN` (OutOfMemory, error de BD); `docker compose restart apiN`. Si se repite, revisar el último cambio (PR) y hacer rollback.
- **Escalar:** si caen 2 réplicas o más → N3 inmediato.

## ServicioNoDisponible
- **Significa:** `/api/health` por el balanceador falla 1 minuto. Caída total: P1.
- **Confirmar:** `curl -i http://localhost:8088/api/health`; si responde 503 con `baseDatos: DOWN`, el problema es MySQL.
- **Resolver:** BD caída → `docker compose restart mysql` y revisar espacio en disco; Nginx caído → `docker compose restart nginx`. Si los datos están dañados, aplicar el DRP (restauración).

## ProduccionNoDisponible
- **Significa:** Render o Vercel no responden 3 minutos.
- **Confirmar:** abrir https://rentamax-backend.onrender.com/api/health (puede tardar ~50 s si estaba dormido: cold start) y el panel de Render/Aiven.
- **Resolver:** Render → *Manual Deploy* o *Rollback*; Aiven apagado o vencido → procedimiento del post-mortem INC-0001; Vercel → *Promote* del deploy anterior.

## ErroresHttp5xxAltos
- **Significa:** más del 5 % de las peticiones terminan en 5xx durante 5 minutos.
- **Confirmar:** panel "Errores por código HTTP"; logs filtrando `log.level=ERROR` y el `requestId`.
- **Resolver:** si empezó tras un despliegue → **rollback primero**, corregir después en una rama. Si es la BD → ver ServicioNoDisponible.

## LatenciaP95Alta
- **Significa:** el 5 % más lento supera 1 s (SLA) durante 5 minutos.
- **Confirmar:** paneles de latencia, CPU y pool de conexiones.
- **Resolver:** CPU alta → escalar réplicas (`docker compose up -d --scale` o agregar `api4`); pool saturado → revisar consultas lentas e índices; BD en otra región → acercarla al backend (plan de capacidad del APF3).

## CpuAlta
- **Significa:** una réplica usa más del 85 % de CPU 5 minutos.
- **Resolver:** confirmar si es carga real (RPS alto) → escalar horizontalmente; si es un bucle o consulta mala → reiniciar la réplica y abrir un problema.

## MemoriaHeapAlta
- **Significa:** el heap de Java supera 90 % 5 minutos (riesgo de OutOfMemory).
- **Resolver:** reiniciar la réplica afectada (las otras atienden); revisar fugas (listas grandes cargadas en memoria).

## PoolConexionesSaturado
- **Significa:** hay hilos esperando una conexión a MySQL (pool HikariCP de 10).
- **Resolver:** revisar consultas lentas en MySQL; si es carga legítima, subir `maximum-pool-size` sin superar `max_connections / réplicas`.

## RespaldoFallido
- **Significa:** el workflow "Respaldo automático" falló o el contenedor `db-backup` registró `ERROR`.
- **Resolver:** revisar que existan los secretos (`BACKUP_PASSPHRASE`, `AIVEN_DB_*`) y que Aiven esté encendido; ejecutar el workflow manualmente. Un respaldo fallido deja el RPO en 12 h: tratar como P2.
