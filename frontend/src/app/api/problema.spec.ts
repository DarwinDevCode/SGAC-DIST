import { HttpErrorResponse } from '@angular/common/http';
import { leerProblema } from './problema';

describe('leerProblema', () => {
  const con = (status: number, error: unknown) => leerProblema(new HttpErrorResponse({ status, error }));

  it('quita el código del requisito de los mensajes de la base', () => {
    expect(con(409, { detail: 'RF-005: el período se cruza con otro.' }).mensaje).toBe('El período se cruza con otro.');
  });
  it('conserva los dos puntos que forman parte del mensaje', () => {
    expect(con(409, { detail: 'No se puede guardar: ya existe.' }).mensaje).toBe('No se puede guardar: ya existe.');
  });
  it('reparte los errores por campo', () => {
    expect(con(422, { detail: 'Revisa los datos.', errores: { correo: 'Ya tiene una cuenta.' } }).campos).toEqual({ correo: 'Ya tiene una cuenta.' });
  });
  it('no muestra detalles técnicos cuando la respuesta no es de la API', () => {
    expect(con(502, '<html>Bad Gateway</html>').mensaje).toBe('No se pudo completar la acción. Inténtalo de nuevo.');
    expect(leerProblema(new TypeError('x is undefined')).mensaje).toBe('No se pudo completar la acción. Inténtalo de nuevo.');
  });
  it('distingue la falta de conexión', () => {
    expect(con(0, null).mensaje).toContain('No hay conexión');
  });
});
