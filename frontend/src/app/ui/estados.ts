export type Tono = 'exito' | 'aviso' | 'error' | 'info' | 'neutro';
export interface DefEstado { etiqueta: string; tono: Tono; icono: string; }

/** Cómo se muestra cada estado. Nunca se comunica solo con color: la insignia lleva icono y texto. */
export const ESTADOS: Record<string, DefEstado> = {
  'cuenta.activa': { etiqueta: 'Activa', tono: 'exito', icono: 'user-check' },
  'cuenta.desactivada': { etiqueta: 'Desactivada', tono: 'neutro', icono: 'user-minus' },
  'periodo.vigente': { etiqueta: 'Vigente', tono: 'exito', icono: 'circle-check' },
  'convocatoria.BORRADOR': { etiqueta: 'Borrador', tono: 'neutro', icono: 'pencil' },
  'convocatoria.PUBLICADA': { etiqueta: 'Publicada', tono: 'neutro', icono: 'calendar' },
  'convocatoria.INSCRIPCION_ABIERTA': { etiqueta: 'Inscripción abierta', tono: 'info', icono: 'megaphone' },
  'convocatoria.INSCRIPCION_CERRADA': { etiqueta: 'Inscripción cerrada', tono: 'neutro', icono: 'lock' },
  'convocatoria.RESULTADOS_PUBLICADOS': { etiqueta: 'Resultados publicados', tono: 'exito', icono: 'badge-check' },
};

export const defEstado = (clave: string): DefEstado => ESTADOS[clave] ?? { etiqueta: clave, tono: 'neutro', icono: 'circle' };
