import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { ApiAvisos } from '../../api/avisos';
import type { Aviso } from '../../api/tipos';
import { PaginaAvisos } from './avisos';

const aviso = (id: number, leido: boolean, enlace: string | null = '/estudiante/postulaciones/90'): Aviso =>
  ({ id, titulo: `Aviso ${id}`, mensaje: 'Estructuras de Datos', enlace, creadoEn: '2026-12-29T03:30:00Z', leido });

describe('PaginaAvisos', () => {
  let pantalla: ComponentFixture<PaginaAvisos>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const lista = (r: { url: string }) => r.url === '/api/v1/avisos';

  beforeEach(async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    TestBed.inject(ApiAvisos).sinLeer.set(1);
    pantalla = TestBed.createComponent(PaginaAvisos);
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne(lista).flush({ contenido: [aviso(8, false), aviso(7, true, null)], pagina: 0, tamano: 20, total: 2 });
    await pantalla.whenStable();
  });

  it('al abrir uno lo marca como leído, baja el contador y va al registro', async () => {
    const ir = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    expect(html().querySelectorAll('.nuevo')).toHaveLength(1);
    html().querySelector<HTMLButtonElement>('.avisos button')!.click();
    expect(ir).toHaveBeenCalledWith('/estudiante/postulaciones/90');
    servidor.expectOne('/api/v1/avisos/8/lectura').flush(null);
    servidor.expectOne('/api/v1/avisos/sin-leer').flush({ cantidad: 0 });
    await pantalla.whenStable();
    expect(html().querySelectorAll('.nuevo')).toHaveLength(0);
    expect(TestBed.inject(ApiAvisos).sinLeer()).toBe(0);
  });

  it('marca todos hasta el más reciente que se ve', () => {
    html().querySelector<HTMLButtonElement>('.encabezado-vista button')!.click();
    expect(servidor.expectOne((r) => r.url === '/api/v1/avisos/lectura').request.params.get('hasta')).toBe('8');
  });
});
