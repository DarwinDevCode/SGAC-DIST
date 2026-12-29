-- Roles que asigna Acceso: los mismos de su migración V2, con sus identificadores
INSERT INTO seguridad.rol (id_rol, codigo, nombre, ambito) VALUES
  (1, 'ADMINISTRADOR',    'Administrador',         'GLOBAL'),
  (2, 'GESTOR_NORMATIVO', 'Gestor normativo',      'GLOBAL'),
  (3, 'COORDINADOR',      'Coordinador de carrera','CARRERA'),
  (4, 'DECANO',           'Decano',                'UNIDAD'),
  (5, 'DOCENTE',          'Docente',               'PROPIO'),
  (6, 'ESTUDIANTE',       'Estudiante',            'PROPIO');

-- El reglamento queda en borrador: para activarlo hacen falta la resolución que lo aprueba y su fecha de vigencia (RN-26),
-- que deben confirmarse con la Facultad.

-- Reglamento vigente: condiciones y plazos (Arts. 7, 12, 17, 18, 21, 23, 28, 30 y 31)
INSERT INTO normativa.version_normativa
  (nombre, puntaje_minimo, max_postulaciones, max_ayudantias, quorum_comision, dias_inscripcion, dias_citacion,
   minutos_exposicion, minutos_preguntas, periodicidad_informe, umbral_incumplimientos, meses_inhabilitacion)
VALUES ('Reglamento de Ayudantes de Cátedra e Investigación, texto reformado', 25, 1, 1, 3, 5, 7, 20, 10, 'MENSUAL', 2, NULL);

-- Requisitos de postulación (Art. 15)
INSERT INTO normativa.requisito (id_version, literal, descripcion, articulo, condicion, responsable)
SELECT v.id_version, x.* FROM normativa.version_normativa v, (VALUES
  ('a', 'Ser estudiante regular con al menos el 25 % de la malla aprobada', 'Art. 15 a)', 'SIEMPRE', 'COORDINADOR'),
  ('b', 'Cumplir la normativa de prácticas preprofesionales, si la ayudantía se aplica como práctica laboral', 'Art. 15 b)', 'PRACTICA_LABORAL', 'COORDINADOR'),
  ('c', 'No tener sanciones disciplinarias', 'Art. 15 c)', 'SIEMPRE', 'COORDINADOR'),
  ('d', 'Tener una calificación de la asignatura superior al promedio de notas de la asignatura en el período de aprobación', 'Art. 15 d)', 'SIEMPRE', 'COORDINADOR'),
  ('e', 'Presentar el horario de clases con las horas de ayudantía', 'Art. 15 e)', 'SIEMPRE', 'COORDINADOR'),
  ('f', 'Contar con el aval escrito del docente', 'Art. 15 f)', 'SIEMPRE', 'DOCENTE'),
  ('g', 'Contar con la certificación del coordinador de carrera', 'Art. 15 g)', 'SIEMPRE', 'COORDINADOR')
) AS x(literal, descripcion, articulo, condicion, responsable);

-- Documentos de la postulación (RF-012, S3) y requisitos que respaldan
INSERT INTO normativa.tipo_documento (id_version, nombre, obligatorio, orden)
SELECT v.id_version, x.* FROM normativa.version_normativa v, (VALUES
  ('Horario de clases', true, 1), ('Certificado de no sanción', true, 2),
  ('Récord académico', true, 3), ('Certificados de cursos o seminarios', false, 4)
) AS x(nombre, obligatorio, orden);
INSERT INTO normativa.formato_documento (id_tipo_documento, formato)
SELECT t.id_tipo_documento, f FROM normativa.tipo_documento t, unnest(ARRAY['PDF', 'JPG', 'PNG']) f;
INSERT INTO normativa.requisito_documento (id_requisito, id_tipo_documento)
SELECT r.id_requisito, t.id_tipo_documento
  FROM (VALUES ('a', 'Récord académico'), ('d', 'Récord académico'), ('c', 'Certificado de no sanción'), ('e', 'Horario de clases')) AS x(literal, documento)
  JOIN normativa.requisito r ON r.literal = x.literal
  JOIN normativa.tipo_documento t ON t.nombre = x.documento AND t.id_version = r.id_version;

-- Modelo de evaluación (Arts. 16 y 19)
INSERT INTO normativa.componente_evaluacion (id_version, nombre, puntaje_maximo, modo_calificacion, orden)
SELECT v.id_version, x.* FROM normativa.version_normativa v, (VALUES ('Méritos', 20, 'UNICA', 1), ('Oposición', 20, 'PROMEDIO', 2)) AS x(n, p, m, o);
INSERT INTO normativa.rubro (id_componente, literal, nombre, tipo_calculo, puntaje_maximo, puntos_por_unidad, ventana_meses)
SELECT c.id_componente, x.literal, x.nombre, x.tipo, x.maximo, x.unidad, x.meses
  FROM (VALUES
    ('Méritos',   'a', 'Calificación final de la asignatura',                               'RANGO',           10, NULL::numeric, NULL::smallint),
    ('Méritos',   'b', 'Promedio de cada semestre cursado',                                 'RANGO_ACUMULADO',  4, NULL, NULL),
    ('Méritos',   'c', 'Semestres de colaboración académica en cátedras relacionadas',      'POR_UNIDAD',       4, 2, 24),
    ('Méritos',   'd', 'Seminarios o cursos recibidos y representaciones de la materia',    'POR_UNIDAD',       2, 1, 24),
    ('Oposición', 'a', 'Material impreso, digital y didáctico',                             'DIRECTO',         10, NULL, NULL),
    ('Oposición', 'b', 'Calidad de la exposición',                                          'DIRECTO',          4, NULL, NULL),
    ('Oposición', 'c', 'Pertinencia de las respuestas',                                     'DIRECTO',          6, NULL, NULL)
  ) AS x(componente, literal, nombre, tipo, maximo, unidad, meses)
  JOIN normativa.componente_evaluacion c ON c.nombre = x.componente;
INSERT INTO normativa.rango_rubro (id_rubro, desde, hasta, puntos)
SELECT r.id_rubro, x.desde, x.hasta, CASE r.literal WHEN 'a' THEN x.puntos_a ELSE x.puntos_b END
  FROM (VALUES (9.50, 10.00, 10, 1.00), (9.00, 9.49, 9, 0.75), (8.50, 8.99, 8, 0.50), (8.00, 8.49, 7, 0.25), (7.10, 7.99, 5, 0.10))
       AS x(desde, hasta, puntos_a, puntos_b)
  CROSS JOIN normativa.rubro r JOIN normativa.componente_evaluacion c USING (id_componente)
 WHERE c.nombre = 'Méritos' AND r.literal IN ('a', 'b');

-- Desempate (Art. 22, S6)
INSERT INTO normativa.criterio_desempate (id_version, orden, descripcion, id_componente)
SELECT id_version, 1, 'Mayor puntaje en la oposición', id_componente FROM normativa.componente_evaluacion WHERE nombre = 'Oposición'
UNION ALL
SELECT id_version, 2, 'Criterios restantes del Art. 22, aplicados por la comisión', NULL FROM normativa.version_normativa;

-- Modalidades (Art. 7, S1), comisión (Art. 23) y causales (Art. 31, S18)
INSERT INTO normativa.modalidad (id_version, nombre, horas_min, horas_max, practica_laboral)
SELECT id_version, x.* FROM normativa.version_normativa, (VALUES ('Docencia', 5, 10, false), ('Práctica laboral', 0, 20, true)) AS x(n, a, b, p);
INSERT INTO normativa.cargo_comision (id_version, nombre, descripcion)
SELECT id_version, x.* FROM normativa.version_normativa, (VALUES
  ('Presidente', 'Decano o su delegado'), ('Integrante', 'Coordinador de carrera'), ('Secretario', 'Profesor especialista de la materia')) AS x(n, d);
INSERT INTO normativa.causal_terminacion (id_version, tipo, descripcion, articulo)
SELECT id_version, x.* FROM normativa.version_normativa, (VALUES
  ('PERDIDA', 'Incumplir las tareas asignadas más de dos veces', 'Art. 31'),
  ('PERDIDA', 'Faltas disciplinarias', 'Art. 31'),
  ('PERDIDA', 'Inasistencia a capacitaciones convocadas', 'Art. 31'),
  ('FINALIZACION', 'Renuncia', 'Supuesto S18'),
  ('FINALIZACION', 'Egreso', 'Supuesto S18'),
  ('FINALIZACION', 'Pérdida de la condición de estudiante regular', 'Supuesto S18')) AS x(t, d, a);
