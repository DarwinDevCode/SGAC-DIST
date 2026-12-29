import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { Observable } from 'rxjs';
import { Envio } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import type { Convocatoria, Oferta } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';

export type CambioPublicada = 'prorroga' | 'correccion' | 'retiro' | 'anulacion';
const TEXTOS: Record<CambioPublicada, { titulo: string; boton: string; listo: string }> = {
  prorroga: { titulo: 'Prorrogar la inscripción', boton: 'Prorrogar', listo: 'Inscripción prorrogada.' },
  correccion: { titulo: 'Corregir datos', boton: 'Guardar cambios', listo: 'Cambios guardados.' },
  retiro: { titulo: 'Retirar la asignatura', boton: 'Retirar', listo: 'Asignatura retirada.' },
  anulacion: { titulo: 'Anular la convocatoria', boton: 'Anular convocatoria', listo: 'Convocatoria anulada.' },
};

/** Diálogo para cambiar una convocatoria publicada, siempre con un motivo (CU-14; RF-058). */
@Component({
  selector: 'app-modificar-convocatoria',
  imports: [FormsModule, DatePipe, Campo, Dialogo, ErrorEnvio, Icono],
  template: `
    <app-dialogo [titulo]="textos().titulo" [abierto]="!!cual()" (cerrar)="cual.set(null)">
      <app-error-envio [error]="envio.error()" />
      @switch (cual()) {
        @case ('prorroga') {
          <p>La inscripción termina el {{ convocatoria().inscripcionHasta | date: 'dd/MM/yyyy' }}.</p>
          <app-campo para="m-hasta" etiqueta="Nuevo fin de la inscripción" [error]="envio.campos()['inscripcionHasta']"><input type="date" id="m-hasta" name="hasta" [(ngModel)]="hasta" /></app-campo>
        }
        @case ('correccion') {
          <app-campo para="m-opo" etiqueta="Oposición prevista" [error]="envio.campos()['oposicionPrevista']"><input type="date" id="m-opo" name="oposicion" [(ngModel)]="oposicion" /></app-campo>
          @if (cupos.length) {<fieldset class="grupo"><legend>Cupos</legend>
            @for (o of cupos; track o.idOferta) {
              <app-campo [para]="'m-cupos' + o.idOferta" [etiqueta]="o.asignatura" [error]="envio.campos()['cupos[' + o.idOferta + ']']"><input type="number" min="1" class="corto" [id]="'m-cupos' + o.idOferta" [name]="'cupos' + o.idOferta" [(ngModel)]="o.cupos" /></app-campo>
            }
          </fieldset>}
          <fieldset class="grupo"><legend>Otras actividades</legend>
            @for (a of calendario; track a; let i = $index) {
              <div class="actividad">
                <app-campo [para]="'m-act' + i" etiqueta="Actividad" [error]="envio.campos()['calendario[' + i + '].nombre']"><input [id]="'m-act' + i" [name]="'act' + i" maxlength="120" [(ngModel)]="a.nombre" /></app-campo>
                <app-campo [para]="'m-fecha' + i" etiqueta="Fecha" [error]="envio.campos()['calendario[' + i + '].fecha']"><input type="date" [id]="'m-fecha' + i" [name]="'fecha' + i" [(ngModel)]="a.fecha" /></app-campo>
                <button type="button" class="btn btn-texto" (click)="calendario.splice(i, 1)" [attr.aria-label]="'Quitar la actividad ' + (i + 1)"><app-icono nombre="trash-2" /></button>
              </div>
            }
            <div><button type="button" class="btn btn-secundario btn-pequeno" (click)="calendario.push({ nombre: '', fecha: null })"><app-icono nombre="plus" />Agregar actividad</button></div>
          </fieldset>
        }
        @case ('retiro') { <p>{{ oferta()?.asignatura }} saldrá de la convocatoria y sus postulaciones quedarán anuladas.</p> }
        @case ('anulacion') { <p>Se retirarán todas las asignaturas y sus postulaciones quedarán anuladas.</p> }
      }
      @if (cual()) {
        <app-campo para="m-motivo" etiqueta="Motivo" ayuda="Lo verán los estudiantes." [error]="envio.campos()['motivo']"><textarea id="m-motivo" name="motivo" maxlength="500" [(ngModel)]="motivo"></textarea></app-campo>
        @if (definitivo()) { <p class="fuerte">Este cambio no se puede deshacer.</p> }
      }
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="cual.set(null)">Cancelar</button>
        <button type="button" class="btn" [class.btn-primario]="!definitivo()" [class.btn-peligro]="definitivo()" [disabled]="envio.enviando()" (click)="guardar()">{{ textos().boton }}</button>
      </ng-container>
    </app-dialogo>
  `,
  styles: `
    .grupo { border: 0; margin: 0; padding: 0; min-width: 0; display: flex; flex-direction: column; gap: var(--e3); }
    .grupo legend { font-weight: 600; margin-bottom: var(--e2); }
    .corto { max-width: 110px; }
    .actividad { display: grid; grid-template-columns: minmax(0, 1fr) 160px 40px; gap: var(--e3); }
    .actividad .btn { align-self: start; margin-top: 27px; padding-inline: 10px; }
    @media (max-width: 767px) { .actividad { grid-template-columns: minmax(0, 1fr) 44px; } .actividad app-campo:first-child { grid-column: 1 / -1; } }
  `,
})
export class ModificarConvocatoria {
  readonly convocatoria = input.required<Convocatoria>();
  readonly guardada = output<Convocatoria>();
  private readonly api = inject(ApiConvocatorias);
  private readonly mensajes = inject(Mensajes);
  protected readonly envio = new Envio();
  protected readonly cual = signal<CambioPublicada | null>(null);
  protected readonly oferta = signal<Oferta | null>(null);
  protected readonly textos = computed(() => TEXTOS[this.cual() ?? 'correccion']);
  protected readonly definitivo = computed(() => this.cual() === 'retiro' || this.cual() === 'anulacion');
  protected hasta: string | null = null;
  protected oposicion: string | null = null;
  protected cupos: { idOferta: number; asignatura: string; cupos: number }[] = [];
  protected calendario: { nombre: string; fecha: string | null }[] = [];
  protected motivo = '';

  abrir(cual: CambioPublicada, oferta: Oferta | null = null): void {
    const c = this.convocatoria();
    this.envio.limpiar();
    this.oferta.set(oferta);
    this.hasta = null;
    this.oposicion = c.oposicionPrevista;
    this.cupos = c.ofertas.filter((o) => o.estado === 'ACTIVA').map((o) => ({ idOferta: o.id, asignatura: o.asignatura, cupos: o.cupos }));
    this.calendario = c.calendario.map((a) => ({ ...a }));
    this.motivo = '';
    this.cual.set(cual);
  }

  protected guardar(): void {
    const cual = this.cual();
    if (!cual) return;
    const { listo } = TEXTOS[cual];
    void this.envio.hacer(this.peticion(cual), (c) => {
      this.cual.set(null);
      this.guardada.emit(c);
      this.mensajes.exito(listo);
    });
  }

  private peticion(cual: CambioPublicada): Observable<Convocatoria> {
    const c = this.convocatoria();
    const motivo = this.motivo;
    switch (cual) {
      case 'prorroga': return this.api.prorrogar(c.id, { inscripcionHasta: this.hasta || null, motivo });
      case 'correccion': return this.api.corregir(c.id, { oposicionPrevista: this.oposicion || null, cupos: this.cupos.map(({ idOferta, cupos }) => ({ idOferta, cupos })),
        calendario: this.calendario.map((a) => ({ nombre: a.nombre, fecha: a.fecha || null })), motivo, revision: c.revision });
      case 'retiro': return this.api.retirar(c.id, this.oferta()!.id, motivo);
      case 'anulacion': return this.api.anular(c.id, motivo);
    }
  }
}
