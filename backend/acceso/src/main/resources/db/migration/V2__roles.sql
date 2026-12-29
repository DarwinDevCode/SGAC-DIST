-- Roles que se asignan a una cuenta (RF-004)
INSERT INTO seguridad.rol (codigo, nombre, ambito) VALUES
  ('ADMINISTRADOR',    'Administrador',         'GLOBAL'),
  ('GESTOR_NORMATIVO', 'Gestor normativo',      'GLOBAL'),
  ('COORDINADOR',      'Coordinador de carrera','CARRERA'),
  ('DECANO',           'Decano',                'UNIDAD'),
  ('DOCENTE',          'Docente',               'PROPIO'),
  ('ESTUDIANTE',       'Estudiante',            'PROPIO');
