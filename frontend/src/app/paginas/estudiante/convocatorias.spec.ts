import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { ResumenConvocatoria } from '../../api/tipos';
import { restante } from '../../ui/plazos';
import { ConvocatoriasPublicadas } from './convocatorias';

const base: ResumenConvocatoria = {
  id: 1, nombre: 'Ordinaria', tipo: 'ORDINARIA', etapa: 'INSCRIPCION_ABIERTA', idPeriodo: 2, periodo: '2026-2027 (II)', idCarrera: 1, carrera: 'Software',
  inscripcionDesde: '2026-12-28', inscripcionHasta: '2027-01-08', asignaturas: [{ nombre: 'Programación Orientada a Objetos', cupos: 2 }],
};

describe('ConvocatoriasPublicadas', () => {
  let pantalla: ComponentFixture<ConvocatoriasPublicadas>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const enlaces = () => [...html().querySelectorAll('h3 a, td a')].map((a) => a.textContent);
  const abrir = async (lista: ResumenConvocatoria[]) => { servidor.expectOne('/api/v1/convocatorias').flush(lista); await pantalla.whenStable(); };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    pantalla = TestBed.createComponent(ConvocatoriasPublicadas);
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
  });

  it('separa las abiertas de las próximas y las cerradas, y muestra primero la que cierra antes', async () => {
    await abrir([base, { ...base, id: 2, nombre: 'Urgente', inscripcionHasta: '2027-01-02' }, { ...base, id: 3, nombre: 'Cerrada', etapa: 'INSCRIPCION_CERRADA' },
      { ...base, id: 4, nombre: 'Próxima', etapa: 'PUBLICADA' }]);
    expect([...html().querySelectorAll('h2')].map((h) => h.textContent)).toEqual(['Inscripción abierta', 'Próxima inscripción', 'Inscripción cerrada']);
    expect(enlaces()).toEqual(['Urgente', 'Ordinaria', 'Próxima', 'Cerrada']);
  });

  it('busca la asignatura sin distinguir tildes', async () => {
    await abrir([base, { ...base, id: 5, nombre: 'Redes', asignaturas: [{ nombre: 'Redes de Computadores', cupos: 1 }] }]);
    const busqueda = html().querySelector<HTMLInputElement>('#f-busqueda')!;
    busqueda.value = 'programacion';
    busqueda.dispatchEvent(new Event('input'));
    await pantalla.whenStable();
    expect(enlaces()).toEqual(['Ordinaria']);
  });

  it('indica cuánto falta para el cierre', () => {
    expect(restante('2027-01-08', '2027-01-08')).toBe('Cierra hoy');
    expect(restante('2027-01-08', '2027-01-07')).toBe('Cierra mañana');
    expect(restante('2027-01-08', '2026-12-28')).toBe('Cierra en 11 días');
  });
});
