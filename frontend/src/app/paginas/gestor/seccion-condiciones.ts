import { Component, input } from '@angular/core';
import { FormsModule } from '@angular/forms';
import type { Envio } from '../../api/consulta';
import type { ContenidoDelReglamento } from '../../api/tipos';
import { Campo } from '../../ui/campo';

type Numerico = 'puntajeMinimo' | 'maxPostulaciones' | 'maxAyudantias' | 'quorum' | 'diasInscripcion' | 'diasCitacion' | 'minutosExposicion' | 'minutosPreguntas' | 'umbral';
const GRUPOS: { titulo: string; campos: { clave: Numerico; texto: string; ayuda?: string }[] }[] = [
  { titulo: 'Postulación', campos: [{ clave: 'diasInscripcion', texto: 'Días laborables de inscripción' }, { clave: 'maxPostulaciones', texto: 'Postulaciones por estudiante', ayuda: 'En una misma convocatoria' }, { clave: 'maxAyudantias', texto: 'Ayudantías por estudiante', ayuda: 'Al mismo tiempo' }] },
  { titulo: 'Concurso', campos: [{ clave: 'puntajeMinimo', texto: 'Puntaje mínimo para ganar' }, { clave: 'quorum', texto: 'Integrantes para sesionar' }, { clave: 'diasCitacion', texto: 'Días entre la citación y la oposición' }, { clave: 'minutosExposicion', texto: 'Minutos de exposición' }, { clave: 'minutosPreguntas', texto: 'Minutos de preguntas' }] },
];

/** Plazos, límites y mínimos del reglamento. */
@Component({
  selector: 'app-seccion-condiciones',
  imports: [FormsModule, Campo],
  template: `
    @let c = contenido();
    <app-campo para="g-nom" etiqueta="Nombre" [error]="envio().campos()['nombre']"><input id="g-nom" maxlength="150" [(ngModel)]="c.nombre" /></app-campo>
    @for (g of grupos; track g.titulo) {
      <h2>{{ g.titulo }}</h2>
      <div class="rejilla-3">
        @for (x of g.campos; track x.clave) {
          <app-campo [para]="'g-' + x.clave" [etiqueta]="x.texto" [ayuda]="x.ayuda ?? ''" [error]="envio().campos()[x.clave]"><input [id]="'g-' + x.clave" type="number" min="0" [step]="x.clave === 'puntajeMinimo' ? 0.01 : 1" [(ngModel)]="c[x.clave]" /></app-campo>
        }
      </div>
    }
    <h2>Seguimiento</h2>
    <div class="rejilla-3">
      <app-campo para="g-per" etiqueta="Informes de labores" [error]="envio().campos()['periodicidad']">
        <select id="g-per" [(ngModel)]="c.periodicidad"><option value="SEMANAL">Cada semana</option><option value="QUINCENAL">Cada quincena</option><option value="MENSUAL">Cada mes</option><option value="SEMESTRAL">Uno por período</option></select></app-campo>
      <app-campo para="g-umb" etiqueta="Incumplimientos tolerados" [error]="envio().campos()['umbral']"><input id="g-umb" type="number" min="0" [(ngModel)]="c.umbral" /></app-campo>
      <app-campo para="g-inh" etiqueta="Meses sin postular tras una pérdida" ayuda="Vacío si no puede volver a postular" [opcional]="true" [error]="envio().campos()['mesesInhabilitacion']"><input id="g-inh" type="number" placeholder="No vuelve a postular" min="1" [(ngModel)]="c.mesesInhabilitacion" /></app-campo>
    </div>
  `,
  styles: `:host { display: grid; gap: var(--e4); } h2 { margin-top: var(--e3); }`,
})
export class SeccionCondiciones {
  readonly contenido = input.required<ContenidoDelReglamento>();
  readonly envio = input.required<Envio>();
  protected readonly grupos = GRUPOS;
}
