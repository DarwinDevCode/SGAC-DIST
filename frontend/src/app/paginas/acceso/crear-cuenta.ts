import { Component, computed, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta, Envio } from '../../api/consulta';
import { Cuentas } from '../../api/cuentas';
import type { RegistroEstudiante } from '../../api/tipos';
import { Sesion } from '../../sesion/sesion';
import { Campo } from '../../ui/campo';
import { ErrorEnvio } from '../../ui/espera';

/** Registro de la cuenta de estudiante (CU-04; RF-002). */
@Component({
  selector: 'app-crear-cuenta',
  imports: [FormsModule, RouterLink, Campo, ErrorEnvio],
  template: `
    <h1>Crear cuenta de estudiante</h1>
    <app-error-envio [error]="envio.error()" />
    <form class="pila" (submit)="$event.preventDefault(); crear()" novalidate>
      <div class="campos">
        @for (c of campos(); track c.id) {
          <app-campo [class.doble]="c.doble" [para]="c.id" [etiqueta]="c.texto" [ayuda]="c.ayuda ?? ''" [error]="envio.campos()[c.id]">
            <input [id]="c.id" [name]="c.id" [type]="c.tipo" [attr.autocomplete]="c.auto" [(ngModel)]="d[c.id]" />
          </app-campo>
        }
      </div>
      <button type="submit" class="btn btn-primario" [disabled]="envio.enviando()">{{ envio.enviando() ? 'Creando…' : 'Crear cuenta' }}</button>
    </form>
    <p class="enlaces"><a routerLink="/ingresar">Ya tengo cuenta</a></p>
  `,
  styles: `
    .campos { display: grid; grid-template-columns: 1fr 1fr; gap: 18px 14px; align-items: start; }
    .doble { grid-column: 1 / -1; }
    @media (max-width: 480px) { .campos { grid-template-columns: 1fr; } }
  `,
})
export class CrearCuenta {
  private readonly cuentas = inject(Cuentas);
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  private readonly configuracion = new Consulta(() => this.sesion.configuracion());
  protected readonly envio = new Envio();
  protected d: RegistroEstudiante = { nombres: '', apellidos: '', cedula: '', correo: '', clave: '', confirmacion: '' };
  protected readonly campos = computed<{ id: keyof RegistroEstudiante; texto: string; tipo: string; auto: string; doble?: boolean; ayuda?: string }[]>(() => {
    const c = this.configuracion.datos();
    return [
      { id: 'nombres', texto: 'Nombres', tipo: 'text', auto: 'given-name' },
      { id: 'apellidos', texto: 'Apellidos', tipo: 'text', auto: 'family-name' },
      { id: 'cedula', texto: 'Cédula', tipo: 'text', auto: 'off', doble: true },
      { id: 'correo', texto: 'Correo institucional', tipo: 'email', auto: 'email', doble: true, ayuda: c && `Termina en @${c.dominioCorreo}` },
      { id: 'clave', texto: 'Contraseña', tipo: 'password', auto: 'new-password', ayuda: c && `Mínimo ${c.longitudMinimaClave} caracteres, sin tu cédula ni tu usuario de correo` },
      { id: 'confirmacion', texto: 'Confirmar contraseña', tipo: 'password', auto: 'new-password' },
    ];
  });

  constructor() { this.configuracion.cargar(); }

  protected crear(): void {
    void this.envio.hacer(this.cuentas.registrarEstudiante(this.d), () => void this.router.navigate(['/ingresar'], { queryParams: { mensaje: 'creada' } }));
  }
}
