-- =====================================================================
-- RentaMax — Datos v2 (después de migracion_v1_a_v2.sql)
-- Registra como tickets un incidente real del proyecto (INC-0001, APF3) y un problema conocido
-- documentado como incidente (INC-0002, arranque en frío de Render Free). Horas en hora de Lima (UTC-5);
-- las de INC-0001 hasta el cierre del diagnóstico son aproximadas (ver docs/operacion/post-mortem-INC-0001.md).
-- Sirve para que el módulo de incidentes muestre el ciclo completo detección -> ticket -> solución.
-- Idempotente: usa INSERT IGNORE sobre el código único del ticket.
-- =====================================================================
SET NAMES utf8mb4;
USE rentamax;

INSERT IGNORE INTO ticket (codigo, titulo, descripcion, modulo, impacto, urgencia, prioridad_id, estado_id,
                           origen, reportado_por, asignado_a, solucion, creado_en, primera_respuesta,
                           resuelto_en, cerrado_en)
SELECT 'INC-0001',
       'Login queda en "Conectando con el servidor"',
       'Ningún usuario puede iniciar sesión. /api/health responde DOWN en baseDatos. Causa: terminó la prueba del servicio MySQL de Aiven y la base se apagó.',
       'Infraestructura', 'ALTO', 'ALTA', p.id, e.id, 'USUARIO', u.id, a.id,
       'Cambio de emergencia: nuevo servicio MySQL Free en Aiven, carga del esquema con el workflow cargar-bd.yml y actualización de DB_URL/DB_USER/DB_PASSWORD en Render. Sin cambios de código. Post-mortem en docs/operacion/post-mortem-INC-0001.md.',
       '2026-11-04 22:05:00', '2026-11-04 22:20:00', '2026-11-05 00:03:00', '2026-11-05 09:00:00'
FROM ticket_prioridad p, ticket_estado e, usuario u, usuario a
WHERE p.codigo = 'P1' AND e.codigo = 'CERRADO'
  AND u.correo = 'carlos.mendoza@rentamax.pe' AND a.correo = 'admin@rentamax.pe';

INSERT IGNORE INTO ticket (codigo, titulo, descripcion, modulo, impacto, urgencia, prioridad_id, estado_id,
                           origen, reportado_por, asignado_a, solucion, creado_en, primera_respuesta,
                           resuelto_en, cerrado_en)
SELECT 'INC-0002',
       'Primer acceso tarda cerca de un minuto',
       'Tras 15 minutos sin tráfico, Render Free apaga la instancia y la primera petición tarda unos 50 s (cold start).',
       'Infraestructura', 'MEDIO', 'MEDIA', p.id, e.id, 'USUARIO', u.id, a.id,
       'Solución temporal (workaround): consultar /api/health cada 10 minutos mantiene caliente la instancia (implementado después con el workflow monitoreo-uptime.yml en el Proyecto Final). Solución definitiva: plan Starter de Render (registrado como error conocido).',
       '2026-11-05 17:19:00', '2026-11-05 17:40:00', '2026-11-05 18:30:00', NULL
FROM ticket_prioridad p, ticket_estado e, usuario u, usuario a
WHERE p.codigo = 'P3' AND e.codigo = 'RESUELTO'
  AND u.correo = 'ana.silva@rentamax.pe' AND a.correo = 'admin@rentamax.pe';

INSERT INTO ticket_historial (ticket_id, fecha, actor, accion, detalle)
SELECT t.id, x.fecha, x.actor, x.accion, x.detalle
FROM ticket t
JOIN (
    SELECT 'INC-0001' c, '2026-11-04 22:05:00' fecha, 'carlos.mendoza@rentamax.pe' actor, 'CREADO' accion, 'Reportado desde la mesa de ayuda (P1)' detalle
    UNION ALL SELECT 'INC-0001', '2026-11-04 22:20:00', 'admin@rentamax.pe', 'EN_PROGRESO', 'Diagnóstico: Aiven "Your platform trial has ended"'
    UNION ALL SELECT 'INC-0001', '2026-11-05 00:03:00', 'admin@rentamax.pe', 'RESUELTO', 'Nueva base cargada y variables actualizadas en Render'
    UNION ALL SELECT 'INC-0001', '2026-11-05 09:00:00', 'carlos.mendoza@rentamax.pe', 'CERRADO', 'Usuario confirma que el login funciona'
    UNION ALL SELECT 'INC-0002', '2026-11-05 17:19:00', 'ana.silva@rentamax.pe', 'CREADO', 'Reportado desde la mesa de ayuda (P3)'
    UNION ALL SELECT 'INC-0002', '2026-11-05 17:40:00', 'admin@rentamax.pe', 'EN_PROGRESO', 'Se confirma cold start del plan gratuito'
    UNION ALL SELECT 'INC-0002', '2026-11-05 18:30:00', 'admin@rentamax.pe', 'RESUELTO', 'Workaround documentado en la base de conocimiento'
) x ON x.c = t.codigo
WHERE NOT EXISTS (SELECT 1 FROM ticket_historial h WHERE h.ticket_id = t.id);
