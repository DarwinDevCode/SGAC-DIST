import { Component, computed, effect, inject, input, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
import { Consulta } from '../../api/consulta';
import { ApiHistorial } from '../../api/historial';
import type { EntradaHistorial, HechoDeAyudantia, HistorialDeConcursos } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { defEstado } from '../../ui/estados';
import { Icono } from '../../ui/icono';
import { LineaTiempo } from '../../ui/linea-tiempo';
import { textoDeRuta } from '../../ui/parametro';

const DE_AYUDANTIA: Record<HechoDeAyudantia['tipo'], string> = {
  DESIGNACION: 'Designación como ayudante', INCUMPLIMIENTO: 'Incumplimiento', PERDIDA: 'Pérdida de la ayudantía', FINALIZACION: 'Finalización anticipada', INFORME_FINAL: 'Informe final', CERTIFICADO: 'Certificado emitido',
};

const deConcurso = (h: HistorialDeConcursos['hechos'][number]): EntradaHistorial => ({
  fecha: h.fecha,
  operacion: h.tipo === 'RESULTADO' ? 'Resultado del concurso' : 'Postulación',
  detalle: h.tipo === 'RESULTADO' ? (h.detalle ?? '') : [defEstado(`postulacion.${h.estado}`).etiqueta, h.detalle].filter(Boolean).join('. '),
  autor: `${h.asignatura} · ${h.periodo}`,
});
const deAyudantia = (h: HechoDeAyudantia): EntradaHistorial => ({ fecha: h.fecha, operacion: DE_AYUDANTIA[h.tipo], detalle: h.detalle, autor: `${h.asignatura} · ${h.periodo}` });

/** Postulaciones, resultados y ayudantías de un estudiante en orden (CU-47; RF-042). Son de dos servicios: si uno no responde se muestra la parte del otro. */
@Component({
  selector: 'app-historial-de-estudiante',
  imports: [RouterLink, Espera, Icono, LineaTiempo],
  template: `
    @if (concursos.estadoError() === 404 && !concursos.datos()) {
      <div class="encabezado-vista"><div><h1>Historial no disponible</h1></div></div>
      <div class="vacio"><p>El estudiante no tiene postulaciones que puedas ver.</p><a class="btn btn-secundario" [routerLink]="lista">Ver estudiantes</a></div>
    } @else {
      <nav class="migas" aria-label="Ubicación"><a [routerLink]="lista">Historial</a> / <span aria-current="page">{{ concursos.datos()?.nombre ?? 'Estudiante' }}</span></nav>
      <div class="encabezado-vista"><div><h1>{{ concursos.datos()?.nombre ?? 'Historial del estudiante' }}</h1>@if (concursos.datos(); as d) { <p class="subtitulo">{{ d.correo }}</p> }</div></div>
      @if (falta(); as f) {
        <div class="franja tono-aviso"><app-icono nombre="triangle-alert" /><p>{{ f }}</p><button type="button" class="btn btn-secundario btn-pequeno" (click)="cargar()">Reintentar</button></div>
      }
      @if (hechos(); as h) { <section class="seccion" aria-label="Historial"><app-linea-tiempo [entradas]="h" [conHora]="false" /></section> }
      @else { <app-espera [consulta]="concursos" /> }
    }
  `,
  styles: `.franja { margin-bottom: var(--e4); align-items: center; } .franja p { flex: 1; }`,
})
export class HistorialDeEstudiante {
  readonly id = input('', { transform: textoDeRuta });
  private readonly apiConcursos = inject(ApiHistorial);
  private readonly apiAyudantias = inject(ApiAyudantias);
  protected readonly lista = `/${inject(Router).url.split('/')[1]}/historial`;
  protected readonly concursos = new Consulta(() => this.apiConcursos.deConcursos(this.id()));
  protected readonly ayudantias = new Consulta(() => this.apiAyudantias.historial(this.id()));

  /** La parte que no se pudo consultar, si la otra sí. */
  protected readonly falta = computed(() => {
    if (this.concursos.error() && this.ayudantias.datos()) return 'No se pudieron consultar las postulaciones ni los resultados.';
    return this.ayudantias.error() && this.concursos.datos() ? 'No se pudieron consultar las ayudantías.' : '';
  });
  /** Espera a las dos respuestas para no mover lo que ya se está leyendo. */
  protected readonly hechos = computed(() => {
    const [c, a] = [this.concursos.datos(), this.ayudantias.datos()];
    if ((!c && !this.concursos.error()) || (!a && !this.ayudantias.error()) || (!c && !a)) return undefined;
    return [...(a ?? []).map(deAyudantia), ...(c?.hechos ?? []).map(deConcurso)].sort((x, y) => y.fecha.localeCompare(x.fecha));
  });

  constructor() { effect(() => { if (this.id()) untracked(() => this.cargar()); }); }

  protected cargar(): void { this.concursos.cargar(); this.ayudantias.cargar(); }
}
