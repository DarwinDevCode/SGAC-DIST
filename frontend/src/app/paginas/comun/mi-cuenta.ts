import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiAyudantias } from '../../api/ayudantias';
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
        <div class="tabla-contenedor" tabindex="0" role="region" aria-label="Mis roles"><table class="tabla"><caption class="sr-only">Mis roles</caption>
          <thead><tr><th scope="col">Rol</th><th scope="col">{{ activas().length ? 'Ámbito' : 'Unidad o carrera' }}</th></tr></thead>
          <tbody>
            @for (r of u.roles; track r.idAsignacion) { <tr><td>{{ r.nombreRol }}@if (u.roles.length > 1 && r.idAsignacion === u.idAsignacionActiva) { <span class="texto-sec"> (en uso)</span> }</td><td>{{ r.ambito ?? '—' }}</td></tr> }
            @for (a of activas(); track a.id) { <tr><td>Ayudante de cátedra</td><td>{{ a.asignatura }}</td></tr> }
          </tbody>
        </table></div>
      </section>
    }
  `,
})
export class MiCuenta {
  protected readonly sesion = inject(Sesion);
  private readonly ayudantias = inject(ApiAyudantias);
  /** El rol de ayudante no se asigna: lo da una ayudantía activa (RF-027). */
  protected readonly activas = computed(() => this.ayudantias.propias().filter((a) => a.estado === 'ACTIVA'));
}
