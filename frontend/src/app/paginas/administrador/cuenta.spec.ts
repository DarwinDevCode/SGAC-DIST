import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { Cuenta } from '../../api/tipos';
import { PaginaCuenta } from './cuenta';

const LAURA: Cuenta = { id: 7, cedula: '1200000001', nombres: 'Laura', apellidos: 'Paredes', correo: 'laura.paredes@uteq.edu.ec', activa: true, debeCambiarClave: false, roles: [] };

describe('PaginaCuenta', () => {
  let pantalla: ComponentFixture<PaginaCuenta>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const boton = (texto: string) => [...html().querySelectorAll('button')].find((b) => b.textContent!.trim() === texto)!;
  const asentar = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };

  beforeEach(async () => {
    HTMLDialogElement.prototype.showModal = function () { this.open = true; };
    HTMLDialogElement.prototype.close = function () { this.open = false; };
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    pantalla = TestBed.createComponent(PaginaCuenta);
    pantalla.componentRef.setInput('id', '7');
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne('/api/v1/cuentas/7').flush(LAURA);
    servidor.expectOne('/api/v1/cuentas/7/historial').flush([]);
    servidor.expectOne('/api/v1/carreras').flush([]);
    servidor.expectOne('/api/v1/unidades').flush([{ id: 3, nombre: 'Computación', activo: true }, { id: 4, nombre: 'Cerrada', activo: false }]);
    await asentar();
  });

  it('pide la unidad solo a los roles que la necesitan y ofrece las activas', async () => {
    expect(html().querySelector('#n-uni')).toBeNull();
    const rol = html().querySelector<HTMLSelectElement>('#n-rol')!;
    rol.value = 'DOCENTE';
    rol.dispatchEvent(new Event('change'));
    await asentar();
    expect([...html().querySelectorAll('#n-uni option')].map((o) => o.textContent)).toEqual(['Elige la unidad', 'Computación']);
    boton('Agregar rol').click();
    await asentar();
    const envio = servidor.expectOne('/api/v1/cuentas/7/roles');
    expect(envio.request.body).toEqual({ rol: 'DOCENTE', idUnidad: null, idCarrera: null });
    envio.flush({ detail: 'Revisa los datos.', errores: { idUnidad: 'Elige la unidad.' } }, { status: 422, statusText: 'Unprocessable Content' });
    await asentar();
    expect(html().querySelector('.agregar .error-campo')!.textContent).toBe('Elige la unidad.');
  });

  it('muestra la contraseña temporal una sola vez', async () => {
    boton('Restablecer contraseña').click();
    await asentar();
    boton('Restablecer').click();
    servidor.expectOne('/api/v1/cuentas/7/clave').flush({ claveTemporal: 'Temporal-9' });
    await asentar();
    servidor.expectOne('/api/v1/cuentas/7/historial').flush([]);
    expect(html().textContent).toContain('Temporal-9');
    boton('Cerrar').click();
    await asentar();
    expect(html().textContent).not.toContain('Temporal-9');
    expect(html().textContent).toContain('Debe cambiar la contraseña temporal');
  });
});
