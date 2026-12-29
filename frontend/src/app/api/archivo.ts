import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, catchError, from, switchMap, throwError } from 'rxjs';

/** Pide un archivo. Si la API responde con un problema, llega como Blob: se lee para poder mostrar su mensaje. */
export function pedirArchivo(http: HttpClient, url: string): Observable<Blob> {
  return http.get(url, { responseType: 'blob' }).pipe(catchError((e: HttpErrorResponse) => {
    if (!(e.error instanceof Blob)) return throwError(() => e);
    return from(leerJson(e.error)).pipe(
      switchMap((error) => throwError(() => new HttpErrorResponse({ error, status: e.status, statusText: e.statusText, headers: e.headers, url: e.url ?? undefined }))));
  }));
}

function leerJson(contenido: Blob): Promise<unknown> {
  return new Promise((listo) => {
    const lector = new FileReader();
    lector.onloadend = () => { try { listo(JSON.parse(lector.result as string)); } catch { listo(null); } };
    lector.readAsText(contenido);
  });
}
