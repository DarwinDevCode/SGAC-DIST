import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { leerProblema } from '../../api/problema';
import { Consulta, Envio } from '../../api/consulta';
import { Sesion } from '../../sesion/sesion';
import { Campo } from '../../ui/campo';
import { ErrorEnvio } from '../../ui/espera';
import { Mensajes } from '../../ui/mensajes';

/** Cambio de la propia contraseña, obligatorio después de un restablecimiento (CU-05; RF-053). */
@Component({
  selector: 'app-cambiar-clave',
  imports: [FormsModule, RouterLink, Campo, ErrorEnvio],
  template: `
    <h1>{{ obligatorio ? 'Crea una contraseña nueva' : 'Cambiar contraseña' }}</h1>
    <p class="subtitulo">{{ sesion.usuario()?.correo }}</p>
    <app-error-envio [error]="envio.error()" />
    <form class="pila" (submit)="$event.preventDefault(); guardar()" novalidate>
      <app-campo para="actual" [etiqueta]="obligatorio ? 'Contraseña temporal' : 'Contraseña actual'" [error]="envio.campos()['actual']">
        <input id="actual" name="actual" type="password" autocomplete="current-password" [(ngModel)]="actual" />
      </app-campo>
      <app-campo para="clave" etiqueta="Contraseña nueva" [ayuda]="minimo()" [error]="envio.campos()['clave']">
        <input id="clave" name="clave" type="password" autocomplete="new-password" [(ngModel)]="clave" />
      </app-campo>
      <app-campo para="confirmacion" etiqueta="Confirmar contraseña" [error]="envio.campos()['confirmacion']">
        <input id="confirmacion" name="confirmacion" type="password" autocomplete="new-password" [(ngModel)]="confirmacion" />
      </app-campo>
      <button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">{{ envio.enviando() ? 'Guardando…' : obligatorio ? 'Guardar y continuar' : 'Guardar' }}</button>
    </form>
    <p class="enlaces">
      @if (obligatorio) { <button type="button" class="btn btn-texto" (click)="salir()">Cerrar sesión</button> }
      @else { <a [routerLink]="sesion.inicio()">Cancelar</a> }
    </p>
  `,
})
export class CambiarClave {
  protected readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  private readonly mensajes = inject(Mensajes);
  private readonly configuracion = new Consulta(() => this.sesion.configuracion());
  protected readonly envio = new Envio();
  /** Se fija al abrir: al guardar deja de ser obligatorio y la pantalla no debe cambiar antes de salir. */
  protected readonly obligatorio = !!this.sesion.usuario()?.debeCambiarClave;
  protected actual = '';
  protected clave = '';
  protected confirmacion = '';

  constructor() { this.configuracion.cargar(); }

  protected minimo(): string {
    const c = this.configuracion.datos();
    return c ? `Mínimo ${c.longitudMinimaClave} caracteres, sin tu cédula ni tu usuario de correo` : '';
  }

  protected guardar(): void {
    void this.envio.hacer(this.sesion.cambiarClave(this.actual, this.clave, this.confirmacion), () => {
      this.mensajes.exito('Contraseña actualizada.');
      void this.router.navigateByUrl(this.sesion.inicio());
    });
  }

  protected salir(): void {
    this.sesion.cerrar().subscribe({
      next: () => void this.router.navigate(['/ingresar'], { queryParams: { mensaje: 'salida' } }),
      error: (e) => this.mensajes.error(leerProblema(e).mensaje),
    });
  }
}
