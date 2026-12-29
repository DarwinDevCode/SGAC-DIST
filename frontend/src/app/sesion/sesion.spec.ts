import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { interceptorSesion } from './interceptor';
import { ADMINISTRADOR, sesionDe } from './pruebas';
import { Sesion } from './sesion';

const RENOVACION = '/api/v1/sesion/renovacion';

describe('Sesion', () => {
  let http: HttpClient;
  let servidor: HttpTestingController;
  let sesion: Sesion;
  let router: Router;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(withInterceptors([interceptorSesion])), provideHttpClientTesting()] });
    http = TestBed.inject(HttpClient);
    servidor = TestBed.inject(HttpTestingController);
    sesion = TestBed.inject(Sesion);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
  });
  afterEach(() => servidor.verify());

  const ingresar = () => {
    sesion.ingresar('marco.cedeno@uteq.edu.ec', 'x').subscribe();
    servidor.expectOne('/api/v1/sesion').flush(sesionDe([ADMINISTRADOR]));
  };

  it('envía el token y no lo guarda en el navegador', () => {
    ingresar();
    http.get('/api/v1/periodos').subscribe();
    expect(servidor.expectOne('/api/v1/periodos').request.headers.get('Authorization')).toBe('Bearer token-1');
    expect(JSON.stringify({ ...localStorage, ...sessionStorage })).not.toContain('token-1');
  });

  it('no envía el token a otros sitios', () => {
    ingresar();
    http.get('https://otro.example/api/v1/periodos').subscribe();
    expect(servidor.expectOne('https://otro.example/api/v1/periodos').request.headers.has('Authorization')).toBe(false);
  });

  it('con el token vencido, renueva una sola vez y repite todas las solicitudes', () => {
    ingresar();
    const recibidas: unknown[] = [];
    http.get('/api/v1/periodos').subscribe((r) => recibidas.push(r));
    http.get('/api/v1/carreras').subscribe((r) => recibidas.push(r));
    for (const ruta of ['/api/v1/periodos', '/api/v1/carreras']) servidor.expectOne(ruta).flush(null, { status: 401, statusText: 'Unauthorized' });
    servidor.expectOne(RENOVACION).flush(sesionDe([ADMINISTRADOR], { token: 'token-2' }));
    for (const ruta of ['/api/v1/periodos', '/api/v1/carreras']) {
      const repetida = servidor.expectOne(ruta);
      expect(repetida.request.headers.get('Authorization')).toBe('Bearer token-2');
      repetida.flush([]);
    }
    expect(recibidas.length).toBe(2);
  });

  it('si la sesión terminó, la olvida y vuelve al ingreso', () => {
    ingresar();
    http.get('/api/v1/periodos').subscribe({ error: () => undefined });
    servidor.expectOne('/api/v1/periodos').flush(null, { status: 401, statusText: 'Unauthorized' });
    servidor.expectOne(RENOVACION).flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(sesion.usuario()).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/ingresar'], { queryParams: { mensaje: 'vencida', volver: '/' } });
  });

  it('si el servicio no responde al renovar, conserva la sesión', () => {
    ingresar();
    http.get('/api/v1/periodos').subscribe({ error: () => undefined });
    servidor.expectOne('/api/v1/periodos').flush(null, { status: 401, statusText: 'Unauthorized' });
    servidor.expectOne(RENOVACION).flush(null, { status: 503, statusText: 'Service Unavailable' });
    expect(sesion.usuario()).not.toBeNull();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('al abrir la página solo pide la renovación si antes hubo una sesión', async () => {
    await sesion.restaurar();
    servidor.expectNone(RENOVACION);
    localStorage.setItem('sgac:sesion', '1');
    const espera = sesion.restaurar();
    servidor.expectOne(RENOVACION).flush(sesionDe([ADMINISTRADOR]));
    await espera;
    expect(sesion.rol()?.rol).toBe('ADMINISTRADOR');
    expect(sesion.inicio()).toBe('/administrador/usuarios');
  });
});
