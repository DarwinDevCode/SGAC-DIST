-- Base del servicio Concurso: normativa, convocatorias y concurso, con las copias que necesita de Acceso y de Ayudantías.
-- Sale del modelo v1.1 (BD-07) con los cambios aprobados C-1 a C-5.

-- Permite combinar igualdad e intervalos en las restricciones EXCLUDE
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE SCHEMA seguridad;
COMMENT ON SCHEMA seguridad IS 'Copia de solo lectura de cuentas y roles; el dueño es Acceso.';
CREATE SCHEMA academico;
COMMENT ON SCHEMA academico IS 'Copia de solo lectura de los catálogos; el dueño es Acceso.';
CREATE SCHEMA normativa;
COMMENT ON SCHEMA normativa IS 'Reglas del reglamento guardadas como datos con versiones (M10).';
CREATE SCHEMA seleccion;
COMMENT ON SCHEMA seleccion IS 'Convocatoria, postulación y concurso de méritos y oposición (M3 a M5).';
CREATE SCHEMA ayudantia;
COMMENT ON SCHEMA ayudantia IS 'Copia de solo lectura de las ayudantías terminadas; el dueño es Ayudantías.';
CREATE SCHEMA soporte;
COMMENT ON SCHEMA soporte IS 'Archivos, resoluciones, eventos y auditoría de este servicio.';

-- Fecha en Ecuador continental. Se crea antes que las tablas porque es un valor predeterminado
CREATE FUNCTION soporte.fn_fecha_local(p_momento timestamptz DEFAULT now()) RETURNS date LANGUAGE sql STABLE AS $$
  SELECT (p_momento AT TIME ZONE 'America/Guayaquil')::date
$$;
COMMENT ON FUNCTION soporte.fn_fecha_local(timestamptz) IS 'Fecha en Ecuador continental, sin depender de la zona horaria del servidor.';


-- ===== Copias (C-1 y C-2) =====
-- Solo las columnas que Concurso necesita (RNF-004). secuencia_origen evita que un cambio antiguo reemplace a uno nuevo.
-- Entre ellas no hay claves foráneas ni UNIQUE: esas reglas las comprueba su dueño, y un evento puede llegar antes que
-- el del registro al que se refiere. Las tablas propias sí tienen claves foráneas hacia las copias.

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
CREATE TABLE ayudantia.ayudantia (
  id_ayudantia     integer NOT NULL,
  id_postulacion   integer NOT NULL,
  estado           varchar(25) NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_ayudantia PRIMARY KEY (id_ayudantia)
);
CREATE TABLE ayudantia.terminacion (
  id_ayudantia     integer NOT NULL,
  id_causal        integer NOT NULL,
  fecha            date NOT NULL,
  secuencia_origen bigint NOT NULL,
  CONSTRAINT pk_terminacion PRIMARY KEY (id_ayudantia)
);

-- ===== Normativa =====

CREATE TABLE normativa.version_normativa (
  id_version             integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  tipo_ayudantia         varchar(15) DEFAULT 'CATEDRA' NOT NULL,
  nombre                 varchar(150) NOT NULL,
  estado                 varchar(10) DEFAULT 'BORRADOR' NOT NULL,
  id_resolucion          integer,
  vigente_desde          date,
  vigente_hasta          date,
  id_version_origen      integer,
  puntaje_minimo         numeric(5,2) NOT NULL,
  max_postulaciones      smallint DEFAULT 1 NOT NULL,
  max_ayudantias         smallint DEFAULT 1 NOT NULL,
  quorum_comision        smallint NOT NULL,
  dias_inscripcion       smallint NOT NULL,
  dias_citacion          smallint NOT NULL,
  minutos_exposicion     smallint NOT NULL,
  minutos_preguntas      smallint NOT NULL,
  periodicidad_informe   varchar(10) DEFAULT 'MENSUAL' NOT NULL,
  umbral_incumplimientos smallint NOT NULL,
  meses_inhabilitacion   smallint,
  CONSTRAINT pk_version_normativa PRIMARY KEY (id_version),
  CONSTRAINT uq_version_nombre UNIQUE (tipo_ayudantia, nombre),
  CONSTRAINT ck_version_normativa_tipo_ayudantia CHECK (tipo_ayudantia IN ('CATEDRA', 'INVESTIGACION')),
  CONSTRAINT ck_version_normativa_estado CHECK (estado IN ('BORRADOR', 'VIGENTE', 'DEROGADA')),
  CONSTRAINT ck_version_normativa_puntaje_minimo CHECK (puntaje_minimo>=0),
  CONSTRAINT ck_version_normativa_max_postulaciones CHECK (max_postulaciones>0),
  CONSTRAINT ck_version_normativa_max_ayudantias CHECK (max_ayudantias>0),
  CONSTRAINT ck_version_normativa_quorum_comision CHECK (quorum_comision>0),
  CONSTRAINT ck_version_normativa_dias_inscripcion CHECK (dias_inscripcion>0),
  CONSTRAINT ck_version_normativa_dias_citacion CHECK (dias_citacion>=0),
  CONSTRAINT ck_version_normativa_minutos_exposicion CHECK (minutos_exposicion>0),
  CONSTRAINT ck_version_normativa_minutos_preguntas CHECK (minutos_preguntas>=0),
  CONSTRAINT ck_version_normativa_periodicidad_informe CHECK (periodicidad_informe IN ('SEMANAL', 'QUINCENAL', 'MENSUAL', 'SEMESTRAL')),
  CONSTRAINT ck_version_normativa_umbral_incumplimientos CHECK (umbral_incumplimientos>=0),
  CONSTRAINT ck_version_normativa_meses_inhabilitacion CHECK (meses_inhabilitacion>0),
  CONSTRAINT ck_version_vigencia CHECK (vigente_hasta IS NULL OR vigente_hasta > vigente_desde),
  CONSTRAINT ck_version_activa CHECK (estado = 'BORRADOR' OR (id_resolucion IS NOT NULL AND vigente_desde IS NOT NULL)),
  CONSTRAINT ck_version_derogada CHECK (CASE estado WHEN 'BORRADOR' THEN vigente_hasta IS NULL WHEN 'DEROGADA' THEN vigente_hasta IS NOT NULL ELSE true END),
  CONSTRAINT ex_version_vigencia EXCLUDE USING gist (tipo_ayudantia WITH =, daterange(vigente_desde, vigente_hasta, '[)') WITH &&) WHERE (estado <> 'BORRADOR') DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE normativa.requisito (
  id_requisito integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_version   integer NOT NULL,
  literal      varchar(5) NOT NULL,
  descripcion  varchar(400) NOT NULL,
  articulo     varchar(30) NOT NULL,
  obligatorio  boolean DEFAULT true NOT NULL,
  condicion    varchar(20) DEFAULT 'SIEMPRE' NOT NULL,
  responsable  varchar(15),
  CONSTRAINT pk_requisito PRIMARY KEY (id_requisito),
  CONSTRAINT uq_requisito_literal UNIQUE (id_version, literal),
  CONSTRAINT ck_requisito_condicion CHECK (condicion IN ('SIEMPRE', 'PRACTICA_LABORAL')),
  CONSTRAINT ck_requisito_responsable CHECK (responsable IN ('COORDINADOR', 'DOCENTE'))
);

CREATE TABLE normativa.tipo_documento (
  id_tipo_documento integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_version        integer NOT NULL,
  nombre            varchar(120) NOT NULL,
  tamano_max_kb     integer DEFAULT 5120 NOT NULL,
  obligatorio       boolean DEFAULT true NOT NULL,
  orden             smallint DEFAULT 1 NOT NULL,
  CONSTRAINT pk_tipo_documento PRIMARY KEY (id_tipo_documento),
  CONSTRAINT uq_tipo_documento_nombre UNIQUE (id_version, nombre),
  CONSTRAINT ck_tipo_documento_tamano_max_kb CHECK (tamano_max_kb>0)
);

CREATE TABLE normativa.formato_documento (
  id_tipo_documento integer NOT NULL,
  formato           varchar(10) NOT NULL,
  CONSTRAINT pk_formato_documento PRIMARY KEY (id_tipo_documento, formato),
  CONSTRAINT ck_formato_documento_formato CHECK (formato=upper(formato))
);

CREATE TABLE normativa.requisito_documento (
  id_requisito      integer NOT NULL,
  id_tipo_documento integer NOT NULL,
  CONSTRAINT pk_requisito_documento PRIMARY KEY (id_requisito, id_tipo_documento)
);

CREATE TABLE normativa.componente_evaluacion (
  id_componente     integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_version        integer NOT NULL,
  nombre            varchar(60) NOT NULL,
  puntaje_maximo    numeric(5,2) NOT NULL,
  modo_calificacion varchar(10) NOT NULL,
  orden             smallint NOT NULL,
  CONSTRAINT pk_componente_evaluacion PRIMARY KEY (id_componente),
  CONSTRAINT uq_componente_nombre UNIQUE (id_version, nombre),
  CONSTRAINT uq_componente_version UNIQUE (id_componente, id_version),
  CONSTRAINT ck_componente_evaluacion_puntaje_maximo CHECK (puntaje_maximo>0),
  CONSTRAINT ck_componente_evaluacion_modo_calificacion CHECK (modo_calificacion IN ('UNICA', 'PROMEDIO'))
);

CREATE TABLE normativa.rubro (
  id_rubro          integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_componente     integer NOT NULL,
  literal           varchar(5) NOT NULL,
  nombre            varchar(200) NOT NULL,
  tipo_calculo      varchar(20) NOT NULL,
  puntaje_maximo    numeric(5,2) NOT NULL,
  puntos_por_unidad numeric(5,2),
  ventana_meses     smallint,
  CONSTRAINT pk_rubro PRIMARY KEY (id_rubro),
  CONSTRAINT uq_rubro_literal UNIQUE (id_componente, literal),
  CONSTRAINT ck_rubro_tipo_calculo CHECK (tipo_calculo IN ('RANGO', 'RANGO_ACUMULADO', 'POR_UNIDAD', 'DIRECTO')),
  CONSTRAINT ck_rubro_puntaje_maximo CHECK (puntaje_maximo>0),
  CONSTRAINT ck_rubro_puntos_por_unidad CHECK (puntos_por_unidad>0),
  CONSTRAINT ck_rubro_ventana_meses CHECK (ventana_meses>0),
  CONSTRAINT ck_rubro_unidad CHECK ((tipo_calculo = 'POR_UNIDAD') = (puntos_por_unidad IS NOT NULL))
);

CREATE TABLE normativa.rango_rubro (
  id_rango integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_rubro integer NOT NULL,
  desde    numeric(5,2) NOT NULL,
  hasta    numeric(5,2) NOT NULL,
  puntos   numeric(5,2) NOT NULL,
  CONSTRAINT pk_rango_rubro PRIMARY KEY (id_rango),
  CONSTRAINT ck_rango_rubro_puntos CHECK (puntos>=0),
  CONSTRAINT ck_rango_limites CHECK (hasta >= desde),
  CONSTRAINT ex_rango_rubro EXCLUDE USING gist (id_rubro WITH =, numrange(desde, hasta, '[]') WITH &&)
);

CREATE TABLE normativa.criterio_desempate (
  id_criterio   integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_version    integer NOT NULL,
  orden         smallint NOT NULL,
  descripcion   varchar(200) NOT NULL,
  id_componente integer,
  CONSTRAINT pk_criterio_desempate PRIMARY KEY (id_criterio),
  CONSTRAINT uq_criterio_orden UNIQUE (id_version, orden),
  CONSTRAINT ck_criterio_desempate_orden CHECK (orden>0)
);

CREATE TABLE normativa.modalidad (
  id_modalidad     integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_version       integer NOT NULL,
  nombre           varchar(60) NOT NULL,
  horas_min        numeric(4,1) DEFAULT 0 NOT NULL,
  horas_max        numeric(4,1) NOT NULL,
  practica_laboral boolean DEFAULT false NOT NULL,
  CONSTRAINT pk_modalidad PRIMARY KEY (id_modalidad),
  CONSTRAINT uq_modalidad_nombre UNIQUE (id_version, nombre),
  CONSTRAINT ck_modalidad_horas_min CHECK (horas_min>=0),
  CONSTRAINT ck_modalidad_horas_max CHECK (horas_max>0),
  CONSTRAINT ck_modalidad_horas CHECK (horas_max >= horas_min)
);

CREATE TABLE normativa.cargo_comision (
  id_cargo    integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_version  integer NOT NULL,
  nombre      varchar(40) NOT NULL,
  descripcion varchar(200) NOT NULL,
  cantidad    smallint DEFAULT 1 NOT NULL,
  CONSTRAINT pk_cargo_comision PRIMARY KEY (id_cargo),
  CONSTRAINT uq_cargo_nombre UNIQUE (id_version, nombre),
  CONSTRAINT ck_cargo_comision_cantidad CHECK (cantidad>0)
);

CREATE TABLE normativa.causal_terminacion (
  id_causal   integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_version  integer NOT NULL,
  tipo        varchar(12) NOT NULL,
  descripcion varchar(200) NOT NULL,
  articulo    varchar(30),
  CONSTRAINT pk_causal_terminacion PRIMARY KEY (id_causal),
  CONSTRAINT uq_causal_descripcion UNIQUE (id_version, descripcion),
  CONSTRAINT ck_causal_terminacion_tipo CHECK (tipo IN ('PERDIDA', 'FINALIZACION'))
);

CREATE TABLE normativa.dia_no_laborable (
  id_dia       integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  fecha_inicio date NOT NULL,
  fecha_fin    date NOT NULL,
  tipo         varchar(12) NOT NULL,
  descripcion  varchar(150) NOT NULL,
  CONSTRAINT pk_dia_no_laborable PRIMARY KEY (id_dia),
  CONSTRAINT ck_dia_no_laborable_tipo CHECK (tipo IN ('FERIADO', 'SUSPENSION')),
  CONSTRAINT ck_dia_fechas CHECK (fecha_fin >= fecha_inicio),
  CONSTRAINT ex_dia_no_laborable EXCLUDE USING gist (tipo WITH =, daterange(fecha_inicio, fecha_fin, '[]') WITH &&)
);

CREATE TABLE normativa.plantilla_documento (
  id_plantilla   integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  tipo           varchar(20) NOT NULL,
  numero_version smallint NOT NULL,
  contenido      text NOT NULL,
  vigente        boolean DEFAULT false NOT NULL,
  CONSTRAINT pk_plantilla_documento PRIMARY KEY (id_plantilla),
  CONSTRAINT uq_plantilla_version UNIQUE (tipo, numero_version),
  CONSTRAINT ck_plantilla_documento_tipo CHECK (tipo IN ('ACTA', 'CERTIFICADO', 'REPORTE_HORAS', 'REPORTE_RESULTADOS', 'AVISO')),
  CONSTRAINT ck_plantilla_documento_numero_version CHECK (numero_version>0),
  CONSTRAINT ex_plantilla_vigente EXCLUDE USING btree (tipo WITH =) WHERE (vigente) DEFERRABLE INITIALLY DEFERRED
);

-- ===== Convocatoria y concurso =====

CREATE TABLE seleccion.convocatoria (
  id_convocatoria          integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_periodo               integer NOT NULL,
  id_carrera               integer NOT NULL,
  id_version               integer NOT NULL,
  nombre                   varchar(150) NOT NULL,
  tipo                     varchar(15) DEFAULT 'ORDINARIA' NOT NULL,
  estado                   varchar(25) DEFAULT 'BORRADOR' NOT NULL,
  inscripcion_desde        date,
  inscripcion_hasta        date,
  oposicion_prevista       date,
  id_archivo_bases         integer,
  publicada_en             timestamptz,
  id_resolucion_resultados integer,
  revision                 integer DEFAULT 0 NOT NULL,
  CONSTRAINT pk_convocatoria PRIMARY KEY (id_convocatoria),
  CONSTRAINT uq_convocatoria_nombre UNIQUE (id_carrera, nombre),
  CONSTRAINT ck_convocatoria_tipo CHECK (tipo IN ('ORDINARIA', 'EXTRAORDINARIA')),
  CONSTRAINT ck_convocatoria_estado CHECK (estado IN ('BORRADOR', 'PUBLICADA', 'RESULTADOS_PUBLICADOS')),
  CONSTRAINT ck_convocatoria_inscripcion CHECK (inscripcion_hasta >= inscripcion_desde),
  CONSTRAINT ck_convocatoria_oposicion CHECK (oposicion_prevista > inscripcion_hasta),
  CONSTRAINT ck_convocatoria_publicada CHECK (estado = 'BORRADOR' OR num_nulls(inscripcion_desde, inscripcion_hasta, oposicion_prevista, id_archivo_bases, publicada_en) = 0),
  CONSTRAINT ck_convocatoria_resultados CHECK (estado <> 'RESULTADOS_PUBLICADOS' OR id_resolucion_resultados IS NOT NULL)
);

CREATE TABLE seleccion.actividad_calendario (
  id_actividad_calendario integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_convocatoria         integer NOT NULL,
  nombre                  varchar(120) NOT NULL,
  fecha                   date NOT NULL,
  CONSTRAINT pk_actividad_calendario PRIMARY KEY (id_actividad_calendario),
  CONSTRAINT uq_actividad_calendario UNIQUE (id_convocatoria, fecha, nombre)
);

CREATE TABLE seleccion.oferta (
  id_oferta              integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_convocatoria        integer NOT NULL,
  id_asignatura          integer NOT NULL,
  id_modalidad           integer NOT NULL,
  horas_semanales        numeric(4,1) NOT NULL,
  cupos                  smallint DEFAULT 1 NOT NULL,
  estado                 varchar(12) DEFAULT 'ACTIVA' NOT NULL,
  consolidada_en         timestamptz,
  id_consolidada_por     integer,
  id_modificacion_retiro integer,
  CONSTRAINT pk_oferta PRIMARY KEY (id_oferta),
  CONSTRAINT uq_oferta_asignatura UNIQUE (id_convocatoria, id_asignatura),
  CONSTRAINT ck_oferta_horas_semanales CHECK (horas_semanales>0),
  CONSTRAINT ck_oferta_cupos CHECK (cupos>0),
  CONSTRAINT ck_oferta_estado CHECK (estado IN ('ACTIVA', 'RETIRADA', 'CONSOLIDADA', 'DESIERTA')),
  CONSTRAINT ck_oferta_retiro CHECK ((estado = 'RETIRADA') = (id_modificacion_retiro IS NOT NULL)),
  CONSTRAINT ck_oferta_cierre CHECK ((estado IN ('CONSOLIDADA','DESIERTA')) = (consolidada_en IS NOT NULL) AND (consolidada_en IS NULL) = (id_consolidada_por IS NULL))
);

CREATE TABLE seleccion.modificacion_convocatoria (
  id_modificacion integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_convocatoria integer NOT NULL,
  tipo            varchar(12) NOT NULL,
  motivo          varchar(500) NOT NULL,
  valor_anterior  varchar(500),
  valor_nuevo     varchar(500),
  id_autor        integer NOT NULL,
  registrada_en   timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_modificacion_convocatoria PRIMARY KEY (id_modificacion),
  CONSTRAINT uq_modificacion_convocatoria UNIQUE (id_modificacion, id_convocatoria),
  CONSTRAINT ck_modificacion_convocatoria_tipo CHECK (tipo IN ('PRORROGA', 'CORRECCION', 'RETIRO', 'ANULACION')),
  CONSTRAINT ck_modificacion_convocatoria_motivo_texto CHECK (btrim(motivo) <> '')
);

CREATE TABLE seleccion.postulacion (
  id_postulacion          integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_oferta               integer NOT NULL,
  id_estudiante           integer NOT NULL,
  id_carrera              integer NOT NULL,
  semestre                smallint NOT NULL,
  porcentaje_malla        numeric(5,2) NOT NULL,
  calificacion_asignatura numeric(4,2) NOT NULL,
  horas_disponibles       numeric(4,1) NOT NULL,
  practica_laboral        boolean DEFAULT false NOT NULL,
  estado                  varchar(15) DEFAULT 'ENVIADA' NOT NULL,
  motivo_estado           varchar(500),
  enviada_en              timestamptz DEFAULT now() NOT NULL,
  revision                integer DEFAULT 0 NOT NULL,
  CONSTRAINT pk_postulacion PRIMARY KEY (id_postulacion),
  CONSTRAINT ck_postulacion_semestre CHECK (semestre BETWEEN 1 AND 12),
  CONSTRAINT ck_postulacion_porcentaje_malla CHECK (porcentaje_malla BETWEEN 0 AND 100),
  CONSTRAINT ck_postulacion_calificacion_asignatura CHECK (calificacion_asignatura BETWEEN 0 AND 10),
  CONSTRAINT ck_postulacion_horas_disponibles CHECK (horas_disponibles>0),
  CONSTRAINT ck_postulacion_estado CHECK (estado IN ('ENVIADA', 'ADMITIDA', 'NO_ADMITIDA', 'DESISTIDA', 'ANULADA', 'CALIFICADA', 'NO_SE_PRESENTO', 'GANADORA', 'NO_GANADORA', 'DESIERTA'))
);

CREATE TABLE seleccion.documento_postulacion (
  id_documento      integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_postulacion    integer NOT NULL,
  id_tipo_documento integer NOT NULL,
  id_archivo        integer NOT NULL,
  vigente           boolean DEFAULT true NOT NULL,
  estado            varchar(10) DEFAULT 'PENDIENTE' NOT NULL,
  observacion       varchar(500),
  id_revisor        integer,
  revisado_en       timestamptz,
  CONSTRAINT pk_documento_postulacion PRIMARY KEY (id_documento),
  CONSTRAINT uq_documento_archivo UNIQUE (id_archivo),
  CONSTRAINT ck_documento_postulacion_estado CHECK (estado IN ('PENDIENTE', 'APROBADO', 'OBSERVADO')),
  CONSTRAINT ck_documento_postulacion_observacion_texto CHECK (btrim(observacion) <> ''),
  CONSTRAINT ck_documento_revision CHECK ((estado = 'PENDIENTE') = (revisado_en IS NULL) AND (revisado_en IS NULL) = (id_revisor IS NULL)),
  CONSTRAINT ck_documento_observacion CHECK (estado <> 'OBSERVADO' OR observacion IS NOT NULL),
  CONSTRAINT ex_documento_vigente EXCLUDE USING btree (id_postulacion WITH =, id_tipo_documento WITH =) WHERE (vigente) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE seleccion.aval_docente (
  id_postulacion integer NOT NULL,
  id_docente     integer NOT NULL,
  favorable      boolean NOT NULL,
  observacion    varchar(500),
  registrado_en  timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_aval_docente PRIMARY KEY (id_postulacion)
);

CREATE TABLE seleccion.verificacion_requisito (
  id_postulacion integer NOT NULL,
  id_requisito   integer NOT NULL,
  resultado      varchar(10) NOT NULL,
  observacion    varchar(500),
  id_documento   integer,
  id_verificador integer NOT NULL,
  verificado_en  timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_verificacion_requisito PRIMARY KEY (id_postulacion, id_requisito),
  CONSTRAINT ck_verificacion_requisito_resultado CHECK (resultado IN ('CUMPLE', 'NO_CUMPLE', 'NO_APLICA'))
);

CREATE TABLE seleccion.comision (
  id_convocatoria integer NOT NULL,
  id_resolucion   integer NOT NULL,
  conformada_en   timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_comision PRIMARY KEY (id_convocatoria)
);

CREATE TABLE seleccion.integrante_comision (
  id_integrante       integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_convocatoria     integer NOT NULL,
  id_usuario          integer NOT NULL,
  id_cargo            integer NOT NULL,
  desde               timestamptz DEFAULT now() NOT NULL,
  hasta               timestamptz,
  id_reemplaza_a      integer,
  motivo_reemplazo    varchar(300),
  documento_reemplazo varchar(100),
  CONSTRAINT pk_integrante_comision PRIMARY KEY (id_integrante),
  CONSTRAINT uq_integrante_convocatoria UNIQUE (id_integrante, id_convocatoria),
  CONSTRAINT uq_integrante_reemplazo UNIQUE (id_reemplaza_a),
  CONSTRAINT ck_integrante_comision_motivo_reemplazo_texto CHECK (btrim(motivo_reemplazo) <> ''),
  CONSTRAINT ck_integrante_comision_documento_reemplazo_texto CHECK (btrim(documento_reemplazo) <> ''),
  CONSTRAINT ck_integrante_reemplazo CHECK ((hasta IS NULL) = (motivo_reemplazo IS NULL) AND (hasta IS NULL) = (documento_reemplazo IS NULL)),
  CONSTRAINT ck_integrante_fechas CHECK (hasta IS NULL OR hasta >= desde)
);

CREATE TABLE seleccion.oposicion (
  id_postulacion    integer NOT NULL,
  tema              varchar(300) NOT NULL,
  fecha_hora        timestamptz NOT NULL,
  lugar             varchar(150) NOT NULL,
  citado_en         timestamptz DEFAULT now() NOT NULL,
  id_registrado_por integer NOT NULL,
  CONSTRAINT pk_oposicion PRIMARY KEY (id_postulacion),
  CONSTRAINT ck_oposicion_tema_texto CHECK (btrim(tema) <> ''),
  CONSTRAINT ck_oposicion_lugar_texto CHECK (btrim(lugar) <> ''),
  CONSTRAINT ck_oposicion_fecha CHECK (fecha_hora > citado_en)
);

CREATE TABLE seleccion.calificacion (
  id_calificacion integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_postulacion  integer NOT NULL,
  id_rubro        integer NOT NULL,
  id_integrante   integer NOT NULL,
  puntos          numeric(5,2) NOT NULL,
  registrada_en   timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_calificacion PRIMARY KEY (id_calificacion),
  CONSTRAINT uq_calificacion UNIQUE (id_postulacion, id_rubro, id_integrante),
  CONSTRAINT ck_calificacion_puntos CHECK (puntos>=0)
);

CREATE TABLE seleccion.dato_calificacion (
  id_calificacion integer NOT NULL,
  orden           smallint NOT NULL,
  descripcion     varchar(120) NOT NULL,
  valor           numeric(6,2) NOT NULL,
  id_documento    integer,
  CONSTRAINT pk_dato_calificacion PRIMARY KEY (id_calificacion, orden),
  CONSTRAINT ck_dato_calificacion_orden CHECK (orden>0),
  CONSTRAINT ck_dato_calificacion_valor CHECK (valor>=0)
);

CREATE TABLE seleccion.resultado (
  id_postulacion integer NOT NULL,
  puntaje_total  numeric(5,2) NOT NULL,
  posicion       smallint NOT NULL,
  id_criterio    integer,
  CONSTRAINT pk_resultado PRIMARY KEY (id_postulacion),
  CONSTRAINT ck_resultado_puntaje_total CHECK (puntaje_total>=0),
  CONSTRAINT ck_resultado_posicion CHECK (posicion>0)
);

CREATE TABLE seleccion.correccion (
  id_correccion  integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_postulacion integer NOT NULL,
  objeto         varchar(15) NOT NULL,
  detalle        varchar(200) NOT NULL,
  valor_anterior varchar(200) NOT NULL,
  valor_nuevo    varchar(200) NOT NULL,
  motivo         varchar(500) NOT NULL,
  id_resolucion  integer,
  id_autor       integer NOT NULL,
  corregida_en   timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_correccion PRIMARY KEY (id_correccion),
  CONSTRAINT ck_correccion_objeto CHECK (objeto IN ('CALIFICACION', 'VERIFICACION', 'RESULTADO')),
  CONSTRAINT ck_correccion_motivo_texto CHECK (btrim(motivo) <> '')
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

ALTER TABLE normativa.version_normativa
  ADD CONSTRAINT fk_version_normativa_id_resolucion FOREIGN KEY (id_resolucion) REFERENCES soporte.resolucion (id_resolucion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_version_normativa_id_version_origen FOREIGN KEY (id_version_origen) REFERENCES normativa.version_normativa (id_version) ON DELETE RESTRICT;

ALTER TABLE normativa.requisito
  ADD CONSTRAINT fk_requisito_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version) ON DELETE CASCADE;

ALTER TABLE normativa.tipo_documento
  ADD CONSTRAINT fk_tipo_documento_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version) ON DELETE CASCADE;

ALTER TABLE normativa.formato_documento
  ADD CONSTRAINT fk_formato_documento_id_tipo_documento FOREIGN KEY (id_tipo_documento) REFERENCES normativa.tipo_documento (id_tipo_documento) ON DELETE CASCADE;

ALTER TABLE normativa.requisito_documento
  ADD CONSTRAINT fk_requisito_documento_id_requisito FOREIGN KEY (id_requisito) REFERENCES normativa.requisito (id_requisito) ON DELETE CASCADE,
  ADD CONSTRAINT fk_requisito_documento_id_tipo_documento FOREIGN KEY (id_tipo_documento) REFERENCES normativa.tipo_documento (id_tipo_documento) ON DELETE CASCADE;

ALTER TABLE normativa.componente_evaluacion
  ADD CONSTRAINT fk_componente_evaluacion_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version) ON DELETE CASCADE;

ALTER TABLE normativa.rubro
  ADD CONSTRAINT fk_rubro_id_componente FOREIGN KEY (id_componente) REFERENCES normativa.componente_evaluacion (id_componente) ON DELETE CASCADE;

ALTER TABLE normativa.rango_rubro
  ADD CONSTRAINT fk_rango_rubro_id_rubro FOREIGN KEY (id_rubro) REFERENCES normativa.rubro (id_rubro) ON DELETE CASCADE;

ALTER TABLE normativa.criterio_desempate
  ADD CONSTRAINT fk_criterio_desempate_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version) ON DELETE CASCADE,
  ADD CONSTRAINT fk_criterio_componente FOREIGN KEY (id_componente, id_version) REFERENCES normativa.componente_evaluacion (id_componente, id_version) ON DELETE CASCADE;

ALTER TABLE normativa.modalidad
  ADD CONSTRAINT fk_modalidad_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version) ON DELETE CASCADE;

ALTER TABLE normativa.cargo_comision
  ADD CONSTRAINT fk_cargo_comision_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version) ON DELETE CASCADE;

ALTER TABLE normativa.causal_terminacion
  ADD CONSTRAINT fk_causal_terminacion_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version) ON DELETE CASCADE;

ALTER TABLE seleccion.convocatoria
  ADD CONSTRAINT fk_convocatoria_id_periodo FOREIGN KEY (id_periodo) REFERENCES academico.periodo_academico (id_periodo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_convocatoria_id_carrera FOREIGN KEY (id_carrera) REFERENCES academico.carrera (id_carrera) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_convocatoria_id_version FOREIGN KEY (id_version) REFERENCES normativa.version_normativa (id_version) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_convocatoria_id_archivo_bases FOREIGN KEY (id_archivo_bases) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_convocatoria_id_resolucion_resultados FOREIGN KEY (id_resolucion_resultados) REFERENCES soporte.resolucion (id_resolucion) ON DELETE RESTRICT;

ALTER TABLE seleccion.actividad_calendario
  ADD CONSTRAINT fk_actividad_calendario_id_convocatoria FOREIGN KEY (id_convocatoria) REFERENCES seleccion.convocatoria (id_convocatoria) ON DELETE CASCADE;

ALTER TABLE seleccion.oferta
  ADD CONSTRAINT fk_oferta_id_convocatoria FOREIGN KEY (id_convocatoria) REFERENCES seleccion.convocatoria (id_convocatoria) ON DELETE CASCADE,
  ADD CONSTRAINT fk_oferta_id_asignatura FOREIGN KEY (id_asignatura) REFERENCES academico.asignatura (id_asignatura) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_oferta_id_modalidad FOREIGN KEY (id_modalidad) REFERENCES normativa.modalidad (id_modalidad) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_oferta_id_consolidada_por FOREIGN KEY (id_consolidada_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_oferta_retiro FOREIGN KEY (id_modificacion_retiro, id_convocatoria) REFERENCES seleccion.modificacion_convocatoria (id_modificacion, id_convocatoria) ON DELETE RESTRICT;

ALTER TABLE seleccion.modificacion_convocatoria
  ADD CONSTRAINT fk_modificacion_convocatoria_id_convocatoria FOREIGN KEY (id_convocatoria) REFERENCES seleccion.convocatoria (id_convocatoria) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_modificacion_convocatoria_id_autor FOREIGN KEY (id_autor) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE seleccion.postulacion
  ADD CONSTRAINT fk_postulacion_id_oferta FOREIGN KEY (id_oferta) REFERENCES seleccion.oferta (id_oferta) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_postulacion_id_estudiante FOREIGN KEY (id_estudiante) REFERENCES academico.estudiante (id_estudiante) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_postulacion_id_carrera FOREIGN KEY (id_carrera) REFERENCES academico.carrera (id_carrera) ON DELETE RESTRICT;

ALTER TABLE seleccion.documento_postulacion
  ADD CONSTRAINT fk_documento_postulacion_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_documento_postulacion_id_tipo_documento FOREIGN KEY (id_tipo_documento) REFERENCES normativa.tipo_documento (id_tipo_documento) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_documento_postulacion_id_archivo FOREIGN KEY (id_archivo) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_documento_postulacion_id_revisor FOREIGN KEY (id_revisor) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE seleccion.aval_docente
  ADD CONSTRAINT fk_aval_docente_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_aval_docente_id_docente FOREIGN KEY (id_docente) REFERENCES academico.docente (id_docente) ON DELETE RESTRICT;

ALTER TABLE seleccion.verificacion_requisito
  ADD CONSTRAINT fk_verificacion_requisito_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_verificacion_requisito_id_requisito FOREIGN KEY (id_requisito) REFERENCES normativa.requisito (id_requisito) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_verificacion_requisito_id_documento FOREIGN KEY (id_documento) REFERENCES seleccion.documento_postulacion (id_documento) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_verificacion_requisito_id_verificador FOREIGN KEY (id_verificador) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE seleccion.comision
  ADD CONSTRAINT fk_comision_id_convocatoria FOREIGN KEY (id_convocatoria) REFERENCES seleccion.convocatoria (id_convocatoria) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_comision_id_resolucion FOREIGN KEY (id_resolucion) REFERENCES soporte.resolucion (id_resolucion) ON DELETE RESTRICT;

ALTER TABLE seleccion.integrante_comision
  ADD CONSTRAINT fk_integrante_comision_id_convocatoria FOREIGN KEY (id_convocatoria) REFERENCES seleccion.comision (id_convocatoria) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_integrante_comision_id_usuario FOREIGN KEY (id_usuario) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_integrante_comision_id_cargo FOREIGN KEY (id_cargo) REFERENCES normativa.cargo_comision (id_cargo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_integrante_reemplaza FOREIGN KEY (id_reemplaza_a, id_convocatoria) REFERENCES seleccion.integrante_comision (id_integrante, id_convocatoria) ON DELETE RESTRICT;

ALTER TABLE seleccion.oposicion
  ADD CONSTRAINT fk_oposicion_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_oposicion_id_registrado_por FOREIGN KEY (id_registrado_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE seleccion.calificacion
  ADD CONSTRAINT fk_calificacion_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_calificacion_id_rubro FOREIGN KEY (id_rubro) REFERENCES normativa.rubro (id_rubro) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_calificacion_id_integrante FOREIGN KEY (id_integrante) REFERENCES seleccion.integrante_comision (id_integrante) ON DELETE RESTRICT;

ALTER TABLE seleccion.dato_calificacion
  ADD CONSTRAINT fk_dato_calificacion_id_calificacion FOREIGN KEY (id_calificacion) REFERENCES seleccion.calificacion (id_calificacion) ON DELETE CASCADE,
  ADD CONSTRAINT fk_dato_calificacion_id_documento FOREIGN KEY (id_documento) REFERENCES seleccion.documento_postulacion (id_documento) ON DELETE RESTRICT;

ALTER TABLE seleccion.resultado
  ADD CONSTRAINT fk_resultado_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_resultado_id_criterio FOREIGN KEY (id_criterio) REFERENCES normativa.criterio_desempate (id_criterio) ON DELETE RESTRICT;

ALTER TABLE seleccion.correccion
  ADD CONSTRAINT fk_correccion_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_correccion_id_resolucion FOREIGN KEY (id_resolucion) REFERENCES soporte.resolucion (id_resolucion) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_correccion_id_autor FOREIGN KEY (id_autor) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE soporte.archivo
  ADD CONSTRAINT fk_archivo_id_subido_por FOREIGN KEY (id_subido_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE soporte.resolucion
  ADD CONSTRAINT fk_resolucion_id_archivo FOREIGN KEY (id_archivo) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_resolucion_id_unidad FOREIGN KEY (id_unidad) REFERENCES academico.unidad_academica (id_unidad) ON DELETE RESTRICT;

ALTER TABLE soporte.auditoria
  ADD CONSTRAINT fk_auditoria_id_usuario FOREIGN KEY (id_usuario) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

-- ===== Índices =====

CREATE INDEX ix_usuario_rol_usuario ON seguridad.usuario_rol (id_usuario);
CREATE INDEX ix_asignatura_carrera ON academico.asignatura (id_carrera);
CREATE INDEX ix_responsable_asignatura ON academico.responsable_asignatura (id_asignatura, id_periodo);
CREATE INDEX ix_oferta_asignatura ON seleccion.oferta (id_asignatura);
CREATE INDEX ix_modificacion_convocatoria ON seleccion.modificacion_convocatoria (id_convocatoria);
CREATE UNIQUE INDEX uq_postulacion_activa ON seleccion.postulacion (id_oferta, id_estudiante) WHERE estado NOT IN ('DESISTIDA','ANULADA');
CREATE INDEX ix_postulacion_oferta ON seleccion.postulacion (id_oferta, estado);
CREATE INDEX ix_postulacion_estudiante ON seleccion.postulacion (id_estudiante, enviada_en);
CREATE INDEX ix_documento_postulacion ON seleccion.documento_postulacion (id_postulacion);
CREATE UNIQUE INDEX uq_integrante_activo ON seleccion.integrante_comision (id_convocatoria, id_usuario) WHERE hasta IS NULL;
CREATE INDEX ix_integrante_usuario ON seleccion.integrante_comision (id_usuario) WHERE hasta IS NULL;
CREATE INDEX ix_calificacion_integrante ON seleccion.calificacion (id_integrante);
CREATE INDEX ix_correccion_postulacion ON seleccion.correccion (id_postulacion);
CREATE INDEX ix_evento_pendiente ON soporte.evento (id_evento) WHERE procesado_en IS NULL;
CREATE INDEX ix_auditoria_registro ON soporte.auditoria (tabla, id_registro);
CREATE INDEX ix_auditoria_usuario ON soporte.auditoria (id_usuario, ocurrido_en DESC);

-- ===== Reglas que dependen de más de una tabla =====
-- Los errores usan el código 23514 y empiezan con el identificador de la regla o del requisito.

-- ===== Configuración normativa =====

-- Errores en los puntajes, los responsables y la composición de una versión
CREATE FUNCTION normativa.fn_errores_modelo(p_version integer) RETURNS SETOF text LANGUAGE sql STABLE AS $$
  SELECT 'El requisito ' || literal || ' no tiene responsable'
    FROM normativa.requisito WHERE id_version = p_version AND responsable IS NULL
  UNION ALL
  SELECT 'Los rubros de ' || c.nombre || ' suman ' || sum(r.puntaje_maximo) || ' y su máximo es ' || c.puntaje_maximo
    FROM normativa.componente_evaluacion c JOIN normativa.rubro r USING (id_componente)
   WHERE c.id_version = p_version GROUP BY c.id_componente HAVING sum(r.puntaje_maximo) > c.puntaje_maximo
  UNION ALL
  SELECT 'El componente ' || c.nombre || ' no tiene rubros'
    FROM normativa.componente_evaluacion c
   WHERE c.id_version = p_version AND NOT EXISTS (SELECT 1 FROM normativa.rubro r WHERE r.id_componente = c.id_componente)
  UNION ALL
  SELECT 'El rubro ' || r.nombre || ' no tiene tabla de rangos'
    FROM normativa.componente_evaluacion c JOIN normativa.rubro r USING (id_componente)
   WHERE c.id_version = p_version AND r.tipo_calculo IN ('RANGO', 'RANGO_ACUMULADO')
     AND NOT EXISTS (SELECT 1 FROM normativa.rango_rubro g WHERE g.id_rubro = r.id_rubro)
  UNION ALL
  SELECT 'El puntaje mínimo supera el puntaje total'
    FROM normativa.version_normativa v
   WHERE v.id_version = p_version
     AND v.puntaje_minimo > (SELECT coalesce(sum(puntaje_maximo), 0) FROM normativa.componente_evaluacion WHERE id_version = p_version)
  UNION ALL
  SELECT 'El quórum supera el número de integrantes de la comisión'
    FROM normativa.version_normativa v
   WHERE v.id_version = p_version
     AND v.quorum_comision > (SELECT coalesce(sum(cantidad), 0) FROM normativa.cargo_comision WHERE id_version = p_version)
  UNION ALL
  SELECT 'No hay modalidades definidas'
   WHERE NOT EXISTS (SELECT 1 FROM normativa.modalidad WHERE id_version = p_version)
$$;

-- Errores que impiden activar una versión: los anteriores y los elementos que faltan (RN-26)
CREATE FUNCTION normativa.fn_errores_version(p_version integer) RETURNS SETOF text LANGUAGE sql STABLE AS $$
  SELECT * FROM normativa.fn_errores_modelo(p_version)
  UNION ALL SELECT 'No hay componentes de evaluación' WHERE NOT EXISTS (SELECT 1 FROM normativa.componente_evaluacion WHERE id_version = p_version)
  UNION ALL SELECT 'No hay requisitos de postulación'  WHERE NOT EXISTS (SELECT 1 FROM normativa.requisito WHERE id_version = p_version)
  UNION ALL SELECT 'No hay documentos de postulación'  WHERE NOT EXISTS (SELECT 1 FROM normativa.tipo_documento WHERE id_version = p_version)
  UNION ALL SELECT 'No hay causales de tipo ' || t FROM unnest(ARRAY['PERDIDA', 'FINALIZACION']) t
   WHERE NOT EXISTS (SELECT 1 FROM normativa.causal_terminacion WHERE id_version = p_version AND tipo = t)
  UNION ALL SELECT 'El documento ' || d.nombre || ' no tiene formatos admitidos' FROM normativa.tipo_documento d
   WHERE d.id_version = p_version AND NOT EXISTS (SELECT 1 FROM normativa.formato_documento f WHERE f.id_tipo_documento = d.id_tipo_documento)
  UNION ALL SELECT DISTINCT 'La tabla del rubro ' || r.nombre || ' asigna más puntos que su máximo'
    FROM normativa.componente_evaluacion c JOIN normativa.rubro r USING (id_componente) JOIN normativa.rango_rubro g USING (id_rubro)
   WHERE c.id_version = p_version AND g.puntos > r.puntaje_maximo
$$;

-- Ciclo de vida de la versión: Borrador, Vigente, Derogada (RN-24, RN-26)
CREATE FUNCTION normativa.fn_proteger_version() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_error text;
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.estado <> 'BORRADOR' THEN
      RAISE EXCEPTION 'RN-24: solo se elimina una versión en borrador' USING ERRCODE = '23514';
    END IF;
    RETURN OLD;
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'BORRADOR' THEN
      RAISE EXCEPTION 'RN-26: una versión se registra en borrador y luego se activa' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
  END IF;
  IF (OLD.estado, NEW.estado) NOT IN (('BORRADOR','BORRADOR'), ('BORRADOR','VIGENTE'), ('VIGENTE','VIGENTE'),
                                      ('VIGENTE','DEROGADA'), ('DEROGADA','DEROGADA')) THEN
    RAISE EXCEPTION 'RF-050: no se puede pasar de % a %', OLD.estado, NEW.estado USING ERRCODE = '23514';
  END IF;
  IF OLD.estado <> 'BORRADOR'
     AND (to_jsonb(OLD) - 'estado' - 'vigente_hasta') <> (to_jsonb(NEW) - 'estado' - 'vigente_hasta') THEN
    RAISE EXCEPTION 'RN-24: una versión activada no se modifica; registre una versión nueva' USING ERRCODE = '23514';
  END IF;
  IF OLD.estado = 'BORRADOR' AND NEW.estado = 'VIGENTE' THEN
    SELECT string_agg(e, '; ') INTO v_error FROM normativa.fn_errores_version(NEW.id_version) e;
    IF v_error IS NOT NULL THEN
      RAISE EXCEPTION 'RN-26: la versión no es consistente: %', v_error USING ERRCODE = '23514';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_proteger_version BEFORE INSERT OR UPDATE OR DELETE ON normativa.version_normativa
  FOR EACH ROW EXECUTE FUNCTION normativa.fn_proteger_version();

-- Versión que rige en una fecha: una reforma puede aprobarse con anticipación (RF-009, RN-25)
CREATE FUNCTION normativa.fn_version_vigente(p_tipo text, p_fecha date DEFAULT soporte.fn_fecha_local()) RETURNS integer LANGUAGE sql STABLE AS $$
  SELECT id_version FROM normativa.version_normativa
   WHERE tipo_ayudantia = p_tipo AND estado <> 'BORRADOR' AND daterange(vigente_desde, vigente_hasta, '[)') @> p_fecha
$$;
COMMENT ON FUNCTION normativa.fn_version_vigente(text, date) IS 'Versión que rige en una fecha (RF-009, RN-25).';

-- Versión a la que pertenece un elemento normativo
CREATE FUNCTION normativa.fn_version_de(p_tabla text, p_id integer) RETURNS integer LANGUAGE sql STABLE AS $$
  SELECT CASE p_tabla
    WHEN 'requisito'      THEN (SELECT id_version FROM normativa.requisito WHERE id_requisito = p_id)
    WHEN 'tipo_documento' THEN (SELECT id_version FROM normativa.tipo_documento WHERE id_tipo_documento = p_id)
    WHEN 'componente'     THEN (SELECT id_version FROM normativa.componente_evaluacion WHERE id_componente = p_id)
    WHEN 'rubro'          THEN (SELECT c.id_version FROM normativa.rubro r JOIN normativa.componente_evaluacion c USING (id_componente) WHERE r.id_rubro = p_id)
    WHEN 'criterio'       THEN (SELECT id_version FROM normativa.criterio_desempate WHERE id_criterio = p_id)
    WHEN 'modalidad'      THEN (SELECT id_version FROM normativa.modalidad WHERE id_modalidad = p_id)
    WHEN 'cargo'          THEN (SELECT id_version FROM normativa.cargo_comision WHERE id_cargo = p_id)
    WHEN 'causal'         THEN (SELECT id_version FROM normativa.causal_terminacion WHERE id_causal = p_id)
  END
$$;

-- El contenido de una versión solo cambia mientras está en borrador (RN-24)
CREATE FUNCTION normativa.fn_proteger_contenido() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_fila jsonb; v_version integer; v_estado text;
BEGIN
  FOREACH v_fila IN ARRAY CASE TG_OP WHEN 'INSERT' THEN ARRAY[to_jsonb(NEW)] WHEN 'DELETE' THEN ARRAY[to_jsonb(OLD)]
                          ELSE ARRAY[to_jsonb(OLD), to_jsonb(NEW)] END LOOP
    v_version := CASE
      WHEN v_fila ? 'id_version'        THEN (v_fila->>'id_version')::integer
      WHEN v_fila ? 'id_componente'     THEN normativa.fn_version_de('componente', (v_fila->>'id_componente')::integer)
      WHEN v_fila ? 'id_rubro'          THEN normativa.fn_version_de('rubro', (v_fila->>'id_rubro')::integer)
      WHEN v_fila ? 'id_tipo_documento' THEN normativa.fn_version_de('tipo_documento', (v_fila->>'id_tipo_documento')::integer)
    END;
    -- El bloqueo impide activar la versión mientras se modifica su contenido
    SELECT estado INTO v_estado FROM normativa.version_normativa WHERE id_version = v_version FOR SHARE;
    IF v_estado <> 'BORRADOR' THEN
      RAISE EXCEPTION 'RN-24: el contenido de una versión activada no se modifica' USING ERRCODE = '23514';
    END IF;
    IF TG_TABLE_NAME = 'requisito_documento'
       AND normativa.fn_version_de('requisito', (v_fila->>'id_requisito')::integer) IS DISTINCT FROM v_version
       AND TG_OP <> 'DELETE' THEN
      RAISE EXCEPTION 'RF-051: el requisito y el documento son de versiones distintas' USING ERRCODE = '23514';
    END IF;
  END LOOP;
  RETURN CASE TG_OP WHEN 'DELETE' THEN OLD ELSE NEW END;
END $$;
DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['requisito','tipo_documento','formato_documento','requisito_documento','componente_evaluacion','rubro',
                           'rango_rubro','criterio_desempate','modalidad','cargo_comision','causal_terminacion'] LOOP
    EXECUTE format('CREATE TRIGGER tg_proteger_contenido BEFORE INSERT OR UPDATE OR DELETE ON normativa.%I
                    FOR EACH ROW EXECUTE FUNCTION normativa.fn_proteger_contenido()', t);
  END LOOP;
END $$;

-- Versión normativa que rige una postulación
CREATE FUNCTION seleccion.fn_version_postulacion(p_postulacion integer) RETURNS integer LANGUAGE sql STABLE AS $$
  SELECT c.id_version FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta)
    JOIN seleccion.convocatoria c USING (id_convocatoria) WHERE p.id_postulacion = p_postulacion
$$;

-- Todo elemento normativo que usa un registro pertenece a la versión de su convocatoria (RN-23)
CREATE FUNCTION seleccion.fn_validar_version() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE f jsonb := to_jsonb(NEW); v_version integer; v_tipo text := TG_ARGV[0]; v_id integer;
BEGIN
  v_id := (f->>TG_ARGV[1])::integer;
  IF v_id IS NULL THEN RETURN NEW; END IF;
  v_version := CASE
    WHEN f ? 'id_convocatoria' THEN (SELECT id_version FROM seleccion.convocatoria WHERE id_convocatoria = (f->>'id_convocatoria')::integer)
    WHEN f ? 'id_postulacion'  THEN seleccion.fn_version_postulacion((f->>'id_postulacion')::integer)
    ELSE (SELECT seleccion.fn_version_postulacion(a.id_postulacion) FROM ayudantia.ayudantia a WHERE a.id_ayudantia = (f->>'id_ayudantia')::integer)
  END;
  IF normativa.fn_version_de(v_tipo, v_id) IS DISTINCT FROM v_version THEN
    RAISE EXCEPTION 'RN-23: % pertenece a otra versión normativa', TG_ARGV[1] USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_version BEFORE INSERT OR UPDATE OF id_modalidad, id_convocatoria ON seleccion.oferta
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_version('modalidad', 'id_modalidad');
CREATE TRIGGER tg_validar_version BEFORE INSERT OR UPDATE OF id_tipo_documento, id_postulacion ON seleccion.documento_postulacion
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_version('tipo_documento', 'id_tipo_documento');
CREATE TRIGGER tg_validar_version BEFORE INSERT OR UPDATE OF id_requisito, id_postulacion ON seleccion.verificacion_requisito
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_version('requisito', 'id_requisito');
CREATE TRIGGER tg_validar_version BEFORE INSERT OR UPDATE OF id_cargo, id_convocatoria ON seleccion.integrante_comision
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_version('cargo', 'id_cargo');
CREATE TRIGGER tg_validar_version BEFORE INSERT OR UPDATE OF id_criterio ON seleccion.resultado
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_version('criterio', 'id_criterio');

-- ===== Estados y registros de respaldo =====

-- Corrección registrada en esta misma transacción para el concurso de la asignatura (RN-27)
CREATE FUNCTION seleccion.fn_hay_correccion(p_oferta integer) RETURNS boolean LANGUAGE sql STABLE AS $$
  SELECT EXISTS (SELECT 1 FROM seleccion.postulacion p JOIN seleccion.correccion c USING (id_postulacion)
                  WHERE p.id_oferta = p_oferta AND c.corregida_en = now())
$$;

-- Modificación registrada en esta misma transacción para la convocatoria (RF-058)
CREATE FUNCTION seleccion.fn_hay_modificacion(p_convocatoria integer) RETURNS boolean LANGUAGE sql STABLE AS $$
  SELECT EXISTS (SELECT 1 FROM seleccion.modificacion_convocatoria WHERE id_convocatoria = p_convocatoria AND registrada_en = now())
$$;

-- Pasos permitidos entre estados. Un par con * exige una corrección registrada (RF-061)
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
  IF '*' || v_paso = ANY (TG_ARGV[1:]) THEN
    IF seleccion.fn_hay_correccion(OLD.id_oferta) THEN RETURN NEW; END IF;
    RAISE EXCEPTION 'RN-27: pasar % de % a % exige registrar la corrección', TG_TABLE_NAME, OLD.estado, NEW.estado USING ERRCODE = '23514';
  END IF;
  RAISE EXCEPTION 'Estados: % no pasa de % a %', TG_TABLE_NAME, OLD.estado, NEW.estado USING ERRCODE = '23514';
END $$;
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON seleccion.oferta FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'ACTIVA', 'ACTIVA>RETIRADA', 'ACTIVA>CONSOLIDADA', 'ACTIVA>DESIERTA', '*CONSOLIDADA>DESIERTA', '*DESIERTA>CONSOLIDADA');
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON seleccion.postulacion FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'ENVIADA', 'ENVIADA>ADMITIDA', 'ENVIADA>NO_ADMITIDA', 'ENVIADA>DESISTIDA', 'ENVIADA>ANULADA', 'NO_ADMITIDA>ANULADA',
  'ADMITIDA>CALIFICADA', 'ADMITIDA>NO_SE_PRESENTO', 'ADMITIDA>DESISTIDA', 'ADMITIDA>ANULADA', 'NO_SE_PRESENTO>ANULADA',
  'CALIFICADA>GANADORA', 'CALIFICADA>NO_GANADORA', 'CALIFICADA>DESIERTA', 'CALIFICADA>ANULADA',
  '*NO_ADMITIDA>ADMITIDA', '*ADMITIDA>NO_ADMITIDA', '*NO_SE_PRESENTO>ADMITIDA', '*CALIFICADA>ADMITIDA',
  '*GANADORA>NO_GANADORA', '*GANADORA>DESIERTA', '*NO_GANADORA>GANADORA', '*NO_GANADORA>DESIERTA', '*DESIERTA>GANADORA', '*DESIERTA>NO_GANADORA');

-- Las correcciones y las modificaciones no se alteran ni se borran (RF-058, RN-27)
CREATE FUNCTION seleccion.fn_registro_fijo() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP <> 'INSERT' THEN
    RAISE EXCEPTION '%: el registro de % no se modifica ni se borra', TG_ARGV[0], TG_TABLE_NAME USING ERRCODE = '23514';
  END IF;
  -- La fecha es la de la transacción: así se reconoce el cambio que este registro respalda
  IF TG_TABLE_NAME = 'modificacion_convocatoria' THEN
    NEW.registrada_en := now();
  ELSE
    NEW.corregida_en := now();
    IF NEW.id_resolucion IS NULL AND (SELECT c.estado FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta)
         JOIN seleccion.convocatoria c USING (id_convocatoria) WHERE p.id_postulacion = NEW.id_postulacion) = 'RESULTADOS_PUBLICADOS' THEN
      RAISE EXCEPTION 'RN-27: corregir un resultado publicado exige la resolución que lo autoriza' USING ERRCODE = '23514';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_registro_fijo BEFORE INSERT OR UPDATE OR DELETE ON seleccion.modificacion_convocatoria FOR EACH ROW EXECUTE FUNCTION seleccion.fn_registro_fijo('RF-058');
CREATE TRIGGER tg_registro_fijo BEFORE INSERT OR UPDATE OR DELETE ON seleccion.correccion FOR EACH ROW EXECUTE FUNCTION seleccion.fn_registro_fijo('RN-27');

-- ===== Convocatoria =====

-- Publicación, cambios con motivo y permanencia de la versión (RF-006 a RF-010, RF-026, RF-058, RN-23)
CREATE FUNCTION seleccion.fn_validar_convocatoria() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_faltan text;
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.estado <> 'BORRADOR' THEN
      RAISE EXCEPTION 'RF-058: una convocatoria publicada no se elimina; se modifica o se retiran sus asignaturas' USING ERRCODE = '23514';
    END IF;
    RETURN OLD;
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'BORRADOR' THEN
      RAISE EXCEPTION 'RF-009: una convocatoria se registra en borrador' USING ERRCODE = '23514';
    END IF;
    IF NOT (SELECT activo FROM academico.carrera WHERE id_carrera = NEW.id_carrera) THEN
      RAISE EXCEPTION 'RF-006: la carrera está desactivada' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
  END IF;
  IF (OLD.estado, NEW.estado) NOT IN (('BORRADOR','BORRADOR'), ('BORRADOR','PUBLICADA'), ('PUBLICADA','PUBLICADA'),
                                      ('PUBLICADA','RESULTADOS_PUBLICADOS'), ('RESULTADOS_PUBLICADOS','RESULTADOS_PUBLICADOS')) THEN
    RAISE EXCEPTION 'RF-010: no se puede pasar de % a %', OLD.estado, NEW.estado USING ERRCODE = '23514';
  END IF;
  IF (NEW.id_version, NEW.id_carrera, NEW.id_periodo) IS DISTINCT FROM (OLD.id_version, OLD.id_carrera, OLD.id_periodo)
     AND (OLD.estado <> 'BORRADOR' OR EXISTS (SELECT 1 FROM seleccion.oferta WHERE id_convocatoria = OLD.id_convocatoria)
          OR EXISTS (SELECT 1 FROM seleccion.integrante_comision WHERE id_convocatoria = OLD.id_convocatoria)) THEN
    RAISE EXCEPTION 'RN-23: la versión, la carrera y el período no cambian si ya hay ofertas, comisión o publicación' USING ERRCODE = '23514';
  END IF;
  IF OLD.estado <> 'BORRADOR' AND (to_jsonb(OLD) - '{estado,id_resolucion_resultados,revision}'::text[]) <> (to_jsonb(NEW) - '{estado,id_resolucion_resultados,revision}'::text[])
     AND NOT seleccion.fn_hay_modificacion(NEW.id_convocatoria) THEN
    RAISE EXCEPTION 'RF-058: cambiar una convocatoria publicada exige registrar el motivo' USING ERRCODE = '23514';
  END IF;
  IF OLD.estado = 'BORRADOR' AND NEW.estado = 'PUBLICADA' THEN
    IF NOT EXISTS (SELECT 1 FROM normativa.version_normativa WHERE id_version = NEW.id_version AND estado <> 'BORRADOR'
                     AND daterange(vigente_desde, vigente_hasta, '[)') @> soporte.fn_fecha_local(NEW.publicada_en)) THEN
      RAISE EXCEPTION 'RN-23: la versión normativa no rige en la fecha de publicación' USING ERRCODE = '23514';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM seleccion.oferta WHERE id_convocatoria = NEW.id_convocatoria AND estado = 'ACTIVA') THEN
      RAISE EXCEPTION 'RF-010: la convocatoria no tiene asignaturas' USING ERRCODE = '23514';
    END IF;
    SELECT string_agg(a.nombre, ', ') INTO v_faltan
      FROM seleccion.oferta o JOIN academico.asignatura a USING (id_asignatura)
     WHERE o.id_convocatoria = NEW.id_convocatoria AND o.estado = 'ACTIVA'
       AND NOT EXISTS (SELECT 1 FROM academico.responsable_asignatura r JOIN academico.docente d USING (id_docente)
                        WHERE r.id_asignatura = o.id_asignatura AND r.id_periodo = NEW.id_periodo AND d.activo);
    IF v_faltan IS NOT NULL THEN
      RAISE EXCEPTION 'RF-008: sin docente responsable activo en el período: %', v_faltan USING ERRCODE = '23514';
    END IF;
  ELSIF OLD.estado = 'PUBLICADA' AND NEW.estado = 'RESULTADOS_PUBLICADOS' THEN
    SELECT string_agg(a.nombre, ', ') INTO v_faltan FROM seleccion.oferta o JOIN academico.asignatura a USING (id_asignatura)
     WHERE o.id_convocatoria = NEW.id_convocatoria AND o.estado = 'ACTIVA';
    IF v_faltan IS NOT NULL THEN
      RAISE EXCEPTION 'RF-026: falta cerrar la calificación de: %', v_faltan USING ERRCODE = '23514';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_convocatoria BEFORE INSERT OR UPDATE OR DELETE ON seleccion.convocatoria
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_convocatoria();

-- La asignatura ofertada está activa y es de la carrera que convoca (RF-007, RNF-019)
CREATE FUNCTION seleccion.fn_validar_oferta() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v record;
BEGIN
  SELECT id_carrera, activo INTO v FROM academico.asignatura WHERE id_asignatura = NEW.id_asignatura;
  IF v.id_carrera <> (SELECT id_carrera FROM seleccion.convocatoria WHERE id_convocatoria = NEW.id_convocatoria) THEN
    RAISE EXCEPTION 'RNF-019: la asignatura no pertenece a la carrera de la convocatoria' USING ERRCODE = '23514';
  END IF;
  IF NOT v.activo THEN
    RAISE EXCEPTION 'RF-007: la asignatura está desactivada' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_oferta BEFORE INSERT OR UPDATE OF id_asignatura, id_convocatoria ON seleccion.oferta
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_oferta();

-- La oferta y el calendario de una convocatoria publicada solo cambian con una modificación registrada (RF-058)
CREATE FUNCTION seleccion.fn_proteger_publicada() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_conv integer; v_estado text;
BEGIN
  IF TG_OP = 'DELETE' THEN v_conv := OLD.id_convocatoria; ELSE v_conv := NEW.id_convocatoria; END IF;
  SELECT estado INTO v_estado FROM seleccion.convocatoria WHERE id_convocatoria = v_conv;
  IF v_estado = 'RESULTADOS_PUBLICADOS' OR (v_estado = 'PUBLICADA' AND NOT seleccion.fn_hay_modificacion(v_conv)) THEN
    RAISE EXCEPTION 'RF-058: cambiar una convocatoria publicada exige registrar el motivo antes de publicar los resultados' USING ERRCODE = '23514';
  END IF;
  RETURN CASE TG_OP WHEN 'DELETE' THEN OLD ELSE NEW END;
END $$;
CREATE TRIGGER tg_proteger_publicada BEFORE INSERT OR DELETE OR UPDATE OF id_convocatoria, id_asignatura, id_modalidad, horas_semanales, cupos
  ON seleccion.oferta FOR EACH ROW EXECUTE FUNCTION seleccion.fn_proteger_publicada();
CREATE TRIGGER tg_proteger_publicada BEFORE INSERT OR UPDATE OR DELETE ON seleccion.actividad_calendario
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_proteger_publicada();

-- ===== Postulación =====

-- Inhabilitación por pérdida de una ayudantía (RN-05)
CREATE FUNCTION seleccion.fn_inhabilitado(p_estudiante integer, p_fecha date) RETURNS boolean LANGUAGE sql STABLE AS $$
  SELECT EXISTS (SELECT 1 FROM ayudantia.terminacion t JOIN normativa.causal_terminacion k USING (id_causal)
                   JOIN normativa.version_normativa v USING (id_version) JOIN ayudantia.ayudantia a USING (id_ayudantia)
                   JOIN seleccion.postulacion p USING (id_postulacion)
                  WHERE p.id_estudiante = p_estudiante AND k.tipo = 'PERDIDA'
                    AND (v.meses_inhabilitacion IS NULL OR t.fecha + make_interval(months => v.meses_inhabilitacion) > p_fecha))
$$;
COMMENT ON FUNCTION seleccion.fn_inhabilitado(integer, date) IS 'Inhabilitación por pérdida de una ayudantía (RN-05). Único punto que debe cambiar cuando se registren antecedentes (RF-068).';

-- Motivos que impiden admitir una postulación (RF-012, RF-015, RF-016)
CREATE FUNCTION seleccion.fn_errores_admision(p_postulacion integer) RETURNS SETOF text LANGUAGE sql STABLE AS $$
  SELECT 'RF-016: el requisito ' || r.literal || ' no está verificado como cumplido'
    FROM seleccion.postulacion p JOIN normativa.requisito r ON r.id_version = seleccion.fn_version_postulacion(p.id_postulacion)
    LEFT JOIN seleccion.verificacion_requisito v ON v.id_postulacion = p.id_postulacion AND v.id_requisito = r.id_requisito
   WHERE p.id_postulacion = p_postulacion AND r.obligatorio AND (r.condicion = 'SIEMPRE' OR p.practica_laboral) AND v.resultado IS DISTINCT FROM 'CUMPLE'
  UNION ALL
  SELECT 'RF-015: no hay aval favorable del docente'
   WHERE NOT EXISTS (SELECT 1 FROM seleccion.aval_docente WHERE id_postulacion = p_postulacion AND favorable)
  UNION ALL
  SELECT 'RF-012: falta el documento ' || t.nombre FROM normativa.tipo_documento t
   WHERE t.id_version = seleccion.fn_version_postulacion(p_postulacion) AND t.obligatorio
     AND NOT EXISTS (SELECT 1 FROM seleccion.documento_postulacion d WHERE d.id_postulacion = p_postulacion AND d.id_tipo_documento = t.id_tipo_documento AND d.vigente)
$$;
COMMENT ON FUNCTION seleccion.fn_errores_admision(integer) IS 'Motivos que impiden fijar una postulación como admitida; sin filas, puede admitirse (RF-016).';

-- Plazo, inhabilitación, máximo por convocatoria, admisión, desistimiento e inasistencia (RF-013, RF-016, RF-054, RF-059, RN-01, RN-04, RN-05)
CREATE FUNCTION seleccion.fn_validar_postulacion() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v record; v_error text; v_dia date;
BEGIN
  IF TG_OP = 'UPDATE' AND NEW.estado <> OLD.estado THEN
    IF NEW.estado = 'ADMITIDA' THEN
      SELECT string_agg(e, '; ') INTO v_error FROM seleccion.fn_errores_admision(NEW.id_postulacion) e;
      IF v_error IS NOT NULL THEN RAISE EXCEPTION '%', v_error USING ERRCODE = '23514'; END IF;
    ELSIF NEW.estado = 'DESISTIDA' AND EXISTS (SELECT 1 FROM seleccion.oposicion WHERE id_postulacion = NEW.id_postulacion) THEN
      RAISE EXCEPTION 'RF-059: el postulante ya fue citado a la oposición' USING ERRCODE = '23514';
    ELSIF NEW.estado = 'NO_SE_PRESENTO' AND NOT EXISTS (SELECT 1 FROM seleccion.oposicion WHERE id_postulacion = NEW.id_postulacion) THEN
      RAISE EXCEPTION 'RF-054: el postulante no fue citado a la oposición' USING ERRCODE = '23514';
    END IF;
  END IF;
  IF NEW.estado IN ('DESISTIDA', 'ANULADA') THEN RETURN NEW; END IF;
  SELECT o.id_convocatoria, n.max_postulaciones, c.estado, o.estado AS estado_oferta, c.inscripcion_desde, c.inscripcion_hasta INTO v
    FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN normativa.version_normativa n USING (id_version)
   WHERE o.id_oferta = NEW.id_oferta;
  -- El bloqueo del estudiante hace que dos envíos simultáneos se cuenten uno después del otro
  PERFORM 1 FROM academico.estudiante WHERE id_estudiante = NEW.id_estudiante FOR UPDATE;
  IF TG_OP = 'INSERT' THEN
    v_dia := soporte.fn_fecha_local(NEW.enviada_en);
    IF v.estado <> 'PUBLICADA' OR v.estado_oferta <> 'ACTIVA' THEN
      RAISE EXCEPTION 'RF-013: la asignatura no admite postulaciones' USING ERRCODE = '23514';
    ELSIF v_dia NOT BETWEEN v.inscripcion_desde AND v.inscripcion_hasta THEN
      RAISE EXCEPTION 'RN-01: la inscripción es del % al %', v.inscripcion_desde, v.inscripcion_hasta USING ERRCODE = '23514';
    ELSIF seleccion.fn_inhabilitado(NEW.id_estudiante, v_dia) THEN
      RAISE EXCEPTION 'RN-05: el estudiante está inhabilitado por la pérdida de una ayudantía' USING ERRCODE = '23514';
    END IF;
  END IF;
  IF (SELECT count(*) FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta)
       WHERE p.id_estudiante = NEW.id_estudiante AND o.id_convocatoria = v.id_convocatoria
         AND p.estado NOT IN ('DESISTIDA', 'ANULADA') AND p.id_postulacion <> NEW.id_postulacion) >= v.max_postulaciones THEN
    RAISE EXCEPTION 'RN-04: el estudiante ya alcanzó el máximo de postulaciones en la convocatoria (%)', v.max_postulaciones USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_postulacion BEFORE INSERT OR UPDATE OF id_oferta, id_estudiante, estado ON seleccion.postulacion
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_postulacion();

-- Los documentos se entregan y se reemplazan dentro del plazo de inscripción (RF-012)
CREATE FUNCTION seleccion.fn_validar_documento() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria), soporte.archivo a
              WHERE p.id_postulacion = NEW.id_postulacion AND a.id_archivo = NEW.id_archivo AND soporte.fn_fecha_local(a.subido_en) > c.inscripcion_hasta) THEN
    RAISE EXCEPTION 'RF-012: el plazo para entregar o reemplazar documentos terminó' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_documento BEFORE INSERT OR UPDATE OF id_archivo, id_postulacion ON seleccion.documento_postulacion
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_documento();

-- El documento de respaldo pertenece a la misma postulación (RF-016, RF-021)
CREATE FUNCTION seleccion.fn_validar_respaldo() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_postulacion integer;
BEGIN
  IF NEW.id_documento IS NULL THEN RETURN NEW; END IF;
  IF TG_TABLE_NAME = 'dato_calificacion' THEN
    SELECT id_postulacion INTO v_postulacion FROM seleccion.calificacion WHERE id_calificacion = NEW.id_calificacion;
  ELSE
    v_postulacion := NEW.id_postulacion;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM seleccion.documento_postulacion WHERE id_documento = NEW.id_documento AND id_postulacion = v_postulacion) THEN
    RAISE EXCEPTION 'RNF-007: el documento de respaldo es de otra postulación' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_respaldo BEFORE INSERT OR UPDATE ON seleccion.verificacion_requisito
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_respaldo();
CREATE TRIGGER tg_validar_respaldo BEFORE INSERT OR UPDATE ON seleccion.dato_calificacion
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_respaldo();

-- ===== Comisión y calificación =====

-- Puesto de la comisión: el integrante original y quienes lo reemplazan ocupan el mismo puesto (RF-060)
CREATE FUNCTION seleccion.fn_puesto(p_integrante integer) RETURNS integer LANGUAGE sql STABLE AS $$
  WITH RECURSIVE c AS (SELECT id_integrante, id_reemplaza_a FROM seleccion.integrante_comision WHERE id_integrante = p_integrante
                       UNION SELECT i.id_integrante, i.id_reemplaza_a FROM c JOIN seleccion.integrante_comision i ON i.id_integrante = c.id_reemplaza_a)
  SELECT id_integrante FROM c WHERE id_reemplaza_a IS NULL
$$;

-- Composición de la comisión según la versión normativa (RF-020, RN-11)
CREATE FUNCTION seleccion.fn_errores_comision(p_convocatoria integer) RETURNS SETOF text LANGUAGE sql STABLE AS $$
  SELECT 'RF-020: la comisión tiene ' || count(i.id_integrante) || ' de ' || k.cantidad || ' en el cargo ' || k.nombre
    FROM seleccion.convocatoria c JOIN normativa.cargo_comision k USING (id_version)
    LEFT JOIN seleccion.integrante_comision i ON i.id_convocatoria = c.id_convocatoria AND i.id_cargo = k.id_cargo AND i.hasta IS NULL
   WHERE c.id_convocatoria = p_convocatoria GROUP BY k.id_cargo HAVING count(i.id_integrante) <> k.cantidad
  UNION ALL
  SELECT 'RF-060: el reemplazo no ocupa el cargo de quien dejó la comisión'
    FROM seleccion.integrante_comision n JOIN seleccion.integrante_comision a ON a.id_integrante = n.id_reemplaza_a
   WHERE n.id_convocatoria = p_convocatoria AND n.hasta IS NULL AND (a.hasta IS NULL OR a.id_cargo <> n.id_cargo)
$$;
COMMENT ON FUNCTION seleccion.fn_errores_comision(integer) IS 'Diferencias entre la comisión y la composición de la versión normativa; sin filas, puede calificar (RF-020).';

-- Citación a la oposición: postulación admitida y anticipación mínima (RF-022, RN-07)
CREATE FUNCTION seleccion.fn_validar_oposicion() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_estado text; v_dias integer;
BEGIN
  SELECT p.estado, n.dias_citacion INTO v_estado, v_dias FROM seleccion.postulacion p JOIN normativa.version_normativa n
    ON n.id_version = seleccion.fn_version_postulacion(p.id_postulacion) WHERE p.id_postulacion = NEW.id_postulacion;
  IF v_estado <> 'ADMITIDA' THEN
    RAISE EXCEPTION 'RF-022: solo se cita a una postulación admitida' USING ERRCODE = '23514';
  END IF;
  -- Al cambiar la fecha, el plazo se cuenta desde el nuevo aviso
  IF TG_OP = 'UPDATE' AND NEW.fecha_hora <> OLD.fecha_hora THEN NEW.citado_en := now(); END IF;
  IF soporte.fn_fecha_local(NEW.fecha_hora) - soporte.fn_fecha_local(NEW.citado_en) < v_dias THEN
    RAISE EXCEPTION 'RF-022: la oposición debe avisarse con al menos % días', v_dias USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_oposicion BEFORE INSERT OR UPDATE OF id_postulacion, fecha_hora, citado_en ON seleccion.oposicion
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_oposicion();

-- Calificación: rubro de la versión, máximo, comisión completa e integrante activo (RF-020 a RF-023, RN-06, RN-08)
CREATE FUNCTION seleccion.fn_validar_calificacion() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_max numeric; v_modo text; v_version integer; p record; v_error text; i record;
BEGIN
  SELECT r.puntaje_maximo, c.modo_calificacion, c.id_version INTO v_max, v_modo, v_version
    FROM normativa.rubro r JOIN normativa.componente_evaluacion c USING (id_componente) WHERE r.id_rubro = NEW.id_rubro;
  IF v_version IS DISTINCT FROM seleccion.fn_version_postulacion(NEW.id_postulacion) THEN
    RAISE EXCEPTION 'RN-23: el rubro pertenece a otra versión normativa' USING ERRCODE = '23514';
  END IF;
  IF NEW.puntos > v_max THEN
    RAISE EXCEPTION 'RF-023: los puntos superan el máximo del rubro (%)', v_max USING ERRCODE = '23514';
  END IF;
  -- El bloqueo evita dos registros simultáneos del mismo rubro y ordena la calificación con el cierre
  PERFORM 1 FROM seleccion.postulacion WHERE id_postulacion = NEW.id_postulacion FOR UPDATE;
  SELECT x.estado, x.id_oferta, o.id_convocatoria INTO p FROM seleccion.postulacion x JOIN seleccion.oferta o USING (id_oferta) WHERE x.id_postulacion = NEW.id_postulacion;
  SELECT id_convocatoria, hasta INTO i FROM seleccion.integrante_comision WHERE id_integrante = NEW.id_integrante;
  IF i.id_convocatoria IS DISTINCT FROM p.id_convocatoria THEN
    RAISE EXCEPTION 'RF-020: quien califica no integra la comisión de la convocatoria' USING ERRCODE = '23514';
  END IF;
  IF EXISTS (SELECT 1 FROM seleccion.calificacion c WHERE c.id_postulacion = NEW.id_postulacion AND c.id_rubro = NEW.id_rubro
               AND c.id_calificacion <> NEW.id_calificacion
               AND (v_modo = 'UNICA' OR seleccion.fn_puesto(c.id_integrante) = seleccion.fn_puesto(NEW.id_integrante))) THEN
    RAISE EXCEPTION 'RF-021: el rubro ya está calificado' USING ERRCODE = '23514', CONSTRAINT = 'uq_calificacion';
  END IF;
  IF seleccion.fn_hay_correccion(p.id_oferta) THEN RETURN NEW; END IF;
  IF p.estado <> 'ADMITIDA' THEN
    RAISE EXCEPTION 'RF-021: solo se califica una postulación admitida' USING ERRCODE = '23514';
  END IF;
  IF i.hasta IS NOT NULL THEN
    RAISE EXCEPTION 'RF-060: el integrante fue reemplazado y ya no califica' USING ERRCODE = '23514';
  END IF;
  SELECT string_agg(e, '; ') INTO v_error FROM seleccion.fn_errores_comision(p.id_convocatoria) e;
  IF v_error IS NOT NULL THEN RAISE EXCEPTION '%', v_error USING ERRCODE = '23514'; END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_calificacion BEFORE INSERT OR UPDATE ON seleccion.calificacion
  FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_calificacion();

-- Puntaje de cada componente: suma de rubros, promediada por puesto, e indica si la calificación está completa
CREATE VIEW seleccion.v_puntaje_componente AS
SELECT x.id_postulacion, x.id_componente, round(avg(x.puntos), 2) AS puntaje, count(*) AS calificaciones,
       bool_and(x.rubros = (SELECT count(*) FROM normativa.rubro r WHERE r.id_componente = x.id_componente))
         AND count(*) >= max(x.exigidos) AS completa
  FROM (SELECT c.id_postulacion, r.id_componente, CASE e.modo_calificacion WHEN 'PROMEDIO' THEN seleccion.fn_puesto(c.id_integrante) END AS id_puesto,
               sum(c.puntos) AS puntos, count(*) AS rubros, CASE e.modo_calificacion WHEN 'PROMEDIO' THEN max(v.quorum_comision) ELSE 1 END AS exigidos
          FROM seleccion.calificacion c JOIN normativa.rubro r USING (id_rubro) JOIN normativa.componente_evaluacion e USING (id_componente)
          JOIN normativa.version_normativa v USING (id_version)
         GROUP BY 1, 2, 3, e.modo_calificacion) x
 GROUP BY 1, 2;
COMMENT ON VIEW seleccion.v_puntaje_componente IS 'Puntaje de cada componente por postulación (RF-021, RF-023, RF-041).';

-- ===== Cierre del concurso =====

-- Motivos que impiden cerrar una asignatura (RF-024, RN-09, RN-10)
CREATE FUNCTION seleccion.fn_errores_cierre(p_oferta integer, p_estado text) RETURNS SETOF text LANGUAGE sql STABLE AS $$
  WITH o AS (SELECT o.cupos, v.puntaje_minimo, v.id_version FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria)
               JOIN normativa.version_normativa v USING (id_version) WHERE o.id_oferta = p_oferta),
  p AS (SELECT p.id_postulacion, p.estado, r.puntaje_total, r.posicion, r.id_criterio, s.suma, s.completa
          FROM seleccion.postulacion p LEFT JOIN seleccion.resultado r USING (id_postulacion)
          LEFT JOIN LATERAL (SELECT sum(puntaje) AS suma, bool_and(completa) AND count(*) = (SELECT count(*) FROM normativa.componente_evaluacion e, o WHERE e.id_version = o.id_version) AS completa
                       FROM seleccion.v_puntaje_componente v WHERE v.id_postulacion = p.id_postulacion) s ON true
         WHERE p.id_oferta = p_oferta AND p.estado NOT IN ('DESISTIDA', 'ANULADA', 'NO_ADMITIDA', 'NO_SE_PRESENTO')),
  g AS (SELECT count(*) FILTER (WHERE estado = 'GANADORA') AS ganadoras, count(*) FILTER (WHERE puntaje_total >= o.puntaje_minimo) AS aptas FROM p, o)
  SELECT count(*) || ' postulaciones sin resultado' FROM p WHERE estado NOT IN ('GANADORA', 'NO_GANADORA', 'DESIERTA') HAVING count(*) > 0
  UNION ALL SELECT count(*) || ' postulaciones con la calificación incompleta' FROM p WHERE completa IS NOT TRUE HAVING count(*) > 0
  UNION ALL SELECT count(*) || ' totales no coinciden con la suma de los componentes' FROM p WHERE puntaje_total IS DISTINCT FROM suma HAVING count(*) > 0
  UNION ALL SELECT 'Hay ' || ganadoras || ' ganadores y corresponden ' || least(aptas, cupos) FROM g, o WHERE ganadoras <> least(aptas, cupos)
  UNION ALL SELECT 'Un ganador no alcanza el puntaje mínimo' WHERE EXISTS (SELECT 1 FROM p, o WHERE estado = 'GANADORA' AND puntaje_total < puntaje_minimo)
  UNION ALL SELECT 'El orden de mérito no corresponde a los puntajes' WHERE EXISTS (
    SELECT 1 FROM p a JOIN p b ON a.id_postulacion <> b.id_postulacion
     WHERE a.posicion = b.posicion OR (a.puntaje_total > b.puntaje_total AND a.posicion > b.posicion) OR (a.estado <> 'GANADORA' AND b.estado = 'GANADORA' AND a.posicion < b.posicion))
  UNION ALL SELECT 'RN-10: falta el criterio que resolvió un empate' WHERE EXISTS (
    SELECT 1 FROM o, p a JOIN p b ON a.puntaje_total = b.puntaje_total AND a.posicion < b.posicion WHERE a.puntaje_total >= o.puntaje_minimo AND a.id_criterio IS NULL)
  UNION ALL SELECT 'El concurso se declara desierto solo si no hay ganadores' FROM g WHERE (p_estado = 'DESIERTA') <> (ganadoras = 0)
$$;
COMMENT ON FUNCTION seleccion.fn_errores_cierre(integer, text) IS 'Motivos que impiden cerrar una asignatura como CONSOLIDADA o DESIERTA; sin filas, puede cerrarse (RF-024).';

-- Se comprueba al cerrar y, si hubo una corrección o un retiro, al confirmar la transacción
CREATE FUNCTION seleccion.fn_validar_cierre() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_oferta integer; v_estado text; v_error text;
BEGIN
  IF TG_TABLE_NAME = 'oferta' THEN
    v_oferta := NEW.id_oferta; v_estado := NEW.estado;
  ELSE
    SELECT o.id_oferta, o.estado INTO v_oferta, v_estado FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) WHERE p.id_postulacion = NEW.id_postulacion;
  END IF;
  IF v_estado = 'RETIRADA' AND EXISTS (SELECT 1 FROM seleccion.postulacion WHERE id_oferta = v_oferta AND estado NOT IN ('ANULADA', 'DESISTIDA')) THEN
    RAISE EXCEPTION 'RF-058: las postulaciones de la asignatura retirada deben quedar anuladas' USING ERRCODE = '23514';
  ELSIF v_estado IN ('CONSOLIDADA', 'DESIERTA') THEN
    SELECT string_agg(e, '; ') INTO v_error FROM seleccion.fn_errores_cierre(v_oferta, v_estado) e;
    IF v_error IS NOT NULL THEN RAISE EXCEPTION 'RF-024: %', v_error USING ERRCODE = '23514'; END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_cierre BEFORE UPDATE OF estado ON seleccion.oferta FOR EACH ROW WHEN (OLD.estado = 'ACTIVA' AND NEW.estado IN ('CONSOLIDADA', 'DESIERTA')) EXECUTE FUNCTION seleccion.fn_validar_cierre();
CREATE CONSTRAINT TRIGGER tg_validar_retiro AFTER UPDATE OF estado ON seleccion.oferta DEFERRABLE INITIALLY DEFERRED FOR EACH ROW WHEN (NEW.estado = 'RETIRADA') EXECUTE FUNCTION seleccion.fn_validar_cierre();
CREATE CONSTRAINT TRIGGER tg_validar_cierre AFTER INSERT ON seleccion.correccion DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION seleccion.fn_validar_cierre();

-- Un puntaje, un resultado o una verificación cerrados solo cambian con una corrección registrada (RN-27)
CREATE FUNCTION seleccion.fn_proteger_cierre() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE f jsonb; v record; v_postulacion integer;
BEGIN
  IF TG_OP = 'DELETE' THEN f := to_jsonb(OLD); ELSE f := to_jsonb(NEW); END IF;
  v_postulacion := coalesce((f->>'id_postulacion')::integer, (SELECT id_postulacion FROM seleccion.calificacion WHERE id_calificacion = (f->>'id_calificacion')::integer));
  SELECT p.estado, o.estado AS estado_oferta, o.id_oferta INTO v FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) WHERE p.id_postulacion = v_postulacion;
  IF (CASE TG_ARGV[0] WHEN 'concurso' THEN v.estado_oferta IN ('CONSOLIDADA', 'DESIERTA') ELSE v.estado <> 'ENVIADA' END)
     AND NOT seleccion.fn_hay_correccion(v.id_oferta) THEN
    RAISE EXCEPTION 'RN-27: el registro está cerrado; registre la corrección con su motivo' USING ERRCODE = '23514';
  END IF;
  RETURN CASE TG_OP WHEN 'DELETE' THEN OLD ELSE NEW END;
END $$;
CREATE TRIGGER tg_proteger_cierre BEFORE INSERT OR UPDATE OR DELETE ON seleccion.calificacion FOR EACH ROW EXECUTE FUNCTION seleccion.fn_proteger_cierre('concurso');
CREATE TRIGGER tg_proteger_cierre BEFORE INSERT OR UPDATE OR DELETE ON seleccion.dato_calificacion FOR EACH ROW EXECUTE FUNCTION seleccion.fn_proteger_cierre('concurso');
CREATE TRIGGER tg_proteger_cierre BEFORE INSERT OR UPDATE OR DELETE ON seleccion.resultado FOR EACH ROW EXECUTE FUNCTION seleccion.fn_proteger_cierre('concurso');
CREATE TRIGGER tg_proteger_cierre BEFORE INSERT OR UPDATE OR DELETE ON seleccion.verificacion_requisito FOR EACH ROW EXECUTE FUNCTION seleccion.fn_proteger_cierre('admision');
CREATE TRIGGER tg_proteger_cierre BEFORE INSERT OR UPDATE OR DELETE ON seleccion.aval_docente FOR EACH ROW EXECUTE FUNCTION seleccion.fn_proteger_cierre('admision');

-- Etapa visible de la convocatoria: la inscripción se cierra por fecha
CREATE VIEW seleccion.v_etapa_convocatoria AS
SELECT id_convocatoria,
       CASE WHEN estado = 'PUBLICADA' AND (now() AT TIME ZONE 'America/Guayaquil')::date > inscripcion_hasta
            THEN 'INSCRIPCION_CERRADA' ELSE estado END AS etapa
  FROM seleccion.convocatoria;
COMMENT ON VIEW seleccion.v_etapa_convocatoria IS 'Etapa de la convocatoria según la ERS; «inscripción cerrada» se deduce de la fecha.';

-- Auditoría (RNF-003). El servicio indica el usuario y la dirección al abrir cada transacción; si faltan, quedan nulos.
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

CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.version_normativa FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_version');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.requisito FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_requisito');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.tipo_documento FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_tipo_documento');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.formato_documento FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_tipo_documento', 'formato');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.requisito_documento FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_requisito', 'id_tipo_documento');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.componente_evaluacion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_componente');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.rubro FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_rubro');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.rango_rubro FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_rango');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.criterio_desempate FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_criterio');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.modalidad FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_modalidad');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.cargo_comision FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_cargo');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.causal_terminacion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_causal');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.dia_no_laborable FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_dia');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON normativa.plantilla_documento FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_plantilla');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.comision FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_convocatoria');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON soporte.resolucion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_resolucion');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.convocatoria FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_convocatoria');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.oferta FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_oferta');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.postulacion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_postulacion');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.documento_postulacion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_documento');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.aval_docente FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_postulacion');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.verificacion_requisito FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_postulacion', 'id_requisito');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.integrante_comision FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_integrante');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.oposicion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_postulacion');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.calificacion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_calificacion');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.dato_calificacion FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_calificacion', 'orden');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seleccion.resultado FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_postulacion');

CREATE FUNCTION soporte.fn_solo_insercion() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'RNF-003: la auditoría no se modifica ni se borra' USING ERRCODE = '42501';
END $$;
CREATE TRIGGER tg_solo_insercion BEFORE UPDATE OR DELETE OR TRUNCATE ON soporte.auditoria
  FOR EACH STATEMENT EXECUTE FUNCTION soporte.fn_solo_insercion();

COMMENT ON TABLE normativa.version_normativa IS 'Conjunto de reglas del reglamento que rige las convocatorias desde una fecha.';
COMMENT ON COLUMN normativa.version_normativa.id_version IS 'Identificador de la versión.';
COMMENT ON COLUMN normativa.version_normativa.tipo_ayudantia IS 'Tipo de ayudantía que regula. Hoy solo se usa CATEDRA (D20, D21).';
COMMENT ON COLUMN normativa.version_normativa.nombre IS 'Identificación del reglamento o de la reforma.';
COMMENT ON COLUMN normativa.version_normativa.estado IS 'Etapa de la versión.';
COMMENT ON COLUMN normativa.version_normativa.id_resolucion IS 'Resolución que la aprueba; obligatoria para activarla.';
COMMENT ON COLUMN normativa.version_normativa.vigente_desde IS 'Primer día de vigencia.';
COMMENT ON COLUMN normativa.version_normativa.vigente_hasta IS 'Primer día en que deja de regir; se fija con anticipación cuando se aprueba una reforma.';
COMMENT ON COLUMN normativa.version_normativa.id_version_origen IS 'Versión de la que se copió.';
COMMENT ON COLUMN normativa.version_normativa.puntaje_minimo IS 'Puntaje mínimo para ganar el concurso (Art. 21).';
COMMENT ON COLUMN normativa.version_normativa.max_postulaciones IS 'Postulaciones permitidas por estudiante y convocatoria.';
COMMENT ON COLUMN normativa.version_normativa.max_ayudantias IS 'Ayudantías activas permitidas por estudiante y período (Art. 30a).';
COMMENT ON COLUMN normativa.version_normativa.quorum_comision IS 'Integrantes que deben calificar la oposición.';
COMMENT ON COLUMN normativa.version_normativa.dias_inscripcion IS 'Duración de la inscripción en días laborables (Art. 12).';
COMMENT ON COLUMN normativa.version_normativa.dias_citacion IS 'Días de anticipación de la citación a la oposición (Art. 17).';
COMMENT ON COLUMN normativa.version_normativa.minutos_exposicion IS 'Duración de la exposición (Art. 18).';
COMMENT ON COLUMN normativa.version_normativa.minutos_preguntas IS 'Duración de las preguntas (Art. 18).';
COMMENT ON COLUMN normativa.version_normativa.periodicidad_informe IS 'Cada cuánto se presenta el informe de labores (Art. 28i, S7).';
COMMENT ON COLUMN normativa.version_normativa.umbral_incumplimientos IS 'Incumplimientos tolerados antes de la causal de pérdida (Art. 31a).';
COMMENT ON COLUMN normativa.version_normativa.meses_inhabilitacion IS 'Duración de la inhabilitación por pérdida; nulo si no tiene término.';
COMMENT ON TABLE normativa.requisito IS 'Requisito que debe cumplir un postulante según la versión.';
COMMENT ON COLUMN normativa.requisito.id_requisito IS 'Identificador del requisito.';
COMMENT ON COLUMN normativa.requisito.id_version IS 'Versión a la que pertenece.';
COMMENT ON COLUMN normativa.requisito.literal IS 'Literal del artículo (a, b, c…).';
COMMENT ON COLUMN normativa.requisito.descripcion IS 'Texto del requisito.';
COMMENT ON COLUMN normativa.requisito.articulo IS 'Artículo que lo establece.';
COMMENT ON COLUMN normativa.requisito.obligatorio IS 'Impide la admisión si no se cumple.';
COMMENT ON COLUMN normativa.requisito.condicion IS 'Cuándo se aplica.';
COMMENT ON COLUMN normativa.requisito.responsable IS 'Quién lo verifica; puede faltar solo en un borrador.';
COMMENT ON TABLE normativa.tipo_documento IS 'Documento que se pide en la postulación según la versión.';
COMMENT ON COLUMN normativa.tipo_documento.id_tipo_documento IS 'Identificador del tipo de documento.';
COMMENT ON COLUMN normativa.tipo_documento.id_version IS 'Versión a la que pertenece.';
COMMENT ON COLUMN normativa.tipo_documento.nombre IS 'Nombre del documento.';
COMMENT ON COLUMN normativa.tipo_documento.tamano_max_kb IS 'Tamaño máximo en kilobytes.';
COMMENT ON COLUMN normativa.tipo_documento.obligatorio IS 'Impide enviar la postulación si falta.';
COMMENT ON COLUMN normativa.tipo_documento.orden IS 'Posición en el formulario.';
COMMENT ON TABLE normativa.formato_documento IS 'Formato de archivo admitido para un tipo de documento.';
COMMENT ON COLUMN normativa.formato_documento.id_tipo_documento IS 'Tipo de documento.';
COMMENT ON COLUMN normativa.formato_documento.formato IS 'Extensión admitida en mayúsculas (PDF, JPG, PNG).';
COMMENT ON TABLE normativa.requisito_documento IS 'Documento que respalda un requisito. Un documento puede respaldar varios requisitos.';
COMMENT ON COLUMN normativa.requisito_documento.id_requisito IS 'Requisito respaldado.';
COMMENT ON COLUMN normativa.requisito_documento.id_tipo_documento IS 'Documento que lo respalda.';
COMMENT ON TABLE normativa.componente_evaluacion IS 'Parte del concurso que se califica (en la versión vigente, méritos y oposición).';
COMMENT ON COLUMN normativa.componente_evaluacion.id_componente IS 'Identificador del componente.';
COMMENT ON COLUMN normativa.componente_evaluacion.id_version IS 'Versión a la que pertenece.';
COMMENT ON COLUMN normativa.componente_evaluacion.nombre IS 'Nombre del componente.';
COMMENT ON COLUMN normativa.componente_evaluacion.puntaje_maximo IS 'Puntaje máximo del componente.';
COMMENT ON COLUMN normativa.componente_evaluacion.modo_calificacion IS 'UNICA: la registra un integrante. PROMEDIO: califica cada integrante y se promedia.';
COMMENT ON COLUMN normativa.componente_evaluacion.orden IS 'Orden de aplicación.';
COMMENT ON TABLE normativa.rubro IS 'Aspecto que se califica dentro de un componente y forma de calcularlo.';
COMMENT ON COLUMN normativa.rubro.id_rubro IS 'Identificador del rubro.';
COMMENT ON COLUMN normativa.rubro.id_componente IS 'Componente al que pertenece.';
COMMENT ON COLUMN normativa.rubro.literal IS 'Literal del artículo.';
COMMENT ON COLUMN normativa.rubro.nombre IS 'Descripción del rubro.';
COMMENT ON COLUMN normativa.rubro.tipo_calculo IS 'Tipo de cálculo predefinido (D16).';
COMMENT ON COLUMN normativa.rubro.puntaje_maximo IS 'Tope de puntos del rubro.';
COMMENT ON COLUMN normativa.rubro.puntos_por_unidad IS 'Puntos por cada unidad; solo en POR_UNIDAD.';
COMMENT ON COLUMN normativa.rubro.ventana_meses IS 'Antigüedad máxima de lo que se califica (24 meses en los literales c y d).';
COMMENT ON TABLE normativa.rango_rubro IS 'Fila de la tabla de conversión de un valor en puntos.';
COMMENT ON COLUMN normativa.rango_rubro.id_rango IS 'Identificador del rango.';
COMMENT ON COLUMN normativa.rango_rubro.id_rubro IS 'Rubro al que pertenece.';
COMMENT ON COLUMN normativa.rango_rubro.desde IS 'Límite inferior, incluido.';
COMMENT ON COLUMN normativa.rango_rubro.hasta IS 'Límite superior, incluido.';
COMMENT ON COLUMN normativa.rango_rubro.puntos IS 'Puntos que se asignan.';
COMMENT ON TABLE normativa.criterio_desempate IS 'Criterio de desempate de la versión, en orden de aplicación.';
COMMENT ON COLUMN normativa.criterio_desempate.id_criterio IS 'Identificador del criterio.';
COMMENT ON COLUMN normativa.criterio_desempate.id_version IS 'Versión a la que pertenece.';
COMMENT ON COLUMN normativa.criterio_desempate.orden IS 'Orden de aplicación.';
COMMENT ON COLUMN normativa.criterio_desempate.descripcion IS 'Texto del criterio.';
COMMENT ON COLUMN normativa.criterio_desempate.id_componente IS 'Componente que lo resuelve de forma automática; nulo si lo decide la comisión.';
COMMENT ON TABLE normativa.modalidad IS 'Modalidad de la ayudantía y su rango de horas semanales.';
COMMENT ON COLUMN normativa.modalidad.id_modalidad IS 'Identificador de la modalidad.';
COMMENT ON COLUMN normativa.modalidad.id_version IS 'Versión a la que pertenece.';
COMMENT ON COLUMN normativa.modalidad.nombre IS 'Nombre (docencia, práctica laboral).';
COMMENT ON COLUMN normativa.modalidad.horas_min IS 'Mínimo de horas semanales; cero si el reglamento no lo fija.';
COMMENT ON COLUMN normativa.modalidad.horas_max IS 'Máximo de horas semanales.';
COMMENT ON COLUMN normativa.modalidad.practica_laboral IS 'Verdadero si la ayudantía de esta modalidad se aplica como práctica laboral; exige los requisitos con esa condición.';
COMMENT ON TABLE normativa.cargo_comision IS 'Cargo que integra la comisión de selección.';
COMMENT ON COLUMN normativa.cargo_comision.id_cargo IS 'Identificador del cargo.';
COMMENT ON COLUMN normativa.cargo_comision.id_version IS 'Versión a la que pertenece.';
COMMENT ON COLUMN normativa.cargo_comision.nombre IS 'Nombre (presidente, integrante, secretario).';
COMMENT ON COLUMN normativa.cargo_comision.descripcion IS 'Quién puede ocuparlo según el Art. 23.';
COMMENT ON COLUMN normativa.cargo_comision.cantidad IS 'Integrantes que se exigen con este cargo.';
COMMENT ON TABLE normativa.causal_terminacion IS 'Causa por la que una ayudantía puede terminar antes de tiempo.';
COMMENT ON COLUMN normativa.causal_terminacion.id_causal IS 'Identificador de la causal.';
COMMENT ON COLUMN normativa.causal_terminacion.id_version IS 'Versión a la que pertenece.';
COMMENT ON COLUMN normativa.causal_terminacion.tipo IS 'PERDIDA inhabilita al estudiante; FINALIZACION no.';
COMMENT ON COLUMN normativa.causal_terminacion.descripcion IS 'Texto de la causal.';
COMMENT ON COLUMN normativa.causal_terminacion.articulo IS 'Artículo o supuesto que la sustenta.';
COMMENT ON TABLE normativa.dia_no_laborable IS 'Feriado o suspensión de actividades que no cuenta en los plazos laborables.';
COMMENT ON COLUMN normativa.dia_no_laborable.id_dia IS 'Identificador del registro.';
COMMENT ON COLUMN normativa.dia_no_laborable.fecha_inicio IS 'Primer día.';
COMMENT ON COLUMN normativa.dia_no_laborable.fecha_fin IS 'Último día.';
COMMENT ON COLUMN normativa.dia_no_laborable.tipo IS 'Clase de día no laborable.';
COMMENT ON COLUMN normativa.dia_no_laborable.descripcion IS 'Motivo.';
COMMENT ON TABLE normativa.plantilla_documento IS 'Texto con el que se generan actas, certificados, reportes y avisos.';
COMMENT ON COLUMN normativa.plantilla_documento.id_plantilla IS 'Identificador de la plantilla.';
COMMENT ON COLUMN normativa.plantilla_documento.tipo IS 'Documento que genera.';
COMMENT ON COLUMN normativa.plantilla_documento.numero_version IS 'Versión de la plantilla.';
COMMENT ON COLUMN normativa.plantilla_documento.contenido IS 'Plantilla en HTML con los campos variables.';
COMMENT ON COLUMN normativa.plantilla_documento.vigente IS 'Se usa para los documentos nuevos.';
COMMENT ON TABLE seleccion.convocatoria IS 'Llamado a concurso de una carrera en un período, regido por una versión normativa.';
COMMENT ON COLUMN seleccion.convocatoria.id_convocatoria IS 'Identificador de la convocatoria.';
COMMENT ON COLUMN seleccion.convocatoria.id_periodo IS 'Período en que se ejecutarán las ayudantías.';
COMMENT ON COLUMN seleccion.convocatoria.id_carrera IS 'Carrera que convoca; define el ámbito del coordinador.';
COMMENT ON COLUMN seleccion.convocatoria.id_version IS 'Versión normativa que la rige.';
COMMENT ON COLUMN seleccion.convocatoria.nombre IS 'Nombre visible.';
COMMENT ON COLUMN seleccion.convocatoria.tipo IS 'Clase de convocatoria.';
COMMENT ON COLUMN seleccion.convocatoria.estado IS 'Etapa guardada. «Inscripción cerrada» se deduce de la fecha.';
COMMENT ON COLUMN seleccion.convocatoria.inscripcion_desde IS 'Primer día de inscripción.';
COMMENT ON COLUMN seleccion.convocatoria.inscripcion_hasta IS 'Último día de inscripción.';
COMMENT ON COLUMN seleccion.convocatoria.oposicion_prevista IS 'Fecha prevista de la oposición.';
COMMENT ON COLUMN seleccion.convocatoria.id_archivo_bases IS 'Bases del concurso.';
COMMENT ON COLUMN seleccion.convocatoria.publicada_en IS 'Momento de la publicación.';
COMMENT ON COLUMN seleccion.convocatoria.id_resolucion_resultados IS 'Resolución del Consejo Directivo que aprueba los resultados.';
COMMENT ON COLUMN seleccion.convocatoria.revision IS 'Aumenta en cada actualización; permite rechazar un cambio hecho sobre datos que otra persona ya modificó.';
COMMENT ON TABLE seleccion.actividad_calendario IS 'Actividad del calendario de la convocatoria.';
COMMENT ON COLUMN seleccion.actividad_calendario.id_actividad_calendario IS 'Identificador de la actividad.';
COMMENT ON COLUMN seleccion.actividad_calendario.id_convocatoria IS 'Convocatoria.';
COMMENT ON COLUMN seleccion.actividad_calendario.nombre IS 'Actividad (por ejemplo, sorteo de temas).';
COMMENT ON COLUMN seleccion.actividad_calendario.fecha IS 'Fecha prevista.';
COMMENT ON TABLE seleccion.oferta IS 'Asignatura que ofrece una convocatoria, con sus cupos y condiciones.';
COMMENT ON COLUMN seleccion.oferta.id_oferta IS 'Identificador de la oferta.';
COMMENT ON COLUMN seleccion.oferta.id_convocatoria IS 'Convocatoria.';
COMMENT ON COLUMN seleccion.oferta.id_asignatura IS 'Asignatura que requiere ayudante.';
COMMENT ON COLUMN seleccion.oferta.id_modalidad IS 'Modalidad prevista.';
COMMENT ON COLUMN seleccion.oferta.horas_semanales IS 'Horas semanales previstas.';
COMMENT ON COLUMN seleccion.oferta.cupos IS 'Número de ayudantes requeridos.';
COMMENT ON COLUMN seleccion.oferta.estado IS 'Situación del concurso de la asignatura.';
COMMENT ON COLUMN seleccion.oferta.consolidada_en IS 'Cierre de la calificación.';
COMMENT ON COLUMN seleccion.oferta.id_consolidada_por IS 'Integrante que cerró la calificación.';
COMMENT ON COLUMN seleccion.oferta.id_modificacion_retiro IS 'Modificación con la que se retiró la asignatura.';
COMMENT ON TABLE seleccion.modificacion_convocatoria IS 'Cambio hecho a una convocatoria ya publicada, con su motivo.';
COMMENT ON COLUMN seleccion.modificacion_convocatoria.id_modificacion IS 'Identificador del cambio.';
COMMENT ON COLUMN seleccion.modificacion_convocatoria.id_convocatoria IS 'Convocatoria modificada.';
COMMENT ON COLUMN seleccion.modificacion_convocatoria.tipo IS 'Clase de cambio.';
COMMENT ON COLUMN seleccion.modificacion_convocatoria.motivo IS 'Motivo del cambio.';
COMMENT ON COLUMN seleccion.modificacion_convocatoria.valor_anterior IS 'Valor antes del cambio.';
COMMENT ON COLUMN seleccion.modificacion_convocatoria.valor_nuevo IS 'Valor después del cambio.';
COMMENT ON COLUMN seleccion.modificacion_convocatoria.id_autor IS 'Quién hizo el cambio.';
COMMENT ON COLUMN seleccion.modificacion_convocatoria.registrada_en IS 'Cuándo se hizo.';
COMMENT ON TABLE seleccion.postulacion IS 'Solicitud de un estudiante para una asignatura ofertada, con los datos académicos que declara.';
COMMENT ON COLUMN seleccion.postulacion.id_postulacion IS 'Identificador de la postulación.';
COMMENT ON COLUMN seleccion.postulacion.id_oferta IS 'Asignatura a la que postula.';
COMMENT ON COLUMN seleccion.postulacion.id_estudiante IS 'Postulante.';
COMMENT ON COLUMN seleccion.postulacion.id_carrera IS 'Carrera declarada al postular.';
COMMENT ON COLUMN seleccion.postulacion.semestre IS 'Semestre declarado.';
COMMENT ON COLUMN seleccion.postulacion.porcentaje_malla IS 'Porcentaje de malla aprobada declarado.';
COMMENT ON COLUMN seleccion.postulacion.calificacion_asignatura IS 'Calificación de la asignatura declarada.';
COMMENT ON COLUMN seleccion.postulacion.horas_disponibles IS 'Horas semanales disponibles declaradas.';
COMMENT ON COLUMN seleccion.postulacion.practica_laboral IS 'Declara que la ayudantía se aplicará como práctica laboral.';
COMMENT ON COLUMN seleccion.postulacion.estado IS 'Situación de la postulación.';
COMMENT ON COLUMN seleccion.postulacion.motivo_estado IS 'Motivo del desistimiento, la anulación o la no admisión.';
COMMENT ON COLUMN seleccion.postulacion.enviada_en IS 'Momento del envío; define el orden de la oposición.';
COMMENT ON COLUMN seleccion.postulacion.revision IS 'Aumenta en cada actualización; permite rechazar un cambio hecho sobre datos que otra persona ya modificó.';
COMMENT ON TABLE seleccion.documento_postulacion IS 'Archivo entregado para un tipo de documento, con su revisión. Al reemplazarlo se conserva el anterior.';
COMMENT ON COLUMN seleccion.documento_postulacion.id_documento IS 'Identificador del documento.';
COMMENT ON COLUMN seleccion.documento_postulacion.id_postulacion IS 'Postulación.';
COMMENT ON COLUMN seleccion.documento_postulacion.id_tipo_documento IS 'Tipo de documento entregado.';
COMMENT ON COLUMN seleccion.documento_postulacion.id_archivo IS 'Archivo.';
COMMENT ON COLUMN seleccion.documento_postulacion.vigente IS 'Falso cuando otro archivo lo reemplazó.';
COMMENT ON COLUMN seleccion.documento_postulacion.estado IS 'Resultado de la revisión.';
COMMENT ON COLUMN seleccion.documento_postulacion.observacion IS 'Qué debe corregirse.';
COMMENT ON COLUMN seleccion.documento_postulacion.id_revisor IS 'Coordinador que lo revisó.';
COMMENT ON COLUMN seleccion.documento_postulacion.revisado_en IS 'Momento de la revisión.';
COMMENT ON TABLE seleccion.aval_docente IS 'Aval del docente responsable a un postulante.';
COMMENT ON COLUMN seleccion.aval_docente.id_postulacion IS 'Postulación avalada.';
COMMENT ON COLUMN seleccion.aval_docente.id_docente IS 'Docente que lo emite.';
COMMENT ON COLUMN seleccion.aval_docente.favorable IS 'Decisión.';
COMMENT ON COLUMN seleccion.aval_docente.observacion IS 'Comentario.';
COMMENT ON COLUMN seleccion.aval_docente.registrado_en IS 'Momento del registro.';
COMMENT ON TABLE seleccion.verificacion_requisito IS 'Resultado de verificar un requisito en una postulación. Si no existe la fila, el requisito está sin verificar.';
COMMENT ON COLUMN seleccion.verificacion_requisito.id_postulacion IS 'Postulación.';
COMMENT ON COLUMN seleccion.verificacion_requisito.id_requisito IS 'Requisito verificado.';
COMMENT ON COLUMN seleccion.verificacion_requisito.resultado IS 'Resultado.';
COMMENT ON COLUMN seleccion.verificacion_requisito.observacion IS 'Observación.';
COMMENT ON COLUMN seleccion.verificacion_requisito.id_documento IS 'Documento de respaldo.';
COMMENT ON COLUMN seleccion.verificacion_requisito.id_verificador IS 'Quién verificó.';
COMMENT ON COLUMN seleccion.verificacion_requisito.verificado_en IS 'Cuándo verificó.';
COMMENT ON TABLE seleccion.comision IS 'Comisión de selección de una convocatoria.';
COMMENT ON COLUMN seleccion.comision.id_convocatoria IS 'Convocatoria a la que pertenece.';
COMMENT ON COLUMN seleccion.comision.id_resolucion IS 'Resolución que la designa.';
COMMENT ON COLUMN seleccion.comision.conformada_en IS 'Momento del registro.';
COMMENT ON TABLE seleccion.integrante_comision IS 'Persona que integra la comisión con un cargo durante un período.';
COMMENT ON COLUMN seleccion.integrante_comision.id_integrante IS 'Identificador del integrante.';
COMMENT ON COLUMN seleccion.integrante_comision.id_convocatoria IS 'Comisión.';
COMMENT ON COLUMN seleccion.integrante_comision.id_usuario IS 'Persona.';
COMMENT ON COLUMN seleccion.integrante_comision.id_cargo IS 'Cargo que ocupa.';
COMMENT ON COLUMN seleccion.integrante_comision.desde IS 'Inicio de su participación.';
COMMENT ON COLUMN seleccion.integrante_comision.hasta IS 'Fin por reemplazo; nulo si sigue activo.';
COMMENT ON COLUMN seleccion.integrante_comision.id_reemplaza_a IS 'Integrante al que reemplaza.';
COMMENT ON COLUMN seleccion.integrante_comision.motivo_reemplazo IS 'Causa por la que dejó la comisión.';
COMMENT ON COLUMN seleccion.integrante_comision.documento_reemplazo IS 'Referencia del documento que dispone el reemplazo.';
COMMENT ON TABLE seleccion.oposicion IS 'Citación a la oposición: tema sorteado, fecha y lugar.';
COMMENT ON COLUMN seleccion.oposicion.id_postulacion IS 'Postulación citada.';
COMMENT ON COLUMN seleccion.oposicion.tema IS 'Tema sorteado del sílabo.';
COMMENT ON COLUMN seleccion.oposicion.fecha_hora IS 'Fecha y hora de la prueba.';
COMMENT ON COLUMN seleccion.oposicion.lugar IS 'Lugar.';
COMMENT ON COLUMN seleccion.oposicion.citado_en IS 'Momento de la citación.';
COMMENT ON COLUMN seleccion.oposicion.id_registrado_por IS 'Integrante que la registró.';
COMMENT ON TABLE seleccion.calificacion IS 'Puntos que un integrante de la comisión registra en un rubro para una postulación.';
COMMENT ON COLUMN seleccion.calificacion.id_calificacion IS 'Identificador de la calificación.';
COMMENT ON COLUMN seleccion.calificacion.id_postulacion IS 'Postulación calificada.';
COMMENT ON COLUMN seleccion.calificacion.id_rubro IS 'Rubro calificado.';
COMMENT ON COLUMN seleccion.calificacion.id_integrante IS 'Integrante que califica.';
COMMENT ON COLUMN seleccion.calificacion.puntos IS 'Puntos obtenidos, calculados o asignados según el rubro.';
COMMENT ON COLUMN seleccion.calificacion.registrada_en IS 'Momento del registro.';
COMMENT ON TABLE seleccion.dato_calificacion IS 'Valor con el que se calculan los puntos de un rubro (por ejemplo, el promedio de cada semestre).';
COMMENT ON COLUMN seleccion.dato_calificacion.id_calificacion IS 'Calificación a la que alimenta.';
COMMENT ON COLUMN seleccion.dato_calificacion.orden IS 'Número del dato dentro de la calificación.';
COMMENT ON COLUMN seleccion.dato_calificacion.descripcion IS 'Qué representa el valor.';
COMMENT ON COLUMN seleccion.dato_calificacion.valor IS 'Valor registrado.';
COMMENT ON COLUMN seleccion.dato_calificacion.id_documento IS 'Documento de respaldo.';
COMMENT ON TABLE seleccion.resultado IS 'Resultado consolidado de una postulación en el orden de mérito.';
COMMENT ON COLUMN seleccion.resultado.id_postulacion IS 'Postulación.';
COMMENT ON COLUMN seleccion.resultado.puntaje_total IS 'Suma de los componentes al consolidar.';
COMMENT ON COLUMN seleccion.resultado.posicion IS 'Lugar en el orden de mérito.';
COMMENT ON COLUMN seleccion.resultado.id_criterio IS 'Criterio con el que se resolvió un empate.';
COMMENT ON TABLE seleccion.correccion IS 'Corrección de un registro cerrado, con su motivo y su autorización.';
COMMENT ON COLUMN seleccion.correccion.id_correccion IS 'Identificador de la corrección.';
COMMENT ON COLUMN seleccion.correccion.id_postulacion IS 'Postulación afectada.';
COMMENT ON COLUMN seleccion.correccion.objeto IS 'Qué se corrigió.';
COMMENT ON COLUMN seleccion.correccion.detalle IS 'Rubro o requisito corregido.';
COMMENT ON COLUMN seleccion.correccion.valor_anterior IS 'Valor antes de la corrección.';
COMMENT ON COLUMN seleccion.correccion.valor_nuevo IS 'Valor después de la corrección.';
COMMENT ON COLUMN seleccion.correccion.motivo IS 'Motivo.';
COMMENT ON COLUMN seleccion.correccion.id_resolucion IS 'Resolución que la autoriza; obligatoria si los resultados se publicaron.';
COMMENT ON COLUMN seleccion.correccion.id_autor IS 'Quién corrigió.';
COMMENT ON COLUMN seleccion.correccion.corregida_en IS 'Cuándo corrigió.';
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

-- Permisos: el servicio trabaja con una cuenta de este rol, que no puede cambiar la estructura ni la auditoría.
-- En el despliegue, el rol y la cuenta los crea infra/postgres/crear-usuario.sh antes de esta migración.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sgac_aplicacion') THEN CREATE ROLE sgac_aplicacion NOLOGIN; END IF;
END $$;
GRANT USAGE ON SCHEMA seguridad, academico, normativa, seleccion, ayudantia, soporte TO sgac_aplicacion;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA seguridad, academico, normativa, seleccion, ayudantia, soporte TO sgac_aplicacion;
REVOKE INSERT, UPDATE, DELETE ON soporte.auditoria FROM sgac_aplicacion;
