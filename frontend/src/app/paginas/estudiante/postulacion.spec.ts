import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { Postulacion } from '../../api/tipos';
import { etapasDe } from '../../ui/etapas';
import { PaginaPostulacion } from './postulacion';

const POSTULACION: Postulacion = {
  id: 90, estado: 'ENVIADA', motivoEstado: null, enviadaEn: '2026-12-29T03:30:00Z', idConvocatoria: 40, convocatoria: 'Ordinaria', inscripcionHasta: '2027-01-05',
  asignatura: 'Base de Datos I', docente: null, declarados: { carrera: 'Software', semestre: 6, porcentajeMalla: 62.5, calificacion: 9.35, horasDisponibles: 8, practicaLaboral: false },
  documentos: [{ id: 3, tipo: 'Horario de clases', nombre: 'horario.pdf', tamano: 2048, estado: 'OBSERVADO', observacion: 'No se lee la firma.' }],
  historial: [{ estado: 'ENVIADA', fecha: '2026-12-29T03:30:00Z' }],
};

describe('PaginaPostulacion', () => {
  let pantalla: ComponentFixture<PaginaPostulacion>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    pantalla = TestBed.createComponent(PaginaPostulacion);
    pantalla.componentRef.setInput('id', '90');
    pantalla.detectChanges();
    servidor = TestBed.inject(HttpTestingController);
  });

  it('muestra el estado, la observación del documento y la fecha en la hora de Ecuador', async () => {
    servidor.expectOne('/api/v1/postulaciones/90').flush(POSTULACION);
    await pantalla.whenStable();
    expect(html().querySelector('.titulo-estado')!.textContent).toContain('Enviada');
    expect(html().querySelector('.observacion')!.textContent).toBe('No se lee la firma.');
    expect(html().querySelector('time')!.textContent).toBe('28/12/2026, 22:30');
  });

  it('explica que no está disponible si no existe o es de otra persona', async () => {
    servidor.expectOne('/api/v1/postulaciones/90').flush({ detail: 'No existe.' }, { status: 404, statusText: 'Not Found' });
    await pantalla.whenStable();
    expect(html().querySelector('h1')!.textContent).toBe('Postulación no disponible');
  });

  it('ubica cada estado en su etapa', () => {
    const marcas = (estado: Parameters<typeof etapasDe>[0]) => etapasDe(estado).map((e) => e.estado);
    expect(marcas('ENVIADA')).toEqual(['actual', 'futura', 'futura']);
    expect(marcas('NO_ADMITIDA')).toEqual(['detenida', 'futura', 'futura']);
    expect(marcas('ADMITIDA')).toEqual(['hecha', 'actual', 'futura']);
    expect(marcas('CALIFICADA')).toEqual(['hecha', 'hecha', 'actual']);
    expect(marcas('GANADORA')).toEqual(['hecha', 'hecha', 'hecha']);
    expect(marcas('DESISTIDA')).toEqual(['detenida']);
  });
});
