import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { Router } from '@angular/router';
import { ApiAvisos } from '../../api/avisos';
import { Consulta } from '../../api/consulta';
import { leerProblema } from '../../api/problema';
import type { Aviso } from '../../api/tipos';
import { Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Mensajes } from '../../ui/mensajes';
import { Paginacion } from '../../ui/paginacion';

/** Avisos recibidos, con el enlace al registro relacionado (CU-02; RF-018). */
@Component({
  selector: 'app-avisos',
  imports: [DatePipe, Espera, Icono, Paginacion],
  template: `
    <div class="encabezado-vista">
      <div><h1>Avisos</h1></div>
      @if (api.sinLeer() && masReciente()) { <button type="button" class="btn btn-secundario" (click)="leerTodos()">Marcar todos como leídos</button> }
    </div>
    <div class="hoja">
      <div class="segmentos" role="group" aria-label="Avisos">
        <button type="button" [attr.aria-pressed]="!filtro().soloSinLeer" (click)="filtro.set({ soloSinLeer: false, pagina: 0 })">Todos</button>
        <button type="button" [attr.aria-pressed]="filtro().soloSinLeer" (click)="filtro.set({ soloSinLeer: true, pagina: 0 })">Sin leer @if (api.sinLeer()) { <span class="n">{{ api.sinLeer() }}</span> }</button>
      </div>
      @if (consulta.datos(); as d) {
        @if (d.contenido.length) {
          <ul class="avisos" [attr.aria-busy]="consulta.cargando()">
            @for (a of d.contenido; track a.id) {
              <li>
                <button type="button" [class.nuevo]="!a.leido" (click)="abrir(a)">
                  <span class="crece"><span class="titulo">{{ a.titulo }}@if (!a.leido) { <span class="sr-only">(sin leer)</span> }</span><span class="mensaje">{{ a.mensaje }}</span></span>
                  <span class="fecha">{{ a.creadoEn | date: 'dd/MM/yyyy, HH:mm' : '-0500' }}</span>
                  @if (a.enlace) { <app-icono nombre="chevron-right" /> }
                </button>
              </li>
            }
          </ul>
          <app-paginacion [de]="d" (ir)="ir($event)" />
        } @else { <div class="vacio"><p>{{ filtro().soloSinLeer ? 'No tienes avisos sin leer.' : 'No tienes avisos.' }}</p></div> }
      } @else { <app-espera [consulta]="consulta" /> }
    </div>
  `,
  styles: `
    .avisos { list-style: none; margin: 0; padding: 0; }
    li + li { border-top: var(--borde); }
    li button { all: unset; box-sizing: border-box; position: relative; width: 100%; display: flex; align-items: center; gap: 4px 20px; padding: 14px var(--hoja) 14px calc(var(--hoja) + 18px); cursor: pointer; }
    li button:hover { background: var(--neutro-50); }
    li button:focus-visible { box-shadow: inset 0 0 0 2px var(--verde-600); }
    .crece { display: flex; flex-direction: column; }
    .nuevo .titulo { font-weight: 600; }
    .nuevo::before { content: ''; position: absolute; left: var(--hoja); top: 22px; width: 8px; height: 8px; border-radius: 50%; background: var(--verde-600); }
    .mensaje { font-size: var(--t-dato); color: var(--neutro-700); }
    .fecha { flex: none; font-size: var(--t-nota); color: var(--neutro-600); }
    li app-icono { color: var(--neutro-500); }
    @media (max-width: 767px) { li button { flex-wrap: wrap; } .crece { flex: 1 1 70%; } .fecha { order: 3; flex: 1 1 100%; } }
  `,
})
export class PaginaAvisos {
  protected readonly api = inject(ApiAvisos);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  protected readonly filtro = signal({ soloSinLeer: false, pagina: 0 });
  protected readonly consulta = new Consulta(() => this.api.listar(this.filtro().soloSinLeer, this.filtro().pagina));
  /** Solo la primera página muestra el más reciente. */
  protected readonly masReciente = computed(() => (this.filtro().pagina === 0 ? Math.max(0, ...(this.consulta.datos()?.contenido ?? []).map((a) => a.id)) : 0));

  constructor() { effect(() => { this.filtro(); untracked(() => this.consulta.cargar()); }); }

  protected ir(pagina: number): void { this.filtro.update((f) => ({ ...f, pagina })); }

  /** Lo abre aunque no se haya podido marcar: seguirá sin leer. */
  protected abrir(a: Aviso): void {
    if (!a.leido) {
      this.api.leer(a.id).subscribe({
        next: () => this.consulta.datos.update((d) => d && { ...d, contenido: d.contenido.map((x) => (x.id === a.id ? { ...x, leido: true } : x)) }),
        error: () => undefined,
      });
    }
    if (a.enlace) void this.router.navigateByUrl(a.enlace);
  }

  protected leerTodos(): void {
    this.api.leerTodos(this.masReciente()).subscribe({
      next: () => this.consulta.cargar(),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
