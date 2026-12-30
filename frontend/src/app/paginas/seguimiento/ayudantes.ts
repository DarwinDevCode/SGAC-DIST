import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta } from '../../api/consulta';
import { Espera } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';
import { Paginacion } from '../../ui/paginacion';

/** Ayudantías a cargo del docente, con lo que tiene por revisar. */
@Component({
  selector: 'app-ayudantes',
  imports: [RouterLink, Espera, Insignia, Paginacion],
  template: `
    <div class="encabezado-vista"><div><h1>Mis ayudantes</h1></div></div>
    @if (consulta.datos(); as d) {
      @if (d.total) {
        <div class="hoja">
          <div class="tabla-contenedor" [attr.aria-busy]="consulta.cargando()">
            <table class="tabla tabla-tarjetas">
              <caption class="sr-only">Ayudantías a tu cargo</caption>
              <thead><tr><th scope="col">Ayudante</th><th scope="col">Asignatura</th><th scope="col" class="num">Actividades por validar</th><th scope="col" class="num">Informes por revisar</th><th scope="col">Estado</th></tr></thead>
              <tbody>
                @for (a of d.contenido; track a.id) {
                  <tr>
                    <th scope="row"><a [routerLink]="['/docente/ayudantias', a.id]">{{ a.estudiante }}</a></th>
                    <td data-etiqueta="Asignatura"><div>{{ a.asignatura }}<span class="sub">{{ a.periodo }}</span></div></td>
                    <td data-etiqueta="Actividades por validar" class="num">{{ a.actividadesPorRevisar }}</td>
                    <td data-etiqueta="Informes por revisar" class="num">{{ a.informesPorRevisar }}</td>
                    <td data-etiqueta="Estado"><app-insignia [clave]="'ayudantia.' + a.estado" /></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <app-paginacion [de]="d" (ir)="ir($event)" />
        </div>
      } @else { <div class="vacio"><p>No tienes ayudantes a tu cargo.</p></div> }
    } @else { <app-espera [consulta]="consulta" /> }
  `,
})
export class Ayudantes {
  private readonly api = inject(ApiAyudantias);
  private readonly pagina = signal(0);
  protected readonly consulta = new Consulta(() => this.api.listar({ pagina: this.pagina() }));

  constructor() { this.consulta.cargar(); }

  protected ir(pagina: number): void { this.pagina.set(pagina); this.consulta.cargar(); }
}
