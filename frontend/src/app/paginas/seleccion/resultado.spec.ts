import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import type { ConcursoDeAsignatura } from '../../api/tipos';
import { Confirmacion } from '../../ui/confirmacion';
import { Resultado } from './resultado';

const CONCURSO = { id: 7, asignatura: 'Base de Datos I', componentes: [{ id: 1, nombre: 'Méritos' }] } as unknown as ConcursoDeAsignatura;
const puesto = (posicion: number, idPostulacion: number, estudiante: string, resultado: string) => ({ posicion, idPostulacion, estudiante, puntajes: [{ idComponente: 1, puntaje: 15, completo: true }], total: 30, resultado, criterio: null });
const VISTA = { estado: 'ACTIVA', impedimentos: [], puestos: [puesto(1, 1, 'Ana', 'GANADORA'), puesto(2, 2, 'Beto', 'NO_GANADORA'), puesto(3, 3, 'Caro', 'NO_GANADORA')], empates: [[1, 2]], criterios: [{ id: 9, descripcion: 'Art. 22' }] };

describe('Resultado', () => {
  let pantalla: ComponentFixture<Resultado>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const boton = (texto: string) => [...html().querySelectorAll('button')].find((b) => (b.getAttribute('aria-label') ?? b.textContent!).includes(texto))!;
  const abrir = async (vista: object) => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    pantalla = TestBed.createComponent(Resultado);
    pantalla.componentRef.setInput('concurso', CONCURSO);
    servidor = TestBed.inject(HttpTestingController);
    pantalla.detectChanges();
    servidor.expectOne('/api/v1/seleccion/ofertas/7/cierre').flush(vista);
    await pantalla.whenStable();
    pantalla.detectChanges();
  };

  it('dice lo que falta para cerrar', async () => {
    await abrir({ ...VISTA, impedimentos: ['La inscripción sigue abierta.'], puestos: [], empates: [] });
    expect(html().textContent).toContain('La inscripción sigue abierta.');
    expect(boton('Cerrar')).toBeUndefined();
  });

  it('la comisión ordena el empate y debe indicar el criterio', async () => {
    await abrir(VISTA);
    expect(boton('Subir a Caro')).toBeUndefined();
    boton('Subir a Beto').click();
    boton('Cerrar').click();
    pantalla.detectChanges();
    expect(html().querySelector('#criterio-0-err')).not.toBeNull();
    const criterio = html().querySelector('select')!;
    criterio.selectedIndex = 1;
    criterio.dispatchEvent(new Event('change'));
    const confirmacion = TestBed.inject(Confirmacion);
    boton('Cerrar').click();
    expect(confirmacion.actual()!.mensaje).toBe('Gana Beto en Base de Datos I.');
    confirmacion.responder(true);
    await new Promise((r) => setTimeout(r));
    const envio = servidor.expectOne({ method: 'POST', url: '/api/v1/seleccion/ofertas/7/cierre' });
    expect(envio.request.body).toEqual({ orden: [2, 1, 3], desempates: [{ idPostulacion: 1, idCriterio: 9 }] });
  });
});
