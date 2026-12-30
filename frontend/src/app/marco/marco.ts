import { Component, DestroyRef, ElementRef, HostListener, computed, effect, inject, signal, untracked, viewChild } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { ApiAyudantias } from '../api/ayudantias';
import { Catalogos } from '../api/catalogos';
import type { CodigoRol } from '../sesion/roles';
import { Sesion } from '../sesion/sesion';
import { Icono } from '../ui/icono';
import { MarcaSgac } from '../ui/marca-sgac';
import { Campana } from './campana';
import { MenuUsuario } from './menu-usuario';
import { DE_AYUDANTE, MENUS } from './menus';

const PREFERENCIA = 'sgac:panel-contraido';

/**
 * Marco de las vistas con sesión. La cabecera reúne lo que no depende del módulo (período y cuenta);
 * el panel lateral, los módulos del rol. En escritorio el panel se contrae a iconos y recuerda la elección;
 * por debajo de 1024 px se abre sobre el contenido.
 */
@Component({
  selector: 'app-marco',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icono, MarcaSgac, MenuUsuario, Campana],
  template: `
    <button type="button" class="saltar" (click)="irAlContenido()">Saltar al contenido</button>
    <header>
      <button #boton type="button" class="alternar" (click)="alternar()" [attr.aria-expanded]="movil() ? abierto() : !contraido()" aria-controls="panel-lateral"
              [attr.aria-label]="movil() ? (abierto() ? 'Cerrar menú' : 'Menú') : contraido() ? 'Expandir el panel' : 'Contraer el panel'">
        <app-icono [nombre]="movil() ? (abierto() ? 'x' : 'menu') : 'panel-left'" [tamano]="20" />
      </button>
      <a class="marca" [routerLink]="inicio()">
        <app-marca-sgac [tamano]="24" />
        <span class="nombre"><span>Ayudantías de Cátedra</span><span class="facultad">Facultad de Ciencias de la Computación · UTEQ</span></span><span class="sr-only">, ir al inicio</span>
      </a>
      <span class="espacio"></span>
      @if (periodo(); as p) { <span class="periodo"><span class="rotulo">Período</span> {{ p }}</span> }
      <app-campana />
      <app-menu-usuario />
    </header>
    <div class="cuerpo" [class.contraido]="contraido() && !movil()">
      @if (movil() && abierto()) { <div class="velo" (click)="cerrar()"></div> }
      <aside id="panel-lateral" [class.abierto]="abierto()" [attr.inert]="movil() && !abierto() ? '' : null">
        <nav #menu aria-label="Menú principal">
          @for (g of grupos(); track $index) {
            <div class="grupo">
              @if (g.titulo) { <p class="titulo" [id]="'grupo-' + $index">{{ g.titulo }}</p> }
              <ul [attr.aria-labelledby]="g.titulo ? 'grupo-' + $index : null">
                @for (i of g.items; track i.ruta) {
                  <li><a [routerLink]="i.ruta" routerLinkActive="activo" ariaCurrentWhenActive="page"><app-icono [nombre]="i.icono" [tamano]="18" /><span class="texto">{{ i.texto }}</span></a></li>
                }
              </ul>
            </div>
          }
        </nav>
      </aside>
      <main #principal id="contenido" tabindex="-1">
        <router-outlet />
      </main>
    </div>
  `,
  styles: `
    :host { display: block; min-height: 100vh; }
    .saltar { position: absolute; left: 8px; top: -60px; z-index: 100; background: var(--neutro-0); color: var(--verde-800); border: 2px solid var(--verde-600); padding: 8px 12px; border-radius: var(--radio); font: inherit; cursor: pointer; }
    .saltar:focus { top: 8px; }

    header { position: sticky; top: 0; z-index: 30; height: var(--alto-cabecera); display: flex; align-items: center; gap: 12px; padding: 0 20px 0 12px; background: var(--verde-800); color: var(--neutro-0); --foco: 0 0 0 2px var(--verde-800), 0 0 0 4px var(--oro); }
    .alternar { flex: none; width: 44px; height: 44px; display: inline-flex; align-items: center; justify-content: center; background: none; border: none; border-radius: var(--radio); color: var(--neutro-0); cursor: pointer; }
    .alternar:hover { background: var(--verde-900); }
    .marca { display: inline-flex; align-items: center; gap: 14px; color: var(--neutro-0); text-decoration: none; min-width: 0; }
    .marca:hover { color: var(--neutro-0); }
    .nombre { display: flex; flex-direction: column; border-left: 1px solid rgb(255 255 255 / 32%); padding-left: 14px; font-size: 15px; font-weight: 600; line-height: 1.3; white-space: nowrap; }
    .facultad { font-size: 12.5px; font-weight: 400; color: var(--verde-100); }
    .espacio { flex: 1; }
    .periodo { font-size: var(--t-dato); white-space: nowrap; padding-right: 12px; }
    .rotulo { color: var(--verde-100); }

    .cuerpo { display: grid; grid-template-columns: var(--ancho-panel) minmax(0, 1fr); align-items: start; }
    .cuerpo.contraido { grid-template-columns: var(--ancho-riel) minmax(0, 1fr); }
    aside { position: sticky; top: var(--alto-cabecera); height: calc(100vh - var(--alto-cabecera)); background: var(--neutro-0); border-right: 1px solid var(--neutro-200); overflow-y: auto; z-index: 20; }
    nav { padding: 14px 12px 24px; display: flex; flex-direction: column; }
    .grupo + .grupo { margin-top: 10px; padding-top: 12px; border-top: 1px solid var(--neutro-100); }
    .titulo { padding: 0 12px 6px; font-size: var(--t-nota); color: var(--neutro-500); }
    ul { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 2px; }
    nav a { position: relative; display: flex; align-items: center; gap: 12px; min-height: 42px; padding: 8px 12px; border-radius: var(--radio); color: var(--neutro-700); font-size: var(--t-dato); font-weight: 600; line-height: 1.35; text-decoration: none; }
    nav a app-icono { color: var(--neutro-500); }
    nav a:hover { background: var(--neutro-100); color: var(--neutro-900); }
    nav a.activo { background: var(--verde-50); color: var(--verde-800); }
    nav a.activo app-icono { color: var(--verde-800); }
    nav a.activo::before { content: ''; position: absolute; left: -12px; top: 6px; bottom: 6px; width: 4px; border-radius: 0 2px 2px 0; background: var(--verde-600); }

    .contraido aside { overflow: visible; }
    .contraido .titulo { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    .contraido nav a { justify-content: center; padding-inline: 0; }
    .contraido .texto { position: absolute; left: calc(100% + 10px); top: 50%; transform: translateY(-50%); z-index: 1; padding: 6px 10px; border-radius: var(--radio); background: var(--neutro-900); color: var(--neutro-0); white-space: nowrap; font-size: var(--t-nota); opacity: 0; pointer-events: none; }
    .contraido a:hover .texto, .contraido a:focus-visible .texto { opacity: 1; }

    main { min-width: 0; padding-bottom: 56px; }
    main:focus { outline: none; box-shadow: none; }

    @media (max-width: 1100px) { .periodo { display: none; } }
    @media (max-width: 1023px) {
      .cuerpo, .cuerpo.contraido { grid-template-columns: minmax(0, 1fr); }
      aside { position: fixed; left: 0; bottom: 0; width: min(300px, 84vw); height: auto; visibility: hidden; transform: translateX(-100%); box-shadow: var(--sombra-flotante); }
      aside.abierto { visibility: visible; transform: none; }
      .velo { position: fixed; inset: var(--alto-cabecera) 0 0; background: rgb(1 40 18 / 48%); z-index: 15; }
      nav a { min-height: 46px; }
    }
    @media (max-width: 767px) { header { padding: 0 8px 0 6px; gap: 4px; } .nombre { display: none; } }
    @media (prefers-reduced-motion: no-preference) { .cuerpo { transition: grid-template-columns .16s ease; } }
    @media (max-width: 1023px) and (prefers-reduced-motion: no-preference) { aside { transition: transform .16s ease, visibility .16s; } }
  `,
})
export class Marco {
  private readonly sesion = inject(Sesion);
  private readonly catalogos = inject(Catalogos);
  private readonly ayudantias = inject(ApiAyudantias);
  private readonly principal = viewChild.required<ElementRef<HTMLElement>>('principal');
  private readonly boton = viewChild.required<ElementRef<HTMLElement>>('boton');
  private readonly menu = viewChild.required<ElementRef<HTMLElement>>('menu');
  private readonly esMovil = matchMedia('(max-width: 1023px)');
  private readonly esEstrecho = matchMedia('(max-width: 1279px)');

  protected readonly movil = signal(this.esMovil.matches);
  protected readonly abierto = signal(false);
  protected readonly contraido = signal(this.preferencia() ?? this.esEstrecho.matches);
  /** No cambia al renovar la sesión. */
  private readonly rol = computed(() => this.sesion.rol()?.rol);
  protected readonly grupos = computed(() => {
    const rol = this.rol() as CodigoRol;
    const grupos = MENUS[rol] ?? [];
    return rol === 'ESTUDIANTE' && this.ayudantias.propias().length ? [...grupos.slice(0, -1), DE_AYUDANTE, ...grupos.slice(-1)] : grupos;
  });
  protected readonly inicio = this.sesion.inicio;
  protected readonly periodo = computed(() => this.catalogos.vigente()?.nombre);

  constructor() {
    // El período es un dato de apoyo: si no se puede consultar, la cabecera se muestra sin él
    this.catalogos.periodos().subscribe({ error: () => undefined });
    effect(() => {
      const estudiante = this.rol() === 'ESTUDIANTE';
      this.ayudantias.propias.set([]);
      if (estudiante) untracked(() => this.ayudantias.cargarPropias());
    });
    const alMovil = () => { this.movil.set(this.esMovil.matches); this.abierto.set(false); };
    const alEstrecho = () => { if (this.preferencia() === null) this.contraido.set(this.esEstrecho.matches); };
    this.esMovil.addEventListener('change', alMovil);
    this.esEstrecho.addEventListener('change', alEstrecho);
    const sub = inject(Router).events.subscribe((ev) => {
      if (ev instanceof NavigationEnd) this.abierto.set(false);
    });
    inject(DestroyRef).onDestroy(() => {
      this.esMovil.removeEventListener('change', alMovil);
      this.esEstrecho.removeEventListener('change', alEstrecho);
      sub.unsubscribe();
    });
  }

  private preferencia(): boolean | null {
    try { const v = localStorage.getItem(PREFERENCIA); return v === null ? null : v === 'si'; } catch { return null; }
  }

  protected alternar(): void {
    if (this.movil()) {
      this.abierto.set(!this.abierto());
      if (this.abierto()) setTimeout(() => (this.menu().nativeElement.querySelector('a.activo, a') as HTMLElement | null)?.focus(), 30);
      return;
    }
    this.contraido.set(!this.contraido());
    try { localStorage.setItem(PREFERENCIA, this.contraido() ? 'si' : 'no'); } catch { /* sin almacenamiento, la elección dura lo que la visita */ }
  }

  protected cerrar(): void {
    this.abierto.set(false);
    this.boton().nativeElement.focus();
  }

  @HostListener('document:keydown.escape')
  protected escape(): void { if (this.movil() && this.abierto()) this.cerrar(); }

  protected irAlContenido(): void {
    this.principal().nativeElement.focus();
  }
}
