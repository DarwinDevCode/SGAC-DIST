import { Component, Injectable, inject, signal } from '@angular/core';
import { Icono } from './icono';

interface Mensaje { id: number; texto: string; tipo: 'exito' | 'error'; }

/** Mensajes breves después de una acción (role="status", 5 s, sin acciones). */
@Injectable({ providedIn: 'root' })
export class Mensajes {
  readonly lista = signal<Mensaje[]>([]);
  private n = 0;

  exito(texto: string): void { this.agregar(texto, 'exito'); }
  error(texto: string): void { this.agregar(texto, 'error'); }

  private agregar(texto: string, tipo: Mensaje['tipo']): void {
    const id = ++this.n;
    this.lista.update((l) => [...l, { id, texto, tipo }]);
    setTimeout(() => this.lista.update((l) => l.filter((m) => m.id !== id)), 5000);
  }
}

@Component({
  selector: 'app-mensajes-host',
  imports: [Icono],
  template: `
    <div class="contenedor" role="status" aria-live="polite">
      @for (m of srv.lista(); track m.id) {
        <div class="mensaje" [class]="'mensaje tono-' + m.tipo">
          <app-icono [nombre]="m.tipo === 'exito' ? 'circle-check' : 'circle-x'" />
          <span>{{ m.texto }}</span>
        </div>
      }
    </div>
  `,
  styles: `
    .contenedor { position: fixed; right: 16px; bottom: 16px; display: flex; flex-direction: column; gap: 8px; z-index: 50; max-width: min(420px, calc(100vw - 32px)); }
    .mensaje { display: flex; gap: 8px; align-items: flex-start; padding: 12px 14px; border-radius: var(--radio); box-shadow: var(--sombra-flotante); background: var(--neutro-0); border: 1px solid var(--neutro-300); }
    .mensaje span { color: var(--neutro-900); }
  `,
})
export class MensajesHost {
  protected readonly srv = inject(Mensajes);
}
