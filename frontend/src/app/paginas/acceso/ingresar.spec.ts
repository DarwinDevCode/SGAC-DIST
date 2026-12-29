import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { ADMINISTRADOR, sesionDe } from '../../sesion/pruebas';
import { Ingresar } from './ingresar';

describe('Ingresar', () => {
  let pantalla: ComponentFixture<Ingresar>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    pantalla = TestBed.createComponent(Ingresar);
    servidor = TestBed.inject(HttpTestingController);
    await pantalla.whenStable();
  });

  async function enviar(correo: string, clave: string): Promise<void> {
    for (const [id, valor] of [['correo', correo], ['clave', clave]]) {
      const c = html().querySelector<HTMLInputElement>('#' + id)!;
      c.value = valor;
      c.dispatchEvent(new Event('input'));
    }
    html().querySelector('form')!.dispatchEvent(new Event('submit'));
    await pantalla.whenStable();
  }

  it('indica los campos vacíos sin llamar a la API', async () => {
    await enviar('', '');
    servidor.expectNone('/api/v1/sesion');
    const correo = html().querySelector('#correo')!;
    expect(correo.getAttribute('aria-invalid')).toBe('true');
    expect(html().querySelector('#' + correo.getAttribute('aria-describedby'))!.textContent).toContain('Escribe tu correo');
  });

  it('muestra el mensaje de la API y permite volver a intentar', async () => {
    await enviar('marco.cedeno@uteq.edu.ec', 'otra');
    expect(html().querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);
    servidor.expectOne('/api/v1/sesion').flush({ detail: 'El correo o la contraseña no son correctos.' }, { status: 401, statusText: 'Unauthorized' });
    await new Promise((r) => setTimeout(r));
    await pantalla.whenStable();
    expect(html().querySelector('[role=alert]')!.textContent).toContain('El correo o la contraseña no son correctos.');
    expect(html().querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(false);
  });

  it.each([
    [undefined, '/administrador/usuarios'],
    ['/administrador/periodos', '/administrador/periodos'],
    ['https://otro.example', '/administrador/usuarios'],
  ])('con «volver» en %s abre %s', async (volver, destino) => {
    const ir = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    pantalla.componentRef.setInput('volver', volver);
    await enviar('marco.cedeno@uteq.edu.ec', 'x');
    servidor.expectOne('/api/v1/sesion').flush(sesionDe([ADMINISTRADOR]));
    await new Promise((r) => setTimeout(r));
    expect(ir).toHaveBeenCalledWith(destino);
  });
});
