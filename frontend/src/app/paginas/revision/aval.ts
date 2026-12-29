import { DatePipe } from '@angular/common';
import { Component, inject, input, linkedSignal, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Envio } from '../../api/consulta';
import { ApiRevision } from '../../api/revision';
import type { RevisionDePostulacion } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { ErrorEnvio } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';

/** Aval del docente responsable, favorable o no (CU-21; RF-015). Puede corregirlo mientras la postulación siga en revisión. */
@Component({
  selector: 'app-aval',
  imports: [FormsModule, DatePipe, Campo, ErrorEnvio, Insignia],
  template: `
    <section class="seccion pila" aria-labelledby="t-aval">
      <h2 id="t-aval">Aval del docente</h2>
      @if (!editando() && postulacion().aval; as a) {
        <div class="pila-8">
          <app-insignia [clave]="a.favorable ? 'aval.FAVORABLE' : 'aval.NO_FAVORABLE'" />
          @if (a.observacion) { <p>{{ a.observacion }}</p> }
          <p class="texto-sec pequeno">{{ a.docente }}, {{ a.registradoEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</p>
        </div>
        @if (editable()) { <div><button type="button" class="btn btn-secundario btn-pequeno" (click)="editando.set(true)">Cambiar aval</button></div> }
      } @else if (editable()) {
        <app-error-envio [error]="envio.error()" />
        <fieldset class="campo" [class.con-error]="envio.campos()['favorable']">
          <legend class="etiqueta">Decisión <span class="obligatorio" aria-hidden="true">*</span></legend>
          <div class="fila">
            <label class="opcion"><input type="radio" name="favorable" [checked]="favorable() === true" (change)="favorable.set(true)" />Favorable</label>
            <label class="opcion"><input type="radio" name="favorable" [checked]="favorable() === false" (change)="favorable.set(false)" />No favorable</label>
          </div>
          @if (envio.campos()['favorable']; as e) { <span class="error-campo" role="alert">{{ e }}</span> }
        </fieldset>
        <app-campo para="obs-aval" etiqueta="Observación (opcional)" [opcional]="true" [error]="envio.campos()['observacion']">
          <textarea id="obs-aval" name="obs-aval" maxlength="500" [ngModel]="observacion()" (ngModelChange)="observacion.set($event)"></textarea></app-campo>
        <div class="fila">
          <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="guardar()">Guardar aval</button>
          @if (editando()) { <button type="button" class="btn btn-secundario" (click)="cancelar()">Cancelar</button> }
        </div>
      } @else { <p class="texto-sec">Sin aval registrado.</p> }
    </section>
  `,
  styles: `fieldset { border: none; margin: 0; padding: 0; } fieldset .fila { gap: 4px var(--e5); }`,
})
export class Aval {
  readonly postulacion = input.required<RevisionDePostulacion>();
  readonly editable = input(false);
  readonly guardada = output<RevisionDePostulacion>();
  private readonly api = inject(ApiRevision);
  private readonly mensajes = inject(Mensajes);
  protected readonly envio = new Envio();
  protected readonly editando = signal(false);
  protected readonly favorable = linkedSignal<boolean | null>(() => this.postulacion().aval?.favorable ?? null);
  protected readonly observacion = linkedSignal(() => this.postulacion().aval?.observacion ?? '');

  protected cancelar(): void {
    const a = this.postulacion().aval;
    this.favorable.set(a?.favorable ?? null);
    this.observacion.set(a?.observacion ?? '');
    this.envio.limpiar();
    this.editando.set(false);
  }

  protected guardar(): void {
    const favorable = this.favorable();
    if (favorable === null) { this.envio.rechazar({ favorable: 'Elige una decisión.' }); return; }
    void this.envio.hacer(this.api.registrarAval(this.postulacion().id, favorable, this.observacion()), (p) => {
      this.editando.set(false);
      this.guardada.emit(p);
      this.mensajes.exito('Aval registrado.');
    });
  }
}
