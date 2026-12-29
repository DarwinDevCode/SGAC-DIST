import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiSeleccion } from '../../api/seleccion';
import { leerProblema } from '../../api/problema';
import type { ConvocatoriaPorCalificar } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';

/** Convocatorias cuya comisión integra quien ingresó, con sus asignaturas (CU-24; RF-020). */
@Component({
  selector: 'app-concursos',
  imports: [RouterLink, Insignia, Espera],
  template: `
    <div class="encabezado-vista"><div><h1>Selección</h1></div></div>
    @if (consulta.datos(); as cs) {
      <div class="pila">
        @for (c of cs; track c.id) {
          <section class="hoja" [attr.aria-labelledby]="'t-' + c.id">
            <div class="hoja-cab"><div><h2 [id]="'t-' + c.id">{{ c.nombre }}</h2><p class="texto-sec pequeno">{{ c.carrera }}</p></div>
              @if (hayCerradas(c)) { <button type="button" class="btn btn-texto" (click)="generarActas(c)">Volver a generar las actas</button> }</div>
            <div class="tabla-contenedor">
              <table class="tabla tabla-tarjetas">
                <caption class="sr-only">Asignaturas de {{ c.nombre }}</caption>
                <thead><tr><th scope="col">Asignatura</th><th scope="col" class="num">Cupos</th><th scope="col" class="num">Postulantes admitidos</th><th scope="col">Estado</th></tr></thead>
                <tbody>
                  @for (a of c.asignaturas; track a.idOferta) {
                    <tr><th scope="row"><a [routerLink]="['/seleccion/asignaturas', a.idOferta]">{{ a.nombre }}</a></th>
                      <td data-etiqueta="Cupos" class="num">{{ a.cupos }}</td><td data-etiqueta="Postulantes" class="num">{{ a.postulantes }}</td>
                      <td data-etiqueta="Estado"><app-insignia [clave]="'concurso.' + a.estado" /></td></tr>
                  }
                </tbody>
              </table>
            </div>
          </section>
        } @empty { <div class="vacio"><p>No integras ninguna comisión de selección.</p></div> }
      </div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
})
export class Concursos {
  private readonly api = inject(ApiSeleccion);
  private readonly mensajes = inject(Mensajes);
  protected readonly consulta = new Consulta(() => this.api.convocatorias());

  protected hayCerradas(c: ConvocatoriaPorCalificar): boolean { return c.asignaturas.some((a) => a.estado === 'CONSOLIDADA' || a.estado === 'DESIERTA'); }

  protected generarActas(c: ConvocatoriaPorCalificar): void {
    this.api.generarActas(c.id).subscribe({
      next: (r) => this.mensajes.exito(r.cantidad === 1 ? 'El acta estará lista en unos segundos.' : `Las ${r.cantidad} actas estarán listas en unos segundos.`),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }

  constructor() { this.consulta.cargar(); }
}
