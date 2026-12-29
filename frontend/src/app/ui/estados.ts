export type Tono = 'exito' | 'aviso' | 'error' | 'info' | 'neutro';
export interface DefEstado { etiqueta: string; tono: Tono; icono: string; }

/** Cómo se muestra cada estado. Nunca se comunica solo con color: la insignia lleva icono y texto. */
export const ESTADOS: Record<string, DefEstado> = {
  'cuenta.activa': { etiqueta: 'Activa', tono: 'exito', icono: 'user-check' },
  'cuenta.desactivada': { etiqueta: 'Desactivada', tono: 'neutro', icono: 'user-minus' },
  'periodo.vigente': { etiqueta: 'Vigente', tono: 'exito', icono: 'circle-check' },
};

export const defEstado = (clave: string): DefEstado => ESTADOS[clave] ?? { etiqueta: clave, tono: 'neutro', icono: 'circle' };
