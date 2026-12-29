import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { Catalogos } from '../../api/catalogos';
import { Consulta, Envio } from '../../api/consulta';
import type { Asignatura } from '../../api/tipos';
import { Campo } from '../../ui/campo';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Mensajes } from '../../ui/mensajes';

/** Docente responsable de cada asignatura en un período (CU-09; RF-008). */
@Component({
  selector: 'app-docentes',
  imports: [FormsModule, Dialogo, Campo, Espera, ErrorEnvio],
  template: `
    <div class="encabezado-vista"><div><h1>Docentes responsables</h1></div></div>
    <div class="hoja">
      @if (base.datos(); as b) {
        <div class="filtros" role="group" aria-label="Filtros">
          <div class="campo"><label for="f-per">Período</label>
            <select id="f-per" [ngModel]="periodo()" (ngModelChange)="periodo.set($event)">@for (p of b.periodos; track p.id) { <option [ngValue]="p.id">{{ p.nombre }}{{ p.vigente ? ' (vigente)' : '' }}</option> }</select></div>
          <div class="campo"><label for="f-car">Carrera</label>
            <select id="f-car" [ngModel]="carrera()" (ngModelChange)="carrera.set($event)"><option [ngValue]="0">Todas</option>@for (c of carreras(); track c.id) { <option [ngValue]="c.id">{{ c.nombre }}</option> }</select></div>
        </div>
        @if (!b.periodos.length) { <div class="vacio"><p>Registra primero un período académico.</p></div> }
        @else if (!grupos().length) { <div class="vacio"><p>No hay asignaturas activas.</p></div> }
        @else if (responsables.datos()) {
          <div class="tabla-contenedor" [attr.aria-busy]="responsables.cargando()"><table class="tabla tabla-tarjetas fija"><caption class="sr-only">Asignaturas y su docente responsable</caption>
            <thead><tr><th scope="col">Asignatura</th><th scope="col" class="cod">Código</th><th scope="col">Docente responsable</th><th scope="col" class="acciones"><span class="sr-only">Acción</span></th></tr></thead>
            @for (g of grupos(); track g.nombre) {
              <tbody>
                <tr class="grupo"><th scope="rowgroup" colspan="4">{{ g.nombre }}</th></tr>
                @for (a of g.asignaturas; track a.id) {
                  <tr>
                    <td><strong>{{ a.nombre }}</strong></td><td data-etiqueta="Código">{{ a.codigo }}</td>
                    <td data-etiqueta="Docente">@if (actual().get(a.id); as r) { {{ r.docente }} } @else { <span class="indicador">Sin asignar</span> }</td>
                    <td class="acciones"><button type="button" class="btn btn-pequeno" [class.btn-secundario]="!actual().has(a.id)" [class.btn-texto]="actual().has(a.id)" (click)="abrir(a)" [attr.aria-label]="(actual().has(a.id) ? 'Cambiar el docente de ' : 'Asignar docente a ') + a.nombre">{{ actual().has(a.id) ? 'Cambiar' : 'Asignar' }}</button></td>
                  </tr>
                }
              </tbody>
            }
          </table></div>
        } @else { <app-espera [consulta]="responsables" /> }
      } @else { <app-espera [consulta]="base" /> }
    </div>
    <app-dialogo [titulo]="'Docente responsable de ' + (elegida()?.nombre ?? '')" [abierto]="!!elegida()" (cerrar)="elegida.set(null)">
      <p class="texto-sec">Período {{ nombrePeriodo() }}</p>
      <app-error-envio [error]="envio.error()" />
      <app-campo para="d-doc" etiqueta="Docente" [error]="envio.campos()['idDocente']">
        <select id="d-doc" [(ngModel)]="docente"><option [ngValue]="null">Elige el docente</option>@for (p of base.datos()?.docentes; track p.id) { <option [ngValue]="p.id">{{ p.apellidos }} {{ p.nombres }}</option> }</select>
      </app-campo>
      <ng-container pie>
        <button type="button" class="btn btn-secundario" (click)="elegida.set(null)">Cancelar</button>
        <button type="button" class="btn btn-primario" [disabled]="envio.enviando()" (click)="guardar()">Guardar</button>
      </ng-container>
    </app-dialogo>
  `,
  styles: `
    .fija { table-layout: fixed; }
    .fija .cod { width: 150px; } .fija .acciones { width: 130px; }
    @media (max-width: 767px) { .fija .cod, .fija .acciones { width: auto; } }
  `,
})
export class Docentes {
  private readonly api = inject(Catalogos);
  private readonly mensajes = inject(Mensajes);
  protected readonly base = new Consulta(() => forkJoin({ periodos: this.api.periodos(), asignaturas: this.api.asignaturas(), docentes: this.api.docentes() }));
  protected readonly periodo = signal(0);
  protected readonly carrera = signal(0);
  protected readonly responsables = new Consulta(() => this.api.responsables(this.periodo()));
  protected readonly actual = computed(() => new Map((this.responsables.datos() ?? []).map((r) => [r.idAsignatura, r])));
  protected readonly envio = new Envio();
  protected readonly elegida = signal<Asignatura | null>(null);
  protected docente: number | null = null;

  private readonly activas = computed(() => (this.base.datos()?.asignaturas ?? []).filter((a) => a.activo));
  protected readonly carreras = computed(() => [...new Map(this.activas().map((a) => [a.idCarrera, { id: a.idCarrera, nombre: a.carrera }])).values()]);
  protected readonly grupos = computed(() => this.carreras().filter((c) => !this.carrera() || c.id === this.carrera())
    .map((c) => ({ nombre: c.nombre, asignaturas: this.activas().filter((a) => a.idCarrera === c.id) })));
  protected readonly nombrePeriodo = computed(() => this.base.datos()?.periodos.find((p) => p.id === this.periodo())?.nombre ?? '');

  constructor() {
    this.base.cargar();
    effect(() => {
      const periodos = this.base.datos()?.periodos;
      if (periodos?.length && !untracked(this.periodo)) this.periodo.set((periodos.find((p) => p.vigente) ?? periodos[0]).id);
    });
    effect(() => { if (this.periodo()) untracked(() => this.responsables.cargar()); });
  }

  protected abrir(a: Asignatura): void {
    this.docente = this.actual().get(a.id)?.idDocente ?? null;
    this.envio.limpiar();
    this.elegida.set(a);
  }
  protected guardar(): void {
    void this.envio.hacer(this.api.asignarResponsable(this.elegida()!.id, this.periodo(), this.docente), () => {
      this.elegida.set(null);
      this.mensajes.exito('Docente responsable guardado.');
      this.responsables.cargar();
    });
  }
}
