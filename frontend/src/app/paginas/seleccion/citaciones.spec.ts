import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { PaginaCitaciones } from './citaciones';

const CONCURSO = { id: 7, asignatura: 'Base de Datos I', inscripcionCerrada: true, inscripcionHasta: '2027-01-10', diasCitacion: 7, minutosPorPostulante: 30, componentes: [{ id: 2, modo: 'PROMEDIO' }], faltantes: [] };
const persona = (id: number, orden: number, otros = {}) => ({ id, orden, estudiante: `Persona ${orden}`, estado: 'ADMITIDA', puntajes: [{ idComponente: 2, puntaje: null, completo: false }], citacion: null, ...otros });

describe('PaginaCitaciones', () => {
  let pantalla: ComponentFixture<PaginaCitaciones>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const valor = (id: string) => html().querySelector<HTMLInputElement>(`#${id}`)!.value;
  const escribir = (id: string, v: string) => {
    const x = html().querySelector<HTMLInputElement>(`#${id}`)!;
    x.value = v;
    x.dispatchEvent(new Event('input'));
  };
  const estabilizar = async () => { pantalla.detectChanges(); await pantalla.whenStable(); pantalla.detectChanges(); await pantalla.whenStable(); };

  it('reparte los turnos en hora de Ecuador, envía solo los cambios y ubica el error en su fila', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    pantalla = TestBed.createComponent(PaginaCitaciones);
    pantalla.componentRef.setInput('id', '7');
    servidor = TestBed.inject(HttpTestingController);
    pantalla.detectChanges();
    servidor.expectOne('/api/v1/seleccion/ofertas/7').flush(CONCURSO);
    const citada = { tema: 'Índices', fechaHora: '2027-01-20T15:00:00Z', lugar: 'Aula 1' };
    servidor.expectOne('/api/v1/seleccion/ofertas/7/postulaciones?pagina=0&tamano=100').flush({
      contenido: [persona(1, 1, { citacion: citada }), persona(2, 2), persona(3, 3), persona(4, 4, { estado: 'NO_SE_PRESENTO' })], pagina: 0, tamano: 100, total: 4,
    });
    await estabilizar();
    expect(valor('f1')).toBe('2027-01-20T10:00');
    expect(html().querySelector('#f4')).toBeNull();

    escribir('desde', '2027-01-20T10:00');
    escribir('lugar', 'Aula 1');
    html().querySelector('form')!.dispatchEvent(new Event('submit'));
    await estabilizar();
    expect([valor('f1'), valor('f2'), valor('f3'), valor('l3')]).toEqual(['2027-01-20T10:00', '2027-01-20T10:30', '2027-01-20T11:00', 'Aula 1']);

    escribir('t2', 'Vistas');
    html().querySelectorAll('form')[1].dispatchEvent(new Event('submit'));
    const envio = servidor.expectOne({ method: 'PUT', url: '/api/v1/seleccion/ofertas/7/citaciones' });
    expect(envio.request.body).toEqual([
      { idPostulacion: 2, tema: 'Vistas', lugar: 'Aula 1', fechaHora: '2027-01-20T10:30:00-05:00' },
      { idPostulacion: 3, tema: '', lugar: 'Aula 1', fechaHora: '2027-01-20T11:00:00-05:00' },
    ]);
    envio.flush({ detail: 'Revisa', errores: { 'citaciones[1].tema': 'Escribe el tema sorteado.' } }, { status: 400, statusText: 'Bad Request' });
    await new Promise((r) => setTimeout(r));
    await estabilizar();
    expect(html().querySelector('#t3-err')!.textContent).toContain('Escribe el tema');
    expect(html().querySelector('#t2-err')).toBeNull();
  });
});
