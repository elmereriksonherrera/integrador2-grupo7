# Gestión de incidentes

**Incidente:** interrupción no planificada o degradación de la calidad del servicio RentaMax.
**Solicitud de servicio:** pedido sobre un servicio que funciona (acceso, información, recursos). Se atiende con el catálogo de solicitudes del APF3 (GitHub Issues), **no** con este proceso. Tratar ambos igual haría que un "créenme un usuario" compita con un "nadie puede registrar alquileres".

## 1. Ciclo de vida (implementado en el sistema)

| Etapa | Cómo se hace en RentaMax | Evidencia |
|---|---|---|
| 1. Detección y registro | **Vía 1 – automática:** Prometheus detecta, Alertmanager llama a `POST /api/monitoreo/alertas` y se crea el ticket (origen MONITOREO). **Vía 2 – usuario:** formulario *Incidentes → Reportar un incidente*. **Vía 3 – producción:** el workflow `monitoreo-uptime.yml` abre un Issue P1 si Render/Vercel no responden. | Tabla `ticket` + `ticket_historial` |
| 2. Clasificación y priorización | El usuario indica impacto y urgencia; el **servidor** calcula la prioridad con la matriz (el cliente no puede forzarla). | `TicketService.prioridadPara` + prueba `TicketPrioridadTest` |
| 3. Diagnóstico y resolución | Soporte (Supervisora/Administrador) asigna, pasa a *En progreso* y registra la **solución obligatoria** (parche, rollback, reinicio, workaround). | Historial ASIGNADO / EN_PROGRESO / RESUELTO |
| 4. Cierre | El solicitante confirma (*Cerrado*) o reabre. Las alertas resueltas por el monitoreo pasan a *Resuelto* y una persona las cierra. | Historial CERRADO |

Registro único: ningún incidente se resuelve sin ticket; todo cambio de estado queda con fecha, actor y detalle.

## 2. Matriz de priorización (impacto × urgencia)

| Impacto \ Urgencia | Alta | Media | Baja |
|---|---|---|---|
| **Alto** (toda la empresa) | **P1** | P2 | P3 |
| **Medio** (un área / varios usuarios) | P2 | P3 | P4 |
| **Bajo** (un usuario) | P3 | P4 | P4 |

## 3. SLA por prioridad (catálogo `ticket_prioridad`)

| Prioridad | Ejemplo en RentaMax | Respuesta | Solución | Nivel |
|---|---|---|---|---|
| P1 Crítico | Nadie puede iniciar sesión; error 500 en alquileres | 15 min | 2 h | N3 |
| P2 Alto | Módulo de devoluciones no guarda; latencia > 1 s sostenida | 1 h | 6 h | N2 |
| P3 Medio | Un reporte muestra datos desactualizados | 4 h | 24 h | N1 |
| P4 Bajo | Logo desalineado, consulta de uso | 8 h | 72 h | N1 |

Coherencia con el APF1 (Semana 4): P1 respuesta < 15 min y MTTR < 2 h; P2 < 1 h y < 6 h. La pantalla de incidentes calcula y muestra el cumplimiento de SLA de respuesta y solución de cada ticket, el % de SLA cumplido y el MTTR.

## 4. Niveles de soporte

| Nivel | Quién (rol en el sistema) | Atiende |
|---|---|---|
| N1 – Mesa de ayuda | Supervisora de local | Dudas de uso, P3/P4, validación inicial |
| N2 – Especialistas | Supervisora / responsable Backend-BD | P2, datos, rendimiento, configuración |
| N3 – Arquitectura y desarrollo | Administrador / equipo de desarrollo | P1, caídas, rollback, cambios de emergencia |

Escalamiento: si el SLA de respuesta está por vencer sin asignación, se escala al siguiente nivel. Los P1 automáticos llegan directamente a N3.

## 5. Herramientas y buenas prácticas

- **Sistema de tickets propio** (módulo Incidentes, MySQL) + **GitHub Issues** para incidentes de producción detectados desde fuera.
- **Monitoreo automatizado:** Prometheus, Grafana, Alertmanager (ver [monitoreo-eventos.md](monitoreo-eventos.md)).
- **Canal de respuesta:** las alertas van a la cola de tickets del equipo de guardia, no a un canal público (evita ruido y exposición de información).
- **Base de conocimiento:** workarounds registrados como solución (ej. INC-0002 cold start) y [runbooks](runbooks.md).
- **Post-mortem** obligatorio para P1 (ver [post-mortem-INC-0001.md](post-mortem-INC-0001.md)).
- **Rollback antes que parche en caliente:** si un despliegue rompe producción, se revierte en Render (*Rollback* al deploy anterior) y luego se corrige en una rama con PR.
