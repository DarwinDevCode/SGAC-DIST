import { Component, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Envio } from '../../api/consulta';
import { Sesion } from '../../sesion/sesion';
import { Campo } from '../../ui/campo';
import { ErrorEnvio } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { textoDeRuta } from '../../ui/parametro';

const AVISOS: Record<string, string> = {
  creada: 'Cuenta creada. Ya puedes ingresar.',
  salida: 'Cerraste la sesión.',
  vencida: 'Tu sesión terminó. Ingresa de nuevo para continuar.',
};

/** Inicio de sesión (CU-01). El mensaje es el mismo para cualquier dato incorrecto (RF-001). */
@Component({
  selector: 'app-ingresar',
  imports: [FormsModule, RouterLink, Icono, Campo, ErrorEnvio],
  template: `
    <h1>Iniciar sesión</h1>
    @if (envio.error()) { <app-error-envio [error]="envio.error()" /> }
    @else if (aviso()) { <div class="franja" [class.tono-exito]="mensaje() !== 'vencida'" [class.tono-info]="mensaje() === 'vencida'" role="status"><app-icono [nombre]="mensaje() === 'vencida' ? 'info' : 'circle-check'" /><p>{{ aviso() }}</p></div> }
    @else if (sesion.sinServicio()) { <div class="franja tono-aviso" role="status"><app-icono nombre="info" /><p>No se pudo recuperar tu sesión porque el servicio no respondió. Vuelve a cargar la página en unos minutos.</p></div> }
    <form class="pila" (submit)="$event.preventDefault(); ingresar()" novalidate>
      <app-campo para="correo" etiqueta="Correo institucional" [error]="envio.campos()['correo']">
        <input id="correo" name="correo" type="email" autocomplete="username" [(ngModel)]="correo" />
      </app-campo>
      <app-campo para="clave" etiqueta="Contraseña" [error]="envio.campos()['clave']">
        <div class="clave">
          <input id="clave" name="clave" [type]="ver() ? 'text' : 'password'" autocomplete="current-password" [(ngModel)]="clave" />
          <button type="button" class="btn btn-texto btn-pequeno" (click)="ver.set(!ver())" aria-label="Mostrar la contraseña" [attr.aria-pressed]="ver()">{{ ver() ? 'Ocultar' : 'Mostrar' }}</button>
        </div>
      </app-campo>
      <button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">{{ envio.enviando() ? 'Ingresando…' : 'Ingresar' }}</button>
    </form>
    <div class="enlaces">
      <a routerLink="/crear-cuenta">Crear cuenta de estudiante</a>
      <a routerLink="/restablecer">¿Olvidaste tu contraseña?</a>
    </div>
  `,
  styles: `
    .clave { position: relative; }
    .clave input { padding-right: 92px; }
    .clave .btn { position: absolute; right: 4px; top: 50%; transform: translateY(-50%); min-height: 32px; }
  `,
})
export class Ingresar {
  readonly mensaje = input('', { transform: textoDeRuta });
  /** Página a la que se quería entrar. */
  readonly volver = input('', { transform: textoDeRuta });
  protected readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  protected correo = '';
  protected clave = '';
  protected readonly ver = signal(false);
  protected readonly envio = new Envio();
  protected readonly aviso = computed(() => AVISOS[this.mensaje()] ?? '');

  protected ingresar(): void {
    const faltan: Record<string, string> = {};
    if (!this.correo.trim()) faltan['correo'] = 'Escribe tu correo institucional.';
    if (!this.clave) faltan['clave'] = 'Escribe tu contraseña.';
    if (this.envio.rechazar(faltan)) return;
    void this.envio.hacer(this.sesion.ingresar(this.correo.trim(), this.clave), (s) => {
      const destino = s.debeCambiarClave ? '/cambiar-clave' : this.volver().startsWith('/') ? this.volver() : this.sesion.inicio();
      void this.router.navigateByUrl(destino);
    });
  }
}
