-- Regla propuesta el 28/12/2026, pendiente de confirmar con el tutor: dos períodos no comparten ningún día
ALTER TABLE academico.periodo_academico
  ADD CONSTRAINT ex_periodo_fechas EXCLUDE USING gist (daterange(fecha_inicio, fecha_fin, '[]') WITH &&);
