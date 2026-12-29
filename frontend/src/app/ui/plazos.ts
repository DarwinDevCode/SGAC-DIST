const DIA = 86_400_000;

/** Fecha de hoy en Ecuador, como la escribe la API. */
export const hoy = (): string => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Guayaquil' }).format();

/** Cuánto falta para que termine un plazo que incluye su último día. */
export function restante(hasta: string, desde = hoy()): string {
  const dias = Math.round((Date.parse(hasta) - Date.parse(desde)) / DIA);
  if (dias <= 0) return 'Cierra hoy';
  return dias === 1 ? 'Cierra mañana' : `Cierra en ${dias} días`;
}
