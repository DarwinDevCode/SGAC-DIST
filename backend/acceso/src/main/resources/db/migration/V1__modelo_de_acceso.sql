-- Base del servicio Acceso: cuentas, roles y catálogos académicos.
-- Sale del modelo v1.1 (BD-07) con los cambios aprobados C-1, C-3 y C-5.

CREATE SCHEMA seguridad;
COMMENT ON SCHEMA seguridad IS 'Cuentas, roles con ámbito y restablecimiento de contraseñas (M1).';

CREATE SCHEMA academico;
COMMENT ON SCHEMA academico IS 'Estructura académica y personas que participan en el proceso (M2).';

CREATE SCHEMA soporte;
COMMENT ON SCHEMA soporte IS 'Bandeja de salida de eventos y auditoría del servicio.';

-- Fecha en Ecuador continental. Se crea antes que las tablas porque es un valor predeterminado
CREATE FUNCTION soporte.fn_fecha_local(p_momento timestamptz DEFAULT now()) RETURNS date LANGUAGE sql STABLE AS $$
  SELECT (p_momento AT TIME ZONE 'America/Guayaquil')::date
$$;
COMMENT ON FUNCTION soporte.fn_fecha_local(timestamptz) IS 'Fecha en Ecuador continental, sin depender de la zona horaria del servidor.';

CREATE TABLE seguridad.usuario (
  id_usuario         integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  cedula             varchar(20),
  titulo             varchar(20),
  nombres            varchar(100) NOT NULL,
  apellidos          varchar(100) NOT NULL,
  correo             varchar(150) NOT NULL,
  clave_hash         varchar(255),
  debe_cambiar_clave boolean DEFAULT false NOT NULL,
  estado             varchar(10) DEFAULT 'PENDIENTE' NOT NULL,
  intentos_fallidos  smallint DEFAULT 0 NOT NULL,
  bloqueado_hasta    timestamptz,
  creado_en          timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_usuario PRIMARY KEY (id_usuario),
  CONSTRAINT uq_usuario_cedula UNIQUE (cedula),
  CONSTRAINT uq_usuario_correo UNIQUE (correo),
  CONSTRAINT ck_usuario_cedula CHECK (cedula~'^[0-9A-Z]{5,20}$'),
  CONSTRAINT ck_usuario_nombres_texto CHECK (btrim(nombres) <> ''),
  CONSTRAINT ck_usuario_apellidos_texto CHECK (btrim(apellidos) <> ''),
  CONSTRAINT ck_usuario_estado CHECK (estado IN ('PENDIENTE', 'ACTIVO', 'INACTIVO')),
  CONSTRAINT ck_usuario_intentos_fallidos CHECK (intentos_fallidos>=0),
  CONSTRAINT ck_usuario_correo CHECK (correo = lower(correo) AND correo ~ '^[^@[:space:]]+@[^@[:space:]]+$'),
  CONSTRAINT ck_usuario_cuenta_completa CHECK (estado = 'PENDIENTE' OR (cedula IS NOT NULL AND clave_hash IS NOT NULL))
);

CREATE TABLE seguridad.rol (
  id_rol integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  codigo varchar(20) NOT NULL,
  nombre varchar(60) NOT NULL,
  ambito varchar(10) NOT NULL,
  CONSTRAINT pk_rol PRIMARY KEY (id_rol),
  CONSTRAINT uq_rol_codigo UNIQUE (codigo),
  CONSTRAINT ck_rol_ambito CHECK (ambito IN ('GLOBAL', 'UNIDAD', 'CARRERA', 'PROPIO'))
);

CREATE TABLE seguridad.usuario_rol (
  id_usuario_rol  integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_usuario      integer NOT NULL,
  id_rol          integer NOT NULL,
  id_unidad       integer,
  id_carrera      integer,
  desde           date DEFAULT soporte.fn_fecha_local() NOT NULL,
  hasta           date,
  id_asignado_por integer,
  CONSTRAINT pk_usuario_rol PRIMARY KEY (id_usuario_rol),
  CONSTRAINT ck_usuario_rol_fechas CHECK (hasta IS NULL OR hasta >= desde),
  CONSTRAINT ck_usuario_rol_ambito CHECK (num_nonnulls(id_unidad, id_carrera) <= 1)
);

CREATE TABLE seguridad.restablecimiento_clave (
  id_restablecimiento integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_usuario          integer NOT NULL,
  token_hash          char(64) NOT NULL,
  creado_en           timestamptz DEFAULT now() NOT NULL,
  vence_en            timestamptz NOT NULL,
  usado_en            timestamptz,
  id_solicitado_por   integer NOT NULL,
  CONSTRAINT pk_restablecimiento_clave PRIMARY KEY (id_restablecimiento),
  CONSTRAINT uq_restablecimiento_token UNIQUE (token_hash),
  CONSTRAINT ck_restablecimiento_fechas CHECK (vence_en > creado_en AND (usado_en IS NULL OR usado_en >= creado_en))
);

CREATE TABLE academico.unidad_academica (
  id_unidad integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  nombre    varchar(150) NOT NULL,
  activo    boolean DEFAULT true NOT NULL,
  CONSTRAINT pk_unidad_academica PRIMARY KEY (id_unidad),
  CONSTRAINT uq_unidad_nombre UNIQUE (nombre)
);

CREATE TABLE academico.carrera (
  id_carrera integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_unidad  integer NOT NULL,
  codigo     varchar(20) NOT NULL,
  nombre     varchar(150) NOT NULL,
  activo     boolean DEFAULT true NOT NULL,
  CONSTRAINT pk_carrera PRIMARY KEY (id_carrera),
  CONSTRAINT uq_carrera_codigo UNIQUE (codigo),
  CONSTRAINT uq_carrera_nombre UNIQUE (id_unidad, nombre)
);

CREATE TABLE academico.periodo_academico (
  id_periodo   integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  nombre       varchar(100) NOT NULL,
  fecha_inicio date NOT NULL,
  fecha_fin    date NOT NULL,
  vigente      boolean DEFAULT false NOT NULL,
  CONSTRAINT pk_periodo_academico PRIMARY KEY (id_periodo),
  CONSTRAINT uq_periodo_nombre UNIQUE (nombre),
  CONSTRAINT ck_periodo_fechas CHECK (fecha_fin > fecha_inicio),
  CONSTRAINT ex_periodo_vigente EXCLUDE USING btree (vigente WITH =) WHERE (vigente) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE academico.asignatura (
  id_asignatura integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_carrera    integer NOT NULL,
  codigo        varchar(20) NOT NULL,
  nombre        varchar(150) NOT NULL,
  nivel         smallint NOT NULL,
  activo        boolean DEFAULT true NOT NULL,
  CONSTRAINT pk_asignatura PRIMARY KEY (id_asignatura),
  CONSTRAINT uq_asignatura_codigo UNIQUE (id_carrera, codigo),
  CONSTRAINT ck_asignatura_nivel CHECK (nivel BETWEEN 1 AND 12)
);

CREATE TABLE academico.docente (
  id_docente integer NOT NULL,
  id_unidad  integer NOT NULL,
  activo     boolean DEFAULT true NOT NULL,
  CONSTRAINT pk_docente PRIMARY KEY (id_docente)
);

CREATE TABLE academico.estudiante (
  id_estudiante integer NOT NULL,
  id_carrera    integer,
  CONSTRAINT pk_estudiante PRIMARY KEY (id_estudiante)
);

CREATE TABLE academico.responsable_asignatura (
  id_responsable integer GENERATED ALWAYS AS IDENTITY NOT NULL,
  id_asignatura  integer NOT NULL,
  id_periodo     integer NOT NULL,
  id_docente     integer NOT NULL,
  CONSTRAINT pk_responsable_asignatura PRIMARY KEY (id_responsable),
  CONSTRAINT uq_responsable UNIQUE (id_asignatura, id_periodo)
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

ALTER TABLE seguridad.usuario_rol
  ADD CONSTRAINT fk_usuario_rol_id_usuario FOREIGN KEY (id_usuario) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_usuario_rol_id_rol FOREIGN KEY (id_rol) REFERENCES seguridad.rol (id_rol) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_usuario_rol_id_unidad FOREIGN KEY (id_unidad) REFERENCES academico.unidad_academica (id_unidad) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_usuario_rol_id_carrera FOREIGN KEY (id_carrera) REFERENCES academico.carrera (id_carrera) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_usuario_rol_id_asignado_por FOREIGN KEY (id_asignado_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE seguridad.restablecimiento_clave
  ADD CONSTRAINT fk_restablecimiento_clave_id_usuario FOREIGN KEY (id_usuario) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_restablecimiento_clave_id_solicitado_por FOREIGN KEY (id_solicitado_por) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

ALTER TABLE academico.carrera
  ADD CONSTRAINT fk_carrera_id_unidad FOREIGN KEY (id_unidad) REFERENCES academico.unidad_academica (id_unidad) ON DELETE RESTRICT;

ALTER TABLE academico.asignatura
  ADD CONSTRAINT fk_asignatura_id_carrera FOREIGN KEY (id_carrera) REFERENCES academico.carrera (id_carrera) ON DELETE RESTRICT;

ALTER TABLE academico.docente
  ADD CONSTRAINT fk_docente_id_docente FOREIGN KEY (id_docente) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_docente_id_unidad FOREIGN KEY (id_unidad) REFERENCES academico.unidad_academica (id_unidad) ON DELETE RESTRICT;

ALTER TABLE academico.estudiante
  ADD CONSTRAINT fk_estudiante_id_estudiante FOREIGN KEY (id_estudiante) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_estudiante_id_carrera FOREIGN KEY (id_carrera) REFERENCES academico.carrera (id_carrera) ON DELETE RESTRICT;

ALTER TABLE academico.responsable_asignatura
  ADD CONSTRAINT fk_responsable_asignatura_id_asignatura FOREIGN KEY (id_asignatura) REFERENCES academico.asignatura (id_asignatura) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_responsable_asignatura_id_periodo FOREIGN KEY (id_periodo) REFERENCES academico.periodo_academico (id_periodo) ON DELETE RESTRICT,
  ADD CONSTRAINT fk_responsable_asignatura_id_docente FOREIGN KEY (id_docente) REFERENCES academico.docente (id_docente) ON DELETE RESTRICT;

ALTER TABLE soporte.auditoria
  ADD CONSTRAINT fk_auditoria_id_usuario FOREIGN KEY (id_usuario) REFERENCES seguridad.usuario (id_usuario) ON DELETE RESTRICT;

CREATE UNIQUE INDEX uq_usuario_rol_activo ON seguridad.usuario_rol (id_usuario, id_rol, id_unidad, id_carrera) NULLS NOT DISTINCT WHERE hasta IS NULL;
CREATE INDEX ix_usuario_rol_carrera ON seguridad.usuario_rol (id_carrera) WHERE hasta IS NULL AND id_carrera IS NOT NULL;
CREATE INDEX ix_usuario_rol_unidad ON seguridad.usuario_rol (id_unidad) WHERE hasta IS NULL AND id_unidad IS NOT NULL;
CREATE INDEX ix_restablecimiento_usuario ON seguridad.restablecimiento_clave (id_usuario);
CREATE INDEX ix_estudiante_carrera ON academico.estudiante (id_carrera);
CREATE INDEX ix_responsable_docente ON academico.responsable_asignatura (id_docente, id_periodo);
CREATE INDEX ix_evento_pendiente ON soporte.evento (id_evento) WHERE procesado_en IS NULL;
CREATE INDEX ix_auditoria_registro ON soporte.auditoria (tabla, id_registro);
CREATE INDEX ix_auditoria_usuario ON soporte.auditoria (id_usuario, ocurrido_en DESC);

-- El ámbito de una asignación corresponde al que define el rol (RF-004)
CREATE FUNCTION seguridad.fn_validar_ambito_rol() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_ambito text;
BEGIN
  SELECT ambito INTO v_ambito FROM seguridad.rol WHERE id_rol = NEW.id_rol;
  IF (v_ambito = 'UNIDAD') <> (NEW.id_unidad IS NOT NULL)
     OR (v_ambito = 'CARRERA') <> (NEW.id_carrera IS NOT NULL) THEN
    RAISE EXCEPTION 'RF-004: el ámbito indicado no corresponde al rol (%)', v_ambito USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER tg_validar_ambito BEFORE INSERT OR UPDATE ON seguridad.usuario_rol
  FOR EACH ROW EXECUTE FUNCTION seguridad.fn_validar_ambito_rol();

-- fn_proteger_asignatura no se crea: las ofertas están en la base de Concurso. El servicio las consulta antes de cambiar la carrera (B1, sección 5).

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
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON academico.unidad_academica FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_unidad');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON academico.carrera FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_carrera');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON academico.periodo_academico FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_periodo');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON academico.asignatura FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_asignatura');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON academico.docente FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_docente');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON academico.responsable_asignatura FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_responsable');
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON seguridad.usuario_rol FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_usuario_rol');
-- En las cuentas no se auditan los intentos de ingreso, que cambian en cada error de contraseña
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OF cedula, titulo, nombres, apellidos, correo, clave_hash, estado, debe_cambiar_clave OR DELETE
  ON seguridad.usuario FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_usuario');

CREATE FUNCTION soporte.fn_solo_insercion() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'RNF-003: la auditoría no se modifica ni se borra' USING ERRCODE = '42501';
END $$;
CREATE TRIGGER tg_solo_insercion BEFORE UPDATE OR DELETE OR TRUNCATE ON soporte.auditoria
  FOR EACH STATEMENT EXECUTE FUNCTION soporte.fn_solo_insercion();

COMMENT ON TABLE seguridad.usuario IS 'Persona con cuenta en el sistema. Es el único lugar donde se guardan nombres, cédula y correo.';
COMMENT ON COLUMN seguridad.usuario.id_usuario IS 'Identificador de la cuenta.';
COMMENT ON COLUMN seguridad.usuario.cedula IS 'Documento de identidad. Es obligatorio salvo en cuentas pendientes.';
COMMENT ON COLUMN seguridad.usuario.titulo IS 'Título que antecede al nombre en actas y certificados.';
COMMENT ON COLUMN seguridad.usuario.nombres IS 'Nombres.';
COMMENT ON COLUMN seguridad.usuario.apellidos IS 'Apellidos.';
COMMENT ON COLUMN seguridad.usuario.correo IS 'Correo institucional en minúsculas; identifica al usuario al iniciar sesión.';
COMMENT ON COLUMN seguridad.usuario.clave_hash IS 'Contraseña derivada con una función de una sola vía; nunca el texto original.';
COMMENT ON COLUMN seguridad.usuario.debe_cambiar_clave IS 'Obliga a cambiar la contraseña en el siguiente ingreso.';
COMMENT ON COLUMN seguridad.usuario.estado IS 'Situación de la cuenta. Pendiente: creada al cargar la lista de un grupo y aún sin contraseña.';
COMMENT ON COLUMN seguridad.usuario.intentos_fallidos IS 'Ingresos fallidos consecutivos.';
COMMENT ON COLUMN seguridad.usuario.bloqueado_hasta IS 'Fin del bloqueo temporal por intentos fallidos.';
COMMENT ON COLUMN seguridad.usuario.creado_en IS 'Fecha y hora de creación.';
COMMENT ON TABLE seguridad.rol IS 'Rol base que puede asignarse a una cuenta. Los roles de comisión y de ayudante no se asignan: se deducen de sus registros.';
COMMENT ON COLUMN seguridad.rol.id_rol IS 'Identificador del rol.';
COMMENT ON COLUMN seguridad.rol.codigo IS 'Código que usa la aplicación (por ejemplo, COORDINADOR).';
COMMENT ON COLUMN seguridad.rol.nombre IS 'Nombre visible.';
COMMENT ON COLUMN seguridad.rol.ambito IS 'Alcance de los datos que el rol puede ver.';
COMMENT ON TABLE seguridad.usuario_rol IS 'Asignación de un rol a una cuenta, con su ámbito y su período de validez.';
COMMENT ON COLUMN seguridad.usuario_rol.id_usuario_rol IS 'Identificador de la asignación.';
COMMENT ON COLUMN seguridad.usuario_rol.id_usuario IS 'Cuenta que recibe el rol.';
COMMENT ON COLUMN seguridad.usuario_rol.id_rol IS 'Rol asignado.';
COMMENT ON COLUMN seguridad.usuario_rol.id_unidad IS 'Unidad a la que se limita (roles de ámbito UNIDAD).';
COMMENT ON COLUMN seguridad.usuario_rol.id_carrera IS 'Carrera a la que se limita (roles de ámbito CARRERA).';
COMMENT ON COLUMN seguridad.usuario_rol.desde IS 'Inicio de la asignación.';
COMMENT ON COLUMN seguridad.usuario_rol.hasta IS 'Primer día en que deja de estar activa; nulo mientras lo está.';
COMMENT ON COLUMN seguridad.usuario_rol.id_asignado_por IS 'Administrador que asignó el rol; nulo en el registro propio del estudiante.';
COMMENT ON TABLE seguridad.restablecimiento_clave IS 'Solicitud de restablecimiento de contraseña con enlace de un solo uso.';
COMMENT ON COLUMN seguridad.restablecimiento_clave.id_restablecimiento IS 'Identificador de la solicitud.';
COMMENT ON COLUMN seguridad.restablecimiento_clave.id_usuario IS 'Cuenta cuya contraseña se restablece.';
COMMENT ON COLUMN seguridad.restablecimiento_clave.token_hash IS 'Huella SHA-256 del código del enlace; el código no se guarda.';
COMMENT ON COLUMN seguridad.restablecimiento_clave.creado_en IS 'Momento de la solicitud.';
COMMENT ON COLUMN seguridad.restablecimiento_clave.vence_en IS 'Momento en que caduca (24 horas).';
COMMENT ON COLUMN seguridad.restablecimiento_clave.usado_en IS 'Momento en que se usó.';
COMMENT ON COLUMN seguridad.restablecimiento_clave.id_solicitado_por IS 'Quién lo pidió: el titular o el administrador.';
COMMENT ON TABLE academico.unidad_academica IS 'Facultad o unidad académica.';
COMMENT ON COLUMN academico.unidad_academica.id_unidad IS 'Identificador de la unidad.';
COMMENT ON COLUMN academico.unidad_academica.nombre IS 'Nombre oficial.';
COMMENT ON COLUMN academico.unidad_academica.activo IS 'Disponible para nuevos registros.';
COMMENT ON TABLE academico.carrera IS 'Carrera de una unidad académica.';
COMMENT ON COLUMN academico.carrera.id_carrera IS 'Identificador de la carrera.';
COMMENT ON COLUMN academico.carrera.id_unidad IS 'Unidad a la que pertenece.';
COMMENT ON COLUMN academico.carrera.codigo IS 'Código de la carrera.';
COMMENT ON COLUMN academico.carrera.nombre IS 'Nombre de la carrera.';
COMMENT ON COLUMN academico.carrera.activo IS 'Disponible para nuevas convocatorias.';
COMMENT ON TABLE academico.periodo_academico IS 'Período académico en el que se ejecutan las ayudantías.';
COMMENT ON COLUMN academico.periodo_academico.id_periodo IS 'Identificador del período.';
COMMENT ON COLUMN academico.periodo_academico.nombre IS 'Nombre del período.';
COMMENT ON COLUMN academico.periodo_academico.fecha_inicio IS 'Primer día.';
COMMENT ON COLUMN academico.periodo_academico.fecha_fin IS 'Último día.';
COMMENT ON COLUMN academico.periodo_academico.vigente IS 'Indica el período en curso.';
COMMENT ON TABLE academico.asignatura IS 'Asignatura de la malla de una carrera.';
COMMENT ON COLUMN academico.asignatura.id_asignatura IS 'Identificador de la asignatura.';
COMMENT ON COLUMN academico.asignatura.id_carrera IS 'Carrera a la que pertenece.';
COMMENT ON COLUMN academico.asignatura.codigo IS 'Código de la asignatura.';
COMMENT ON COLUMN academico.asignatura.nombre IS 'Nombre de la asignatura.';
COMMENT ON COLUMN academico.asignatura.nivel IS 'Semestre de la malla.';
COMMENT ON COLUMN academico.asignatura.activo IS 'Disponible para nuevas convocatorias.';
COMMENT ON TABLE academico.docente IS 'Usuario que ejerce como docente. Comparte identificador con su cuenta.';
COMMENT ON COLUMN academico.docente.id_docente IS 'Identificador; es el mismo de la cuenta.';
COMMENT ON COLUMN academico.docente.id_unidad IS 'Unidad académica a la que está adscrito.';
COMMENT ON COLUMN academico.docente.activo IS 'Puede recibir nuevas asignaturas.';
COMMENT ON TABLE academico.estudiante IS 'Usuario que participa como estudiante: postulante, ayudante o integrante de un grupo. Comparte identificador con su cuenta.';
COMMENT ON COLUMN academico.estudiante.id_estudiante IS 'Identificador; es el mismo de la cuenta.';
COMMENT ON COLUMN academico.estudiante.id_carrera IS 'Carrera que cursa; se completa al postular o al cargar la lista de un grupo.';
COMMENT ON TABLE academico.responsable_asignatura IS 'Docente responsable de una asignatura en un período.';
COMMENT ON COLUMN academico.responsable_asignatura.id_responsable IS 'Identificador de la asignación.';
COMMENT ON COLUMN academico.responsable_asignatura.id_asignatura IS 'Asignatura.';
COMMENT ON COLUMN academico.responsable_asignatura.id_periodo IS 'Período académico.';
COMMENT ON COLUMN academico.responsable_asignatura.id_docente IS 'Docente responsable.';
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
COMMENT ON COLUMN soporte.evento.uid IS 'Identificador del evento para los demás servicios.';

-- Permisos: el servicio trabaja con una cuenta de este rol, que no puede cambiar la estructura ni la auditoría.
-- En el despliegue, el rol y la cuenta los crea infra/postgres/crear-usuario.sh antes de esta migración.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sgac_aplicacion') THEN CREATE ROLE sgac_aplicacion NOLOGIN; END IF;
END $$;
GRANT USAGE ON SCHEMA seguridad, academico, soporte TO sgac_aplicacion;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA seguridad, academico, soporte TO sgac_aplicacion;
REVOKE INSERT, UPDATE, DELETE ON soporte.auditoria FROM sgac_aplicacion;
