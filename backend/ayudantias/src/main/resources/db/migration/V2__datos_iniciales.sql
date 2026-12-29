-- Roles que asigna Acceso: los mismos de su migración V2, con sus identificadores
INSERT INTO seguridad.rol (id_rol, codigo, nombre, ambito) VALUES
  (1, 'ADMINISTRADOR',    'Administrador',         'GLOBAL'),
  (2, 'GESTOR_NORMATIVO', 'Gestor normativo',      'GLOBAL'),
  (3, 'COORDINADOR',      'Coordinador de carrera','CARRERA'),
  (4, 'DECANO',           'Decano',                'UNIDAD'),
  (5, 'DOCENTE',          'Docente',               'PROPIO'),
  (6, 'ESTUDIANTE',       'Estudiante',            'PROPIO');

INSERT INTO ayudantia.tipo_actividad (nombre) VALUES
  ('Acompañamiento tutorial'), ('Preparación de recursos'), ('Apoyo en prácticas');
