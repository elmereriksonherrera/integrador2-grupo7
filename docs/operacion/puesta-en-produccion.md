# Puesta en producción de RentaMax 1.0.0 (cambio normal)

Orden obligatorio: el backend 1.0.0 usa `ddl-auto=validate` y **no arranca** si la base no está migrada a v2.
Render mantiene el deploy anterior si el nuevo no arranca, así que un error en el orden no tumba producción, pero el cambio no se aplica.

## 1. Secretos nuevos

| Dónde | Variable | Cómo generarla | Obligatoria |
|---|---|---|---|
| Render → Environment | `DATA_ENCRYPTION_KEY` | `openssl rand -base64 32` | Sí (cifrado del DNI) |
| Render → Environment | `ALERT_WEBHOOK_TOKEN` | `openssl rand -hex 24` | No (sin ella el webhook queda deshabilitado) |
| GitHub → Settings → Secrets → Actions | `BACKUP_PASSPHRASE` | `openssl rand -base64 32` | Sí (respaldos y migración) |

Guarde `DATA_ENCRYPTION_KEY` y `BACKUP_PASSPHRASE` también en un gestor de contraseñas del equipo: sin ellas no se pueden leer los DNI cifrados ni restaurar respaldos.

## 2. Migrar la base de datos
GitHub → Actions → **Migrar base de datos a v2 (Aiven)** → *Run workflow* → escribir `MIGRAR`.
El workflow hace primero un respaldo cifrado (artefacto `respaldo-pre-migracion`, plan de reversión) y luego aplica `migracion_v1_a_v2.sql` y `seed_v2.sql`.

## 3. Fusionar el Pull Request
CI en verde (backend, integración de 3 capas, Docker, front) → *Merge*. Render y Vercel despliegan solos.

## 4. Verificar
1. `https://rentamax-backend.onrender.com/api/health` → `estado: UP`.
2. Iniciar sesión con los 3 roles; registrar un alquiler y verlo desde otro navegador (los datos ya no viven en el navegador).
3. Reportar un incidente de prueba y gestionarlo como Supervisora.
4. Ejecutar manualmente **Respaldo automático de la base de datos** y revisar que el job *verificar* termine en verde.
5. Si el repositorio es un fork, habilitar los workflows programados en la pestaña *Actions* (GitHub los desactiva por defecto en forks).

## Reversión
- Aplicación: Render → *Events* → *Rollback* al deploy anterior; Vercel → *Promote* del deploy anterior.
- Base de datos: descargar el artefacto `respaldo-pre-migracion` y restaurarlo con `ops/backup/restaurar.sh <archivo> rentamax`.
