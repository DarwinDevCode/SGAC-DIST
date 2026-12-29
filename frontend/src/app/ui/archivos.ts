/** Entrega al navegador un archivo que se obtuvo de la API. */
export function descargar(contenido: Blob, nombre: string): void {
  const url = URL.createObjectURL(contenido);
  const enlace = document.createElement('a');
  enlace.href = url;
  enlace.download = nombre;
  enlace.click();
  setTimeout(() => URL.revokeObjectURL(url));
}

/** Tamaño en la unidad que mejor se lee: 850 KB, 2,4 MB. */
export function tamano(bytes: number): string {
  const enMb = bytes >= 1024 * 1024;
  const n = enMb ? bytes / 1024 / 1024 : Math.max(1, bytes / 1024);
  return `${n.toLocaleString('es-EC', { maximumFractionDigits: enMb ? 1 : 0, minimumFractionDigits: 0 })} ${enMb ? 'MB' : 'KB'}`;
}
