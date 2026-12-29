import { Component, DestroyRef, computed, inject } from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { ApiAvisos } from '../api/avisos';
import { Icono } from '../ui/icono';

const CADA = 60_000;

/** Acceso a los avisos con los que faltan por leer. Si el servicio no responde, solo se muestra el enlace. */
@Component({
  selector: 'app-campana',
  imports: [RouterLink, Icono],
  template: `<a routerLink="/avisos" [attr.aria-label]="etiqueta()"><app-icono nombre="bell" [tamano]="20" />@if (api.sinLeer()) { <span class="numero" aria-hidden="true">{{ api.sinLeer() > 99 ? '99+' : api.sinLeer() }}</span> }</a>`,
  styles: `
    a { position: relative; width: 44px; height: 44px; display: inline-flex; align-items: center; justify-content: center; border-radius: var(--radio); color: var(--neutro-0); }
    a:hover { background: var(--verde-900); color: var(--neutro-0); }
    .numero { position: absolute; top: 3px; right: 1px; min-width: 19px; padding: 0 5px; border-radius: 10px; background: var(--oro); color: var(--neutro-900); font-size: 12px; font-weight: 700; line-height: 19px; text-align: center; }
  `,
})
export class Campana {
  protected readonly api = inject(ApiAvisos);
  protected readonly etiqueta = computed(() => {
    const n = this.api.sinLeer();
    return n ? `Avisos, ${n} sin leer` : 'Avisos';
  });

  constructor() {
    const contar = () => this.api.contar();
    const alMirar = () => { if (document.visibilityState === 'visible') contar(); };
    contar();
    const reloj = setInterval(alMirar, CADA);
    document.addEventListener('visibilitychange', alMirar);
    const sub = inject(Router).events.subscribe((e) => { if (e instanceof NavigationEnd) contar(); });
    inject(DestroyRef).onDestroy(() => {
      clearInterval(reloj);
      document.removeEventListener('visibilitychange', alMirar);
      sub.unsubscribe();
    });
  }
}
