import { Component, ElementRef, effect, input, output, viewChild } from '@angular/core';
import { Icono } from './icono';

let contador = 0;

/**
 * Diálogo modal accesible sobre <dialog>: atrapa el foco, Esc cancela y al cerrar devuelve el foco al disparador.
 * Pantalla completa en móvil.
 */
@Component({
  selector: 'app-dialogo',
  imports: [Icono],
  template: `
    <dialog #dlg class="dialogo" [class.ancho]="ancho()" [attr.aria-labelledby]="idTitulo" (cancel)="$event.preventDefault(); cerrar.emit()">
      <div class="dialogo-cabecera">
        <h2 [id]="idTitulo">{{ titulo() }}</h2>
        <button type="button" class="btn btn-texto btn-pequeno" (click)="cerrar.emit()" aria-label="Cerrar"><app-icono nombre="x" /></button>
      </div>
      <div class="dialogo-cuerpo"><ng-content /></div>
      <div class="dialogo-pie"><ng-content select="[pie]" /></div>
    </dialog>
  `,
})
export class Dialogo {
  readonly titulo = input.required<string>();
  readonly abierto = input(false);
  /** Para mostrar una tabla. */
  readonly ancho = input(false);
  readonly cerrar = output<void>();
  protected readonly idTitulo = `dlg-titulo-${++contador}`;
  private readonly dlg = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  private disparador: HTMLElement | null = null;

  constructor() {
    effect(() => {
      const el = this.dlg().nativeElement;
      if (this.abierto() && !el.open) {
        this.disparador = document.activeElement as HTMLElement | null;
        el.showModal();
        const primero = el.querySelector<HTMLElement>('.dialogo-cuerpo [autofocus], .dialogo-cuerpo input, .dialogo-cuerpo select, .dialogo-cuerpo textarea, .dialogo-pie button');
        primero?.focus();
      } else if (!this.abierto() && el.open) {
        el.close();
        this.disparador?.focus();
      }
    });
  }
}
