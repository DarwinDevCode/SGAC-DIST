export type CodigoRol = 'ADMINISTRADOR' | 'GESTOR_NORMATIVO' | 'COORDINADOR' | 'DECANO' | 'DOCENTE' | 'ESTUDIANTE';

/** @param ambito a qué parte de la Facultad se limita el rol */
export interface DefRol { codigo: CodigoRol; nombre: string; ambito: 'unidad' | 'carrera' | null; }

export const ROLES: DefRol[] = [
  { codigo: 'ADMINISTRADOR', nombre: 'Administrador', ambito: null },
  { codigo: 'GESTOR_NORMATIVO', nombre: 'Gestor normativo', ambito: null },
  { codigo: 'COORDINADOR', nombre: 'Coordinador de carrera', ambito: 'carrera' },
  { codigo: 'DECANO', nombre: 'Decano', ambito: 'unidad' },
  { codigo: 'DOCENTE', nombre: 'Docente', ambito: 'unidad' },
  { codigo: 'ESTUDIANTE', nombre: 'Estudiante', ambito: null },
];

export const inicioDe = (rol: string | undefined): string => (rol === 'ADMINISTRADOR' ? '/administrador/usuarios' : '/inicio');
