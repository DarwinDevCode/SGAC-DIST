-- El reemplazo sigue el orden de la calificación final (RN-17, RF-036). Queda escrito por qué se pasó al siguiente (C-6).
CREATE TABLE ayudantia.candidato_descartado (
  id_ayudantia      integer NOT NULL,
  id_postulacion    integer NOT NULL,
  motivo            varchar(500) NOT NULL,
  id_archivo        integer,
  id_registrado_por integer NOT NULL,
  registrado_en     timestamptz DEFAULT now() NOT NULL,
  CONSTRAINT pk_candidato_descartado PRIMARY KEY (id_ayudantia, id_postulacion),
  CONSTRAINT ck_candidato_descartado_motivo_texto CHECK (btrim(motivo) <> ''),
  CONSTRAINT fk_candidato_descartado_id_ayudantia FOREIGN KEY (id_ayudantia) REFERENCES ayudantia.ayudantia (id_ayudantia) ON DELETE RESTRICT,
  CONSTRAINT fk_candidato_descartado_id_postulacion FOREIGN KEY (id_postulacion) REFERENCES seleccion.postulacion (id_postulacion) ON DELETE RESTRICT,
  CONSTRAINT fk_candidato_descartado_id_archivo FOREIGN KEY (id_archivo) REFERENCES soporte.archivo (id_archivo) ON DELETE RESTRICT
);
COMMENT ON TABLE ayudantia.candidato_descartado IS 'Candidato a un reemplazo que no aceptó o no puede. Permite pasar al siguiente en el orden de la calificación final.';
COMMENT ON COLUMN ayudantia.candidato_descartado.id_ayudantia IS 'Ayudantía que dejó el cupo.';
COMMENT ON COLUMN ayudantia.candidato_descartado.id_postulacion IS 'Postulación del candidato.';
COMMENT ON COLUMN ayudantia.candidato_descartado.motivo IS 'Por qué no ocupa el cupo.';
COMMENT ON COLUMN ayudantia.candidato_descartado.id_archivo IS 'Documento que lo respalda, si existe.';
COMMENT ON COLUMN ayudantia.candidato_descartado.id_registrado_por IS 'Coordinador que lo registró.';
COMMENT ON COLUMN ayudantia.candidato_descartado.registrado_en IS 'Momento del registro.';
CREATE INDEX ix_candidato_descartado_postulacion ON ayudantia.candidato_descartado (id_postulacion);
CREATE TRIGGER tg_auditar AFTER INSERT OR UPDATE OR DELETE ON ayudantia.candidato_descartado FOR EACH ROW EXECUTE FUNCTION soporte.fn_auditar('id_ayudantia', 'id_postulacion');
GRANT SELECT, INSERT, UPDATE, DELETE ON ayudantia.candidato_descartado TO sgac_aplicacion;

-- A quién le toca: el mejor calificado del mismo concurso que alcanzó el mínimo, no ha sido ayudante en él, no se descartó
-- y no tiene ya el máximo de ayudantías del período (RN-13). Nulo si no queda nadie o el cupo ya se ocupó.
CREATE FUNCTION ayudantia.fn_siguiente_reemplazo(p_ayudantia integer) RETURNS integer LANGUAGE sql STABLE AS $$
  SELECT p.id_postulacion
    FROM ayudantia.ayudantia b JOIN seleccion.postulacion q ON q.id_postulacion = b.id_postulacion
    JOIN seleccion.postulacion p ON p.id_oferta = q.id_oferta JOIN seleccion.resultado r ON r.id_postulacion = p.id_postulacion
    JOIN seleccion.oferta o ON o.id_oferta = p.id_oferta JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN normativa.version_normativa n USING (id_version)
   WHERE b.id_ayudantia = p_ayudantia AND b.estado IN ('FINALIZADA_ANTICIPADA', 'TERMINADA_PERDIDA')
     AND NOT EXISTS (SELECT 1 FROM ayudantia.ayudantia x WHERE x.id_reemplaza_a = b.id_ayudantia)
     AND p.estado = 'NO_GANADORA' AND r.puntaje_total >= n.puntaje_minimo
     AND NOT EXISTS (SELECT 1 FROM ayudantia.ayudantia x WHERE x.id_postulacion = p.id_postulacion)
     AND NOT EXISTS (SELECT 1 FROM ayudantia.candidato_descartado d WHERE d.id_ayudantia = b.id_ayudantia AND d.id_postulacion = p.id_postulacion)
     AND (SELECT count(*) FROM ayudantia.ayudantia x JOIN seleccion.postulacion y USING (id_postulacion) JOIN seleccion.oferta z USING (id_oferta) JOIN seleccion.convocatoria w USING (id_convocatoria)
           WHERE x.estado = 'ACTIVA' AND y.id_estudiante = p.id_estudiante AND w.id_periodo = c.id_periodo) < n.max_ayudantias
   ORDER BY r.posicion, p.id_postulacion LIMIT 1
$$;
COMMENT ON FUNCTION ayudantia.fn_siguiente_reemplazo(integer) IS 'Postulación a la que le corresponde ocupar el cupo que dejó una ayudantía (RN-17).';

-- Se designa o se descarta solo a quien le toca. Lo de designar se suma a lo que ya comprueba tg_validar_ayudantia
CREATE FUNCTION ayudantia.fn_validar_orden_de_reemplazo() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_cupo integer;
BEGIN
  IF TG_TABLE_NAME = 'ayudantia' THEN v_cupo := NEW.id_reemplaza_a; ELSE v_cupo := NEW.id_ayudantia; END IF;
  IF ayudantia.fn_siguiente_reemplazo(v_cupo) IS DISTINCT FROM NEW.id_postulacion THEN
    RAISE EXCEPTION 'RN-17: el reemplazo sigue el orden de la calificación final' USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END $$;
-- Los disparadores de una tabla se ejecutan por orden alfabético: este va después de tg_validar_ayudantia y tg_validar_cupo, que dan un motivo más preciso
CREATE TRIGGER tg_validar_orden_de_reemplazo BEFORE INSERT ON ayudantia.ayudantia
  FOR EACH ROW WHEN (NEW.id_reemplaza_a IS NOT NULL) EXECUTE FUNCTION ayudantia.fn_validar_orden_de_reemplazo();
CREATE TRIGGER tg_validar_orden_de_reemplazo BEFORE INSERT ON ayudantia.candidato_descartado
  FOR EACH ROW EXECUTE FUNCTION ayudantia.fn_validar_orden_de_reemplazo();
