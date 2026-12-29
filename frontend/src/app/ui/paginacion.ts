import { Component, computed, input, output } from '@angular/core';

/** Cambio de página de una lista que el servidor entrega por partes. No se muestra si todo cabe en una. */
@Component({
  selector: 'app-paginacion',
  template: `
    @if (paginas() > 1) {
      <nav class="paginacion" aria-label="Paginación">
        <button type="button" class="btn btn-secundario btn-pequeno" [disabled]="de().pagina === 0" (click)="ir.emit(de().pagina - 1)">Anterior</button>
        <span role="status">Página {{ de().pagina + 1 }} de {{ paginas() }}</span>
        <button type="button" class="btn btn-secundario btn-pequeno" [disabled]="de().pagina + 1 >= paginas()" (click)="ir.emit(de().pagina + 1)">Siguiente</button>
      </nav>
    }
  `,
})
export class Paginacion {
  readonly de = input.required<{ pagina: number; tamano: number; total: number }>();
  /** Página elegida; empiezan en 0. */
  readonly ir = output<number>();
  protected readonly paginas = computed(() => Math.ceil(this.de().total / this.de().tamano));
}
