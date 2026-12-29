import { DecimalPipe } from '@angular/common';
import { Component, computed, input, output, signal } from '@angular/core';
import { tamano } from './archivos';
import { Icono } from './icono';

const EXTENSIONES: Record<string, string[]> = { JPG: ['.jpg', '.jpeg'] };

/**
 * Elige un archivo, también arrastrándolo. Revisa el formato y el tamaño antes de enviarlo; el servidor los vuelve a comprobar
 * con el contenido.
 */
@Component({
  selector: 'app-adjunto',
  imports: [Icono, DecimalPipe],
  template: `
    <div class="adjunto" [class.con-error]="!!mensaje()" [class.arrastrando]="arrastrando()"
         (dragover)="$event.preventDefault(); arrastrando.set(true)" (dragleave)="arrastrando.set(false)" (drop)="soltar($event)">
      <div class="datos">
        <span class="etiqueta">{{ etiqueta() }}@if (opcional()) { <span class="opcional">(opcional)</span> } @else { <span class="obligatorio" aria-hidden="true">*</span> }</span>
        @if (archivo(); as a) { <span class="archivo"><app-icono nombre="file-text" /><span class="nombre">{{ a.nombre }}</span><span class="texto-sec">{{ tamano(a.tamano) }}</span></span> }
        <span class="texto-sec pequeno" [class.sr-only]="archivo()" [id]="para() + '-ay'">{{ textoFormatos() }}, hasta {{ maximoMb() | number: '1.0-1' }} MB</span>
      </div>
      <input type="file" class="sr-only" [id]="para()" [accept]="extensiones()" (change)="elegir($event)" [attr.aria-label]="etiqueta()" [attr.aria-required]="!opcional()"
             [attr.aria-describedby]="para() + '-ay' + (mensaje() ? ' ' + para() + '-err' : '')" [attr.aria-invalid]="!!mensaje()" />
      <span class="fila">
        <label class="btn btn-secundario btn-pequeno" [for]="para()"><app-icono nombre="upload" />{{ archivo() ? 'Cambiar' : 'Elegir archivo' }}</label>
        @if (archivo() && opcional()) { <button type="button" class="btn btn-texto btn-pequeno" (click)="quitado.emit()" [attr.aria-label]="'Quitar ' + etiqueta()"><app-icono nombre="trash-2" /></button> }
      </span>
      @if (mensaje()) { <p class="error-campo" [id]="para() + '-err'">{{ mensaje() }}</p> }
    </div>
  `,
  styles: `
    .adjunto { position: relative; border: 1px dashed var(--neutro-400); border-radius: var(--radio); padding: 12px 14px; display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px var(--e4); }
    .arrastrando { border-color: var(--verde-600); background: var(--verde-50); }
    .con-error { border: 1px solid var(--error-700); }
    .datos { display: flex; flex-direction: column; min-width: 0; }
    .archivo { display: flex; align-items: center; gap: 8px; font-size: var(--t-dato); min-width: 0; }
    .archivo app-icono { color: var(--verde-800); }
    .nombre { overflow-wrap: anywhere; }
    .error-campo { flex-basis: 100%; }
    .opcional { margin-left: 5px; font-weight: 400; color: var(--neutro-600); }
    input:focus-visible + .fila label { box-shadow: var(--foco); }
  `,
})
export class Adjunto {
  readonly para = input.required<string>();
  readonly etiqueta = input.required<string>();
  /** Los que admite el reglamento, p. ej. PDF, JPG y PNG. */
  readonly formatos = input.required<string[]>();
  readonly maximoMb = input.required<number>();
  readonly archivo = input<{ nombre: string; tamano: number } | null>(null);
  readonly error = input<string | undefined>('');
  readonly opcional = input(false);
  readonly elegido = output<File>();
  readonly quitado = output<void>();

  protected readonly tamano = tamano;
  protected readonly arrastrando = signal(false);
  private readonly rechazo = signal('');
  protected readonly textoFormatos = computed(() => new Intl.ListFormat('es', { type: 'disjunction' }).format(this.formatos()));
  protected readonly extensiones = computed(() => this.formatos().flatMap((f) => EXTENSIONES[f] ?? [`.${f.toLowerCase()}`]).join(','));
  protected readonly mensaje = computed(() => this.rechazo() || this.error() || '');

  protected elegir(e: Event): void {
    const control = e.target as HTMLInputElement;
    this.recibir(control.files?.[0]);
    // Permite volver a elegir el mismo archivo después de corregirlo
    control.value = '';
  }
  protected soltar(e: DragEvent): void {
    e.preventDefault();
    this.arrastrando.set(false);
    this.recibir(e.dataTransfer?.files[0]);
  }
  private recibir(a?: File): void {
    if (!a) return;
    const formatoValido = this.extensiones().split(',').some((x) => a.name.toLowerCase().endsWith(x));
    const maximo = this.maximoMb().toLocaleString('es-EC', { maximumFractionDigits: 1 });
    this.rechazo.set(!formatoValido ? `El archivo debe ser ${this.textoFormatos()}.` : a.size > this.maximoMb() * 1024 * 1024 ? `El archivo supera el máximo de ${maximo} MB.` : '');
    if (!this.rechazo()) this.elegido.emit(a);
  }
}
