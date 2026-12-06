# Post-mortem INC-0001 · Base de datos de producción apagada

| Campo | Detalle |
|---|---|
| Fecha | 4 de noviembre de 2026 |
| Prioridad | P1 (impacto alto: nadie podía iniciar sesión; urgencia alta) |
| Detección | Reporte de usuario: el login quedaba en "Conectando con el servidor" |
| Duración | ≈ 2 h (≈22:05 → 00:03 del 05/11, hora de Lima), dentro de la cota de 2 h del SLA P1 en la práctica, sin monitoreo automático |
| Impacto | 100 % de los usuarios sin acceso; sin pérdida de datos de negocio (el esquema y el seed estaban versionados) |

## Línea de tiempo
1. ≈22:05 (aprox.) — se detecta que no se puede iniciar sesión.
2. ≈22:20 (aprox.) — diagnóstico: `/api/health` responde `baseDatos: DOWN`; Aiven muestra "Your platform trial has ended".
3. ≈22:40 (aprox.) — cambio de emergencia: nuevo servicio MySQL Free en Aiven.
4. 23:16 (verificado en el historial de Git) — se crea el workflow `cargar-bd.yml`; 23:43 (verificado) se fusiona el PR #6 y Render intenta desplegar, pero falla porque la base seguía caída; a continuación se ejecuta el workflow y se carga el esquema y los datos (hora exacta no registrada).
5. Actualización de `DB_URL`, `DB_USER`, `DB_PASSWORD` en Render y despliegue manual (verificado en Render: 00:00 → 00:02 del 05/11).
6. 00:03 — servicio en línea; 05/11 09:00 se confirma que el login funciona y se cierra.

> Nota: todas las horas están en hora de Lima (UTC-5). Las marcadas «verificado» salen del historial de Git y del registro de despliegues de Render; las marcadas «aprox.» se estimaron a partir de la duración de ≈2 h informada en el APF3.

## Causa raíz (5 porqués)
El login falló porque la API no tenía base de datos → porque Aiven apagó el servicio → porque terminó el periodo de prueba → porque el servicio se creó como *trial* y no como plan Free → porque no había un control que vigilara fechas de vencimiento ni un monitoreo externo que avisara.

## Qué funcionó
- Separar la BD (Aiven) del contenedor (Render): el cambio fue solo de variables, sin tocar código.
- Esquema como código (`schema_v1.sql`, `seed_v1.sql`) y `ddl-auto=validate`.

## Acciones correctivas (implementadas en el Proyecto Final)
| Acción | Estado |
|---|---|
| Monitoreo externo de producción con incidente automático (`monitoreo-uptime.yml`, blackbox en Prometheus) | Implementado |
| Respaldo cifrado cada 6 h con prueba de restauración (`backup-bd.yml`) | Implementado |
| Runbook de restauración y conmutación de BD (`plan-continuidad-drp.md`) | Implementado |
| Registro de este incidente como ticket con historial (seed_v2) | Implementado |
| Revisar mensualmente el plan de cada proveedor (fecha de vencimiento) | Pendiente – responsabilidad del administrador |
