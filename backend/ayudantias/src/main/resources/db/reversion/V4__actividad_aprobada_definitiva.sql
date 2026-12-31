DO $$ BEGIN EXECUTE replace(pg_get_functiondef('ayudantia.fn_validar_actividad()'::regprocedure), 'una actividad aprobada no cambia', 'una actividad aprobada no cambia; el docente debe observarla primero'); END $$;
DROP TRIGGER tg_controlar_estado ON ayudantia.actividad;
CREATE TRIGGER tg_controlar_estado BEFORE INSERT OR UPDATE OF estado ON ayudantia.actividad FOR EACH ROW EXECUTE FUNCTION soporte.fn_controlar_estado(
  'PENDIENTE', 'PENDIENTE>APROBADA', 'PENDIENTE>OBSERVADA', 'OBSERVADA>PENDIENTE', 'APROBADA>OBSERVADA');
