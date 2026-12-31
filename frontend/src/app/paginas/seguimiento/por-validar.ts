import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta, Envio } from '../../api/consulta';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Mensajes } from '../../ui/mensajes';
import { Paginacion } from '../../ui/paginacion';

/** Actividades de sus ayudantes que esperan validación. El docente abre una para revisarla o aprueba varias a la vez (CU-36). */
@Component({
  selector: 'app-por-validar',
  imports: [RouterLink, DatePipe, DecimalPipe, ErrorEnvio, Espera, Paginacion],
  template: `
    <div class="encabezado-vista"><div><h1>Actividades por validar</h1><p class="subtitulo">Una actividad aprobada ya no se puede cambiar.</p></div></div>
    @if (consulta.datos(); as d) {
      @if (d.total) {
        <div class="hoja">
          <div class="hoja-cab">
            <label class="opcion"><input type="checkbox" [checked]="elegidas().length === d.contenido.length" [indeterminate]="elegidas().length > 0 && elegidas().length < d.contenido.length" (change)="todas()" />Elegir todas</label>
            <button type="button" class="btn btn-primario" [disabled]="!elegidas().length || envio.enviando()" (click)="aprobar()">{{ elegidas().length ? 'Aprobar ' + elegidas().length : 'Aprobar' }}</button>
          </div>
          @if (envio.error()) { <div class="hoja-cuerpo"><app-error-envio [error]="envio.error()" /></div> }
          <div class="tabla-contenedor" [attr.aria-busy]="consulta.cargando()">
            <table class="tabla tabla-tarjetas">
              <caption class="sr-only">Actividades por validar</caption>
              <thead><tr><th scope="col"><span class="sr-only">Elegir</span></th><th scope="col">Actividad</th><th scope="col">Ayudante</th><th scope="col">Fecha</th><th scope="col" class="num">Horas</th><th scope="col" class="num">Evidencias</th></tr></thead>
              <tbody>
                @for (a of d.contenido; track a.id) {
                  <tr>
                    <td class="elegir"><label class="opcion"><input type="checkbox" [checked]="elegidas().includes(a.id)" (change)="elegir(a.id)" [attr.aria-label]="'Elegir ' + a.tema + ' de ' + a.estudiante" /></label></td>
                    <th scope="row"><a [routerLink]="['/docente/ayudantias', a.idAyudantia, 'actividades', a.id]">{{ a.tema }}</a><span class="sub">{{ a.tipo }}</span></th>
                    <td data-etiqueta="Ayudante"><div>{{ a.estudiante }}<span class="sub">{{ a.asignatura }}</span></div></td>
                    <td data-etiqueta="Fecha"><div>{{ a.fecha | date: 'dd/MM/yyyy' }}<span class="sub">{{ a.horaInicio }} a {{ a.horaFin }}</span></div></td>
                    <td data-etiqueta="Horas" class="num">{{ a.horas | number: '1.0-2' }}</td>
                    <td data-etiqueta="Evidencias" class="num">{{ a.evidencias }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <app-paginacion [de]="d" (ir)="ir($event)" />
        </div>
      } @else { <div class="vacio"><p>No hay actividades por validar.</p></div> }
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `.elegir { width: 44px; }`,
})
export class PorValidar {
  private readonly api = inject(ApiAyudantias);
  private readonly mensajes = inject(Mensajes);
  private readonly pagina = signal(0);
  protected readonly consulta = new Consulta(() => this.api.actividades({ estado: 'PENDIENTE', pagina: this.pagina() }));
  protected readonly envio = new Envio();
  private readonly visibles = computed(() => this.consulta.datos()?.contenido ?? []);
  /** Solo las de la página que se ve. */
  protected readonly elegidas = linkedSignal<unknown, number[]>({ source: this.visibles, computation: () => [] });

  constructor() { this.consulta.cargar(); }

  protected ir(pagina: number): void { this.envio.limpiar(); this.pagina.set(pagina); this.consulta.cargar(); }
  protected elegir(id: number): void { this.elegidas.update((e) => (e.includes(id) ? e.filter((x) => x !== id) : [...e, id])); }
  protected todas(): void { this.elegidas.update((e) => (e.length === this.visibles().length ? [] : this.visibles().map((a) => a.id))); }

  protected aprobar(): void {
    const actividades = this.visibles().filter((a) => this.elegidas().includes(a.id)).map(({ id, revision }) => ({ id, revision }));
    void this.envio.hacer(this.api.revisarActividades({ actividades, decision: 'APROBADA', observacion: null }), () => {
      this.mensajes.exito(actividades.length === 1 ? 'Actividad aprobada.' : `${actividades.length} actividades aprobadas.`);
      this.ir(0);
    });
  }
}
