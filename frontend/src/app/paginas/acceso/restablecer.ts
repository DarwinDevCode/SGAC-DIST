import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

/** La contraseña la restablece el administrador (CU-05; RF-053). */
@Component({
  selector: 'app-restablecer',
  imports: [RouterLink],
  template: `
    <h1>Restablecer contraseña</h1>
    <p>Pide al administrador del sistema que restablezca tu contraseña. Te entregará una temporal y, al ingresar con ella, crearás una nueva.</p>
    <p class="enlaces"><a routerLink="/ingresar">Volver a iniciar sesión</a></p>
  `,
})
export class Restablecer {}
