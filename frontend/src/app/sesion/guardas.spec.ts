import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Component } from '@angular/core';
import { Router, provideRouter } from '@angular/router';
import { routes } from '../app.routes';
import type { SesionIniciada } from '../api/tipos';
import { guardaRol, guardaSesion, guardaSinSesion } from './guardas';
import { ADMINISTRADOR, DOCENTE, sesionDe } from './pruebas';
import { Sesion } from './sesion';

@Component({ template: '' })
class Vacia {}

describe('Guardas', () => {
  async function abrir(url: string, datos?: SesionIniciada): Promise<string> {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([
        routes[0],
        { path: 'administrador', canActivate: [guardaSesion, guardaRol('ADMINISTRADOR')], component: Vacia },
        { path: 'ingresar', canActivate: [guardaSinSesion], component: Vacia },
        { path: '**', component: Vacia },
      ])],
    });
    if (datos) {
      TestBed.inject(Sesion).ingresar('a', 'b').subscribe();
      TestBed.inject(HttpTestingController).expectOne('/api/v1/sesion').flush(datos);
    }
    const router = TestBed.inject(Router);
    await router.navigateByUrl(url);
    return decodeURIComponent(router.url);
  }

  it('sin sesión va al ingreso y recuerda la página', async () => expect(await abrir('/administrador')).toBe('/ingresar?volver=/administrador'));
  it('con el rol correspondiente abre la sección', async () => expect(await abrir('/administrador', sesionDe([ADMINISTRADOR]))).toBe('/administrador'));
  it('con otro rol activo no la abre', async () => expect(await abrir('/administrador', sesionDe([DOCENTE, ADMINISTRADOR]))).toBe('/no-permitido?rol=ADMINISTRADOR&ruta=/administrador'));
  it('con la contraseña restablecida, primero se define una nueva', async () => expect(await abrir('/administrador', sesionDe([ADMINISTRADOR], { debeCambiarClave: true }))).toBe('/cambiar-clave'));
  it('la dirección raíz lleva a la primera pantalla del rol', async () => expect(await abrir('/', sesionDe([DOCENTE]))).toBe('/docente/postulaciones'));
  it('la dirección raíz sin sesión lleva al ingreso', async () => expect(await abrir('/')).toBe('/ingresar'));
  it('con sesión no vuelve a mostrar el ingreso', async () => expect(await abrir('/ingresar', sesionDe([DOCENTE]))).toBe('/docente/postulaciones'));
});
