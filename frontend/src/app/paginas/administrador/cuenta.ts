import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Catalogos } from '../../api/catalogos';
import { Consulta, Envio } from '../../api/consulta';
import { Cuentas } from '../../api/cuentas';
import { leerProblema } from '../../api/problema';
import type { Cuenta, EdicionCuenta, RolAsignado } from '../../api/tipos';
import { ROLES } from '../../sesion/roles';
import { Campo } from '../../ui/campo';
import { Confirmacion } from '../../ui/confirmacion';
import { Dialogo } from '../../ui/dialogo';
import { ErrorEnvio, Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';
import { LineaTiempo } from '../../ui/linea-tiempo';
import { Mensajes } from '../../ui/mensajes';
import { textoDeRuta } from '../../ui/parametro';

const CAMPOS: { id: keyof EdicionCuenta; texto: string; tipo: string }[] = [
  { id: 'nombres', texto: 'Nombres', tipo: 'text' }, { id: 'apellidos', texto: 'Apellidos', tipo: 'text' },
  { id: 'cedula', texto: 'Cédula', tipo: 'text' }, { id: 'correo', texto: 'Correo institucional', tipo: 'email' },
];

/** Una cuenta: datos, roles, estado, contraseña temporal e historial (CU-05, CU-06; RF-003, RF-004, RF-053). */
@Component({
  selector: 'app-cuenta',
  imports: [FormsModule, RouterLink, Insignia, Icono, Dialogo, LineaTiempo, Campo, Espera, ErrorEnvio],
  template: `
    <nav class="migas" aria-label="Ubicación"><a routerLink="/administrador/usuarios">Usuarios y roles</a> / <span aria-current="page">{{ titulo() }}</span></nav>
    @if (id() && consulta.estadoError() === 404) {
      <div class="encabezado-vista"><div><h1>Cuenta no disponible</h1></div></div>
      <div class="vacio"><p>La cuenta no existe.</p><a class="btn btn-secundario" routerLink="/administrador/usuarios">Ver usuarios</a></div>
    } @else if (id() && !cuenta()) { <app-espera [consulta]="consulta" /> }
    @else {
      <div class="encabezado-vista">
        <div><div class="titulo-estado"><h1>{{ titulo() }}</h1>@if (cuenta(); as p) { <app-insignia [clave]="p.activa ? 'cuenta.activa' : 'cuenta.desactivada'" /> }</div></div>
        @if (cuenta(); as p) {
          <div class="fila">
            <button type="button" class="btn btn-secundario" (click)="restableciendo.set(true)">Restablecer contraseña</button>
            <button type="button" class="btn btn-secundario" [class.peligro]="p.activa" (click)="activacion(p)">{{ p.activa ? 'Desactivar cuenta' : 'Reactivar cuenta' }}</button>
          </div>
        }
      </div>
      <div class="pila contenido-max">
        @if (cuenta()?.debeCambiarClave) { <div class="franja tono-info"><app-icono nombre="key-round" /><p>Debe cambiar la contraseña temporal cuando ingrese.</p></div> }
        <div [class.rejilla-principal]="cuenta()">
          <div class="pila">
            <form class="seccion pila formulario" aria-labelledby="t-datos" (submit)="$event.preventDefault(); guardar()" novalidate>
              <h2 id="t-datos">Datos</h2>
              <app-error-envio [error]="datos.error()" />
              <div class="rejilla-2">
                @for (c of campos; track c.id) {
                  <app-campo [para]="'c-' + c.id" [etiqueta]="c.texto" [error]="datos.campos()[c.id]"><input [id]="'c-' + c.id" [name]="c.id" [type]="c.tipo" autocomplete="off" [(ngModel)]="d[c.id]" /></app-campo>
                }
              </div>
              <div><button type="submit" class="btn btn-primario" [disabled]="datos.enviando()">{{ cuenta() ? 'Guardar cambios' : 'Crear cuenta' }}</button></div>
            </form>

            @if (cuenta(); as p) {
              <section class="hoja" aria-labelledby="t-roles">
                <div class="hoja-cab"><h2 id="t-roles">Roles</h2></div>
                <div class="tabla-contenedor" tabindex="0" role="region" aria-label="Roles"><table class="tabla"><caption class="sr-only">Roles con su unidad o carrera</caption>
                  <thead><tr><th scope="col">Rol</th><th scope="col">Unidad o carrera</th><th scope="col" class="acciones"><span class="sr-only">Acción</span></th></tr></thead>
                  <tbody>
                    @for (r of p.roles; track r.idAsignacion) {
                      <tr><td>{{ r.nombreRol }}</td><td>{{ r.ambito ?? '—' }}</td>
                        <td class="acciones"><button type="button" class="btn btn-texto btn-pequeno" (click)="retirar(r)" [attr.aria-label]="'Retirar el rol ' + r.nombreRol">Retirar</button></td></tr>
                    } @empty { <tr><td colspan="3" class="texto-sec">Sin roles.</td></tr> }
                  </tbody>
                </table></div>
                <form class="fila agregar" (submit)="$event.preventDefault(); agregar()" novalidate>
                  <app-campo para="n-rol" etiqueta="Rol" [error]="rol.campos()['rol']">
                    <select id="n-rol" name="rol" [ngModel]="nuevoRol()" (ngModelChange)="elegirRol($event)"><option value="">Elige el rol</option>@for (x of roles; track x.codigo) { <option [value]="x.codigo">{{ x.nombre }}</option> }</select>
                  </app-campo>
                  @if (ambito() === 'carrera') {
                    <app-campo para="n-car" etiqueta="Carrera" [error]="rol.campos()['idCarrera']">
                      <select id="n-car" name="carrera" [(ngModel)]="idAmbito"><option [ngValue]="null">Elige la carrera</option>@for (c of carreras(); track c.id) { <option [ngValue]="c.id">{{ c.nombre }}</option> }</select>
                    </app-campo>
                  } @else if (ambito() === 'unidad') {
                    <app-campo para="n-uni" etiqueta="Unidad" [error]="rol.campos()['idUnidad']">
                      <select id="n-uni" name="unidad" [(ngModel)]="idAmbito"><option [ngValue]="null">Elige la unidad</option>@for (u of unidades(); track u.id) { <option [ngValue]="u.id">{{ u.nombre }}</option> }</select>
                    </app-campo>
                  }
                  <button type="submit" class="btn btn-secundario" [disabled]="rol.enviando()"><app-icono nombre="plus" />Agregar rol</button>
                  @if (rol.error()) { <span class="error-campo linea" role="alert">{{ rol.error() }}</span> }
                </form>
              </section>
            }
          </div>
          @if (cuenta()) {
            <section class="seccion pila" aria-labelledby="t-hist"><h2 id="t-hist">Historial</h2>
              @if (historial.datos(); as h) { <app-linea-tiempo [entradas]="h" /> } @else { <app-espera [consulta]="historial" /> }
            </section>
          }
        </div>
      </div>

      <app-dialogo [titulo]="creada() ? 'Cuenta creada' : 'Restablecer contraseña'" [abierto]="restableciendo() || !!temporal()" (cerrar)="cerrarClave()">
        @if (temporal()) {
          <div class="franja tono-exito" role="status"><app-icono nombre="circle-check" /><p>Contraseña temporal: <strong class="temporal">{{ temporal() }}</strong></p></div>
          <p>Entrégala a su dueño. No se volverá a mostrar y tendrá que cambiarla cuando ingrese.</p>
        } @else {
          <app-error-envio [error]="clave.error()" />
          <p>Se generará una contraseña temporal. {{ titulo() }} tendrá que cambiarla cuando ingrese.</p>
        }
        <ng-container pie>
          @if (temporal()) { <button type="button" class="btn btn-primario" (click)="cerrarClave()">Cerrar</button> }
          @else {
            <button type="button" class="btn btn-secundario" (click)="cerrarClave()">Cancelar</button>
            <button type="button" class="btn btn-primario" [disabled]="clave.enviando()" (click)="restablecer()">Restablecer</button>
          }
        </ng-container>
      </app-dialogo>
    }
  `,
  styles: `
    .agregar { align-items: flex-end; gap: 12px 16px; padding: 16px var(--hoja) 18px; border-top: var(--borde); }
    .agregar app-campo { flex: 0 1 240px; }
    .linea { flex-basis: 100%; }
    .temporal { font-family: ui-monospace, Consolas, monospace; font-size: 1.1em; user-select: all; }
  `,
})
export class PaginaCuenta {
  readonly id = input('', { transform: textoDeRuta });
  private readonly api = inject(Cuentas);
  private readonly catalogos = inject(Catalogos);
  private readonly router = inject(Router);
  private readonly confirmacion = inject(Confirmacion);
  private readonly mensajes = inject(Mensajes);

  protected readonly consulta = new Consulta(() => this.api.una(Number(this.id())));
  protected readonly historial = new Consulta(() => this.api.historial(Number(this.id())));
  protected readonly cuenta = this.consulta.datos;
  protected readonly titulo = computed(() => { const p = this.cuenta(); return p ? `${p.nombres} ${p.apellidos}` : this.id() ? 'Cuenta' : 'Nueva cuenta'; });
  protected readonly campos = CAMPOS;
  protected readonly roles = ROLES;
  protected d: EdicionCuenta = { nombres: '', apellidos: '', cedula: '', correo: '' };

  protected readonly datos = new Envio();
  protected readonly rol = new Envio();
  protected readonly clave = new Envio();

  protected readonly nuevoRol = signal('');
  protected readonly ambito = computed(() => ROLES.find((r) => r.codigo === this.nuevoRol())?.ambito ?? null);
  protected idAmbito: number | null = null;
  private readonly todasCarreras = new Consulta(() => this.catalogos.carreras());
  private readonly todasUnidades = new Consulta(() => this.catalogos.unidades());
  protected readonly carreras = computed(() => (this.todasCarreras.datos() ?? []).filter((c) => c.activo));
  protected readonly unidades = computed(() => (this.todasUnidades.datos() ?? []).filter((u) => u.activo));

  protected readonly restableciendo = signal(false);
  protected readonly temporal = signal('');
  protected readonly creada = signal<number | null>(null);

  constructor() {
    effect(() => {
      if (!this.id()) return;
      untracked(() => { this.consulta.cargar(); this.historial.cargar(); this.todasCarreras.cargar(); this.todasUnidades.cargar(); });
    });
    effect(() => {
      const p = this.cuenta();
      if (p) this.d = { nombres: p.nombres, apellidos: p.apellidos, cedula: p.cedula, correo: p.correo };
    });
  }

  private actualizada(c: Cuenta, mensaje: string): void {
    this.consulta.datos.set(c);
    this.historial.cargar();
    this.mensajes.exito(mensaje);
  }

  protected guardar(): void {
    const p = this.cuenta();
    if (p) { void this.datos.hacer(this.api.actualizar(p.id, this.d), (c) => this.actualizada(c, 'Cambios guardados.')); return; }
    void this.datos.hacer(this.api.crear(this.d), (r) => { this.creada.set(r.cuenta.id); this.temporal.set(r.claveTemporal); });
  }

  protected elegirRol(codigo: string): void { this.nuevoRol.set(codigo); this.idAmbito = null; this.rol.limpiar(); }

  protected agregar(): void {
    if (this.rol.rechazar(this.nuevoRol() ? {} : { rol: 'Elige el rol.' })) return;
    const nuevo = { rol: this.nuevoRol(), idUnidad: this.ambito() === 'unidad' ? this.idAmbito : null, idCarrera: this.ambito() === 'carrera' ? this.idAmbito : null };
    void this.rol.hacer(this.api.agregarRol(this.cuenta()!.id, nuevo), (c) => { this.elegirRol(''); this.actualizada(c, 'Rol agregado.'); });
  }

  protected async retirar(r: RolAsignado): Promise<void> {
    const ok = await this.confirmacion.pedir({ titulo: 'Retirar rol', mensaje: `${this.titulo()} dejará de trabajar como ${r.nombreRol}${r.ambito ? ` en ${r.ambito}` : ''}. Si tiene la sesión abierta, el cambio se aplica en unos minutos.`, confirmar: 'Retirar rol', peligro: true });
    if (ok) this.aplicar(this.api.retirarRol(this.cuenta()!.id, r.idAsignacion), 'Rol retirado.');
  }

  protected async activacion(p: Cuenta): Promise<void> {
    const ok = await this.confirmacion.pedir(p.activa
      ? { titulo: 'Desactivar cuenta', mensaje: `${this.titulo()} no podrá iniciar sesión. Sus registros se conservan.`, confirmar: 'Desactivar', peligro: true }
      : { titulo: 'Reactivar cuenta', mensaje: `${this.titulo()} podrá volver a iniciar sesión.`, confirmar: 'Reactivar' });
    if (ok) this.aplicar(this.api.cambiarEstado(p.id, !p.activa), p.activa ? 'Cuenta desactivada.' : 'Cuenta reactivada.');
  }

  private aplicar(peticion: ReturnType<Cuentas['una']>, mensaje: string): void {
    peticion.subscribe({ next: (c) => this.actualizada(c, mensaje), error: (e) => this.mensajes.error(leerProblema(e).mensaje) });
  }

  protected restablecer(): void {
    void this.clave.hacer(this.api.restablecerClave(this.cuenta()!.id), (r) => {
      this.temporal.set(r.claveTemporal);
      this.consulta.datos.update((c) => c && { ...c, debeCambiarClave: true });
      this.historial.cargar();
    });
  }

  protected cerrarClave(): void {
    this.restableciendo.set(false);
    this.temporal.set('');
    this.clave.limpiar();
    if (this.creada()) void this.router.navigate(['/administrador/usuarios', this.creada()], { replaceUrl: true });
  }
}
