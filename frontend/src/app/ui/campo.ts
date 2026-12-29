import { Component, ElementRef, afterRenderEffect, inject, input } from '@angular/core';

/** Etiqueta, ayuda y error de un control. El control va dentro y su id se indica en «para». */
@Component({
  selector: 'app-campo',
  template: `
    <div class="campo" [class.con-error]="error()">
      <label [for]="para()">{{ etiqueta() }}@if (!opcional()) { <span class="obligatorio" aria-hidden="true">*</span> }</label>
      <ng-content />
      @if (ayuda()) { <span class="ayuda" [id]="para() + '-ay'">{{ ayuda() }}</span> }
      @if (error()) { <span class="error-campo" [id]="para() + '-err'">{{ error() }}</span> }
    </div>
  `,
  styles: `:host { display: block; min-width: 0; }`,
})
export class Campo {
  readonly para = input.required<string>();
  readonly etiqueta = input.required<string>();
  readonly ayuda = input('');
  readonly error = input<string | undefined>('');
  readonly opcional = input(false);

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    // Un lector de pantalla lee la ayuda y el error junto con el control
    afterRenderEffect(() => {
      const control = host.querySelector(`#${this.para()}`);
      const textos = [this.ayuda() && `${this.para()}-ay`, this.error() && `${this.para()}-err`].filter(Boolean).join(' ');
      control?.setAttribute('aria-invalid', String(!!this.error()));
      if (textos) control?.setAttribute('aria-describedby', textos); else control?.removeAttribute('aria-describedby');
      if (!this.opcional()) control?.setAttribute('aria-required', 'true');
    });
  }
}
