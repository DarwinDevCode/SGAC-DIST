-- Un informe de labores aprobado ya no pasa a observado: ese paso no está en la ERS (RF-033).
DROP TRIGGER tg_controlar_estado ON ayudantia.informe_labores;
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON ayudantia.informe_labores FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'ENVIADO', 'ENVIADO>APROBADO', 'ENVIADO>OBSERVADO', 'OBSERVADO>ENVIADO');
-- El mensaje indicaba observarlo primero; lo demás de la función queda igual
DO $$ BEGIN EXECUTE replace(pg_get_functiondef('ayudantia.fn_proteger_informe()'::regprocedure), 'no cambia; el docente debe observarlo primero', 'no cambia'); END $$;
