import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, input, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { ApiConvocatorias } from '../../api/convocatorias';
import { ApiPostulaciones } from '../../api/postulaciones';
import { leerProblema } from '../../api/problema';
import type { Convocatoria } from '../../api/tipos';
import { descargar } from '../../ui/archivos';
import { ModificarConvocatoria } from '../coordinador/modificar-convocatoria';
import { PublicarResultados } from '../coordinador/publicar-resultados';
import { Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

/** Una convocatoria con sus asignaturas, fechas, requisitos y bases y los cambios hechos después de publicarla (CU-13 a CU-15; RF-009, RF-010, RF-058). */
@Component({
  selector: 'app-convocatoria',
  imports: [RouterLink, DatePipe, DecimalPipe, Insignia, Icono, Espera, ModificarConvocatoria, PublicarResultados],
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
          @if (!deEstudiante && algunaCerrada()) { <button type="button" class="btn btn-secundario" (click)="bajarReporte(c)"><app-icono nombre="download" />Reporte de resultados</button> }
          @if (modificable() || (coordina && c.etapa === 'RESULTADOS_PUBLICADOS')) { <a class="btn btn-secundario" [routerLink]="[lista, c.id, 'comision']">Comisión</a> }
          @if (c.etapa === 'BORRADOR') { <a class="btn btn-primario" [routerLink]="[lista, c.id, 'editar']">Editar borrador</a> }
          @if (cerrada()) { <button type="button" class="btn btn-primario" (click)="publicar.abrir()">Publicar resultados</button> }
          @if (modificable()) {
            @if (c.prorrogable) { <button type="button" class="btn btn-secundario" (click)="modificar.abrir('prorroga')">Prorrogar inscripción</button> }
            <button type="button" class="btn btn-secundario" (click)="modificar.abrir('correccion')">Corregir datos</button>
            @if (!algunaCerrada()) { <button type="button" class="btn btn-secundario peligro" (click)="modificar.abrir('anulacion')">Anular</button> }
          }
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
                <thead><tr><th scope="col">Asignatura</th><th scope="col">Modalidad</th><th scope="col" class="num">Horas semanales</th><th scope="col" class="num">Cupos</th>@if (admite()) { <th scope="col"><span class="sr-only">Postular</span></th> }@if (retirable()) { <th scope="col"><span class="sr-only">Retirar</span></th> }</tr></thead>
                <tbody>
                  @for (o of c.ofertas; track o.id) {
                    <tr>
                      <th scope="row"><div>{{ o.asignatura }}<span class="sub">{{ o.estado === 'RETIRADA' ? 'Retirada' : (o.docente ?? 'Sin docente responsable') }}</span>@if (!deEstudiante && (o.estado === 'CONSOLIDADA' || o.estado === 'DESIERTA')) { <app-insignia [clave]="'concurso.' + o.estado" /> }</div></th>
                      <td data-etiqueta="Modalidad">{{ o.modalidad }}</td>
                      <td data-etiqueta="Horas" class="num">{{ o.horasSemanales | number }} h</td>
                      <td data-etiqueta="Cupos" class="num">{{ o.cupos }}</td>
                      @if (admite()) { <td class="acciones">@if (o.estado === 'ACTIVA') { <a class="btn btn-primario btn-pequeno" [routerLink]="[lista, c.id, 'postular', o.id]" [attr.aria-label]="'Postular a ' + o.asignatura">Postular</a> }</td> }
                      @if (retirable()) { <td class="acciones">@if (o.estado === 'ACTIVA') { <button type="button" class="btn btn-texto btn-pequeno" (click)="modificar.abrir('retiro', o)" [attr.aria-label]="'Retirar ' + o.asignatura">Retirar</button> }</td> }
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
          @if (cambios().length) {
            <section class="seccion pila-8" aria-labelledby="t-cambios">
              <h2 id="t-cambios">Cambios</h2>
              <ul class="lista documentos">
                @for (m of cambios(); track m.registradaEn) {
                  <li><div>
                    <p class="fuerte">{{ tipos[m.tipo] }}<span class="texto-sec opcional">, {{ m.registradaEn | date: 'dd/MM/yyyy' : '-0500' }}</span></p>
                    @for (v of m.valores; track $index) { <p>{{ v.nuevo ?? v.anterior }}@if (v.nuevo && v.anterior) { <span class="texto-sec pequeno anterior">Antes: {{ v.anterior.slice(v.anterior.lastIndexOf(': ') + 2) }}</span> }</p> }
                    <p class="texto-sec pequeno">{{ m.motivo }}</p>
                  </div></li>
                }
              </ul>
            </section>
          }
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
      <app-publicar-resultados #publicar [convocatoria]="c" (publicada)="consulta.datos.set($event)" />
      <app-modificar-convocatoria #modificar [convocatoria]="c" (guardada)="consulta.datos.set($event)" />
    } @else if (consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Convocatoria no disponible</h1></div></div>
      <div class="vacio"><p>Esta convocatoria no existe o no puedes verla.</p><a class="btn btn-secundario" [routerLink]="lista">Ver convocatorias</a></div>
    } @else { <app-espera [consulta]="consulta" /> }
  `,
  styles: `
    .aviso-inscripcion { margin-bottom: var(--e5); }
    .opcional { font-weight: 400; }
    .anterior { display: block; }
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

  protected readonly tipos = { PRORROGA: 'Prórroga', CORRECCION: 'Corrección', RETIRO: 'Asignatura retirada', ANULACION: 'Convocatoria anulada' };
  protected readonly deEstudiante = this.lista.startsWith('/estudiante/');
  protected readonly coordina = this.lista.startsWith('/coordinador/');
  protected readonly modificable = computed(() => this.coordina && ['PUBLICADA', 'INSCRIPCION_ABIERTA', 'INSCRIPCION_CERRADA'].includes(this.consulta.datos()?.etapa ?? ''));
  protected readonly algunaCerrada = computed(() => !!this.consulta.datos()?.ofertas.some((o) => o.estado === 'CONSOLIDADA' || o.estado === 'DESIERTA'));
  protected readonly retirable = computed(() => this.modificable() && !!this.consulta.datos()?.ofertas.some((o) => o.estado === 'ACTIVA'));
  /** La comisión ya cerró todas las asignaturas y falta publicar (RF-026). */
  protected readonly cerrada = computed(() => {
    const c = this.consulta.datos();
    return this.coordina && c?.etapa === 'INSCRIPCION_CERRADA' && c.ofertas.every((o) => o.estado !== 'ACTIVA');
  });
  /** Una corrección deja un registro por cada dato: se muestran juntos. */
  protected readonly cambios = computed(() => {
    const grupos = new Map<string, Convocatoria['modificaciones'][number] & { valores: { anterior: string | null; nuevo: string | null }[] }>();
    for (const m of this.consulta.datos()?.modificaciones ?? []) {
      const g = grupos.get(m.registradaEn) ?? { ...m, valores: [] };
      g.valores.push({ anterior: m.anterior, nuevo: m.nuevo });
      grupos.set(m.registradaEn, g);
    }
    return [...grupos.values()];
  });

  constructor() {
    effect(() => { if (this.id()) untracked(() => this.consulta.cargar()); });
    effect(() => {
      const abierta = this.consulta.datos()?.etapa === 'INSCRIPCION_ABIERTA';
      if (abierta && this.deEstudiante) untracked(() => this.condiciones.cargar());
    });
  }

  protected bajarReporte(c: Convocatoria): void {
    this.api.reporteDeResultados(c.id).subscribe({
      next: (contenido) => descargar(contenido, `Resultados ${c.nombre}.pdf`),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }

  protected bajarBases(c: Convocatoria): void {
    this.api.bases(c.id).subscribe({
      next: (contenido) => descargar(contenido, c.bases!.nombre),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
