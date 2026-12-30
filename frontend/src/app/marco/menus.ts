import type { CodigoRol } from '../sesion/roles';

export interface ItemMenu { texto: string; ruta: string; icono: string; }
/** Sin título, el grupo se muestra al inicio del panel. */
export interface GrupoMenu { titulo?: string; items: ItemMenu[]; }

const i = (texto: string, ruta: string, icono: string): ItemMenu => ({ texto, ruta, icono });
const SELECCION = i('Selección', '/seleccion', 'clipboard-check');
const MI_CUENTA: GrupoMenu = { items: [i('Mi cuenta', '/inicio', 'circle-user')] };

/** Para el estudiante que ya fue designado (RF-027). */
export const DE_AYUDANTE: GrupoMenu = { titulo: 'Ayudante de cátedra', items: [i('Mis ayudantías', '/estudiante/ayudantias', 'graduation-cap')] };

/** Navegación por rol. Cada incremento agrega aquí los módulos que ya funcionan. */
export const MENUS: Record<CodigoRol, GrupoMenu[]> = {
  ADMINISTRADOR: [
    { titulo: 'Personas', items: [i('Usuarios y roles', '/administrador/usuarios', 'user-cog'), i('Docentes responsables', '/administrador/docentes', 'user-check')] },
    { titulo: 'Catálogos', items: [i('Períodos académicos', '/administrador/periodos', 'calendar-range'), i('Estructura académica', '/administrador/estructura', 'landmark')] },
    MI_CUENTA,
  ],
  GESTOR_NORMATIVO: [{ items: [i('Reglamentos', '/gestor/reglamentos', 'book-open'), i('Días no laborables', '/gestor/dias-no-laborables', 'calendar-off')] }, MI_CUENTA],
  COORDINADOR: [{ items: [i('Convocatorias', '/coordinador/convocatorias', 'megaphone'), i('Postulaciones', '/coordinador/postulaciones', 'file-text'), SELECCION, i('Ayudantías', '/coordinador/ayudantias', 'graduation-cap'), i('Historial', '/coordinador/historial', 'history')] }, MI_CUENTA],
  DECANO: [{ items: [i('Convocatorias', '/decano/convocatorias', 'megaphone'), SELECCION, i('Ayudantías', '/decano/ayudantias', 'graduation-cap'), i('Certificados', '/decano/certificados', 'badge-check'), i('Historial', '/decano/historial', 'history')] }, MI_CUENTA],
  DOCENTE: [
    { items: [i('Postulaciones', '/docente/postulaciones', 'file-text'), SELECCION] },
    { titulo: 'Ayudantías', items: [i('Mis ayudantes', '/docente/ayudantias', 'graduation-cap'), i('Actividades por validar', '/docente/actividades', 'list-checks'), i('Informes', '/docente/informes', 'clipboard-list')] },
    MI_CUENTA,
  ],
  ESTUDIANTE: [{ items: [i('Convocatorias', '/estudiante/convocatorias', 'megaphone'), i('Mis postulaciones', '/estudiante/postulaciones', 'file-text')] }, MI_CUENTA],
};
