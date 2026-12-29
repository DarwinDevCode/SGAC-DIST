/** Lee un número escrito con coma o con punto. Devuelve nulo si no lo es. */
export function leerNumero(texto: string): number | null {
  const t = texto.trim().replace(',', '.');
  return /^\d+(\.\d+)?$/.test(t) ? Number(t) : null;
}

/** Cuántos decimales se escribieron. */
export const decimales = (texto: string): number => texto.trim().split(/[.,]/)[1]?.length ?? 0;
