import { Component, computed, inject, input } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { leerProblema } from '../../api/problema';
import { Sesion } from '../../sesion/sesion';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

/** La sección corresponde a otro rol (RF-004). */
@Component({
  selector: 'app-no-permitido',
  imports: [RouterLink],
  template: `
    <div class="encabezado-vista"><div><h1>No tienes acceso a esta sección</h1></div></div>
    <div class="vacio">
      <p>Entraste como {{ sesion.rol()?.nombreRol }} y esta sección corresponde a otro rol.</p>
      @if (otro(); as r) { <p>Tu rol {{ r.nombreRol }} sí tiene acceso.</p> }
      <div class="fila">
        <a class="btn btn-secundario" [routerLink]="sesion.inicio()">Ir a mi inicio</a>
        @if (otro(); as r) { <button type="button" class="btn btn-primario" (click)="cambiar(r.idAsignacion)">Cambiar al rol {{ r.nombreRol }}</button> }
      </div>
    </div>
  `,
})
export class NoPermitido {
  /** Uno o varios, separados por comas. */
  readonly rol = input('', { transform: textoDeRuta });
  private readonly roles = computed(() => this.rol().split(','));
  readonly ruta = input('', { transform: textoDeRuta });
  protected readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  protected readonly otro = computed(() => (this.roles().includes(this.sesion.rol()?.rol ?? '') ? undefined : this.sesion.roles().find((r) => this.roles().includes(r.rol))));

  protected cambiar(idAsignacion: number): void {
    this.sesion.cambiarRol(idAsignacion).subscribe({
      next: () => void this.router.navigateByUrl(this.ruta().startsWith('/') ? this.ruta() : this.sesion.inicio()),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
