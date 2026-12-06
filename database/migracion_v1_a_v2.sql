-- =====================================================================
-- RentaMax — Migración del esquema v1 -> v2 (Proyecto Final, Semana 18)
-- Grupo 07 — Curso Integrador II: Sistemas
--
-- Qué agrega (todo ADITIVO: no borra filas ni tablas existentes):
--   1) equipo:     tarifa diaria, fecha de registro y fecha de ingreso a mantenimiento
--                  (el front las usaba solo en el navegador; ahora viven en MySQL).
--   2) cliente:    DNI cifrado con AES-256-GCM + índice ciego (HMAC-SHA256) para buscarlo
--                  sin descifrar. Se elimina el UNIQUE del documento enmascarado porque dos
--                  DNI distintos pueden producir la misma máscara (45****12).
--   3) alquiler:   días y total calculados por el servidor (antes los calculaba el navegador).
--   4) Módulo de Gestión de Incidentes (Unidad 4, Sesiones 27-28):
--        ticket_prioridad  (P1..P4 con SLA de respuesta y resolución)
--        ticket_estado     (ABIERTO, EN_PROGRESO, RESUELTO, CERRADO)
--        ticket            (con asignado_a -> usuario)
--        ticket_historial  (trazabilidad: detección -> ticket -> solución)
--
-- Cómo se ejecuta en Aiven: GitHub > Actions > "Migrar base de datos a v2" (workflow manual).
-- Se ejecuta UNA sola vez y ANTES de fusionar el PR del Proyecto Final, porque el backend usa
-- ddl-auto=validate y no arrancaría si faltan estas columnas/tablas.
-- =====================================================================

SET NAMES utf8mb4;
USE rentamax;

-- 1) EQUIPO ------------------------------------------------------------
ALTER TABLE equipo
    ADD COLUMN tarifa_dia           DECIMAL(8,2) NOT NULL DEFAULT 0.00 AFTER stock_minimo,
    ADD COLUMN registrado_en        DATE         NULL AFTER tarifa_dia,
    ADD COLUMN mantenimiento_desde  DATE         NULL AFTER registrado_en,
    ADD CONSTRAINT chk_equipo_tarifa CHECK (tarifa_dia >= 0);

UPDATE equipo SET registrado_en = CURRENT_DATE WHERE registrado_en IS NULL;
ALTER TABLE equipo MODIFY registrado_en DATE NOT NULL;

-- Tarifas de referencia para los equipos de demostración (soles por día)
UPDATE equipo SET tarifa_dia = CASE codigo
    WHEN 'EQ-001' THEN 80.00  WHEN 'EQ-002' THEN 15.00  WHEN 'EQ-003' THEN 95.00
    WHEN 'EQ-004' THEN 70.00  WHEN 'EQ-005' THEN 180.00 WHEN 'EQ-006' THEN 35.00
    WHEN 'EQ-007' THEN 90.00  WHEN 'EQ-008' THEN 60.00  WHEN 'EQ-009' THEN 30.00
    WHEN 'EQ-010' THEN 25.00  ELSE tarifa_dia END
WHERE tarifa_dia = 0.00;

UPDATE equipo SET mantenimiento_desde = CURRENT_DATE - INTERVAL 9 DAY
WHERE estado = 'MANTENIMIENTO' AND mantenimiento_desde IS NULL;

-- 2) CLIENTE -----------------------------------------------------------
ALTER TABLE cliente DROP INDEX uq_cliente_documento;
ALTER TABLE cliente
    ADD COLUMN documento_cifrado VARCHAR(255) NULL AFTER documento_enmascarado,
    ADD COLUMN documento_hash    VARCHAR(64)  NULL AFTER documento_cifrado,
    ADD CONSTRAINT uq_cliente_documento_hash UNIQUE (documento_hash);

-- 3) ALQUILER ----------------------------------------------------------
ALTER TABLE alquiler
    ADD COLUMN dias      INT           NOT NULL DEFAULT 1    AFTER fecha_pactada_devolucion,
    ADD COLUMN total     DECIMAL(10,2) NOT NULL DEFAULT 0.00 AFTER dias,
    ADD COLUMN creado_en DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER estado,
    ADD CONSTRAINT chk_alquiler_total CHECK (total >= 0);

UPDATE alquiler a JOIN equipo e ON e.id = a.equipo_id
   SET a.dias  = GREATEST(1, DATEDIFF(a.fecha_pactada_devolucion, a.fecha_inicio)),
       a.total = GREATEST(1, DATEDIFF(a.fecha_pactada_devolucion, a.fecha_inicio)) * e.tarifa_dia
 WHERE a.total = 0.00;

-- 4) GESTIÓN DE INCIDENTES --------------------------------------------
CREATE TABLE IF NOT EXISTS ticket_prioridad (
    id                   INT AUTO_INCREMENT PRIMARY KEY,
    codigo               VARCHAR(2)   NOT NULL,   -- P1..P4
    nombre               VARCHAR(30)  NOT NULL,   -- Crítico, Alto, Medio, Bajo
    sla_respuesta_min    INT          NOT NULL,
    sla_resolucion_min   INT          NOT NULL,
    nivel_soporte        VARCHAR(2)   NOT NULL,   -- N1, N2, N3 (nivel al que se escala)
    CONSTRAINT uq_prioridad_codigo UNIQUE (codigo)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ticket_estado (
    id      INT AUTO_INCREMENT PRIMARY KEY,
    codigo  VARCHAR(20) NOT NULL,                 -- ABIERTO, EN_PROGRESO, RESUELTO, CERRADO
    nombre  VARCHAR(40) NOT NULL,
    orden   INT         NOT NULL,
    CONSTRAINT uq_estado_codigo UNIQUE (codigo)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ticket (
    id                 INT AUTO_INCREMENT PRIMARY KEY,
    codigo             VARCHAR(20)  NOT NULL,     -- INC-0001
    titulo             VARCHAR(120) NOT NULL,
    descripcion        VARCHAR(1000) NOT NULL,
    modulo             VARCHAR(40)  NOT NULL,     -- Login, Inventario, Alquileres, Devoluciones, Infraestructura...
    impacto            VARCHAR(10)  NOT NULL,     -- ALTO / MEDIO / BAJO
    urgencia           VARCHAR(10)  NOT NULL,     -- ALTA / MEDIA / BAJA
    prioridad_id       INT          NOT NULL,
    estado_id          INT          NOT NULL,
    origen             VARCHAR(12)  NOT NULL,     -- USUARIO (Help Desk) o MONITOREO (alerta automática)
    alerta_clave       VARCHAR(120) NULL,         -- deduplicación de alertas repetidas
    reportado_por      INT          NULL,         -- NULL cuando lo crea el monitoreo
    asignado_a         INT          NULL,
    solucion           VARCHAR(1000) NULL,
    creado_en          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    primera_respuesta  DATETIME     NULL,
    resuelto_en        DATETIME     NULL,
    cerrado_en         DATETIME     NULL,
    CONSTRAINT uq_ticket_codigo UNIQUE (codigo),
    CONSTRAINT fk_ticket_prioridad FOREIGN KEY (prioridad_id) REFERENCES ticket_prioridad(id),
    CONSTRAINT fk_ticket_estado    FOREIGN KEY (estado_id)    REFERENCES ticket_estado(id),
    CONSTRAINT fk_ticket_reporta   FOREIGN KEY (reportado_por) REFERENCES usuario(id),
    CONSTRAINT fk_ticket_asignado  FOREIGN KEY (asignado_a)   REFERENCES usuario(id),
    CONSTRAINT chk_ticket_impacto  CHECK (impacto IN ('ALTO','MEDIO','BAJO')),
    CONSTRAINT chk_ticket_urgencia CHECK (urgencia IN ('ALTA','MEDIA','BAJA')),
    CONSTRAINT chk_ticket_origen   CHECK (origen IN ('USUARIO','MONITOREO'))
) ENGINE=InnoDB;

CREATE INDEX idx_ticket_estado      ON ticket (estado_id);
CREATE INDEX idx_ticket_alerta      ON ticket (alerta_clave);

CREATE TABLE IF NOT EXISTS ticket_historial (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    ticket_id  INT          NOT NULL,
    fecha      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actor      VARCHAR(150) NOT NULL,             -- correo del usuario o "monitoreo"
    accion     VARCHAR(40)  NOT NULL,             -- CREADO, ASIGNADO, EN_PROGRESO, RESUELTO, CERRADO, ALERTA_REPETIDA
    detalle    VARCHAR(500) NULL,
    CONSTRAINT fk_historial_ticket FOREIGN KEY (ticket_id) REFERENCES ticket(id)
) ENGINE=InnoDB;

CREATE INDEX idx_historial_ticket ON ticket_historial (ticket_id);

-- Catálogos. Coherentes con la matriz de severidad del APF1 (P1: respuesta < 15 min y MTTR < 2 h;
-- P2: respuesta < 1 h y MTTR < 6 h) y con la Sesión 27. P3/P4 se detallan para el Proyecto Final.
INSERT IGNORE INTO ticket_prioridad (codigo, nombre, sla_respuesta_min, sla_resolucion_min, nivel_soporte) VALUES
    ('P1', 'Crítico', 15,   120,  'N3'),
    ('P2', 'Alto',    60,   360,  'N2'),
    ('P3', 'Medio',   240,  1440, 'N1'),
    ('P4', 'Bajo',    480,  4320, 'N1');

INSERT IGNORE INTO ticket_estado (codigo, nombre, orden) VALUES
    ('ABIERTO',     'Abierto',     1),
    ('EN_PROGRESO', 'En progreso', 2),
    ('RESUELTO',    'Resuelto',    3),
    ('CERRADO',     'Cerrado',     4);
