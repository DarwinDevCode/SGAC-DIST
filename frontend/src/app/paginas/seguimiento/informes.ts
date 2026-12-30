import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta } from '../../api/consulta';
import type { EstadoInforme } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { defEstado } from '../../ui/estados';
import { Insignia } from '../../ui/insignia';
import { Paginacion } from '../../ui/paginacion';

/** Informes de labores de los ayudantes del docente. Empieza por los que esperan su revisión (CU-39). */
@Component({
  selector: 'app-informes',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, Espera, Insignia, Paginacion],
  template: `
    <div class="encabezado-vista"><div><h1>Informes de labores</h1></div></div>
    <div class="hoja">
      <div class="filtros"><div class="campo"><label for="f-ei">Estado</label>
        <select id="f-ei" [ngModel]="estado()" (ngModelChange)="estado.set($event); ir(0)"><option value="">Todos</option>@for (e of estados; track e) { <option [value]="e">{{ etiqueta(e) }}</option> }</select></div></div>
      @if (consulta.datos(); as d) {
        @if (d.contenido.length) {
          <div class="tabla-contenedor" [attr.aria-busy]="consulta.cargando()">
            <table class="tabla tabla-tarjetas">
              <caption class="sr-only">Informes de labores</caption>
              <thead><tr><th scope="col">Ayudante</th><th scope="col">Período</th><th scope="col">Enviado</th><th scope="col" class="num">Horas</th><th scope="col">Estado</th></tr></thead>
              <tbody>
                @for (f of d.contenido; track f.id) {
                  <tr>
                    <th scope="row"><a [routerLink]="['/docente/ayudantias', f.idAyudantia, 'informes', f.id]">{{ f.estudiante }}</a><span class="sub">{{ f.asignatura }}</span></th>
                    <td data-etiqueta="Período">{{ f.desde | date: 'dd/MM/yyyy' }} al {{ f.hasta | date: 'dd/MM/yyyy' }}</td>
                    <td data-etiqueta="Enviado">{{ f.enviadoEn | date: 'dd/MM/yyyy' : '-0500' }}</td>
                    <td data-etiqueta="Horas" class="num">{{ f.horas | number: '1.0-2' }}</td>
                    <td data-etiqueta="Estado"><app-insignia [clave]="'informe.' + f.estado" /></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <app-paginacion [de]="d" (ir)="ir($event)" />
        } @else { <div class="vacio"><p>{{ estado() === 'ENVIADO' ? 'No hay informes por revisar.' : 'No hay informes.' }}</p></div> }
      } @else { <app-espera [consulta]="consulta" /> }
    </div>
  `,
})
export class InformesDeAyudantes {
  private readonly api = inject(ApiAyudantias);
  protected readonly estados: EstadoInforme[] = ['ENVIADO', 'OBSERVADO', 'APROBADO'];
  protected readonly estado = signal('ENVIADO');
  private readonly pagina = signal(0);
  protected readonly consulta = new Consulta(() => this.api.informes({ estado: this.estado(), pagina: this.pagina() }));

  constructor() { this.consulta.cargar(); }

  protected etiqueta(e: EstadoInforme): string { return defEstado('informe.' + e).etiqueta; }
  protected ir(pagina: number): void { this.pagina.set(pagina); this.consulta.cargar(); }
}
