import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Sesion } from '../../sesion/sesion';

@Component({
  selector: 'app-no-encontrada',
  imports: [RouterLink],
  template: `
    <div class="encabezado-vista"><div><h1>Esta página no existe</h1></div></div>
    <div class="vacio">
      <p>Revisa la dirección.</p>
      <a class="btn btn-primario" [routerLink]="inicio()">Ir a mi inicio</a>
    </div>
  `,
})
export class NoEncontrada {
  protected readonly inicio = inject(Sesion).inicio;
}
