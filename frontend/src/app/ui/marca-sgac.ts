import { Component, input } from '@angular/core';

/** Marca del sistema: las siglas con un trazo oblicuo dorado, el mismo gesto de la «Q» del logotipo de la UTEQ. */
@Component({
  selector: 'app-marca-sgac',
  template: `<span class="siglas" [style.font-size.px]="tamano()">SGAC<svg viewBox="0 0 26 10" aria-hidden="true"><path d="M7 0h19l-7 10H0z" /></svg></span>`,
  styles: `
    :host { display: inline-flex; line-height: 1; }
    .siglas { position: relative; font-weight: 700; letter-spacing: .01em; line-height: 1; padding-bottom: .26em; }
    svg { position: absolute; right: 0; bottom: 0; width: .95em; fill: var(--oro); }
    .siglas::after { content: ''; position: absolute; left: 0; right: 1em; bottom: .06em; height: 2px; background: currentColor; opacity: .55; }
  `,
})
export class MarcaSgac {
  readonly tamano = input(26);
}
