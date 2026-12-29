import { Component, computed, input } from '@angular/core';
import { LucideAngularModule } from 'lucide-angular';
import { ICONOS } from './iconos';

/** Icono decorativo: siempre acompaña a un texto visible, por eso se oculta a los lectores de pantalla. */
@Component({
  selector: 'app-icono',
  imports: [LucideAngularModule],
  template: `<lucide-icon [img]="datos()" [size]="tamano()" [strokeWidth]="1.9" aria-hidden="true" />`,
  styles: `:host { display: inline-flex; flex: none; line-height: 0; }`,
})
export class Icono {
  readonly nombre = input.required<string>();
  readonly tamano = input(16);
  protected readonly datos = computed(() => ICONOS[this.nombre()] ?? ICONOS['circle']);
}
