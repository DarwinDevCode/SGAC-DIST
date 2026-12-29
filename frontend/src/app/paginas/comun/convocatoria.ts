import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import { ApiPostulaciones } from '../../api/postulaciones';
import { leerProblema } from '../../api/problema';
import type { Convocatoria } from '../../api/tipos';
import { descargar } from '../../ui/archivos';
import { Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

/** Una convocatoria con sus asignaturas, fechas, requisitos y bases (CU-13, CU-15; RF-009, RF-010). */
@Component({
  selector: 'app-convocatoria',
  imports: [RouterLink, DatePipe, DecimalPipe, Insignia, Icono, Espera],
  template: `
    @if (consulta.datos(); as c) {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="lista">Convocatorias</a> / <span aria-current="page">{{ c.nombre }}</span></nav>
      <div class="encabezado-vista">
        <div>
          <div class="titulo-estado"><h1>{{ c.nombre }}</h1><app-insignia [clave]="'convocatoria.' + c.etapa" /></div>
          <p class="subtitulo">{{ c.carrera }} · Período {{ c.periodo }}</p>
        </div>
        <div class="fila">
          @if (c.bases) { <button type="button" class="btn btn-secundario" (click)="bajarBases(c)"><app-icono nombre="download" />Descargar bases</button> }
          @if (c.etapa === 'BORRADOR') { <a class="btn btn-primario" [routerLink]="[lista, c.id, 'editar']">Editar borrador</a> }
        </div>
      </div>
      @if (condiciones.datos()?.motivo; as motivo) { <div class="franja tono-info aviso-inscripcion"><app-icono nombre="info" /><p>{{ motivo }}@if (condiciones.datos()!.idPostulacion; as mia) {&ngsp;<a [routerLink]="['/estudiante/postulaciones', mia]">Ver mi postulación</a> }</p></div> }
      <div class="rejilla-principal">
        <div class="pila contenido-max">
          <section class="hoja" aria-labelledby="t-oferta">
            <div class="hoja-cab"><h2 id="t-oferta">Asignaturas</h2></div>
            <div class="tabla-contenedor">
              <table class="tabla tabla-tarjetas">
                <caption class="sr-only">Asignaturas de la convocatoria</caption>
                <thead><tr><th scope="col">Asignatura</th><th scope="col">Modalidad</th><th scope="col" class="num">Horas semanales</th><th scope="col" class="num">Cupos</th>@if (admite()) { <th scope="col"><span class="sr-only">Postular</span></th> }</tr></thead>
                <tbody>
                  @for (o of c.ofertas; track o.id) {
                    <tr>
                      <th scope="row"><div>{{ o.asignatura }}<span class="sub">{{ o.docente ?? 'Sin docente responsable' }}</span></div></th>
                      <td data-etiqueta="Modalidad">{{ o.modalidad }}</td>
                      <td data-etiqueta="Horas" class="num">{{ o.horasSemanales | number }} h</td>
                      <td data-etiqueta="Cupos" class="num">{{ o.cupos }}</td>
                      @if (admite()) { <td class="acciones">@if (o.estado === 'ACTIVA') { <a class="btn btn-primario btn-pequeno" [routerLink]="[lista, c.id, 'postular', o.id]" [attr.aria-label]="'Postular a ' + o.asignatura">Postular</a> }</td> }
                    </tr>
                  } @empty { <tr><td colspan="5" class="texto-sec">Sin asignaturas.</td></tr> }
                </tbody>
              </table>
            </div>
          </section>
          <section class="seccion pila" aria-labelledby="t-req">
            <h2 id="t-req">Requisitos</h2>
            <ol class="literales">
              @for (r of c.version.requisitos; track r.id) {
                <li><span>{{ r.literal }})</span><p>{{ r.descripcion }}</p></li>
              }
            </ol>
          </section>
        </div>
        <div class="pila contenido-max">
          <section class="seccion pila" aria-labelledby="t-fechas">
            <h2 id="t-fechas">Fechas</h2>
            <dl class="datos renglones">
              @for (h of fechas(); track $index) { <dt>{{ h.nombre }}</dt><dd>{{ h.fecha ? (h.fecha | date: 'dd/MM/yyyy') : '—' }}</dd> }
            </dl>
          </section>
          <section class="seccion pila-8" aria-labelledby="t-docs">
            <h2 id="t-docs">Documentos por adjuntar</h2>
            <ul class="lista documentos">
              @for (x of c.version.documentos; track x.id) {
                <li><div><p class="fuerte">{{ x.nombre }}@if (!x.obligatorio) {<span class="texto-sec opcional"> (opcional)</span>}</p><p class="texto-sec pequeno">{{ x.formatos.join(', ') }}, hasta {{ x.tamanoMaximoKb / 1024 | number: '1.0-1' }} MB</p></div></li>
              }
            </ul>
          </section>
          <p class="texto-sec pequeno">{{ c.version.nombre }}</p>
        </div>
      </div>
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Convocatoria no disponible</h1></div></div>
      <div class="vacio"><p>Esta convocatoria no existe o no puedes verla.</p><a class="btn btn-secundario" [routerLink]="lista">Ver convocatorias</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .aviso-inscripcion { margin-bottom: var(--e5); }
    .opcional { font-weight: 400; }
    .documentos { font-size: var(--t-dato); }
    .documentos > li { padding-block: 9px; }
  `,
})
export class PaginaConvocatoria {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(ApiConvocatorias);
  private readonly postulaciones = inject(ApiPostulaciones);
  private readonly mensajes = inject(Mensajes);
  protected readonly lista = `/${inject(Router).url.split('/')[1]}/convocatorias`;
  protected readonly consulta = new Consulta(() => this.api.obtener(this.id()));
  /** Si quien consulta es estudiante y la inscripción está abierta, se le indica si puede postular. */
  protected readonly condiciones = new Consulta(() => this.postulaciones.condiciones(this.id()));
  protected readonly admite = computed(() => !!this.condiciones.datos() && !this.condiciones.datos()!.motivo);
  /** Las de la convocatoria junto con las demás actividades, en orden. Las que aún no se definen van al final. */
  protected readonly fechas = computed(() => {
    const c = this.consulta.datos();
    if (!c) return [];
    const propias = [{ nombre: 'Inicio de inscripción', fecha: c.inscripcionDesde }, { nombre: 'Fin de inscripción', fecha: c.inscripcionHasta }, { nombre: 'Oposición prevista', fecha: c.oposicionPrevista }];
    return [...propias, ...c.calendario].sort((a, b) => (a.fecha ?? '9').localeCompare(b.fecha ?? '9'));
  });

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    effect(() => {
      const abierta = this.consulta.datos()?.etapa === 'INSCRIPCION_ABIERTA';
      if (abierta && this.lista.startsWith('/estudiante/')) untracked(() => this.condiciones.cargar());
    });
  }

  protected bajarBases(c: Convocatoria): void {
    this.api.bases(c.id).subscribe({
      next: (contenido) => descargar(contenido, c.bases!.nombre),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
