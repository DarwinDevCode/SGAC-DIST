import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { MarcaSgac } from '../ui/marca-sgac';

/** Marco de las vistas de acceso: identidad institucional a la izquierda y formulario a la derecha. */
@Component({
  selector: 'app-marco-publico',
  imports: [RouterOutlet, MarcaSgac],
  template: `
    <header>
      <svg class="trazos" viewBox="0 0 600 900" preserveAspectRatio="xMaxYMax slice" aria-hidden="true">
        <path class="t1" d="M600 330 L600 900 L200 900 Z" />
        <path class="t2" d="M600 560 L600 900 L362 900 Z" />
        <path class="t3" d="M600 520 L600 560 L362 900 L334 900 Z" />
      </svg>
      <app-marca-sgac [tamano]="46" />
      <p class="sistema">Sistema de Gestión de Ayudantías de Cátedra</p>
      <p class="facultad">Facultad de Ciencias de la Computación<br />Universidad Técnica Estatal de Quevedo</p>
    </header>
    <main class="acceso" id="contenido" tabindex="-1"><router-outlet /></main>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(380px, 5fr) 7fr; min-height: 100vh; }
    header { position: relative; overflow: hidden; background: var(--verde-800); color: var(--neutro-0); padding: 56px 48px; display: flex; flex-direction: column; align-items: flex-start; }
    header > :not(.trazos) { position: relative; }
    .trazos { position: absolute; inset: 0; width: 100%; height: 100%; }
    .t1 { fill: color-mix(in srgb, var(--verde-800), var(--verde-900) 55%); }
    .t2 { fill: var(--verde-900); }
    .t3 { fill: var(--oro); }
    .sistema { margin-top: 40px; font-size: 32px; line-height: 1.2; font-weight: 700; font-stretch: 88%; max-width: 12ch; }
    .facultad { margin-top: 20px; color: var(--verde-100); }
    main { display: flex; align-items: center; justify-content: center; padding: 48px 32px; }
    main:focus { outline: none; box-shadow: none; }
    @media (max-width: 900px) {
      :host { grid-template-columns: 1fr; grid-template-rows: auto 1fr; }
      header { padding: 22px var(--margen) 24px; flex-direction: row; align-items: center; gap: 18px; }
      app-marca-sgac { zoom: .62; }
      .sistema { margin: 0; font-size: 16px; line-height: 1.3; max-width: 28ch; }
      .facultad, .t3 { display: none; }
      main { align-items: flex-start; padding: 32px var(--margen); }
    }
  `,
})
export class MarcoPublico {}
