import { Component, Injectable, inject, signal } from '@angular/core';
import { Dialogo } from './dialogo';

export interface OpcionesConfirmacion {
  titulo: string;
  /** Qué pasará. */
  mensaje: string;
  /** A quién se avisará (si aplica). */
  aviso?: string;
  /** Si se puede deshacer. */
  irreversible?: boolean;
  confirmar: string;
  peligro?: boolean;
}

/** Diálogo de confirmación: dice qué pasará, a quién se avisará y si se puede deshacer (04 §7.2). */
@Injectable({ providedIn: 'root' })
export class Confirmacion {
  readonly actual = signal<(OpcionesConfirmacion & { resolver: (v: boolean) => void }) | null>(null);

  pedir(o: OpcionesConfirmacion): Promise<boolean> {
    return new Promise((resolver) => this.actual.set({ ...o, resolver }));
  }

  responder(v: boolean): void {
    const a = this.actual();
    this.actual.set(null);
    a?.resolver(v);
  }
}

@Component({
  selector: 'app-confirmacion-host',
  imports: [Dialogo],
  template: `
    @let c = srv.actual();
    <app-dialogo [titulo]="c?.titulo ?? ''" [abierto]="!!c" (cerrar)="srv.responder(false)">
      @if (c) {
        <p>{{ c.mensaje }}</p>
        @if (c.aviso) { <p class="texto-sec">{{ c.aviso }}</p> }
        @if (c.irreversible) { <p class="fuerte">Esta acción no se puede deshacer.</p> }
      }
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="srv.responder(false)">Cancelar</button>
        <button type="button" class="btn" [class.btn-peligro]="c?.peligro" [class.btn-primario]="!c?.peligro" (click)="srv.responder(true)">{{ c?.confirmar }}</button>
      </ng-container>
    </app-dialogo>
  `,
})
export class ConfirmacionHost {
  protected readonly srv = inject(Confirmacion);
}
