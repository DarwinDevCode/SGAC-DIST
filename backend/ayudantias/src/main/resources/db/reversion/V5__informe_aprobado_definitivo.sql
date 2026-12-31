DO $$ BEGIN EXECUTE replace(pg_get_functiondef('ayudantia.fn_proteger_informe()'::regprocedure), 'un informe aprobado no cambia', 'un informe aprobado no cambia; el docente debe observarlo primero'); END $$;
DROP TRIGGER tg_controlar_estado ON ayudantia.informe_labores;
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON ayudantia.informe_labores FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'ENVIADO', 'ENVIADO>APROBADO', 'ENVIADO>OBSERVADO', 'OBSERVADO>ENVIADO', 'APROBADO>OBSERVADO');
