import { HttpErrorResponse } from '@angular/common/http';

/** Error de la API, listo para mostrarse. */
export interface Problema {
  estado: number;
  mensaje: string;
  /** Mensaje de cada campo que no es válido. */
  campos: Record<string, string>;
}

/** Los mensajes de la base empiezan con el requisito («RF-024: …»). A quien usa el sistema no le sirve ese código. */
const CODIGO = /^[A-Z]{1,3}-\d+[^:]{0,20}:\s*/;
const limpiar = (texto: string): string => texto.replace(CODIGO, '').replace(/^./, (c) => c.toUpperCase());

export function leerProblema(error: unknown): Problema {
  const estado = error instanceof HttpErrorResponse ? error.status : -1;
  const cuerpo = error instanceof HttpErrorResponse && error.error && typeof error.error === 'object' ? error.error as { detail?: string; errores?: Record<string, string> } : {};
  const campos = Object.fromEntries(Object.entries(cuerpo.errores ?? {}).map(([campo, texto]) => [campo, limpiar(texto)]));
  if (estado === 0) return { estado, campos, mensaje: 'No hay conexión con el servidor. Revisa tu red e inténtalo de nuevo.' };
  return { estado, campos, mensaje: cuerpo.detail ? limpiar(cuerpo.detail) : 'No se pudo completar la acción. Inténtalo de nuevo.' };
}
