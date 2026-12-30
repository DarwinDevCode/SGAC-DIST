import { Component, effect, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { Envio } from '../../api/consulta';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio } from '../../ui/espera';

/** Pide la observación que verá el ayudante. */
@Component({
  selector: 'app-observar',
  imports: [FormsModule, Campo, Dialogo, ErrorEnvio],
  template: `
    <app-dialogo [titulo]="titulo()" [abierto]="abierto()" (cerrar)="cerrar.emit()">
      <app-error-envio [error]="envio().error()" />
      <app-campo para="o-texto" etiqueta="Qué debe corregir" [error]="envio().campos()['observacion']"><textarea id="o-texto" maxlength="500" [ngModel]="texto()" (ngModelChange)="texto.set($event)"></textarea></app-campo>
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="cerrar.emit()">Cancelar</button>
        <button type="button" class="btn btn-primario" [disabled]="envio().enviando()" (click)="observar.emit(texto())">Observar</button>
      </ng-container>
    </app-dialogo>
  `,
})
export class Observar {
  readonly titulo = input.required<string>();
  readonly abierto = input(false);
  readonly envio = input.required<Envio>();
  readonly observar = output<string>();
  readonly cerrar = output<void>();
  protected readonly texto = signal('');

  constructor() { effect(() => { if (this.abierto()) this.texto.set(''); }); }
}
