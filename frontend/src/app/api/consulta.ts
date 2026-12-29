import { DestroyRef, inject, signal } from '@angular/core';
import { Observable, Subscription, firstValueFrom } from 'rxjs';
import { leerProblema } from './problema';

/** Lectura de la API con sus estados. Al repetirla conserva los datos anteriores y descarta la respuesta que quedó pendiente. */
export class Consulta<T> {
  readonly datos = signal<T | undefined>(undefined);
  readonly error = signal('');
  readonly estadoError = signal(0);
  readonly cargando = signal(false);
  private pendiente?: Subscription;

  constructor(private readonly pedir: () => Observable<T>) {
    inject(DestroyRef).onDestroy(() => this.pendiente?.unsubscribe());
  }

  cargar(): void {
    this.pendiente?.unsubscribe();
    this.cargando.set(true);
    this.pendiente = this.pedir().subscribe({
      next: (d) => { this.datos.set(d); this.error.set(''); this.cargando.set(false); },
      error: (e) => {
        const p = leerProblema(e);
        this.datos.set(undefined);
        this.estadoError.set(p.estado);
        this.error.set(p.mensaje);
        this.cargando.set(false);
      },
    });
  }
}

/** Escritura en la API: impide enviarla dos veces y reparte los mensajes de error entre los campos y el formulario. */
export class Envio {
  readonly enviando = signal(false);
  readonly campos = signal<Record<string, string>>({});
  readonly error = signal('');

  limpiar(): void { this.campos.set({}); this.error.set(''); }

  /** Marca los campos sin enviar nada. Devuelve si hay alguno con error. */
  rechazar(campos: Record<string, string>): boolean {
    this.error.set('');
    this.campos.set(campos);
    if (Object.keys(campos).length) this.irAlPrimerError();
    return Object.keys(campos).length > 0;
  }

  async hacer<T>(peticion: Observable<T>, alTerminar: (respuesta: T) => void): Promise<void> {
    if (this.enviando()) return;
    this.enviando.set(true);
    this.limpiar();
    try {
      const respuesta = await firstValueFrom(peticion);
      this.enviando.set(false);
      alTerminar(respuesta);
    } catch (e) {
      const p = leerProblema(e);
      this.campos.set(p.campos);
      if (!Object.keys(p.campos).length) this.error.set(p.mensaje);
      this.enviando.set(false);
      this.irAlPrimerError();
    }
  }

  private irAlPrimerError(): void {
    setTimeout(() => document.querySelector<HTMLElement>('[aria-invalid="true"], .error-envio')?.focus());
  }
}
