import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import type { EstadoPostulacion } from '../api/tipos';
import { defEstado } from './estados';
import { Icono } from './icono';

interface Etapa { nombre: string; detalle: string; estado: 'hecha' | 'actual' | 'futura' | 'detenida'; }

/** Recorrido de una postulación: envío, admisión, oposición y resultado. No decide nada: solo muestra el estado que entrega el servidor. */
export function etapasDe(estado: EstadoPostulacion): Etapa[] {
  const etapa = (nombre: string, detalle: string, e: Etapa['estado']): Etapa => ({ nombre, detalle, estado: e });
  const final = defEstado('postulacion.' + estado).etiqueta;
  if (estado === 'DESISTIDA' || estado === 'ANULADA') return [etapa(final, '', 'detenida')];
  const terminada = estado === 'GANADORA' || estado === 'NO_GANADORA' || estado === 'DESIERTA';
  return [
    estado === 'ENVIADA' ? etapa('Admisión', 'En revisión', 'actual') : estado === 'NO_ADMITIDA' ? etapa('Admisión', final, 'detenida') : etapa('Admisión', 'Admitida', 'hecha'),
    estado === 'ADMITIDA' ? etapa('Oposición', '', 'actual') : estado === 'NO_SE_PRESENTO' ? etapa('Oposición', final, 'detenida')
      : etapa('Oposición', '', terminada || estado === 'CALIFICADA' ? 'hecha' : 'futura'),
    terminada ? etapa('Resultado', final, 'hecha') : etapa('Resultado', '', estado === 'CALIFICADA' ? 'actual' : 'futura'),
  ];
}

/** Cada etapa se distingue por la forma de su marca y por su texto, no solo por el color. */
@Component({
  selector: 'app-etapas',
  imports: [Icono, DatePipe],
  template: `
    <ol>
      <li class="hecha"><span class="marca"><app-icono nombre="check" [tamano]="13" /></span><span class="texto"><span class="nombre">Enviada</span><span class="detalle">{{ enviadaEn() | date: 'dd/MM/yyyy' : '-0500' }}</span></span></li>
      @for (x of etapas(); track x.nombre) {
        <li [class]="x.estado" [attr.aria-current]="x.estado === 'actual' ? 'step' : null">
          <span class="marca">@if (x.estado === 'hecha') { <app-icono nombre="check" [tamano]="13" /> } @else if (x.estado === 'detenida') { <app-icono nombre="x" [tamano]="13" /> }</span>
          <span class="texto"><span class="nombre">{{ x.nombre }}</span>@if (x.detalle) { <span class="detalle">{{ x.detalle }}</span> }@if (x.estado === 'futura') { <span class="sr-only">pendiente</span> }</span>
        </li>
      }
    </ol>
  `,
  styles: `
    :host { display: block; }
    ol { list-style: none; margin: 0; padding: 0; display: flex; }
    li { flex: 1; position: relative; min-width: 0; padding-right: 12px; }
    li::before { content: ''; position: absolute; top: 11px; left: 24px; right: 0; height: 2px; background: var(--neutro-200); }
    li:last-child { flex: 0 1 auto; padding-right: 0; }
    li:last-child::before { display: none; }
    .hecha::before { background: var(--verde-800); }
    .marca { position: relative; width: 24px; height: 24px; border-radius: 50%; display: flex; align-items: center; justify-content: center; border: 2px solid var(--neutro-300); background: var(--neutro-0); color: var(--neutro-0); flex: none; }
    .hecha .marca { background: var(--verde-800); border-color: var(--verde-800); }
    .actual .marca { border-color: var(--verde-800); }
    .actual .marca::after { content: ''; width: 10px; height: 10px; border-radius: 50%; background: var(--verde-600); }
    .detenida .marca { background: var(--neutro-600); border-color: var(--neutro-600); }
    .texto { display: flex; flex-direction: column; padding-top: 7px; line-height: 1.35; }
    .nombre { font-size: var(--t-dato); font-weight: 600; }
    .detalle { font-size: var(--t-nota); color: var(--neutro-600); }
    .futura .nombre { color: var(--neutro-600); font-weight: 400; }
    .actual .nombre { color: var(--verde-800); }
    @media (max-width: 600px) {
      ol { flex-direction: column; }
      li, li:last-child { display: flex; gap: 12px; padding: 0 0 14px; }
      li:last-child { padding-bottom: 0; }
      li::before { top: 24px; bottom: 0; left: 11px; right: auto; width: 2px; height: auto; }
      .texto { padding-top: 2px; }
    }
  `,
})
export class Etapas {
  readonly estado = input.required<EstadoPostulacion>();
  readonly enviadaEn = input.required<string>();
  protected readonly etapas = computed(() => etapasDe(this.estado()));
}
