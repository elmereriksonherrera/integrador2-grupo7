# Plan de continuidad del servicio y recuperación ante desastres (DRP)

Alcance: servicio RentaMax (front en Vercel, API en Render, MySQL en Aiven) y su entorno de operación con Docker.
Responsable del plan: Administrador del sistema (N3). Revisión: cada sprint o tras cada incidente P1.

## 1. Análisis de impacto al negocio (BIA)

| Componente / proceso | Nivel | RTO objetivo | RPO objetivo | Justificación |
|---|---|---|---|---|
| Autenticación (login, JWT) | Tier 1 – misión crítica | < 15 min | 0 (no guarda datos propios) | Sin login nadie opera el local |
| API de alquileres y devoluciones | Tier 1 – misión crítica | < 15 min | ≤ 6 h (respaldo) / ≈ 0 con binlog | Atención al cliente en mostrador |
| Base de datos MySQL | Tier 1 – misión crítica | < 1 h (restauración) | ≤ 6 h | Fuente única de verdad |
| Inventario (consulta y alta) | Tier 2 – operacional | 1 a 4 h | 15 a 60 min | Se puede operar unas horas con el último listado |
| Módulo de incidentes | Tier 2 – operacional | 4 h | 6 h | Respaldo: GitHub Issues |
| Dashboard / indicadores | Tier 3 – soporte | 4 a 24 h | 24 h | Informativo |
| Frontend (Vercel, estático) | Tier 1 | < 15 min | No aplica (se reconstruye desde Git) | Vercel redistribuye en CDN; rollback instantáneo |

Disponibilidad objetivo: 99.9 % (tres nueves = 8.76 h de caída al año, 43.8 min al mes), coherente con el APF1.

## 2. Alta disponibilidad (evita la caída) vs DRP (recupera tras la caída)

| Riesgo | Mecanismo de HA | Mecanismo de DRP |
|---|---|---|
| Falla de una réplica de la API | Nginx con 3 réplicas activas, health check pasivo (`max_fails=2 fail_timeout=10s`) y `proxy_next_upstream`; Docker reinicia el contenedor (`restart: unless-stopped`) | — |
| Despliegue defectuoso | CI bloquea el merge si fallan pruebas; Render mantiene el deploy anterior si el nuevo no arranca | *Rollback* al deploy anterior en Render (minutos) |
| Pérdida o corrupción de datos (error humano, proceso erróneo, ransomware) | — | Restauración desde respaldo cifrado e inmutable |
| Caída del proveedor de BD (caso real INC-0001) | — | Nueva instancia MySQL + esquema versionado + restauración del último respaldo + cambio de variables en Render |
| Caída regional de Render | — | Levantar `ops/docker-compose.yml` en otra nube/VPS (Backup & Restore) |

Estrategia de recuperación elegida: **Backup & Restore** para la base de datos (costo cero en plan gratuito) con **réplicas activas** para la capa de aplicación. Evolución: *Pilot Light* (réplica de lectura de MySQL en otra región) cuando el negocio pague plan.

## 3. Política de respaldos (regla 3-2-1-1-0)

| Regla | Implementación |
|---|---|
| **3** copias | Base viva (Aiven) + artefacto cifrado en GitHub Actions + copia semanal descargada por el administrador |
| **2** medios | Almacenamiento del proveedor de BD y almacenamiento de artefactos de GitHub (y volumen Docker en el entorno local) |
| **1** fuera de sitio | GitHub está fuera de la infraestructura de Aiven y Render |
| **1** inmutable | Un artefacto de GitHub Actions no puede modificarse después de subido (solo expira a los 14 días); cada archivo lleva su SHA-256 |
| **0** errores | Cada respaldo se restaura en un MySQL limpio y se verifican los conteos (job *verificar*). "Un backup sin restore verificado no existe" |

| Parámetro | Valor |
|---|---|
| Tipo | Completo (full) lógico con `mysqldump --single-transaction` (consistente, sin bloquear la operación) |
| Frecuencia | Cada 6 h (`backup-bd.yml` en producción, servicio `db-backup` en Docker) → RPO de diseño 6 h |
| Cifrado | AES-256 (OpenSSL, PBKDF2 200 000 iteraciones, sal aleatoria); clave en el secreto `BACKUP_PASSPHRASE` |
| Retención | 14 días, rotación automática |
| Punto en el tiempo | En Docker, binlog de MySQL por 7 días para reducir el RPO a minutos |
| Prueba de restauración | Automática en cada respaldo de producción; en el entorno Docker con `scripts/prueba-restore.sh` |

## 4. Escenario y runbook de conmutación: caída del servidor principal

1. **Detección (0-1 min):** `InstanciaApiCaida` / `ServicioNoDisponible` / `ProduccionNoDisponible` crean el ticket P1.
2. **Contención:** si es una réplica, el balanceador ya la retiró del pool; verificar en Grafana que las otras atienden.
3. **Diagnóstico (≤ 15 min):** `docker compose logs apiN` o Render → Logs; buscar el `requestId` del reporte.
4. **Recuperación:** reiniciar la réplica (`docker compose start apiN`) o hacer *Rollback* del último deploy en Render.
5. **Si la base de datos está perdida:** crear instancia MySQL nueva → `cargar-bd.yml` (esquema) → `restaurar.sh <último respaldo> rentamax` → actualizar `DB_URL/DB_USER/DB_PASSWORD` en Render.
6. **Verificación:** `/api/health` = UP, `prueba-api.sh`, conteos iguales al último respaldo.
7. **Cierre:** solución en el ticket y post-mortem si fue P1.

## 5. Pruebas del plan

Resultados medidos (RTO, RPO, disponibilidad durante la caída, reparto de carga) en el workflow **Evidencias de operación**: `evidencias/failover.md` y `evidencias/restore.md` de la rama `evidencias`.
