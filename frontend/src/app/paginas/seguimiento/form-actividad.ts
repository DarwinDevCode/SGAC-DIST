import { Component, computed, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import type { Actividad, DatosActividad, SesionPlanificada } from '../../api/tipos';
import { Adjunto } from '../../ui/adjunto';
import { tamano } from '../../ui/archivos';
import { Campo } from '../../ui/campo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';

/** Registra una actividad, también a partir de una planificada, o corrige una observada (CU-35; RF-029). */
@Component({
  selector: 'app-form-actividad',
  imports: [FormsModule, Adjunto, Campo, ErrorEnvio, Espera, Icono],
  template: `
    @if (opciones.datos(); as o) {
      <form class="seccion pila formulario" (ngSubmit)="guardar()">
        <app-error-envio [error]="envio.error()" />
        <div class="rejilla-3">
          <app-campo para="a-fec" etiqueta="Fecha" [error]="envio.campos()['fecha']"><input id="a-fec" name="fecha" type="date" [max]="hoy" [(ngModel)]="d.fecha" /></app-campo>
          <app-campo para="a-ini" etiqueta="Desde" [error]="envio.campos()['horaInicio']"><input id="a-ini" name="inicio" type="time" [(ngModel)]="d.horaInicio" /></app-campo>
          <app-campo para="a-fin" etiqueta="Hasta" [error]="envio.campos()['horaFin']"><input id="a-fin" name="fin" type="time" [(ngModel)]="d.horaFin" /></app-campo>
        </div>
        <div class="rejilla-2">
          <app-campo para="a-tip" etiqueta="Tipo" [error]="envio.campos()['idTipoActividad']">
            <select id="a-tip" name="tipo" [(ngModel)]="d.idTipoActividad"><option [ngValue]="null">Elige el tipo</option>@for (t of tipos(); track t.id) { <option [ngValue]="t.id">{{ t.nombre }}</option> }</select></app-campo>
          <app-campo para="a-mod" etiqueta="Modalidad" [error]="envio.campos()['modalidad']">
            <select id="a-mod" name="modalidad" [(ngModel)]="d.modalidad"><option [ngValue]="null">Elige la modalidad</option><option value="PRESENCIAL">Presencial</option><option value="VIRTUAL">Virtual</option></select></app-campo>
        </div>
        <app-campo para="a-tem" etiqueta="Tema" [error]="envio.campos()['tema']"><input id="a-tem" name="tema" maxlength="300" [(ngModel)]="d.tema" /></app-campo>
        <app-campo para="a-des" etiqueta="Descripción (opcional)" [opcional]="true" [error]="envio.campos()['descripcion']"><textarea id="a-des" name="descripcion" maxlength="2000" [(ngModel)]="d.descripcion"></textarea></app-campo>
        <app-campo class="corto" para="a-asi" etiqueta="Asistentes (opcional)" [opcional]="true" [error]="envio.campos()['numAsistentes']"><input id="a-asi" name="asistentes" type="number" min="0" step="1" [(ngModel)]="d.numAsistentes" /></app-campo>
        <fieldset class="pila-8">
          <legend class="etiqueta">Evidencias</legend>
          @if (conservadas().length || nuevos().length) {
            <ul class="adjuntas">
              @for (e of conservadas(); track e.id) {
                <li><app-icono nombre="file-text" /><span class="crece">{{ e.nombre }} <span class="texto-sec">{{ tamano(e.tamano) }}</span></span><button type="button" class="btn btn-texto btn-pequeno" (click)="quitarGuardada(e.id)" [attr.aria-label]="'Quitar ' + e.nombre"><app-icono nombre="trash-2" /></button></li>
              }
              @for (f of nuevos(); track f; let i = $index) {
                <li><app-icono nombre="file-text" /><span class="crece">{{ f.name }} <span class="texto-sec">{{ tamano(f.size) }}</span>@if (envio.campos()['archivos[' + i + ']']; as m) { <span class="error-campo">{{ m }}</span> }</span><button type="button" class="btn btn-texto btn-pequeno" (click)="quitarNueva(i)" [attr.aria-label]="'Quitar ' + f.name"><app-icono nombre="trash-2" /></button></li>
              }
            </ul>
          }
          @if (conservadas().length + nuevos().length < o.maximoEvidencias) {
            <app-adjunto para="a-evi" etiqueta="Agregar un archivo" [opcional]="true" [formatos]="o.formatos" [maximoMb]="o.maximoMb" [error]="envio.campos()['archivos']" (elegido)="agregar($event)" />
          }
        </fieldset>
        <div class="fila"><button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">{{ actividad() ? 'Enviar corrección' : 'Registrar' }}</button><button type="button" class="btn btn-secundario" (click)="cancelada.emit()">Cancelar</button></div>
      </form>
    } @else { <app-espera [consulta]="opciones" /> }
  `,
  styles: `
    fieldset { border: none; margin: 0; padding: 0; }
    .corto { max-width: 220px; }
    .adjuntas { list-style: none; margin: 0; padding: 0; }
    .adjuntas li { display: flex; align-items: center; gap: 8px; min-height: 40px; overflow-wrap: anywhere; }
    .adjuntas .error-campo { display: block; }
  `,
})
export class FormActividad {
  readonly ayudantia = input.required<number>();
  /** La que se corrige. */
  readonly actividad = input<Actividad | null>(null);
  /** La planificada que se realizó. */
  readonly sesion = input<SesionPlanificada | null>(null);
  readonly guardada = output<Actividad>();
  readonly cancelada = output<void>();
  private readonly api = inject(ApiAyudantias);
  protected readonly hoy = new Intl.DateTimeFormat('sv', { timeZone: 'America/Guayaquil' }).format();
  protected readonly opciones = new Consulta(() => this.api.opciones());
  protected readonly envio = new Envio();
  protected readonly tamano = tamano;
  protected readonly nuevos = signal<File[]>([]);
  private readonly quitadas = signal<number[]>([]);
  protected readonly conservadas = computed(() => (this.actividad()?.evidencias ?? []).filter((e) => !this.quitadas().includes(e.id)));
  /** Un tipo que ya no se usa sigue disponible en la actividad que lo tiene. */
  protected readonly tipos = computed(() => {
    const tipos = this.opciones.datos()?.tipos ?? [];
    const a = this.actividad();
    return !a || tipos.some((t) => t.id === a.idTipoActividad) ? tipos : [...tipos, { id: a.idTipoActividad, nombre: a.tipo }];
  });
  protected d: DatosActividad = VACIA;

  constructor() {
    this.opciones.cargar();
    effect(() => {
      const a = this.actividad();
      const s = this.sesion();
      untracked(() => {
        if (a) this.d = { ...VACIA, fecha: a.fecha, horaInicio: a.horaInicio, horaFin: a.horaFin, modalidad: a.modalidad, idTipoActividad: a.idTipoActividad, tema: a.tema, descripcion: a.descripcion, numAsistentes: a.numAsistentes, revision: a.revision };
        else this.d = s ? { ...VACIA, idSesion: s.id, fecha: s.fecha, horaInicio: s.horaInicio, horaFin: s.horaFin, tema: s.actividadPrevista } : { ...VACIA };
      });
    });
  }

  protected agregar(f: File): void { this.nuevos.update((n) => [...n, f]); }
  protected quitarNueva(i: number): void { this.envio.limpiar(); this.nuevos.update((n) => n.filter((_, j) => j !== i)); }
  protected quitarGuardada(id: number): void { this.quitadas.update((q) => [...q, id]); }

  protected guardar(): void {
    const a = this.actividad();
    const d = { ...this.d, fecha: this.d.fecha || null, horaInicio: this.d.horaInicio || null, horaFin: this.d.horaFin || null, conservar: this.conservadas().map((e) => e.id) };
    void this.envio.hacer(a ? this.api.corregir(a.id, d, this.nuevos()) : this.api.registrar(this.ayudantia(), d, this.nuevos()), (g) => this.guardada.emit(g));
  }
}

const VACIA: DatosActividad = { idSesion: null, fecha: null, horaInicio: null, horaFin: null, modalidad: null, idTipoActividad: null, tema: '', descripcion: null, numAsistentes: null, conservar: null, revision: null };
