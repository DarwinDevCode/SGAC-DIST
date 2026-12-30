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
  'convocatoria.ANULADA': { etiqueta: 'Anulada', tono: 'neutro', icono: 'ban' },
  'convocatoria.RESULTADOS_PUBLICADOS': { etiqueta: 'Resultados publicados', tono: 'exito', icono: 'badge-check' },
  'postulacion.ENVIADA': { etiqueta: 'Enviada', tono: 'info', icono: 'send' },
  'postulacion.ADMITIDA': { etiqueta: 'Admitida', tono: 'exito', icono: 'circle-check' },
  'postulacion.NO_ADMITIDA': { etiqueta: 'No admitida', tono: 'error', icono: 'circle-x' },
  'postulacion.DESISTIDA': { etiqueta: 'Desistida', tono: 'neutro', icono: 'undo' },
  'postulacion.ANULADA': { etiqueta: 'Anulada', tono: 'neutro', icono: 'ban' },
  'postulacion.CALIFICADA': { etiqueta: 'Calificada', tono: 'info', icono: 'clipboard-check' },
  'postulacion.NO_SE_PRESENTO': { etiqueta: 'No se presentó', tono: 'neutro', icono: 'user-minus' },
  'postulacion.GANADORA': { etiqueta: 'Ganadora', tono: 'exito', icono: 'badge-check' },
  'postulacion.NO_GANADORA': { etiqueta: 'No ganadora', tono: 'neutro', icono: 'circle' },
  'postulacion.DESIERTA': { etiqueta: 'Desierta', tono: 'neutro', icono: 'ban' },
  'concurso.ACTIVA': { etiqueta: 'En concurso', tono: 'info', icono: 'clock' },
  'concurso.CONSOLIDADA': { etiqueta: 'Consolidada', tono: 'exito', icono: 'circle-check' },
  'concurso.DESIERTA': { etiqueta: 'Desierta', tono: 'neutro', icono: 'ban' },
  'ayudantia.ACTIVA': { etiqueta: 'Activa', tono: 'exito', icono: 'circle-check' },
  'ayudantia.FINALIZADA': { etiqueta: 'Finalizada', tono: 'neutro', icono: 'badge-check' },
  'ayudantia.FINALIZADA_ANTICIPADA': { etiqueta: 'Finalizada anticipadamente', tono: 'neutro', icono: 'clock' },
  'ayudantia.TERMINADA_PERDIDA': { etiqueta: 'Terminada por pérdida', tono: 'error', icono: 'circle-x' },
  'aval.FAVORABLE': { etiqueta: 'Favorable', tono: 'exito', icono: 'circle-check' },
  'aval.NO_FAVORABLE': { etiqueta: 'No favorable', tono: 'error', icono: 'circle-x' },
  'requisito.CUMPLE': { etiqueta: 'Cumple', tono: 'exito', icono: 'circle-check' },
  'requisito.NO_CUMPLE': { etiqueta: 'No cumple', tono: 'error', icono: 'circle-x' },
  'requisito.SIN_VERIFICAR': { etiqueta: 'Sin verificar', tono: 'neutro', icono: 'circle' },
  'requisito.NO_APLICA': { etiqueta: 'No aplica', tono: 'neutro', icono: 'ban' },
  'documento.PENDIENTE': { etiqueta: 'Por revisar', tono: 'neutro', icono: 'clock' },
  'documento.APROBADO': { etiqueta: 'Aprobado', tono: 'exito', icono: 'circle-check' },
  'documento.OBSERVADO': { etiqueta: 'Observado', tono: 'aviso', icono: 'message-square-warning' },
};

export const defEstado = (clave: string): DefEstado => ESTADOS[clave] ?? { etiqueta: clave, tono: 'neutro', icono: 'circle' };
