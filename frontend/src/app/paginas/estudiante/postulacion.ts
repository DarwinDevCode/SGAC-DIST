import { DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiPostulaciones } from '../../api/postulaciones';
import { leerProblema } from '../../api/problema';
import type { DocumentoPresentado } from '../../api/tipos';
import { descargar, tamano } from '../../ui/archivos';
import { Espera } from '../../ui/espera';
import { defEstado } from '../../ui/estados';
import { Etapas } from '../../ui/etapas';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { LineaTiempo } from '../../ui/linea-tiempo';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

/** Estado, documentos e historial de una postulación propia (CU-17; RF-017). */
@Component({
  selector: 'app-postulacion',
  imports: [RouterLink, DecimalPipe, Insignia, Icono, Etapas, LineaTiempo, Espera],
  template: `
    @if (consulta.datos(); as p) {
      <nav class="migas" aria-label="Ubicación"><a routerLink="/estudiante/postulaciones">Mis postulaciones</a> / <span aria-current="page">{{ p.asignatura }}</span></nav>
      <div class="encabezado-vista">
        <div>
          <div class="titulo-estado"><h1>{{ p.asignatura }}</h1><app-insignia [clave]="'postulacion.' + p.estado" /></div>
          <p class="subtitulo"><a [routerLink]="['/estudiante/convocatorias', p.idConvocatoria]">{{ p.convocatoria }}</a>@if (p.docente) { · {{ p.docente }} }</p>
        </div>
      </div>
      <div class="pila">
        <section class="seccion" aria-label="Avance de la postulación">
          <app-etapas [estado]="p.estado" [enviadaEn]="p.enviadaEn" />
          @if (p.motivoEstado) { <p class="motivo-estado">Motivo: {{ p.motivoEstado }}</p> }
        </section>
        <div class="rejilla-principal">
          <section class="hoja" aria-labelledby="t-docs">
            <div class="hoja-cab"><h2 id="t-docs">Documentos</h2></div>
            <ul class="lista">
              @for (d of p.documentos; track d.id) {
                <li>
                  <div class="crece"><p class="fuerte">{{ d.tipo }}</p><p class="texto-sec pequeno archivo">{{ d.nombre }} ({{ tamano(d.tamano) }})</p>
                    @if (d.observacion) { <p class="observacion">{{ d.observacion }}</p> }</div>
                  <div class="fila"><app-insignia [clave]="'documento.' + d.estado" />
                    <button type="button" class="btn btn-texto btn-pequeno" (click)="bajar(d)" [attr.aria-label]="'Descargar ' + d.tipo"><app-icono nombre="download" /></button></div>
                </li>
              }
            </ul>
          </section>
          <div class="pila contenido-max">
            <section class="seccion pila" aria-labelledby="t-dec">
              <h2 id="t-dec">Datos declarados</h2>
              <dl class="datos renglones">
                <dt>Carrera</dt><dd>{{ p.declarados.carrera }}</dd>
                <dt>Semestre</dt><dd>{{ p.declarados.semestre }}</dd>
                <dt>Malla aprobada</dt><dd>{{ p.declarados.porcentajeMalla | number: '1.0-2' }} %</dd>
                <dt>Calificación</dt><dd>{{ p.declarados.calificacion | number: '1.0-2' }}</dd>
                <dt>Horas semanales</dt><dd>{{ p.declarados.horasDisponibles | number: '1.0-1' }} h</dd>
                <dt>Práctica laboral</dt><dd>{{ p.declarados.practicaLaboral ? 'Sí' : 'No' }}</dd>
              </dl>
            </section>
            <section class="seccion pila" aria-labelledby="t-hist">
              <h2 id="t-hist">Historial</h2>
              <app-linea-tiempo [entradas]="historial()" />
            </section>
          </div>
        </div>
      </div>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Postulación no disponible</h1></div></div>
      <div class="vacio"><p>Esta postulación no existe o no puedes verla.</p><a class="btn btn-secundario" routerLink="/estudiante/postulaciones">Ver mis postulaciones</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .motivo-estado { margin-top: var(--e4); font-size: var(--t-dato); }
    .archivo { overflow-wrap: anywhere; }
    .observacion { margin-top: 6px; padding: 8px 12px; background: var(--aviso-50); border-radius: var(--radio); font-size: var(--t-dato); }
  `,
})
export class PaginaPostulacion {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiPostulaciones);
  private readonly mensajes = inject(Mensajes);
  protected readonly consulta = new Consulta(() => this.api.obtener(this.id()));
  protected readonly historial = computed(() => (this.consulta.datos()?.historial ?? []).map((h) => ({ fecha: h.fecha, operacion: defEstado('postulacion.' + h.estado).etiqueta, detalle: '', autor: '' })));
  protected readonly tamano = tamano;

  constructor() { effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); }); }

  protected bajar(d: DocumentoPresentado): void {
    this.api.documento(Number(this.id()), d.id).subscribe({
      next: (contenido) => descargar(contenido, d.nombre),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
