import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import type { EvaluacionDeComponente, EvaluacionDePostulacion } from '../../api/tipos';
import { Calificar } from './calificar';

const MERITOS = {
  id: 1, nombre: 'Méritos', puntajeMaximo: 20, modo: 'UNICA', rubros: [
    { id: 10, nombre: 'Calificación de la asignatura', calculo: 'RANGO', puntajeMaximo: 10, puntosPorUnidad: null, ventanaMeses: null, rangos: [] },
    { id: 11, nombre: 'Promedios', calculo: 'RANGO_ACUMULADO', puntajeMaximo: 4, puntosPorUnidad: null, ventanaMeses: null, rangos: [] },
    { id: 12, nombre: 'Colaboración', calculo: 'POR_UNIDAD', puntajeMaximo: 4, puntosPorUnidad: 2, ventanaMeses: 24, rangos: [] },
  ],
};
const SIN_CALIFICAR = { corregible: false, componente: MERITOS, puntaje: { idComponente: 1, puntaje: null, completo: false }, calificaciones: [], impedimento: null };
const POSTULACION = { id: 5, declarados: { calificacion: 9.5, semestre: 4 }, documentos: [{ id: 3, tipo: 'Historial', nombre: 'h.pdf', tamano: 1 }] } as unknown as EvaluacionDePostulacion;

describe('Calificar', () => {
  let pantalla: ComponentFixture<Calificar>;
  let servidor: HttpTestingController;
  const html = (): HTMLElement => pantalla.nativeElement;
  const mostrar = async (e: object) => {
    pantalla.componentRef.setInput('postulacion', POSTULACION);
    pantalla.componentRef.setInput('evaluacion', e as EvaluacionDeComponente);
    pantalla.detectChanges();
    await pantalla.whenStable();
    pantalla.detectChanges();
  };
  const escribir = (id: string, valor: string) => {
    const x = html().querySelector<HTMLInputElement>(`#${id}`)!;
    x.value = valor;
    x.dispatchEvent(new Event('input'));
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    pantalla = TestBed.createComponent(Calificar);
    servidor = TestBed.inject(HttpTestingController);
  });

  it('pide un promedio por semestre cursado, envía valores y marca el que rechaza el servidor', async () => {
    await mostrar(SIN_CALIFICAR);
    expect(html().querySelectorAll('.semestres input').length).toBe(3);
    escribir('r10', '9.35');
    escribir('r11-0', '9.5');
    escribir('r11-1', '11');
    escribir('r11-2', '8');
    html().querySelector('form')!.dispatchEvent(new Event('submit'));
    const envio = servidor.expectOne({ method: 'PUT', url: '/api/v1/seleccion/postulaciones/5/calificaciones/1' });
    expect(envio.request.body[0]).toEqual({ idRubro: 10, datos: [{ descripcion: null, valor: 9.35, idDocumento: null }] });
    expect(envio.request.body[1].datos.map((d: { valor: number }) => d.valor)).toEqual([9.5, 11, 8]);
    expect(envio.request.body[2]).toEqual({ idRubro: 12, datos: [] });
    envio.flush({ detail: 'Revisa', errores: { 'rubros[11][1]': 'Está fuera de rango: el máximo es 10.' } }, { status: 400, statusText: 'Bad Request' });
    await new Promise((r) => setTimeout(r));
    pantalla.detectChanges();
    expect(html().querySelector('#r11-1-err')!.textContent).toContain('fuera de rango');
  });

  it('recupera lo registrado para corregirlo y, con un impedimento, solo lo muestra', async () => {
    const hecha = {
      ...SIN_CALIFICAR, puntaje: { idComponente: 1, puntaje: 11.6, completo: true },
      calificaciones: [{ integrante: 'Ing. Laura Paredes', cargo: 'Integrante', registradaEn: '2027-01-10T10:00:00-05:00', puntaje: 11.6, propia: false, rubros: [
        { idRubro: 10, puntos: 9, datos: [{ descripcion: 'Valor', valor: 9.35, idDocumento: null }] },
        { idRubro: 11, puntos: 0.6, datos: [{ descripcion: 'Semestre 1', valor: 8.7, idDocumento: null }] },
        { idRubro: 12, puntos: 2, datos: [{ descripcion: '2026 (I)', valor: 1, idDocumento: 3 }] }] }],
    };
    await mostrar(hecha);
    expect(html().querySelector<HTMLInputElement>('#r10')!.value).toBe('9.35');
    expect(html().querySelector<HTMLInputElement>('#r12-0')!.value).toBe('2026 (I)');
    expect(html().textContent).toContain('Ing. Laura Paredes');
    await mostrar({ ...hecha, impedimento: 'La calificación de esta asignatura ya se cerró.' });
    expect(html().querySelector('form')).toBeNull();
    expect(html().textContent).toContain('ya se cerró');
  });

  it('al corregir pide motivo y resolución, muestra el nuevo orden y solo después lo guarda', async () => {
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    const boton = (t: string) => [...html().querySelectorAll('button')].filter((b) => b.textContent!.trim() === t)[0];
    const cerrada = { ...SIN_CALIFICAR, corregible: true, impedimento: 'La calificación de esta asignatura ya se cerró.', componente: { ...MERITOS, rubros: MERITOS.rubros.slice(0, 1) },
      calificaciones: [{ integrante: 'Ing. Laura Paredes', cargo: 'Integrante', registradaEn: '2027-01-10T10:00:00-05:00', puntaje: 9, propia: true, rubros: [{ idRubro: 10, puntos: 9, datos: [{ descripcion: 'Valor', valor: 9.35, idDocumento: null }] }] }] };
    await mostrar(cerrada);
    pantalla.componentRef.setInput('postulacion', { ...POSTULACION, asignatura: 'Base de Datos I', resultadosPublicados: true, componentes: [cerrada] });
    boton('Corregir').click();
    pantalla.detectChanges();
    await pantalla.whenStable();
    escribir('r10', '8');
    boton('Ver el nuevo orden').click();
    pantalla.detectChanges();
    expect(html().querySelector('#motivo-1-err')).not.toBeNull();
    expect(html().querySelector('#res-num-err')).not.toBeNull();
    escribir('motivo-1', 'Se copió mal');
    escribir('res-num', 'R-9');
    escribir('res-fec', '2027-02-10');
    boton('Ver el nuevo orden').click();
    const puesto = (idPostulacion: number, estudiante: string, resultado: string) => ({ posicion: 1, idPostulacion, estudiante, puntajes: [{ idComponente: 1, puntaje: 9, completo: true }], total: 30, resultado, criterio: null });
    servidor.expectOne('/api/v1/seleccion/postulaciones/5/correcciones/previa').flush({ estado: 'CONSOLIDADA', impedimentos: [], puestos: [puesto(6, 'Beto', 'GANADORA'), puesto(5, 'Ana', 'NO_GANADORA')], empates: [], criterios: [] });
    await pantalla.whenStable();
    pantalla.detectChanges();
    expect(html().querySelector('dialog')!.textContent).toContain('Beto');
    html().querySelector<HTMLButtonElement>('dialog .btn-primario')!.click();
    const envio = servidor.expectOne('/api/v1/seleccion/postulaciones/5/correcciones');
    expect(envio.request.body).toEqual({ idComponente: 1, rubros: [{ idRubro: 10, datos: [{ descripcion: 'Valor', valor: 8, idDocumento: null }] }], motivo: 'Se copió mal',
      resolucion: { organo: 'Consejo Directivo', numero: 'R-9', fecha: '2027-02-10' }, orden: [6, 5], desempates: [] });
  });
});
