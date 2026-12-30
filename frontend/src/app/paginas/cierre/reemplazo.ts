import { DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta } from '../../api/consulta';
import { Espera } from '../../ui/espera';
import { textoDeRuta } from '../../ui/parametro';

/** Participantes del mismo concurso que pueden ocupar el cupo liberado, por orden de mérito (CU-32; RF-036, RN-17). */
@Component({
  selector: 'app-reemplazo',
  imports: [RouterLink, DecimalPipe, Espera],
  template: `
    @if (consulta.datos(); as d) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/coordinador/ayudantias">Ayudantías</a> / <a [routerLink]="['/coordinador/ayudantias', id()]" [queryParams]="{ ver: 'cierre' }">{{ d.estudiante }}</a> / <span aria-current="page">Reemplazo</span></nav>
      <div class="encabezado-vista"><div><h1>Elegir reemplazo</h1><p class="subtitulo">{{ d.asignatura }} · {{ d.convocatoria }}</p></div></div>
      @if (d.candidatos.length) {
        <div class="hoja"><div class="tabla-contenedor">
          <table class="tabla tabla-tarjetas">
            <caption class="sr-only">Candidatos por orden de mérito</caption>
            <thead><tr><th scope="col" class="num">Puesto</th><th scope="col">Estudiante</th><th scope="col" class="num">Puntaje</th><th scope="col"><span class="sr-only">Acción</span></th></tr></thead>
            <tbody>
              @for (c of d.candidatos; track c.idPostulacion) {
                <tr>
                  <td data-etiqueta="Puesto" class="num">{{ c.posicion }}</td>
                  <th scope="row">{{ c.estudiante }}@if (c.impedimento) { <span class="sub">{{ c.impedimento }}</span> }</th>
                  <td data-etiqueta="Puntaje" class="num">{{ c.puntaje | number: '1.2-2' }}</td>
                  <td class="num">@if (!c.impedimento) { <a class="btn btn-secundario btn-pequeno" [routerLink]="[c.idPostulacion]" [attr.aria-label]="'Designar a ' + c.estudiante">Designar</a> }</td>
                </tr>
              }
            </tbody>
          </table>
        </div></div>
      } @else { <div class="vacio"><p>Nadie más alcanzó el puntaje mínimo en este concurso.</p><a class="btn btn-secundario" [routerLink]="['/coordinador/ayudantias', id()]">Volver a la ayudantía</a></div> }
    } @else if (consulta.estadoError() === 404 || consulta.estadoError() === 409) {
      <div class="encabezado-vista"><div><h1>Elegir reemplazo</h1></div></div>
      <div class="vacio"><p>{{ consulta.error() }}</p><a class="btn btn-secundario" routerLink="/coordinador/ayudantias">Ver ayudantías</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
})
export class Reemplazo {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiAyudantias);
  protected readonly consulta = new Consulta(() => this.api.reemplazos(this.id()));

  constructor() { effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); }); }
}
