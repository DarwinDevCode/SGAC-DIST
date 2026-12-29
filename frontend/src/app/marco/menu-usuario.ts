import { Component, ElementRef, HostListener, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import type { RolAsignado } from '../api/tipos';
import { leerProblema } from '../api/problema';
import { Sesion } from '../sesion/sesion';
import { Icono } from '../ui/icono';
import { Mensajes } from '../ui/mensajes';

/** Usuario con su rol activo y ámbito; cambio de rol sin cerrar sesión (RF-004). */
@Component({
  selector: 'app-menu-usuario',
  imports: [Icono],
  template: `
    <button type="button" class="disparador" (click)="abierto.set(!abierto())" [attr.aria-expanded]="abierto()" aria-haspopup="menu" aria-controls="menu-usuario">
      <span class="iniciales" aria-hidden="true">{{ iniciales() }}</span>
      <span class="pila-0 identidad">
        <span class="nombre">{{ nombreUsuario() }}</span>
        <span class="rol">{{ rolTexto() }}</span>
      </span>
      <app-icono nombre="chevron-down" />
    </button>
    @if (abierto()) {
      <div class="menu" id="menu-usuario" role="menu" aria-label="Cuenta">
        <div class="ficha"><p class="fuerte">{{ nombreUsuario() }}</p><p class="ambito">{{ correo() }}</p></div>
        <p class="titulo">{{ roles().length > 1 ? 'Trabajar como' : 'Rol' }}</p>
        @for (r of roles(); track r.idAsignacion) {
          <button type="button" role="menuitemradio" [attr.aria-checked]="r.idAsignacion === rolActivo()?.idAsignacion" class="opcion" (click)="elegir(r)">
            <span class="marca">@if (r.idAsignacion === rolActivo()?.idAsignacion) {<app-icono nombre="check" />}</span>
            <span class="pila-0"><span class="fuerte">{{ r.nombreRol }}</span>@if (r.ambito) { <span class="ambito">{{ r.ambito }}</span> }</span>
          </button>
        }
        <hr />
        <button type="button" role="menuitem" class="opcion" (click)="clave()">
          <span class="marca"><app-icono nombre="key-round" /></span><span class="fuerte">Cambiar contraseña</span>
        </button>
        <button type="button" role="menuitem" class="opcion" (click)="salir()">
          <span class="marca"><app-icono nombre="log-out" /></span><span class="fuerte">Cerrar sesión</span>
        </button>
      </div>
    }
  `,
  styles: `
    :host { position: relative; display: inline-flex; }
    .disparador { display: inline-flex; align-items: center; gap: 10px; background: none; border: none; color: var(--neutro-0); padding: 4px 8px; margin-right: -8px; border-radius: var(--radio); cursor: pointer; font: inherit; text-align: left; min-height: 44px; }
    .disparador:hover { background: var(--verde-900); }
    .iniciales { width: 34px; height: 34px; border-radius: 50%; display: inline-flex; align-items: center; justify-content: center; flex: none; background: var(--neutro-0); color: var(--verde-800); font-size: var(--t-nota); font-weight: 700; }
    .pila-0 { display: flex; flex-direction: column; }
    .nombre { font-size: var(--t-dato); font-weight: 600; line-height: 1.35; }
    .rol { font-size: var(--t-nota); line-height: 1.35; color: var(--verde-100); }
    .menu { --foco: 0 0 0 2px var(--neutro-0), 0 0 0 4px var(--verde-600); position: absolute; right: 0; top: calc(100% + 8px); min-width: 300px; max-width: min(380px, calc(100vw - 24px)); background: var(--neutro-0); border: 1px solid var(--neutro-300); border-radius: var(--radio-hoja); box-shadow: var(--sombra-flotante); padding: 0 0 6px; z-index: 40; color: var(--neutro-900); font-size: var(--t-dato); }
    .ficha { padding: 12px 16px; border-bottom: 1px solid var(--neutro-200); margin-bottom: 6px; }
    .titulo { font-size: var(--t-nota); color: var(--neutro-600); padding: 6px 16px 2px; }
    .opcion { all: unset; box-sizing: border-box; width: 100%; display: flex; gap: 10px; padding: 9px 16px; cursor: pointer; color: var(--neutro-900); }
    .opcion:hover { background: var(--verde-50); }
    .opcion:focus-visible { box-shadow: inset 0 0 0 2px var(--verde-600); }
    .marca { width: 16px; padding-top: 3px; color: var(--verde-800); }
    hr { border: none; border-top: 1px solid var(--neutro-200); margin: 6px 0; }
    .ambito { font-size: var(--t-nota); color: var(--neutro-600); }
    @media (max-width: 767px) { :host { position: static; } .disparador { margin: 0; padding-inline: 6px; } .identidad.identidad { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); } .menu { left: 12px; right: 12px; top: calc(var(--alto-cabecera) + 6px); max-width: none; } }
  `,
})
export class MenuUsuario {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  private readonly host = inject(ElementRef<HTMLElement>);
  protected readonly abierto = signal(false);
  protected readonly roles = this.sesion.roles;
  protected readonly rolActivo = this.sesion.rol;
  protected readonly nombreUsuario = computed(() => { const u = this.sesion.usuario(); return u ? `${u.nombres} ${u.apellidos}` : ''; });
  protected readonly correo = computed(() => this.sesion.usuario()?.correo ?? '');
  protected readonly iniciales = computed(() => { const u = this.sesion.usuario(); return u ? (u.nombres[0] ?? '') + (u.apellidos[0] ?? '') : ''; });
  protected readonly rolTexto = computed(() => this.rolActivo()?.nombreRol ?? '');

  protected clave(): void {
    this.abierto.set(false);
    void this.router.navigate(['/cambiar-clave']);
  }

  protected salir(): void {
    this.abierto.set(false);
    this.sesion.cerrar().subscribe({
      next: () => void this.router.navigate(['/ingresar'], { queryParams: { mensaje: 'salida' } }),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }

  protected elegir(r: RolAsignado): void {
    this.abierto.set(false);
    if (r.idAsignacion === this.rolActivo()?.idAsignacion) return;
    this.sesion.cambiarRol(r.idAsignacion).subscribe({
      next: () => void this.router.navigateByUrl(this.sesion.inicio()),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }

  @HostListener('document:keydown.escape')
  protected escape(): void {
    if (this.abierto()) { this.abierto.set(false); this.host.nativeElement.querySelector('.disparador')?.focus(); }
  }

  @HostListener('document:click', ['$event'])
  protected fuera(ev: MouseEvent): void {
    if (this.abierto() && !this.host.nativeElement.contains(ev.target as Node)) this.abierto.set(false);
  }
}
