-- Base del servicio Avisos: bandeja interna y copia mínima de las cuentas.
-- Sale del modelo v1.1 (BD-07) con los cambios aprobados C-1, C-2, C-3 y C-4.

CREATE SCHEMA seguridad;
COMMENT ON SCHEMA seguridad IS 'Copia de solo lectura de las cuentas; el dueño es Acceso.';
CREATE SCHEMA soporte;
COMMENT ON SCHEMA soporte IS 'Avisos y eventos recibidos.';

-- Solo las columnas que Avisos necesita (RNF-004). C-2: secuencia_origen evita que un cambio antiguo reemplace a uno nuevo
CREATE TABLE seguridad.usuario (
  id_usuario       integer NOT NULL,
  nombres          varchar(100) NOT NULL,
  apellidos        varchar(100) NOT NULL,
  correo           varchar(150) NOT NULL,
  estado           varchar(10) NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_usuario PRIMARY KEY (id_usuario)
);
COMMENT ON TABLE seguridad.usuario IS 'Copia de las cuentas que mantiene Acceso. Se actualiza solo con sus eventos.';
COMMENT ON COLUMN seguridad.usuario.secuencia_origen IS 'Secuencia del último evento aplicado.';

CREATE TABLE soporte.aviso (
  id_aviso          bigint GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_usuario        integer NOT NULL,
  id_evento         uuid,
  titulo            varchar(150) NOT NULL,
  mensaje           varchar(500) NOT NULL,
  enlace            varchar(300),
  creado_en         timestamptz DEFAULT now() NOT NULL,
  leido_en          timestamptz,
  correo_estado     varchar(10) DEFAULT 'NO_APLICA' NOT NULL,
  correo_enviado_en timestamptz,
  CONSTRAINT pk_aviso PRIMARY KEY (id_aviso),
  CONSTRAINT uq_aviso_evento UNIQUE (id_evento, id_usuario),
  CONSTRAINT ck_aviso_correo_estado CHECK (correo_estado IN ('NO_APLICA', 'PENDIENTE', 'ENVIADO', 'FALLIDO')),
  CONSTRAINT ck_aviso_correo CHECK ((correo_estado = 'ENVIADO') = (correo_enviado_en IS NOT NULL))
);

ALTER TABLE soporte.aviso
  ADD CONSTRAINT fk_aviso_id_usuario FOREIGN KEY (id_usuario) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

CREATE INDEX ix_aviso_usuario ON soporte.aviso (id_usuario, creado_en DESC);
CREATE INDEX ix_aviso_no_leido ON soporte.aviso (id_usuario) WHERE leido_en IS NULL;

-- C-4: eventos ya aplicados por cada consumidor
CREATE TABLE soporte.evento_recibido (
  consumidor  varchar(60) NOT NULL,
  uid         uuid NOT NULL,
  recibido_en timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_evento_recibido PRIMARY KEY (consumidor, uid)
);
COMMENT ON TABLE soporte.evento_recibido IS 'Eventos ya aplicados, para reconocer los que llegan repetidos.';

COMMENT ON TABLE soporte.aviso IS 'Aviso para un usuario, con su envío por correo si está habilitado.';
COMMENT ON COLUMN soporte.aviso.id_aviso IS 'Identificador del aviso.';
COMMENT ON COLUMN soporte.aviso.id_usuario IS 'Destinatario.';
COMMENT ON COLUMN soporte.aviso.id_evento IS 'Evento que lo originó.';
COMMENT ON COLUMN soporte.aviso.titulo IS 'Título.';
COMMENT ON COLUMN soporte.aviso.mensaje IS 'Texto.';
COMMENT ON COLUMN soporte.aviso.enlace IS 'Pantalla del registro relacionado.';
COMMENT ON COLUMN soporte.aviso.creado_en IS 'Momento de creación.';
COMMENT ON COLUMN soporte.aviso.leido_en IS 'Momento de lectura.';
COMMENT ON COLUMN soporte.aviso.correo_estado IS 'Situación del envío por correo.';
COMMENT ON COLUMN soporte.aviso.correo_enviado_en IS 'Momento del envío.';

-- Permisos: el servicio trabaja con una cuenta de este rol, que no puede cambiar la estructura ni la auditoría.
-- En el despliegue, el rol y la cuenta los crea infra/postgres/crear-usuario.sh antes de esta migración.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sgac_aplicacion') THEN CREATE ROLE sgac_aplicacion NOLOGIN; END IF;
END $$;
GRANT USAGE ON SCHEMA seguridad, soporte TO sgac_aplicacion;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA seguridad, soporte TO sgac_aplicacion;
