import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { CandidatoDeReemplazo, Reemplazos } from '../../api/tipos';
import { Confirmacion } from '../../ui/confirmacion';
import { Reemplazo } from './reemplazo';

const candidato = (idPostulacion: number, estudiante: string, situacion: CandidatoDeReemplazo['situacion'], otros: Partial<CandidatoDeReemplazo> = {}): CandidatoDeReemplazo =>
  ({ idPostulacion, estudiante, posicion: idPostulacion - 10, puntaje: 30, situacion, impedimento: null, descarte: null, ...otros });
const orden = (candidatos: CandidatoDeReemplazo[], impedimento: string | null = null): Reemplazos => ({ estudiante: 'María Ríos', asignatura: 'Base de Datos I', convocatoria: 'Ayudantías 2027', impedimento, candidatos });
const RUTA = '/api/v1/ayudantias/4/reemplazos';

describe('Reemplazo', () => {
  const abrir = async (d: Reemplazos) => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    const pantalla = TestBed.createComponent(Reemplazo);
    pantalla.componentRef.setInput('id', '4');
    pantalla.detectChanges();
    const servidor = TestBed.inject(HttpTestingController);
    servidor.expectOne(RUTA).flush(d);
    const turno = async () => { await new Promise((r) => setTimeout(r)); await pantalla.whenStable(); };
    await turno();
    const html = pantalla.nativeElement as HTMLElement;
    const pulsar = async (texto: string) => { [...html.querySelectorAll<HTMLButtonElement>('button')].find((b) => b.textContent!.trim() === texto && !b.closest('dialog:not([open])'))!.click(); await turno(); };
    return { html, servidor, turno, pulsar };
  };

  it('solo se designa a quien le toca; al registrar que no acepta, le toca al siguiente', async () => {
    const { html, servidor, turno, pulsar } = await abrir(orden([candidato(12, 'Ana Loor', 'SIGUIENTE'), candidato(13, 'Luis Mora', 'EN_ESPERA')]));
    const designables = () => [...html.querySelectorAll('td a.btn')].map((a) => a.getAttribute('aria-label'));
    expect(designables()).toEqual(['Designar a Ana Loor']);
    await pulsar('No acepta o no puede');
    const motivo = html.querySelector<HTMLTextAreaElement>('#r-mot')!;
    motivo.value = 'Trabaja en ese horario';
    motivo.dispatchEvent(new Event('input'));
    await pulsar('Registrar');
    const envio = servidor.expectOne(`${RUTA}/12/descarte`);
    expect(envio.request.method).toBe('POST');
    expect((envio.request.body as FormData).has('archivo')).toBe(false);
    envio.flush(orden([candidato(12, 'Ana Loor', 'DESCARTADO', { descarte: { motivo: 'Trabaja en ese horario', respaldo: null, registradoPor: 'Ing. Jorge Salazar', registradoEn: '2027-01-20T15:00:00Z' } }), candidato(13, 'Luis Mora', 'SIGUIENTE')]));
    await turno();
    expect(designables()).toEqual(['Designar a Luis Mora']);
    expect(html.querySelector('.motivo')!.textContent).toBe('Trabaja en ese horario');

    vi.spyOn(TestBed.inject(Confirmacion), 'pedir').mockResolvedValue(true);
    await pulsar('Deshacer');
    const quitar = servidor.expectOne(`${RUTA}/12/descarte`);
    expect(quitar.request.method).toBe('DELETE');
    quitar.flush(orden([candidato(12, 'Ana Loor', 'SIGUIENTE'), candidato(13, 'Luis Mora', 'EN_ESPERA')]));
    await turno();
    expect(designables()).toEqual(['Designar a Ana Loor']);
  });

  it('con el cupo ocupado muestra el orden que se siguió, sin acciones', async () => {
    const { html } = await abrir(orden([candidato(12, 'Ana Loor', 'NO_DISPONIBLE', { impedimento: 'Ya tiene una ayudantía activa en este período.' }), candidato(13, 'Luis Mora', 'DESIGNADO')], 'El cupo ya se ocupó.'));
    expect(html.textContent).toContain('El cupo ya se ocupó.');
    expect(html.textContent).toContain('Ya tiene una ayudantía activa en este período.');
    expect(html.querySelectorAll('tbody a, tbody button').length).toBe(0);
  });
});
