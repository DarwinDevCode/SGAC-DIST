import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Sesion } from '../../sesion/sesion';

/** Datos de la persona y los roles con los que puede trabajar. */
@Component({
  selector: 'app-mi-cuenta',
  imports: [RouterLink],
  template: `
    @if (sesion.usuario(); as u) {
      <div class="encabezado-vista">
        <div><h1>{{ u.nombres }} {{ u.apellidos }}</h1><p class="subtitulo">{{ u.correo }}</p></div>
        <a class="btn btn-secundario" routerLink="/cambiar-clave">Cambiar contraseña</a>
      </div>
      <section class="hoja contenido-max" aria-labelledby="t-roles">
        <div class="hoja-cab"><h2 id="t-roles">Mis roles</h2></div>
        <div class="tabla-contenedor"><table class="tabla"><caption class="sr-only">Mis roles</caption>
          <thead><tr><th scope="col">Rol</th><th scope="col">Unidad o carrera</th></tr></thead>
          <tbody>
            @for (r of u.roles; track r.idAsignacion) { <tr><td>{{ r.nombreRol }}@if (u.roles.length > 1 && r.idAsignacion === u.idAsignacionActiva) { <span class="texto-sec"> (en uso)</span> }</td><td>{{ r.ambito ?? 'Toda la Facultad' }}</td></tr> }
          </tbody>
        </table></div>
      </section>
    }
  `,
})
export class MiCuenta {
  protected readonly sesion = inject(Sesion);
}
