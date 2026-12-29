import { DatePipe } from '@angular/common';
import { Component, effect, inject, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiPostulaciones } from '../../api/postulaciones';
import { Espera } from '../../ui/espera';
import { Insignia } from '../../ui/insignia';
import { Paginacion } from '../../ui/paginacion';

/** Mis postulaciones (CU-17; RF-017). */
@Component({
  selector: 'app-postulaciones',
  imports: [RouterLink, DatePipe, Insignia, Espera, Paginacion],
  template: `
    <div class="encabezado-vista"><div><h1>Mis postulaciones</h1></div></div>
    @if (consulta.datos(); as d) {
      @if (d.total) {
        <div class="hoja">
          <ul class="lista" [attr.aria-busy]="consulta.cargando()">
            @for (p of d.contenido; track p.id) {
              <li>
                <div class="crece">
                  <h2><a [routerLink]="['/estudiante/postulaciones', p.id]">{{ p.asignatura }}</a></h2>
                  <p class="texto-sec">{{ p.convocatoria }} · {{ p.carrera }}</p>
                  <p class="texto-sec pequeno">Enviada el {{ p.enviadaEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</p>
                </div>
                <app-insignia [clave]="'postulacion.' + p.estado" />
              </li>
            }
          </ul>
          <app-paginacion [de]="d" (ir)="pagina.set($event)" />
        </div>
      } @else { <div class="vacio"><p>Aún no tienes postulaciones.</p><a class="btn btn-primario" routerLink="/estudiante/convocatorias">Ver convocatorias</a></div> }
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .lista > li { align-items: flex-start; padding-block: var(--e4); }
  `,
})
export class Postulaciones {
  private readonly api = inject(ApiPostulaciones);
  protected readonly pagina = signal(0);
  protected readonly consulta = new Consulta(() => this.api.listar(this.pagina()));

  constructor() { effect(() => { this.pagina(); untracked(() => this.consulta.cargar()); }); }
}
