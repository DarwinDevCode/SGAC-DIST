import type { RolAsignado, SesionIniciada } from '../api/tipos';
import type { CodigoRol } from './roles';

export const rol = (idAsignacion: number, codigo: CodigoRol, nombreRol: string, ambito: string | null = null): RolAsignado =>
  ({ idAsignacion, rol: codigo, nombreRol, ambito, idUnidad: null, idCarrera: null });

export const sesionDe = (roles: RolAsignado[], cambios: Partial<SesionIniciada> = {}): SesionIniciada => ({
  token: 'token-1', segundosVigencia: 900, idUsuario: 1, nombres: 'Marco', apellidos: 'Cedeño', correo: 'marco.cedeno@uteq.edu.ec',
  debeCambiarClave: false, roles, idAsignacionActiva: roles[0]?.idAsignacion ?? null, ...cambios,
});
export const ADMINISTRADOR = rol(1, 'ADMINISTRADOR', 'Administrador');
export const DOCENTE = rol(2, 'DOCENTE', 'Docente', 'Facultad de Ciencias de la Computación y Diseño Digital');
