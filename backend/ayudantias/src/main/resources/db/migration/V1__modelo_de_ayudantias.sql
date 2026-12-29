-- Base del servicio Ayudantías: designación, seguimiento y certificación, con las copias que necesita de Acceso y de Concurso.
-- Sale del modelo v1.1 (BD-07) con los cambios aprobados C-1 a C-5.

-- Permite combinar igualdad e intervalos en las restricciones EXCLUDE
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE SCHEMA seguridad;
COMMENT ON SCHEMA seguridad IS 'Copia de solo lectura de cuentas y roles; el dueño es Acceso.';
CREATE SCHEMA academico;
COMMENT ON SCHEMA academico IS 'Copia de solo lectura de los catálogos; el dueño es Acceso.';
CREATE SCHEMA normativa;
COMMENT ON SCHEMA normativa IS 'Copia de solo lectura de las condiciones de cada concurso publicado; el dueño es Concurso.';
CREATE SCHEMA seleccion;
COMMENT ON SCHEMA seleccion IS 'Copia de solo lectura de los resultados publicados; el dueño es Concurso.';
CREATE SCHEMA ayudantia;
COMMENT ON SCHEMA ayudantia IS 'Designación, seguimiento y certificación (M6 a M8).';
CREATE SCHEMA soporte;
COMMENT ON SCHEMA soporte IS 'Archivos, resoluciones, eventos y auditoría de este servicio.';

-- Fecha en Ecuador continental. Se crea antes que las tablas porque es un valor predeterminado
CREATE FUNCTION soporte.fn_fecha_local(p_momento timestamptz DEFAULT now()) RETURNS date LANGUAGE sql STABLE AS $$
  SELECT (p_momento AT TIME ZONE 'America/Guayaquil')::date
$$;
COMMENT ON FUNCTION soporte.fn_fecha_local(timestamptz) IS 'Fecha en Ecuador continental, sin depender de la zona horaria del servidor.';

-- ===== Copias (C-1 y C-2) =====
-- Solo las columnas que Ayudantías necesita (RNF-004). secuencia_origen evita que un cambio antiguo reemplace a uno nuevo.
-- Las de Acceso no tienen claves foráneas entre ellas, porque sus eventos llegan por separado. Las de Concurso sí: llegan juntas.

CREATE TABLE seguridad.usuario (
  id_usuario       integer NOT NULL,
  titulo           varchar(20),
  nombres          varchar(100) NOT NULL,
  apellidos        varchar(100) NOT NULL,
  correo           varchar(150) NOT NULL,
  estado           varchar(10) NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_usuario PRIMARY KEY (id_usuario)
);
CREATE TABLE seguridad.rol (
  id_rol           integer NOT NULL,
  codigo           varchar(20) NOT NULL,
  nombre           varchar(60) NOT NULL,
  ambito           varchar(10) NOT NULL,
  secuencia_origen bigint DEFAULT 0 NOT NULL,
  CONSTRAINT pk_rol PRIMARY KEY (id_rol),
  CONSTRAINT uq_rol_codigo UNIQUE (codigo)
);
CREATE TABLE seguridad.usuario_rol (
  id_usuario_rol   integer NOT NULL,
  id_usuario       integer NOT NULL,
  id_rol           integer NOT NULL,
  id_unidad        integer,
  id_carrera       integer,
  desde            date NOT NULL,
  hasta            date,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_usuario_rol PRIMARY KEY (id_usuario_rol)
);
CREATE TABLE academico.unidad_academica (
  id_unidad        integer NOT NULL,
  nombre           varchar(150) NOT NULL,
  activo           boolean NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_unidad_academica PRIMARY KEY (id_unidad)
);
CREATE TABLE academico.carrera (
  id_carrera       integer NOT NULL,
  id_unidad        integer NOT NULL,
  codigo           varchar(20) NOT NULL,
  nombre           varchar(150) NOT NULL,
  activo           boolean NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_carrera PRIMARY KEY (id_carrera)
);
CREATE TABLE academico.periodo_academico (
  id_periodo       integer NOT NULL,
  nombre           varchar(100) NOT NULL,
  fecha_inicio     date NOT NULL,
  fecha_fin        date NOT NULL,
  vigente          boolean NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_periodo_academico PRIMARY KEY (id_periodo)
);
CREATE TABLE academico.asignatura (
  id_asignatura    integer NOT NULL,
  id_carrera       integer NOT NULL,
  codigo           varchar(20) NOT NULL,
  nombre           varchar(150) NOT NULL,
  nivel            smallint NOT NULL,
  activo           boolean NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_asignatura PRIMARY KEY (id_asignatura)
);
CREATE TABLE academico.docente (
  id_docente       integer NOT NULL,
  id_unidad        integer NOT NULL,
  activo           boolean NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_docente PRIMARY KEY (id_docente)
);
CREATE TABLE academico.estudiante (
  id_estudiante    integer NOT NULL,
  id_carrera       integer,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_estudiante PRIMARY KEY (id_estudiante)
);
CREATE TABLE academico.responsable_asignatura (
  id_responsable   integer NOT NULL,
  id_asignatura    integer NOT NULL,
  id_periodo       integer NOT NULL,
  id_docente       integer NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_responsable_asignatura PRIMARY KEY (id_responsable)
);
CREATE TABLE normativa.version_normativa (
  id_version             integer NOT NULL,
  nombre                 varchar(150) NOT NULL,
  puntaje_minimo         numeric(5,2) NOT NULL,
  max_ayudantias         smallint NOT NULL,
  periodicidad_informe   varchar(10) NOT NULL,
  umbral_incumplimientos smallint NOT NULL,
  secuencia_origen       bigint NOT NULL,
  CONSTRAINT pk_version_normativa PRIMARY KEY (id_version)
);
CREATE TABLE normativa.modalidad (
  id_modalidad     integer NOT NULL,
  id_version       integer NOT NULL,
  nombre           varchar(60) NOT NULL,
  horas_min        numeric(4,1) NOT NULL,
  horas_max        numeric(4,1) NOT NULL,
  practica_laboral boolean NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_modalidad PRIMARY KEY (id_modalidad),
  CONSTRAINT fk_modalidad_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version)
);
CREATE TABLE normativa.causal_terminacion (
  id_causal        integer NOT NULL,
  id_version       integer NOT NULL,
  tipo             varchar(12) NOT NULL,
  descripcion      varchar(200) NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_causal_terminacion PRIMARY KEY (id_causal),
  CONSTRAINT fk_causal_terminacion_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version)
);
CREATE TABLE normativa.plantilla_documento (
  id_plantilla     integer NOT NULL,
  tipo             varchar(20) NOT NULL,
  numero_version   smallint NOT NULL,
  contenido        text NOT NULL,
  vigente          boolean NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_plantilla_documento PRIMARY KEY (id_plantilla)
);
CREATE TABLE seleccion.convocatoria (
  id_convocatoria  integer NOT NULL,
  id_periodo       integer NOT NULL,
  id_carrera       integer NOT NULL,
  id_version       integer NOT NULL,
  nombre           varchar(150) NOT NULL,
  estado           varchar(25) NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_convocatoria PRIMARY KEY (id_convocatoria),
  CONSTRAINT fk_convocatoria_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version)
);
CREATE TABLE seleccion.oferta (
  id_oferta        integer NOT NULL,
  id_convocatoria  integer NOT NULL,
  id_asignatura    integer NOT NULL,
  id_modalidad     integer NOT NULL,
  horas_semanales  numeric(4,1) NOT NULL,
  cupos            smallint NOT NULL,
  estado           varchar(12) NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_oferta PRIMARY KEY (id_oferta),
  CONSTRAINT fk_oferta_id_convocatoria FOREIGN KEY (id_convocatoria) REFERENCES seleccion.convocatoria (id_convocatoria),
  CONSTRAINT fk_oferta_id_modalidad FOREIGN KEY (id_modalidad) REFERENCES normativa.modalidad (id_modalidad)
);
CREATE TABLE seleccion.postulacion (
  id_postulacion   integer NOT NULL,
  id_oferta        integer NOT NULL,
  id_estudiante    integer NOT NULL,
  practica_laboral boolean NOT NULL,
  estado           varchar(15) NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_postulacion PRIMARY KEY (id_postulacion),
  CONSTRAINT fk_postulacion_id_oferta FOREIGN KEY (id_oferta) REFERENCES seleccion.oferta (id_oferta)
);
CREATE TABLE seleccion.resultado (
  id_postulacion   integer NOT NULL,
  puntaje_total    numeric(5,2) NOT NULL,
  posicion         smallint NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_resultado PRIMARY KEY (id_postulacion),
  CONSTRAINT fk_resultado_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion)
);

-- ===== Designación, seguimiento y certificación =====

CREATE TABLE ayudantia.ayudantia (
  id_ayudantia     integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_postulacion   integer NOT NULL,
  id_modalidad     integer NOT NULL,
  horas_semanales  numeric(4,1) NOT NULL,
  fecha_inicio     date NOT NULL,
  estado           varchar(25) DEFAULT 'ACTIVA' NOT NULL,
  id_reemplaza_a   integer,
  id_designada_por integer NOT NULL,
  designada_en     timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_ayudantia PRIMARY KEY (id_ayudantia),
  CONSTRAINT uq_ayudantia_postulacion UNIQUE (id_postulacion),
  CONSTRAINT uq_ayudantia_reemplazo UNIQUE (id_reemplaza_a),
  CONSTRAINT ck_ayudantia_horas_semanales CHECK (horas_semanales>0),
  CONSTRAINT ck_ayudantia_estado CHECK (estado IN ('ACTIVA', 'FINALIZADA', 'FINALIZADA_ANTICIPADA', 'TERMINADA_PERDIDA')),
  CONSTRAINT ck_ayudantia_reemplazo CHECK (id_reemplaza_a <> id_ayudantia)
);
CREATE TABLE ayudantia.asignacion_docente (
  id_asignacion integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_ayudantia  integer NOT NULL,
  id_docente    integer NOT NULL,
  desde         date NOT NULL,
  hasta         date,
  motivo_cambio varchar(300),
  CONSTRAINT pk_asignacion_docente PRIMARY KEY (id_asignacion),
  CONSTRAINT ck_asignacion_docente_motivo_cambio_texto CHECK (btrim(motivo_cambio) <> ''),
  CONSTRAINT ck_asignacion_fechas CHECK (hasta IS NULL OR hasta > desde),
  CONSTRAINT ck_asignacion_motivo CHECK (hasta IS NULL OR motivo_cambio IS NOT NULL),
  CONSTRAINT ex_asignacion_docente EXCLUDE USING gist (id_ayudantia WITH =, daterange(desde, hasta, '[)') WITH &&) DEFERRABLE INITIALLY DEFERRED
);
CREATE TABLE ayudantia.incumplimiento (
  id_incumplimiento integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_ayudantia      integer NOT NULL,
  id_docente        integer NOT NULL,
  fecha             date NOT NULL,
  descripcion       varchar(500) NOT NULL,
  registrado_en     timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_incumplimiento PRIMARY KEY (id_incumplimiento),
  CONSTRAINT ck_incumplimiento_descripcion_texto CHECK (btrim(descripcion) <> '')
);
CREATE TABLE ayudantia.terminacion (
  id_ayudantia      integer NOT NULL,
  id_causal         integer NOT NULL,
  fecha             date NOT NULL,
  detalle           varchar(500),
  id_resolucion     integer,
  id_archivo        integer,
  id_registrada_por integer NOT NULL,
  registrada_en     timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_terminacion PRIMARY KEY (id_ayudantia),
  CONSTRAINT ck_terminacion_respaldo CHECK (num_nonnulls(id_resolucion, id_archivo) >= 1)
);
CREATE TABLE ayudantia.grupo (
  id_grupo           integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_ayudantia       integer NOT NULL,
  nombre             varchar(80) NOT NULL,
  minutos_asistencia smallint DEFAULT 30 NOT NULL,
  activo             boolean DEFAULT true NOT NULL,
  CONSTRAINT pk_grupo PRIMARY KEY (id_grupo),
  CONSTRAINT uq_grupo_nombre UNIQUE (id_ayudantia, nombre),
  CONSTRAINT uq_grupo_ayudantia UNIQUE (id_grupo, id_ayudantia),
  CONSTRAINT ck_grupo_minutos_asistencia CHECK (minutos_asistencia>0)
);
CREATE TABLE ayudantia.inscripcion_grupo (
  id_inscripcion integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_grupo       integer NOT NULL,
  id_estudiante  integer NOT NULL,
  inscrito_en    timestamptz DEFAULT now() NOT NULL,
  retirado_en    timestamptz,
  CONSTRAINT pk_inscripcion_grupo PRIMARY KEY (id_inscripcion),
  CONSTRAINT uq_inscripcion UNIQUE (id_grupo, id_estudiante),
  CONSTRAINT ck_inscripcion_fechas CHECK (retirado_en IS NULL OR retirado_en >= inscrito_en)
);
CREATE TABLE ayudantia.sesion (
  id_sesion            integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_ayudantia         integer NOT NULL,
  id_grupo             integer,
  fecha                date NOT NULL,
  hora_inicio          time NOT NULL,
  hora_fin             time NOT NULL,
  actividad_prevista   varchar(300) NOT NULL,
  lugar                varchar(150),
  asistencia_cierra_en timestamptz,
  CONSTRAINT pk_sesion PRIMARY KEY (id_sesion),
  CONSTRAINT uq_sesion_ayudantia UNIQUE (id_sesion, id_ayudantia),
  CONSTRAINT ck_sesion_horario CHECK (hora_fin > hora_inicio),
  CONSTRAINT ck_sesion_asistencia CHECK ((id_grupo IS NULL) = (asistencia_cierra_en IS NULL)),
  CONSTRAINT ex_sesion_horario EXCLUDE USING gist (id_ayudantia WITH =, tsrange(fecha + hora_inicio, fecha + hora_fin) WITH &&)
);
CREATE TABLE ayudantia.asistencia (
  id_sesion      integer NOT NULL,
  id_inscripcion integer NOT NULL,
  asistio        boolean NOT NULL,
  registrada_en  timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_asistencia PRIMARY KEY (id_sesion, id_inscripcion)
);
CREATE TABLE ayudantia.material_apoyo (
  id_material  integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_sesion    integer NOT NULL,
  titulo       varchar(150) NOT NULL,
  tipo         varchar(10) NOT NULL,
  id_archivo   integer,
  url          varchar(500),
  publicado_en timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_material_apoyo PRIMARY KEY (id_material),
  CONSTRAINT ck_material_apoyo_tipo CHECK (tipo IN ('DOCUMENTO', 'VIDEO', 'ENLACE')),
  CONSTRAINT ck_material_origen CHECK (num_nonnulls(id_archivo, url) = 1)
);
CREATE TABLE ayudantia.tipo_actividad (
  id_tipo_actividad integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  nombre            varchar(80) NOT NULL,
  activo            boolean DEFAULT true NOT NULL,
  CONSTRAINT pk_tipo_actividad PRIMARY KEY (id_tipo_actividad),
  CONSTRAINT uq_tipo_actividad_nombre UNIQUE (nombre)
);
CREATE TABLE ayudantia.informe_labores (
  id_informe   integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_ayudantia integer NOT NULL,
  desde        date NOT NULL,
  hasta        date NOT NULL,
  resumen      text NOT NULL,
  estado       varchar(10) DEFAULT 'ENVIADO' NOT NULL,
  enviado_en   timestamptz DEFAULT now() NOT NULL,
  observacion  varchar(500),
  id_docente   integer,
  revisado_en  timestamptz,
  revision     integer DEFAULT 0 NOT NULL,
  CONSTRAINT pk_informe_labores PRIMARY KEY (id_informe),
  CONSTRAINT uq_informe_ayudantia UNIQUE (id_informe, id_ayudantia),
  CONSTRAINT ck_informe_labores_resumen_texto CHECK (btrim(resumen) <> ''),
  CONSTRAINT ck_informe_labores_estado CHECK (estado IN ('ENVIADO', 'APROBADO', 'OBSERVADO')),
  CONSTRAINT ck_informe_labores_observacion_texto CHECK (btrim(observacion) <> ''),
  CONSTRAINT ck_informe_fechas CHECK (hasta >= desde),
  CONSTRAINT ck_informe_revision CHECK ((estado = 'ENVIADO') = (revisado_en IS NULL) AND (revisado_en IS NULL) = (id_docente IS NULL)),
  CONSTRAINT ck_informe_observacion CHECK (estado <> 'OBSERVADO' OR observacion IS NOT NULL),
  CONSTRAINT ex_informe_periodo EXCLUDE USING gist (id_ayudantia WITH =, daterange(desde, hasta, '[]') WITH &&)
);
CREATE TABLE ayudantia.actividad (
  id_actividad      integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_ayudantia      integer NOT NULL,
  id_sesion         integer,
  id_informe        integer,
  id_tipo_actividad integer NOT NULL,
  fecha             date NOT NULL,
  hora_inicio       time NOT NULL,
  hora_fin          time NOT NULL,
  horas             numeric(4,2) GENERATED ALWAYS AS (round((EXTRACT(epoch FROM hora_fin - hora_inicio)/3600)::numeric,2)) STORED NOT NULL,
  modalidad         varchar(10) NOT NULL,
  tema              varchar(300) NOT NULL,
  descripcion       text,
  num_asistentes    smallint,
  estado            varchar(10) DEFAULT 'PENDIENTE' NOT NULL,
  observacion       varchar(500),
  id_docente        integer,
  revisada_en       timestamptz,
  registrada_en     timestamptz DEFAULT now() NOT NULL,
  revision          integer DEFAULT 0 NOT NULL,
  CONSTRAINT pk_actividad PRIMARY KEY (id_actividad),
  CONSTRAINT uq_actividad_sesion UNIQUE (id_sesion),
  CONSTRAINT ck_actividad_modalidad CHECK (modalidad IN ('PRESENCIAL', 'VIRTUAL')),
  CONSTRAINT ck_actividad_tema_texto CHECK (btrim(tema) <> ''),
  CONSTRAINT ck_actividad_num_asistentes CHECK (num_asistentes>=0),
  CONSTRAINT ck_actividad_estado CHECK (estado IN ('PENDIENTE', 'APROBADA', 'OBSERVADA')),
  CONSTRAINT ck_actividad_observacion_texto CHECK (btrim(observacion) <> ''),
  CONSTRAINT ck_actividad_horario CHECK (hora_fin > hora_inicio),
  CONSTRAINT ck_actividad_revision CHECK ((estado = 'PENDIENTE') = (revisada_en IS NULL) AND (revisada_en IS NULL) = (id_docente IS NULL)),
  CONSTRAINT ck_actividad_observacion CHECK (estado <> 'OBSERVADA' OR observacion IS NOT NULL),
  CONSTRAINT ck_actividad_informe CHECK (id_informe IS NULL OR estado = 'APROBADA'),
  CONSTRAINT ex_actividad_horario EXCLUDE USING gist (id_ayudantia WITH =, tsrange(fecha + hora_inicio, fecha + hora_fin) WITH &&)
);
CREATE TABLE ayudantia.evidencia (
  id_actividad integer NOT NULL,
  id_archivo   integer NOT NULL,
  descripcion  varchar(200),
  CONSTRAINT pk_evidencia PRIMARY KEY (id_actividad, id_archivo)
);
CREATE TABLE ayudantia.informe_final (
  id_ayudantia  integer NOT NULL,
  id_docente    integer NOT NULL,
  favorable     boolean NOT NULL,
  comentario    text,
  registrado_en timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_informe_final PRIMARY KEY (id_ayudantia)
);
CREATE TABLE ayudantia.certificado (
  id_ayudantia       integer NOT NULL,
  id_autorizado_por  integer NOT NULL,
  autorizado_en      timestamptz DEFAULT now() NOT NULL,
  id_resolucion      integer,
  codigo             varchar(30),
  emitido_en         timestamptz,
  horas_certificadas numeric(6,2),
  id_plantilla       integer,
  id_archivo         integer,
  CONSTRAINT pk_certificado PRIMARY KEY (id_ayudantia),
  CONSTRAINT uq_certificado_codigo UNIQUE (codigo),
  CONSTRAINT ck_certificado_horas_certificadas CHECK (horas_certificadas>=0),
  CONSTRAINT ck_certificado_emision CHECK (num_nonnulls(codigo, emitido_en, horas_certificadas, id_plantilla, id_archivo) IN (0, 5))
);

-- ===== Soporte =====

CREATE TABLE soporte.archivo (
  id_archivo      integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  clave           varchar(300) NOT NULL,
  nombre_original varchar(200) NOT NULL,
  tipo_mime       varchar(100) NOT NULL,
  tamano_bytes    bigint NOT NULL,
  sha256          char(64) NOT NULL,
  id_subido_por   integer NOT NULL,
  subido_en       timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_archivo PRIMARY KEY (id_archivo),
  CONSTRAINT uq_archivo_clave UNIQUE (clave),
  CONSTRAINT ck_archivo_tamano_bytes CHECK (tamano_bytes>0)
);

CREATE TABLE soporte.resolucion (
  id_resolucion integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  organo        varchar(60) NOT NULL,
  numero        varchar(60) NOT NULL,
  fecha         date NOT NULL,
  id_archivo    integer,
  id_unidad     integer,
  CONSTRAINT pk_resolucion PRIMARY KEY (id_resolucion),
  CONSTRAINT uq_resolucion_numero UNIQUE NULLS NOT DISTINCT (id_unidad, organo, numero),
  CONSTRAINT ck_resolucion_organo_texto CHECK (btrim(organo) <> ''),
  CONSTRAINT ck_resolucion_numero_texto CHECK (btrim(numero) <> '')
);

-- Bandeja de salida. C-3: uid identifica el evento fuera de esta base y procesado_en es el momento en que se publicó
CREATE TABLE soporte.evento (
  id_evento    bigint GENERATED ALWAYS AS IDENTITY NOT NULL,
  uid          uuid DEFAULT gen_random_uuid() NOT NULL,
  tipo         varchar(40) NOT NULL,
  entidad      varchar(60) NOT NULL,
  id_entidad   integer NOT NULL,
  datos        jsonb DEFAULT '{}' NOT NULL,
  creado_en    timestamptz DEFAULT now() NOT NULL,
  procesado_en timestamptz,
  intentos     smallint DEFAULT 0 NOT NULL,
  ultimo_error varchar(500),
  CONSTRAINT pk_evento PRIMARY KEY (id_evento),
  CONSTRAINT uq_evento_uid UNIQUE (uid),
  CONSTRAINT ck_evento_intentos CHECK (intentos>=0)
);

CREATE TABLE soporte.auditoria (
  id_auditoria   bigint GENERATED ALWAYS AS IDENTITY NOT NULL,
  ocurrido_en    timestamptz DEFAULT now() NOT NULL,
  id_usuario     integer,
  ip             inet,
  tabla          varchar(80) NOT NULL,
  id_registro    varchar(60) NOT NULL,
  operacion      varchar(10) NOT NULL,
  valor_anterior jsonb,
  valor_nuevo    jsonb,
  CONSTRAINT pk_auditoria PRIMARY KEY (id_auditoria),
  CONSTRAINT ck_auditoria_operacion CHECK (operacion IN ('INSERT', 'UPDATE', 'DELETE'))
);

-- C-4: eventos ya aplicados por cada consumidor
CREATE TABLE soporte.evento_recibido (
  consumidor  varchar(60) NOT NULL,
  uid         uuid NOT NULL,
  recibido_en timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_evento_recibido PRIMARY KEY (consumidor, uid)
);

-- ===== Claves foráneas =====

ALTER TABLE ayudantia.ayudantia
  ADD CONSTRAINT fk_ayudantia_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_ayudantia_id_modalidad FOREIGN KEY (id_modalidad) REFERENCES normativa.modalidad (id_modalidad) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_ayudantia_id_reemplaza_a FOREIGN KEY (id_reemplaza_a) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_ayudantia_id_designada_por FOREIGN KEY (id_designada_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE ayudantia.asignacion_docente
  ADD CONSTRAINT fk_asignacion_docente_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_asignacion_docente_id_docente FOREIGN KEY (id_docente) REFERENCES academico.docente (id_docente) ON DELETE RESTRICT;

ALTER TABLE ayudantia.incumplimiento
  ADD CONSTRAINT fk_incumplimiento_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_incumplimiento_id_docente FOREIGN KEY (id_docente) REFERENCES academico.docente (id_docente) ON DELETE RESTRICT;

ALTER TABLE ayudantia.terminacion
  ADD CONSTRAINT fk_terminacion_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_terminacion_id_causal FOREIGN KEY (id_causal) REFERENCES normativa.causal_terminacion (id_causal) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_terminacion_id_resolucion FOREIGN KEY (id_resolucion) REFERENCES soporte.resolucion (id_resolucion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_terminacion_id_archivo FOREIGN KEY (id_archivo) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_terminacion_id_registrada_por FOREIGN KEY (id_registrada_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE ayudantia.grupo
  ADD CONSTRAINT fk_grupo_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT;

ALTER TABLE ayudantia.inscripcion_grupo
  ADD CONSTRAINT fk_inscripcion_grupo_id_grupo FOREIGN KEY (id_grupo) REFERENCES ayudantia.grupo (id_grupo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_inscripcion_grupo_id_estudiante FOREIGN KEY (id_estudiante) REFERENCES academico.estudiante (id_estudiante) ON DELETE RESTRICT;

ALTER TABLE ayudantia.sesion
  ADD CONSTRAINT fk_sesion_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_sesion_grupo FOREIGN KEY (id_grupo, id_ayudantia) REFERENCES ayudantia.grupo (id_grupo, id_ayudantia) ON DELETE RESTRICT;

ALTER TABLE ayudantia.asistencia
  ADD CONSTRAINT fk_asistencia_id_sesion FOREIGN KEY (id_sesion) REFERENCES ayudantia.sesion (id_sesion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_asistencia_id_inscripcion FOREIGN KEY (id_inscripcion) REFERENCES ayudantia.inscripcion_grupo (id_inscripcion) ON DELETE RESTRICT;

ALTER TABLE ayudantia.material_apoyo
  ADD CONSTRAINT fk_material_apoyo_id_sesion FOREIGN KEY (id_sesion) REFERENCES ayudantia.sesion (id_sesion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_material_apoyo_id_archivo FOREIGN KEY (id_archivo) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT;

ALTER TABLE ayudantia.informe_labores
  ADD CONSTRAINT fk_informe_labores_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_informe_labores_id_docente FOREIGN KEY (id_docente) REFERENCES academico.docente (id_docente) ON DELETE RESTRICT;

ALTER TABLE ayudantia.actividad
  ADD CONSTRAINT fk_actividad_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_actividad_id_tipo_actividad FOREIGN KEY (id_tipo_actividad) REFERENCES ayudantia.tipo_actividad (id_tipo_actividad) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_actividad_id_docente FOREIGN KEY (id_docente) REFERENCES academico.docente (id_docente) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_actividad_sesion FOREIGN KEY (id_sesion, id_ayudantia) REFERENCES ayudantia.sesion (id_sesion, id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_actividad_informe FOREIGN KEY (id_informe, id_ayudantia) REFERENCES ayudantia.informe_labores (id_informe, id_ayudantia) ON DELETE RESTRICT;

ALTER TABLE ayudantia.evidencia
  ADD CONSTRAINT fk_evidencia_id_actividad FOREIGN KEY (id_actividad) REFERENCES ayudantia.actividad (id_actividad) ON DELETE CASCADE,
  ADD CONSTRAINT fk_evidencia_id_archivo FOREIGN KEY (id_archivo) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT;

ALTER TABLE ayudantia.informe_final
  ADD CONSTRAINT fk_informe_final_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_informe_final_id_docente FOREIGN KEY (id_docente) REFERENCES academico.docente (id_docente) ON DELETE RESTRICT;

ALTER TABLE ayudantia.certificado
  ADD CONSTRAINT fk_certificado_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.informe_final (id_ayudantia) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_certificado_id_autorizado_por FOREIGN KEY (id_autorizado_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_certificado_id_resolucion FOREIGN KEY (id_resolucion) REFERENCES soporte.resolucion (id_resolucion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_certificado_id_plantilla FOREIGN KEY (id_plantilla) REFERENCES normativa.plantilla_documento (id_plantilla) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_certificado_id_archivo FOREIGN KEY (id_archivo) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT;

ALTER TABLE soporte.archivo
  ADD CONSTRAINT fk_archivo_id_subido_por FOREIGN KEY (id_subido_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE soporte.resolucion
  ADD CONSTRAINT fk_resolucion_id_archivo FOREIGN KEY (id_archivo) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_resolucion_id_unidad FOREIGN KEY (id_unidad) REFERENCES academico.unidad_academica (id_unidad) ON DELETE RESTRICT;

ALTER TABLE soporte.auditoria
  ADD CONSTRAINT fk_auditoria_id_usuario FOREIGN KEY (id_usuario) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

-- ===== Índices =====

CREATE INDEX ix_oferta_convocatoria ON seleccion.oferta (id_convocatoria);
CREATE INDEX ix_postulacion_oferta ON seleccion.postulacion (id_oferta);
CREATE INDEX ix_postulacion_estudiante ON seleccion.postulacion (id_estudiante);
CREATE INDEX ix_asignacion_docente ON ayudantia.asignacion_docente (id_docente) WHERE hasta IS NULL;
CREATE INDEX ix_incumplimiento_ayudantia ON ayudantia.incumplimiento (id_ayudantia);
CREATE INDEX ix_inscripcion_estudiante ON ayudantia.inscripcion_grupo (id_estudiante);
CREATE INDEX ix_sesion_grupo ON ayudantia.sesion (id_grupo, fecha) WHERE id_grupo IS NOT NULL;
CREATE INDEX ix_asistencia_inscripcion ON ayudantia.asistencia (id_inscripcion);
CREATE INDEX ix_material_sesion ON ayudantia.material_apoyo (id_sesion);
CREATE INDEX ix_actividad_pendiente ON ayudantia.actividad (id_ayudantia) WHERE estado = 'PENDIENTE';
CREATE INDEX ix_actividad_informe ON ayudantia.actividad (id_informe);
CREATE INDEX ix_evento_pendiente ON soporte.evento (id_evento) WHERE procesado_en IS NULL;
CREATE INDEX ix_auditoria_registro ON soporte.auditoria (tabla, id_registro);
CREATE INDEX ix_auditoria_usuario ON soporte.auditoria (id_usuario, ocurrido_en DESC);

-- ===== Estados =====

-- Pasos permitidos entre estados
CREATE FUNCTION soporte.fn_controlar_estado() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_paso text; v_inicial text := TG_ARGV[0];
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> v_inicial THEN
      RAISE EXCEPTION 'Estados: % se registra como %', TG_TABLE_NAME, v_inicial USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
  END IF;
  v_paso := OLD.estado || '>' || NEW.estado;
  IF NEW.estado = OLD.estado OR v_paso = ANY (TG_ARGV[1:]) THEN RETURN NEW; END IF;
  RAISE EXCEPTION 'Estados: % no pasa de % a %', TG_TABLE_NAME, OLD.estado, NEW.estado USING ERRCODE = '23514';
END $$;
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON ayudantia.ayudantia FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'ACTIVA', 'ACTIVA>FINALIZADA', 'ACTIVA>FINALIZADA_ANTICIPADA', 'ACTIVA>TERMINADA_PERDIDA');
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON ayudantia.actividad FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'PENDIENTE', 'PENDIENTE>APROBADA', 'PENDIENTE>OBSERVADA', 'OBSERVADA>PENDIENTE', 'APROBADA>OBSERVADA');
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON ayudantia.informe_labores FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'ENVIADO', 'ENVIADO>APROBADO', 'ENVIADO>OBSERVADO', 'OBSERVADO>ENVIADO', 'APROBADO>OBSERVADO');

-- La causal pertenece a la versión normativa de la convocatoria (RN-23)
CREATE FUNCTION ayudantia.fn_validar_causal() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF (SELECT id_version FROM normativa.causal_terminacion WHERE id_causal = NEW.id_causal) IS DISTINCT FROM
     (SELECT c.id_version FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta)
        JOIN seleccion.convocatoria c USING (id_convocatoria) WHERE a.id_ayudantia = NEW.id_ayudantia) THEN
    RAISE EXCEPTION 'RN-23: la causal pertenece a otra versión normativa' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_causal BEFORE INSERT OR UPDATE OF id_causal ON ayudantia.terminacion
  FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_causal();

-- ===== Designación y término =====

-- Resultado publicado, puntaje mínimo, rango de horas y número de ayudantías (RN-12 a RN-14, RN-17)
CREATE FUNCTION ayudantia.fn_validar_ayudantia() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v record; m record;
BEGIN
  SELECT p.id_estudiante, p.estado AS estado_post, p.id_oferta, c.estado AS estado_conv, c.id_periodo, c.id_version, n.max_ayudantias,
         n.puntaje_minimo, r.puntaje_total INTO v
    FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
    JOIN normativa.version_normativa n USING (id_version) LEFT JOIN seleccion.resultado r USING (id_postulacion)
   WHERE p.id_postulacion = NEW.id_postulacion;
  SELECT id_version, horas_min, horas_max INTO m FROM normativa.modalidad WHERE id_modalidad = NEW.id_modalidad;
  IF m.id_version <> v.id_version THEN
    RAISE EXCEPTION 'RN-23: la modalidad pertenece a otra versión normativa' USING ERRCODE = '23514';
  END IF;
  IF NEW.horas_semanales NOT BETWEEN m.horas_min AND m.horas_max THEN
    RAISE EXCEPTION 'RN-14: las horas semanales deben estar entre % y %', m.horas_min, m.horas_max USING ERRCODE = '23514';
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF v.estado_conv <> 'RESULTADOS_PUBLICADOS' THEN
      RAISE EXCEPTION 'RN-12: los resultados no se han publicado' USING ERRCODE = '23514';
    END IF;
    IF NEW.id_reemplaza_a IS NULL AND v.estado_post <> 'GANADORA' THEN
      RAISE EXCEPTION 'RF-027: solo se designa a una postulación ganadora' USING ERRCODE = '23514';
    END IF;
    IF NEW.id_reemplaza_a IS NOT NULL AND (v.estado_post <> 'NO_GANADORA' OR v.puntaje_total IS NULL OR v.puntaje_total < v.puntaje_minimo
       OR NOT EXISTS (SELECT 1 FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion)
                       WHERE a.id_ayudantia = NEW.id_reemplaza_a AND p.id_oferta = v.id_oferta
                         AND a.estado IN ('FINALIZADA_ANTICIPADA', 'TERMINADA_PERDIDA'))) THEN
      RAISE EXCEPTION 'RN-17: el reemplazo debe ser del mismo concurso, con el puntaje mínimo, y ocupar un cupo liberado' USING ERRCODE = '23514';
    END IF;
  END IF;
  IF NEW.estado = 'ACTIVA' THEN
    PERFORM 1 FROM academico.estudiante WHERE id_estudiante = v.id_estudiante FOR UPDATE;
    IF (SELECT count(*) FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion)
          JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
         WHERE p.id_estudiante = v.id_estudiante AND c.id_periodo = v.id_periodo AND a.estado = 'ACTIVA'
           AND a.id_ayudantia <> NEW.id_ayudantia) >= v.max_ayudantias THEN
      RAISE EXCEPTION 'RN-13: el estudiante ya tiene el máximo de ayudantías activas en el período (%)', v.max_ayudantias USING ERRCODE = '23514';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_ayudantia BEFORE INSERT OR UPDATE ON ayudantia.ayudantia
  FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_ayudantia();

-- Cupos de la asignatura y requisitos de la práctica laboral (RF-027, RN-03)
CREATE FUNCTION ayudantia.fn_validar_cupo() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_oferta integer; v_cupos integer; v_practica boolean;
BEGIN
  SELECT id_oferta, practica_laboral INTO v_oferta, v_practica FROM seleccion.postulacion WHERE id_postulacion = NEW.id_postulacion;
  IF NOT v_practica AND (SELECT practica_laboral FROM normativa.modalidad WHERE id_modalidad = NEW.id_modalidad) THEN
    RAISE EXCEPTION 'RN-03: el postulante no declaró práctica laboral y sus requisitos no se verificaron' USING ERRCODE = '23514';
  END IF;
  IF NEW.estado = 'ACTIVA' THEN
    -- El bloqueo de la oferta ordena dos designaciones simultáneas del mismo concurso
    SELECT cupos INTO v_cupos FROM seleccion.oferta WHERE id_oferta = v_oferta FOR NO KEY UPDATE;
    IF (SELECT count(*) FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion)
         WHERE p.id_oferta = v_oferta AND a.estado = 'ACTIVA' AND a.id_ayudantia <> NEW.id_ayudantia) >= v_cupos THEN
      RAISE EXCEPTION 'RF-027: los cupos de la asignatura están ocupados (%)', v_cupos USING ERRCODE = '23514';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_cupo BEFORE INSERT OR UPDATE OF estado, id_modalidad, id_postulacion ON ayudantia.ayudantia
  FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_cupo();

-- La pérdida exige resolución (RF-035)
CREATE FUNCTION ayudantia.fn_validar_terminacion() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.id_resolucion IS NULL AND (SELECT tipo FROM normativa.causal_terminacion WHERE id_causal = NEW.id_causal) = 'PERDIDA' THEN
    RAISE EXCEPTION 'RF-035: la pérdida de una ayudantía exige la resolución' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_terminacion BEFORE INSERT OR UPDATE ON ayudantia.terminacion
  FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_terminacion();

-- El estado, el término y el docente de una ayudantía coinciden al confirmar la transacción (RF-027, RF-035, RF-063)
CREATE FUNCTION ayudantia.fn_validar_coherencia() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_id integer; v_estado text; v_tipo text;
BEGIN
  IF TG_OP = 'DELETE' THEN v_id := OLD.id_ayudantia; ELSE v_id := NEW.id_ayudantia; END IF;
  SELECT a.estado, k.tipo INTO v_estado, v_tipo FROM ayudantia.ayudantia a LEFT JOIN ayudantia.terminacion t USING (id_ayudantia)
    LEFT JOIN normativa.causal_terminacion k USING (id_causal) WHERE a.id_ayudantia = v_id;
  IF (v_estado = 'TERMINADA_PERDIDA') <> (v_tipo IS NOT DISTINCT FROM 'PERDIDA') THEN
    RAISE EXCEPTION 'RF-035: el estado de la ayudantía no coincide con la pérdida registrada' USING ERRCODE = '23514';
  ELSIF (v_estado = 'FINALIZADA_ANTICIPADA') <> (v_tipo IS NOT DISTINCT FROM 'FINALIZACION') THEN
    RAISE EXCEPTION 'RF-063: el estado de la ayudantía no coincide con la finalización registrada' USING ERRCODE = '23514';
  ELSIF v_estado = 'ACTIVA' AND NOT EXISTS (SELECT 1 FROM ayudantia.asignacion_docente WHERE id_ayudantia = v_id AND hasta IS NULL) THEN
    RAISE EXCEPTION 'RF-027: la ayudantía activa no tiene docente responsable' USING ERRCODE = '23514';
  END IF;
  RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER tg_validar_coherencia AFTER INSERT OR UPDATE OF estado ON ayudantia.ayudantia
  DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_coherencia();
CREATE CONSTRAINT TRIGGER tg_validar_coherencia AFTER INSERT OR UPDATE OR DELETE ON ayudantia.terminacion
  DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_coherencia();
CREATE CONSTRAINT TRIGGER tg_validar_coherencia AFTER UPDATE OR DELETE ON ayudantia.asignacion_docente
  DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_coherencia();

-- ===== Seguimiento =====

-- La planificación semanal no supera las horas asignadas (RN-14)
CREATE FUNCTION ayudantia.fn_validar_sesion() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_horas numeric; v_estado text; v_total numeric;
BEGIN
  SELECT horas_semanales, estado INTO v_horas, v_estado FROM ayudantia.ayudantia WHERE id_ayudantia = NEW.id_ayudantia FOR UPDATE;
  IF TG_OP = 'INSERT' AND v_estado <> 'ACTIVA' THEN
    RAISE EXCEPTION 'RF-028: la ayudantía no está activa' USING ERRCODE = '23514';
  END IF;
  SELECT coalesce(sum(EXTRACT(epoch FROM hora_fin - hora_inicio)), 0) / 3600 INTO v_total FROM ayudantia.sesion
   WHERE id_ayudantia = NEW.id_ayudantia AND id_sesion <> NEW.id_sesion
     AND fecha >= date_trunc('week', NEW.fecha)::date AND fecha < date_trunc('week', NEW.fecha)::date + 7;
  IF v_total + EXTRACT(epoch FROM NEW.hora_fin - NEW.hora_inicio) / 3600 > v_horas THEN
    RAISE EXCEPTION 'RN-14: la planificación de la semana supera las % horas asignadas', v_horas USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_sesion BEFORE INSERT OR UPDATE OF id_ayudantia, fecha, hora_inicio, hora_fin ON ayudantia.sesion
  FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_sesion();

-- Asistencia: estudiante del grupo y registro abierto (RF-045)
CREATE FUNCTION ayudantia.fn_validar_asistencia() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_grupo integer; v_cierre timestamptz;
BEGIN
  SELECT id_grupo, asistencia_cierra_en INTO v_grupo, v_cierre FROM ayudantia.sesion
   WHERE id_sesion = CASE TG_OP WHEN 'DELETE' THEN OLD.id_sesion ELSE NEW.id_sesion END;
  IF v_cierre < now() THEN
    RAISE EXCEPTION 'RF-045: el registro de asistencia de la sesión está cerrado' USING ERRCODE = '23514';
  END IF;
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  IF NOT EXISTS (SELECT 1 FROM ayudantia.inscripcion_grupo WHERE id_inscripcion = NEW.id_inscripcion AND id_grupo = v_grupo AND retirado_en IS NULL) THEN
    RAISE EXCEPTION 'RF-045: el estudiante no está inscrito en el grupo de la sesión' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_asistencia BEFORE INSERT OR UPDATE OR DELETE ON ayudantia.asistencia
  FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_asistencia();

-- Actividad: fecha válida, sin cambios después de aprobarla o de emitir el certificado (RF-029, RF-030, RF-032, RF-045)
CREATE FUNCTION ayudantia.fn_validar_actividad() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_id integer; v record; v_cambia boolean;
BEGIN
  IF TG_OP = 'DELETE' THEN v_id := OLD.id_ayudantia; ELSE v_id := NEW.id_ayudantia; END IF;
  -- El bloqueo ordena el cambio de una actividad con la emisión del certificado
  PERFORM 1 FROM ayudantia.ayudantia WHERE id_ayudantia = v_id FOR SHARE;
  SELECT a.estado, a.fecha_inicio, t.fecha AS termino, c.emitido_en INTO v FROM ayudantia.ayudantia a
    LEFT JOIN ayudantia.terminacion t USING (id_ayudantia) LEFT JOIN ayudantia.certificado c USING (id_ayudantia) WHERE a.id_ayudantia = v_id;
  IF v.emitido_en IS NOT NULL THEN
    RAISE EXCEPTION 'RF-039: el certificado ya fue emitido con las horas aprobadas' USING ERRCODE = '23514';
  END IF;
  IF TG_OP = 'DELETE' THEN
    IF OLD.estado = 'APROBADA' THEN RAISE EXCEPTION 'RF-030: una actividad aprobada no se elimina' USING ERRCODE = '23514'; END IF;
    RETURN OLD;
  END IF;
  IF TG_OP = 'INSERT' AND v.estado <> 'ACTIVA' THEN
    RAISE EXCEPTION 'RF-029: la ayudantía no está activa' USING ERRCODE = '23514';
  END IF;
  -- horas se excluye porque una columna calculada aún no tiene valor en un disparador previo
  v_cambia := TG_OP = 'INSERT' OR (to_jsonb(OLD) - '{estado,observacion,id_docente,revisada_en,id_informe,revision,horas}'::text[])
                               <> (to_jsonb(NEW) - '{estado,observacion,id_docente,revisada_en,id_informe,revision,horas}'::text[]);
  IF v_cambia AND NEW.estado = 'APROBADA' THEN
    RAISE EXCEPTION 'RF-030: una actividad aprobada no cambia; el docente debe observarla primero' USING ERRCODE = '23514';
  END IF;
  IF v_cambia AND (NEW.fecha < v.fecha_inicio OR NEW.fecha > least(soporte.fn_fecha_local(), v.termino)) THEN
    RAISE EXCEPTION 'RF-029: la fecha de la actividad está fuera del tiempo de la ayudantía o es futura' USING ERRCODE = '23514';
  END IF;
  IF NEW.id_informe IS NOT NULL AND NOT EXISTS (SELECT 1 FROM ayudantia.informe_labores WHERE id_informe = NEW.id_informe AND NEW.fecha BETWEEN desde AND hasta) THEN
    RAISE EXCEPTION 'RF-032: la actividad no corresponde al período del informe' USING ERRCODE = '23514';
  END IF;
  IF NEW.num_asistentes IS NOT NULL AND EXISTS (SELECT 1 FROM ayudantia.sesion WHERE id_sesion = NEW.id_sesion AND id_grupo IS NOT NULL) THEN
    RAISE EXCEPTION 'RF-045: el número de asistentes se obtiene de la asistencia de la sesión' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_actividad BEFORE INSERT OR UPDATE OR DELETE ON ayudantia.actividad FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_actividad();

-- Las evidencias de una actividad aprobada no cambian (RF-030)
CREATE FUNCTION ayudantia.fn_proteger_evidencia() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_id integer;
BEGIN
  IF TG_OP = 'DELETE' THEN v_id := OLD.id_actividad; ELSE v_id := NEW.id_actividad; END IF;
  IF (SELECT estado FROM ayudantia.actividad WHERE id_actividad = v_id) = 'APROBADA' THEN
    RAISE EXCEPTION 'RF-030: las evidencias de una actividad aprobada no cambian' USING ERRCODE = '23514';
  END IF;
  RETURN CASE TG_OP WHEN 'DELETE' THEN OLD ELSE NEW END;
END $$;
CREATE TRIGGER tg_proteger_evidencia BEFORE INSERT OR UPDATE OR DELETE ON ayudantia.evidencia FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_proteger_evidencia();

-- Un informe de labores aprobado no cambia ni se elimina (RF-033)
CREATE FUNCTION ayudantia.fn_proteger_informe() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.estado = 'APROBADO' THEN RAISE EXCEPTION 'RF-033: un informe aprobado no se elimina' USING ERRCODE = '23514'; END IF;
    RETURN OLD;
  END IF;
  IF NEW.estado = 'APROBADO' AND (NEW.id_ayudantia, NEW.desde, NEW.hasta, NEW.resumen) IS DISTINCT FROM (OLD.id_ayudantia, OLD.desde, OLD.hasta, OLD.resumen) THEN
    RAISE EXCEPTION 'RF-033: un informe aprobado no cambia; el docente debe observarlo primero' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_proteger_informe BEFORE UPDATE OR DELETE ON ayudantia.informe_labores FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_proteger_informe();

-- ===== Informe final y certificado =====

-- El certificado exige un informe favorable, certifica las horas aprobadas y no cambia después de emitirse (RF-039, RN-20)
CREATE FUNCTION ayudantia.fn_validar_certificado() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_horas numeric;
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.emitido_en IS NOT NULL THEN RAISE EXCEPTION 'RF-039: un certificado emitido no se elimina' USING ERRCODE = '23514'; END IF;
    RETURN OLD;
  END IF;
  IF NOT coalesce((SELECT favorable FROM ayudantia.informe_final WHERE id_ayudantia = NEW.id_ayudantia), false) THEN
    RAISE EXCEPTION 'RN-20: el certificado exige un informe final favorable' USING ERRCODE = '23514';
  END IF;
  IF TG_OP = 'UPDATE' AND OLD.emitido_en IS NOT NULL THEN
    IF NEW IS DISTINCT FROM OLD THEN RAISE EXCEPTION 'RF-039: un certificado emitido no cambia' USING ERRCODE = '23514'; END IF;
  ELSIF NEW.emitido_en IS NOT NULL THEN
    PERFORM 1 FROM ayudantia.ayudantia WHERE id_ayudantia = NEW.id_ayudantia FOR UPDATE;
    SELECT coalesce(sum(horas), 0) INTO v_horas FROM ayudantia.actividad WHERE id_ayudantia = NEW.id_ayudantia AND estado = 'APROBADA';
    IF NEW.horas_certificadas <> v_horas THEN
      RAISE EXCEPTION 'RF-039: las horas del certificado deben ser las aprobadas (%)', v_horas USING ERRCODE = '23514';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_certificado BEFORE INSERT OR UPDATE OR DELETE ON ayudantia.certificado FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_certificado();

-- El informe final no cambia después de autorizar el certificado (RN-20)
CREATE FUNCTION ayudantia.fn_proteger_informe_final() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM ayudantia.certificado WHERE id_ayudantia = OLD.id_ayudantia) THEN
    RAISE EXCEPTION 'RN-20: el informe final no cambia después de autorizar el certificado' USING ERRCODE = '23514';
  END IF;
  RETURN CASE TG_OP WHEN 'DELETE' THEN OLD ELSE NEW END;
END $$;
CREATE TRIGGER tg_proteger_informe_final BEFORE UPDATE OR DELETE ON ayudantia.informe_final FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_proteger_informe_final();

-- ===== Auditoría (RNF-003) =====

CREATE FUNCTION soporte.fn_auditar() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
DECLARE v_ant jsonb; v_nue jsonb; v_clave text; v_fila jsonb; k text;
BEGIN
  IF TG_OP <> 'INSERT' THEN v_ant := to_jsonb(OLD) - 'revision'; END IF;
  IF TG_OP <> 'DELETE' THEN v_nue := to_jsonb(NEW) - 'revision'; END IF;
  v_fila := coalesce(v_nue, v_ant);
  SELECT string_agg(v_fila->>c, '/' ORDER BY n) INTO v_clave FROM unnest(TG_ARGV) WITH ORDINALITY AS x(c, n);
  IF TG_OP = 'UPDATE' THEN
    SELECT jsonb_object_agg(a.key, a.value), jsonb_object_agg(a.key, v_nue->a.key) INTO v_ant, v_nue
      FROM jsonb_each(v_ant) a WHERE a.value IS DISTINCT FROM v_nue->a.key;
    IF v_ant IS NULL THEN RETURN NULL; END IF;
  END IF;
  -- De la contraseña y de los datos personales de una cuenta se audita que cambiaron, no su valor:
  -- así una anonimización no obliga a alterar la auditoría
  IF TG_TABLE_NAME = 'usuario' THEN
    FOREACH k IN ARRAY ARRAY['clave_hash', 'cedula', 'nombres', 'apellidos', 'correo'] LOOP
      IF v_ant ? k THEN v_ant := v_ant || jsonb_build_object(k, '(no se registra)'); END IF;
      IF v_nue ? k THEN v_nue := v_nue || jsonb_build_object(k, '(no se registra)'); END IF;
    END LOOP;
  END IF;
  INSERT INTO soporte.auditoria (id_usuario, ip, tabla, id_registro, operacion, valor_anterior, valor_nuevo)
  VALUES (nullif(current_setting('sgac.id_usuario', true), '')::integer, nullif(current_setting('sgac.ip', true), '')::inet,
          TG_TABLE_SCHEMA || '.' || TG_TABLE_NAME, v_clave, TG_OP, v_ant, v_nue);
  RETURN NULL;
END $$;

CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON soporte.resolucion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_resolucion');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.ayudantia FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_ayudantia');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.asignacion_docente FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_asignacion');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.incumplimiento FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_incumplimiento');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.terminacion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_ayudantia');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.actividad FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_actividad');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.informe_labores FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_informe');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.informe_final FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_ayudantia');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.certificado FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_ayudantia');

CREATE FUNCTION soporte.fn_solo_insercion() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'RNF-003: la auditoría no se modifica ni se borra' USING ERRCODE = '42501';
END $$;
CREATE TRIGGER tg_solo_insercion BEFORE UPDATE OR DELETE OR TRUNCATE ON soporte.auditoria
  FOR EACH STATEMENT EXECUTE FUNCTION soporte.fn_solo_insercion();

-- Horas planificadas, registradas y aprobadas por semana (RF-031)
CREATE VIEW ayudantia.v_horas_semana AS
SELECT id_ayudantia, semana, sum(planificadas) AS planificadas, sum(registradas) AS registradas, sum(aprobadas) AS aprobadas
  FROM (SELECT id_ayudantia, date_trunc('week', fecha)::date AS semana,
               round((EXTRACT(epoch FROM hora_fin - hora_inicio) / 3600)::numeric, 2) AS planificadas, 0::numeric AS registradas, 0::numeric AS aprobadas
          FROM ayudantia.sesion
        UNION ALL
        SELECT id_ayudantia, date_trunc('week', fecha)::date, 0, horas, CASE WHEN estado = 'APROBADA' THEN horas ELSE 0 END
          FROM ayudantia.actividad) h
 GROUP BY 1, 2;
COMMENT ON VIEW ayudantia.v_horas_semana IS 'Horas planificadas, registradas y aprobadas de cada ayudantía por semana (RF-031).';

-- ===== Descripción de tablas y columnas =====

COMMENT ON TABLE soporte.archivo IS 'Datos de un archivo guardado en el almacén de archivos. El contenido no se guarda en la base de datos.';
COMMENT ON COLUMN soporte.archivo.id_archivo IS 'Identificador del archivo.';
COMMENT ON COLUMN soporte.archivo.clave IS 'Ubicación en el almacén, generada por el sistema.';
COMMENT ON COLUMN soporte.archivo.nombre_original IS 'Nombre con el que se cargó.';
COMMENT ON COLUMN soporte.archivo.tipo_mime IS 'Tipo de contenido comprobado por el servidor.';
COMMENT ON COLUMN soporte.archivo.tamano_bytes IS 'Tamaño.';
COMMENT ON COLUMN soporte.archivo.sha256 IS 'Huella para comprobar que no cambió.';
COMMENT ON COLUMN soporte.archivo.id_subido_por IS 'Quién lo cargó.';
COMMENT ON COLUMN soporte.archivo.subido_en IS 'Cuándo lo cargó.';
COMMENT ON TABLE soporte.resolucion IS 'Resolución de un órgano de la universidad que respalda un registro.';
COMMENT ON COLUMN soporte.resolucion.id_resolucion IS 'Identificador de la resolución.';
COMMENT ON COLUMN soporte.resolucion.organo IS 'Órgano que la emite (Consejo Directivo, Consejo Universitario…).';
COMMENT ON COLUMN soporte.resolucion.numero IS 'Número.';
COMMENT ON COLUMN soporte.resolucion.fecha IS 'Fecha.';
COMMENT ON COLUMN soporte.resolucion.id_archivo IS 'Copia digital.';
COMMENT ON COLUMN soporte.resolucion.id_unidad IS 'Unidad académica del órgano que la emite; nulo si es un órgano de toda la universidad.';
COMMENT ON TABLE soporte.evento IS 'Hecho del proceso pendiente de tratar en segundo plano. Se guarda en la misma transacción que lo produce.';
COMMENT ON COLUMN soporte.evento.id_evento IS 'Identificador del evento.';
COMMENT ON COLUMN soporte.evento.tipo IS 'Clase de evento (por ejemplo, RESULTADOS_PUBLICADOS).';
COMMENT ON COLUMN soporte.evento.entidad IS 'Tabla del registro que lo produjo.';
COMMENT ON COLUMN soporte.evento.id_entidad IS 'Identificador del registro que lo produjo.';
COMMENT ON COLUMN soporte.evento.datos IS 'Datos adicionales para tratarlo.';
COMMENT ON COLUMN soporte.evento.creado_en IS 'Momento en que ocurrió.';
COMMENT ON COLUMN soporte.evento.procesado_en IS 'Momento en que se terminó de tratar.';
COMMENT ON COLUMN soporte.evento.intentos IS 'Intentos realizados.';
COMMENT ON COLUMN soporte.evento.ultimo_error IS 'Último error.';
COMMENT ON TABLE soporte.auditoria IS 'Registro de solo inserción de los cambios en datos sensibles.';
COMMENT ON COLUMN soporte.auditoria.id_auditoria IS 'Identificador del registro.';
COMMENT ON COLUMN soporte.auditoria.ocurrido_en IS 'Fecha y hora.';
COMMENT ON COLUMN soporte.auditoria.id_usuario IS 'Quién hizo el cambio; nulo si fue una tarea del sistema.';
COMMENT ON COLUMN soporte.auditoria.ip IS 'Dirección desde la que se hizo.';
COMMENT ON COLUMN soporte.auditoria.tabla IS 'Esquema y tabla.';
COMMENT ON COLUMN soporte.auditoria.id_registro IS 'Clave primaria del registro.';
COMMENT ON COLUMN soporte.auditoria.operacion IS 'Operación.';
COMMENT ON COLUMN soporte.auditoria.valor_anterior IS 'Valores antes del cambio; en una actualización, solo las columnas modificadas.';
COMMENT ON COLUMN soporte.auditoria.valor_nuevo IS 'Valores después del cambio.';
COMMENT ON COLUMN soporte.evento.uid IS 'Identificador del evento fuera de esta base.';
COMMENT ON TABLE soporte.evento_recibido IS 'Eventos ya aplicados, para reconocer los que llegan repetidos.';
COMMENT ON TABLE ayudantia.ayudantia IS 'Designación de un estudiante como ayudante. El período y la asignatura se obtienen de su postulación.';
COMMENT ON COLUMN ayudantia.ayudantia.id_ayudantia IS 'Identificador de la ayudantía.';
COMMENT ON COLUMN ayudantia.ayudantia.id_postulacion IS 'Postulación que la origina.';
COMMENT ON COLUMN ayudantia.ayudantia.id_modalidad IS 'Modalidad asignada.';
COMMENT ON COLUMN ayudantia.ayudantia.horas_semanales IS 'Horas semanales asignadas.';
COMMENT ON COLUMN ayudantia.ayudantia.fecha_inicio IS 'Inicio de la ayudantía.';
COMMENT ON COLUMN ayudantia.ayudantia.estado IS 'Situación de la ayudantía.';
COMMENT ON COLUMN ayudantia.ayudantia.id_reemplaza_a IS 'Ayudantía cuyo cupo ocupa como reemplazo.';
COMMENT ON COLUMN ayudantia.ayudantia.id_designada_por IS 'Coordinador que la registró.';
COMMENT ON COLUMN ayudantia.ayudantia.designada_en IS 'Momento del registro.';
COMMENT ON TABLE ayudantia.asignacion_docente IS 'Docente responsable de la ayudantía durante un período.';
COMMENT ON COLUMN ayudantia.asignacion_docente.id_asignacion IS 'Identificador de la asignación.';
COMMENT ON COLUMN ayudantia.asignacion_docente.id_ayudantia IS 'Ayudantía.';
COMMENT ON COLUMN ayudantia.asignacion_docente.id_docente IS 'Docente responsable.';
COMMENT ON COLUMN ayudantia.asignacion_docente.desde IS 'Primer día de responsabilidad.';
COMMENT ON COLUMN ayudantia.asignacion_docente.hasta IS 'Primer día en que deja de serlo; nulo si sigue activo.';
COMMENT ON COLUMN ayudantia.asignacion_docente.motivo_cambio IS 'Motivo por el que dejó la responsabilidad.';
COMMENT ON TABLE ayudantia.incumplimiento IS 'Incumplimiento de las tareas asignadas, registrado por el docente.';
COMMENT ON COLUMN ayudantia.incumplimiento.id_incumplimiento IS 'Identificador del incumplimiento.';
COMMENT ON COLUMN ayudantia.incumplimiento.id_ayudantia IS 'Ayudantía.';
COMMENT ON COLUMN ayudantia.incumplimiento.id_docente IS 'Docente que lo registra.';
COMMENT ON COLUMN ayudantia.incumplimiento.fecha IS 'Fecha del hecho.';
COMMENT ON COLUMN ayudantia.incumplimiento.descripcion IS 'Descripción.';
COMMENT ON COLUMN ayudantia.incumplimiento.registrado_en IS 'Momento del registro.';
COMMENT ON TABLE ayudantia.terminacion IS 'Término anticipado de una ayudantía, por pérdida u otra causal.';
COMMENT ON COLUMN ayudantia.terminacion.id_ayudantia IS 'Ayudantía que termina.';
COMMENT ON COLUMN ayudantia.terminacion.id_causal IS 'Causal.';
COMMENT ON COLUMN ayudantia.terminacion.fecha IS 'Fecha de efecto.';
COMMENT ON COLUMN ayudantia.terminacion.detalle IS 'Explicación.';
COMMENT ON COLUMN ayudantia.terminacion.id_resolucion IS 'Resolución; obligatoria en una pérdida.';
COMMENT ON COLUMN ayudantia.terminacion.id_archivo IS 'Documento de respaldo.';
COMMENT ON COLUMN ayudantia.terminacion.id_registrada_por IS 'Coordinador que la registró.';
COMMENT ON COLUMN ayudantia.terminacion.registrada_en IS 'Momento del registro.';
COMMENT ON TABLE ayudantia.grupo IS 'Grupo de estudiantes que atiende una ayudantía.';
COMMENT ON COLUMN ayudantia.grupo.id_grupo IS 'Identificador del grupo.';
COMMENT ON COLUMN ayudantia.grupo.id_ayudantia IS 'Ayudantía que lo atiende.';
COMMENT ON COLUMN ayudantia.grupo.nombre IS 'Nombre o paralelo.';
COMMENT ON COLUMN ayudantia.grupo.minutos_asistencia IS 'Minutos desde el inicio de la sesión en los que se acepta la asistencia.';
COMMENT ON COLUMN ayudantia.grupo.activo IS 'Admite nuevas sesiones.';
COMMENT ON TABLE ayudantia.inscripcion_grupo IS 'Inscripción de un estudiante en un grupo.';
COMMENT ON COLUMN ayudantia.inscripcion_grupo.id_inscripcion IS 'Identificador de la inscripción.';
COMMENT ON COLUMN ayudantia.inscripcion_grupo.id_grupo IS 'Grupo.';
COMMENT ON COLUMN ayudantia.inscripcion_grupo.id_estudiante IS 'Estudiante inscrito.';
COMMENT ON COLUMN ayudantia.inscripcion_grupo.inscrito_en IS 'Momento de la inscripción.';
COMMENT ON COLUMN ayudantia.inscripcion_grupo.retirado_en IS 'Momento del retiro; conserva la asistencia anterior.';
COMMENT ON TABLE ayudantia.sesion IS 'Bloque de la planificación semanal: día, horario y actividad prevista. Si tiene grupo, es una sesión con asistencia nominal.';
COMMENT ON COLUMN ayudantia.sesion.id_sesion IS 'Identificador de la sesión.';
COMMENT ON COLUMN ayudantia.sesion.id_ayudantia IS 'Ayudantía.';
COMMENT ON COLUMN ayudantia.sesion.id_grupo IS 'Grupo que asiste; nulo si no hay asistencia nominal.';
COMMENT ON COLUMN ayudantia.sesion.fecha IS 'Día.';
COMMENT ON COLUMN ayudantia.sesion.hora_inicio IS 'Hora de inicio.';
COMMENT ON COLUMN ayudantia.sesion.hora_fin IS 'Hora de fin.';
COMMENT ON COLUMN ayudantia.sesion.actividad_prevista IS 'Actividad prevista.';
COMMENT ON COLUMN ayudantia.sesion.lugar IS 'Lugar o enlace de la reunión.';
COMMENT ON COLUMN ayudantia.sesion.asistencia_cierra_en IS 'Momento en que se cierra el registro de asistencia.';
COMMENT ON TABLE ayudantia.asistencia IS 'Asistencia de un estudiante inscrito a una sesión.';
COMMENT ON COLUMN ayudantia.asistencia.id_sesion IS 'Sesión.';
COMMENT ON COLUMN ayudantia.asistencia.id_inscripcion IS 'Estudiante inscrito en el grupo.';
COMMENT ON COLUMN ayudantia.asistencia.asistio IS 'Verdadero si asistió.';
COMMENT ON COLUMN ayudantia.asistencia.registrada_en IS 'Momento del registro.';
COMMENT ON TABLE ayudantia.material_apoyo IS 'Documento, video o enlace que el ayudante publica en una sesión.';
COMMENT ON COLUMN ayudantia.material_apoyo.id_material IS 'Identificador del material.';
COMMENT ON COLUMN ayudantia.material_apoyo.id_sesion IS 'Sesión en la que se publica.';
COMMENT ON COLUMN ayudantia.material_apoyo.titulo IS 'Título.';
COMMENT ON COLUMN ayudantia.material_apoyo.tipo IS 'Clase de material.';
COMMENT ON COLUMN ayudantia.material_apoyo.id_archivo IS 'Archivo cargado.';
COMMENT ON COLUMN ayudantia.material_apoyo.url IS 'Dirección externa.';
COMMENT ON COLUMN ayudantia.material_apoyo.publicado_en IS 'Momento de la publicación.';
COMMENT ON TABLE ayudantia.tipo_actividad IS 'Clase de actividad que realiza el ayudante.';
COMMENT ON COLUMN ayudantia.tipo_actividad.id_tipo_actividad IS 'Identificador del tipo.';
COMMENT ON COLUMN ayudantia.tipo_actividad.nombre IS 'Nombre (acompañamiento tutorial, preparación de recursos…).';
COMMENT ON COLUMN ayudantia.tipo_actividad.activo IS 'Disponible para nuevos registros.';
COMMENT ON TABLE ayudantia.informe_labores IS 'Informe de labores y novedades de un período.';
COMMENT ON COLUMN ayudantia.informe_labores.id_informe IS 'Identificador del informe.';
COMMENT ON COLUMN ayudantia.informe_labores.id_ayudantia IS 'Ayudantía.';
COMMENT ON COLUMN ayudantia.informe_labores.desde IS 'Primer día del período informado.';
COMMENT ON COLUMN ayudantia.informe_labores.hasta IS 'Último día del período informado.';
COMMENT ON COLUMN ayudantia.informe_labores.resumen IS 'Resumen y novedades redactados por el ayudante.';
COMMENT ON COLUMN ayudantia.informe_labores.estado IS 'Situación del informe.';
COMMENT ON COLUMN ayudantia.informe_labores.enviado_en IS 'Momento del último envío.';
COMMENT ON COLUMN ayudantia.informe_labores.observacion IS 'Qué debe corregirse.';
COMMENT ON COLUMN ayudantia.informe_labores.id_docente IS 'Docente que lo revisó.';
COMMENT ON COLUMN ayudantia.informe_labores.revisado_en IS 'Momento de la revisión.';
COMMENT ON COLUMN ayudantia.informe_labores.revision IS 'Aumenta en cada actualización; permite rechazar un cambio hecho sobre datos que otra persona ya modificó.';
COMMENT ON TABLE ayudantia.actividad IS 'Actividad realizada por el ayudante, con su tema, su horario y su validación.';
COMMENT ON COLUMN ayudantia.actividad.id_actividad IS 'Identificador de la actividad.';
COMMENT ON COLUMN ayudantia.actividad.id_ayudantia IS 'Ayudantía.';
COMMENT ON COLUMN ayudantia.actividad.id_sesion IS 'Sesión planificada que se cumplió; nulo si no estaba planificada.';
COMMENT ON COLUMN ayudantia.actividad.id_informe IS 'Informe de labores que la incorpora.';
COMMENT ON COLUMN ayudantia.actividad.id_tipo_actividad IS 'Clase de actividad.';
COMMENT ON COLUMN ayudantia.actividad.fecha IS 'Día en que se realizó.';
COMMENT ON COLUMN ayudantia.actividad.hora_inicio IS 'Hora de inicio.';
COMMENT ON COLUMN ayudantia.actividad.hora_fin IS 'Hora de fin.';
COMMENT ON COLUMN ayudantia.actividad.horas IS 'Duración en horas; la calcula la base de datos.';
COMMENT ON COLUMN ayudantia.actividad.modalidad IS 'Forma en que se realizó.';
COMMENT ON COLUMN ayudantia.actividad.tema IS 'Tema o contenido tratado.';
COMMENT ON COLUMN ayudantia.actividad.descripcion IS 'Detalle de lo realizado.';
COMMENT ON COLUMN ayudantia.actividad.num_asistentes IS 'Número de asistentes cuando no hay asistencia nominal.';
COMMENT ON COLUMN ayudantia.actividad.estado IS 'Resultado de la validación.';
COMMENT ON COLUMN ayudantia.actividad.observacion IS 'Qué debe corregirse.';
COMMENT ON COLUMN ayudantia.actividad.id_docente IS 'Docente que la revisó.';
COMMENT ON COLUMN ayudantia.actividad.revisada_en IS 'Momento de la revisión.';
COMMENT ON COLUMN ayudantia.actividad.registrada_en IS 'Momento del registro.';
COMMENT ON COLUMN ayudantia.actividad.revision IS 'Aumenta en cada actualización; permite rechazar un cambio hecho sobre datos que otra persona ya modificó.';
COMMENT ON TABLE ayudantia.evidencia IS 'Archivo que respalda una actividad.';
COMMENT ON COLUMN ayudantia.evidencia.id_actividad IS 'Actividad.';
COMMENT ON COLUMN ayudantia.evidencia.id_archivo IS 'Archivo.';
COMMENT ON COLUMN ayudantia.evidencia.descripcion IS 'Descripción.';
COMMENT ON TABLE ayudantia.informe_final IS 'Informe del docente sobre el rendimiento del ayudante al terminar el período.';
COMMENT ON COLUMN ayudantia.informe_final.id_ayudantia IS 'Ayudantía evaluada.';
COMMENT ON COLUMN ayudantia.informe_final.id_docente IS 'Docente que lo emite.';
COMMENT ON COLUMN ayudantia.informe_final.favorable IS 'Valoración.';
COMMENT ON COLUMN ayudantia.informe_final.comentario IS 'Fundamento de la valoración.';
COMMENT ON COLUMN ayudantia.informe_final.registrado_en IS 'Momento del registro.';
COMMENT ON TABLE ayudantia.certificado IS 'Certificado de cumplimiento. Si no existe la fila, está sin autorizar.';
COMMENT ON COLUMN ayudantia.certificado.id_ayudantia IS 'Ayudantía certificada; exige que exista el informe final.';
COMMENT ON COLUMN ayudantia.certificado.id_autorizado_por IS 'Decano que autoriza la emisión.';
COMMENT ON COLUMN ayudantia.certificado.autorizado_en IS 'Momento de la autorización.';
COMMENT ON COLUMN ayudantia.certificado.id_resolucion IS 'Resolución de aprobación, si se registra.';
COMMENT ON COLUMN ayudantia.certificado.codigo IS 'Código único del certificado emitido.';
COMMENT ON COLUMN ayudantia.certificado.emitido_en IS 'Momento de la emisión.';
COMMENT ON COLUMN ayudantia.certificado.horas_certificadas IS 'Horas aprobadas al momento de emitir.';
COMMENT ON COLUMN ayudantia.certificado.id_plantilla IS 'Plantilla con la que se generó.';
COMMENT ON COLUMN ayudantia.certificado.id_archivo IS 'PDF emitido.';

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sgac_aplicacion') THEN CREATE ROLE sgac_aplicacion NOLOGIN; END IF;
END $$;
GRANT USAGE ON SCHEMA seguridad, academico, normativa, seleccion, ayudantia, soporte TO sgac_aplicacion;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA seguridad, academico, normativa, seleccion, ayudantia, soporte TO sgac_aplicacion;
REVOKE INSERT, UPDATE, DELETE ON soporte.auditoria FROM sgac_aplicacion;
