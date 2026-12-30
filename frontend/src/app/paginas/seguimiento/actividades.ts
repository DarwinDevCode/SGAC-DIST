import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta } from '../../api/consulta';
import type { EstadoActividad } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { defEstado } from '../../ui/estados';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Paginacion } from '../../ui/paginacion';

export const ESTADOS_ACTIVIDAD: EstadoActividad[] = ['PENDIENTE', 'OBSERVADA', 'APROBADA'];

/** Actividades de una ayudantía (CU-35 y CU-36). */
@Component({
  selector: 'app-actividades',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Espera, Icono, Insignia, Paginacion],
  template: `
    <section class="hoja" aria-label="Actividades">
      <div class="filtros fin">
        <div class="campo"><label for="f-ea">Estado</label>
          <select id="f-ea" [ngModel]="estado()" (ngModelChange)="estado.set($event); pagina.set(0)"><option value="">Todas</option>@for (e of estados; track e) { <option [value]="e">{{ etiqueta(e) }}</option> }</select></div>
        @if (registra()) { <a class="btn btn-primario" [routerLink]="[ruta(), ayudantia(), 'actividades', 'nueva']"><app-icono nombre="plus" />Registrar actividad</a> }
      </div>
      @if (consulta.datos(); as d) {
        @if (d.contenido.length) {
          <div class="tabla-contenedor" [attr.aria-busy]="consulta.cargando()">
            <table class="tabla tabla-tarjetas">
              <caption class="sr-only">Actividades registradas</caption>
              <thead><tr><th scope="col">Actividad</th><th scope="col">Fecha</th><th scope="col" class="num">Horas</th><th scope="col">Estado</th></tr></thead>
              <tbody>
                @for (a of d.contenido; track a.id) {
                  <tr>
                    <th scope="row"><a [routerLink]="[ruta(), ayudantia(), 'actividades', a.id]">{{ a.tema }}</a><span class="sub">{{ a.tipo }}</span></th>
                    <td data-etiqueta="Fecha"><div>{{ a.fecha | date: 'dd/MM/yyyy' }}<span class="sub">{{ a.horaInicio }} a {{ a.horaFin }}</span></div></td>
                    <td data-etiqueta="Horas" class="num">{{ a.horas | number: '1.0-2' }}</td>
                    <td data-etiqueta="Estado"><app-insignia [clave]="'actividad.' + a.estado" /></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <app-paginacion [de]="d" (ir)="pagina.set($event)" />
        } @else { <div class="vacio"><p>{{ estado() ? 'Ninguna actividad está en ese estado.' : 'Aún no hay actividades registradas.' }}</p></div> }
      } @else { <app-espera [consulta]="consulta" /> }
    </section>
  `,
  styles: `.fin { align-items: flex-end; justify-content: space-between; }`,
})
export class ActividadesDeAyudantia {
  readonly ayudantia = input.required<number>();
  /** Lista de ayudantías de quien consulta. */
  readonly ruta = input.required<string>();
  readonly registra = input(false);
  private readonly api = inject(ApiAyudantias);
  protected readonly estados = ESTADOS_ACTIVIDAD;
  protected readonly estado = signal('');
  protected readonly pagina = signal(0);
  protected readonly consulta = new Consulta(() => this.api.actividades({ idAyudantia: this.ayudantia(), estado: this.estado(), pagina: this.pagina() }));

  constructor() { effect(() => { this.ayudantia(); this.estado(); this.pagina(); untracked(() => this.consulta.cargar()); }); }

  protected etiqueta(e: EstadoActividad): string { return defEstado('actividad.' + e).etiqueta; }
}
