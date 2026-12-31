-- Una actividad aprobada ya no pasa a observada: ese paso no está en la ERS y reducía horas validadas (RF-030, RN-21).
DROP TRIGGER tg_controlar_estado ON ayudantia.actividad;
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON ayudantia.actividad FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'PENDIENTE', 'PENDIENTE>APROBADA', 'PENDIENTE>OBSERVADA', 'OBSERVADA>PENDIENTE');
-- El mensaje indicaba observarla primero; lo demás de la función queda igual
DO $$ BEGIN EXECUTE replace(pg_get_functiondef('ayudantia.fn_validar_actividad()'::regprocedure), 'no cambia; el docente debe observarla primero', 'no cambia'); END $$;
