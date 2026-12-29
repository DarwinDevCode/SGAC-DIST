import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Consulta } from '../../api/consulta';
import { Cuentas } from '../../api/cuentas';
import { ROLES } from '../../sesion/roles';
import { Espera } from '../../ui/espera';
import { Icono } from '../../ui/icono';
import { Insignia } from '../../ui/insignia';

/** Usuarios y roles (CU-06; RF-003, RF-004). */
@Component({
  selector: 'app-usuarios',
  imports: [FormsModule, RouterLink, Insignia, Icono, Espera],
  template: `
    <div class="encabezado-vista">
      <div><h1>Usuarios y roles</h1></div>
      <a class="btn btn-primario" routerLink="/administrador/usuarios/nueva"><app-icono nombre="plus" />Nueva cuenta</a>
    </div>
    <div class="hoja">
      <div class="filtros" role="group" aria-label="Filtros">
        <div class="campo"><label for="f-b">Nombre, cédula o correo</label><input id="f-b" type="search" [ngModel]="texto()" (ngModelChange)="escribir($event)" /></div>
        <div class="campo"><label for="f-r">Rol</label>
          <select id="f-r" [ngModel]="filtro().rol" (ngModelChange)="filtrar({ rol: $event })"><option value="">Todos</option>@for (r of roles; track r.codigo) { <option [value]="r.codigo">{{ r.nombre }}</option> }</select></div>
        <div class="campo"><label for="f-e">Estado</label>
          <select id="f-e" [ngModel]="filtro().activa" (ngModelChange)="filtrar({ activa: $event })"><option value="">Todos</option><option value="true">Activa</option><option value="false">Desactivada</option></select></div>
      </div>
      @if (cuentas.datos(); as d) {
        @if (d.contenido.length) {
          <div class="tabla-contenedor" [attr.aria-busy]="cuentas.cargando()"><table class="tabla tabla-tarjetas"><caption class="sr-only">Cuentas</caption>
            <thead><tr><th scope="col">Nombre</th><th scope="col">Cédula</th><th scope="col">Roles</th><th scope="col">Estado</th></tr></thead>
            <tbody>
              @for (p of d.contenido; track p.id) {
                <tr class="clicable" (click)="abrir(p.id)">
                  <td><div><a [routerLink]="['/administrador/usuarios', p.id]" (click)="$event.stopPropagation()">{{ p.nombres }} {{ p.apellidos }}</a><span class="sub">{{ p.correo }}</span></div></td>
                  <td data-etiqueta="Cédula">{{ p.cedula }}</td>
                  <td data-etiqueta="Roles"><div>@for (r of p.roles; track r.idAsignacion) { <span class="rol">{{ r.nombreRol }}{{ r.ambito ? ' · ' + r.ambito : '' }}</span> } @empty { <span class="texto-sec">Sin roles</span> }</div></td>
                  <td data-etiqueta="Estado"><app-insignia [clave]="p.activa ? 'cuenta.activa' : 'cuenta.desactivada'" /></td>
                </tr>
              }
            </tbody>
          </table></div>
          @if (paginas() > 1) {
            <nav class="paginacion" aria-label="Paginación">
              <button type="button" class="btn btn-secundario btn-pequeno" [disabled]="d.pagina === 0" (click)="ir(d.pagina - 1)">Anterior</button>
              <span role="status">Página {{ d.pagina + 1 }} de {{ paginas() }}</span>
              <button type="button" class="btn btn-secundario btn-pequeno" [disabled]="d.pagina + 1 >= paginas()" (click)="ir(d.pagina + 1)">Siguiente</button>
            </nav>
          }
        } @else {
          <div class="vacio"><p>Ninguna cuenta coincide con los filtros.</p><button type="button" class="btn btn-secundario" (click)="limpiar()">Limpiar filtros</button></div>
        }
      } @else { <app-espera [consulta]="cuentas" /> }
    </div>
  `,
  styles: `
    .filtros .campo:first-child { flex: 1 1 280px; max-width: 380px; }
    .rol { display: block; }
  `,
})
export class Usuarios {
  private readonly api = inject(Cuentas);
  private readonly router = inject(Router);
  protected readonly roles = ROLES;
  protected readonly texto = signal('');
  protected readonly filtro = signal({ texto: '', rol: '', activa: '', pagina: 0 });
  protected readonly cuentas = new Consulta(() => this.api.buscar(this.filtro()));
  protected readonly paginas = computed(() => { const d = this.cuentas.datos(); return d ? Math.ceil(d.total / d.tamano) : 0; });
  private espera?: ReturnType<typeof setTimeout>;

  constructor() {
    effect(() => { this.filtro(); untracked(() => this.cuentas.cargar()); });
  }

  /** Busca cuando se deja de escribir, no con cada letra. */
  protected escribir(texto: string): void {
    this.texto.set(texto);
    clearTimeout(this.espera);
    this.espera = setTimeout(() => this.filtrar({ texto }), 300);
  }
  protected filtrar(cambio: Partial<{ texto: string; rol: string; activa: string }>): void { this.filtro.update((f) => ({ ...f, ...cambio, pagina: 0 })); }
  protected ir(pagina: number): void { this.filtro.update((f) => ({ ...f, pagina })); }
  protected abrir(id: number): void { void this.router.navigate(['/administrador/usuarios', id]); }
  protected limpiar(): void { this.texto.set(''); this.filtro.set({ texto: '', rol: '', activa: '', pagina: 0 }); }
}
