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

const INICIOS: Record<string, string> = { ADMINISTRADOR: '/administrador/usuarios', COORDINADOR: '/coordinador/convocatorias', DOCENTE: '/docente/postulaciones', ESTUDIANTE: '/estudiante/convocatorias', DECANO: '/decano/ayudantias', GESTOR_NORMATIVO: '/gestor/reglamentos' };
export const inicioDe = (rol: string | undefined): string => INICIOS[rol ?? ''] ?? '/inicio';
