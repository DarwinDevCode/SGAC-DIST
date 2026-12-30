// Carga sobre las postulaciones. La ejecuta carga.ps1 con la variable MODO:
//   inscripcion  100 personas envían 350 postulaciones con sus documentos mientras otras 50 consultan (RNF-013)
//   consulta     50 personas consultan el estado de sus postulaciones (RNF-012)
//   capacidad    100 conexiones consultan sin pausa, para saber cuántas solicitudes por segundo se atienden (RNF-020)
import http from 'k6/http';
import exec from 'k6/execution';
import { check, sleep } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';

const API = `${__ENV.URL || 'https://web:8443'}/api/v1`;
const PERSONAS = 350;
const DOCUMENTO = '%PDF-1.4\n' + 'x'.repeat(300 * 1024);
const segundos = Number(__ENV.SEGUNDOS || 30);

const registradas = new Counter('registradas');
const sinRegistrar = new Counter('sin_registrar');
const enviosConError = new Rate('envios_con_error');
const consultasConError = new Rate('consultas_con_error');
const envio = new Trend('envio', true);
const consulta = new Trend('consulta', true);

const escenarios = {
  inscripcion: {
    postular: { executor: 'shared-iterations', vus: 100, iterations: PERSONAS, maxDuration: '3m', exec: 'postular' },
    consultar: { executor: 'constant-vus', vus: 50, duration: segundos + 's', exec: 'consultar' },
  },
  consulta: { consultar: { executor: 'constant-vus', vus: 50, duration: segundos + 's', exec: 'consultar' } },
  capacidad: { sin_pausa: { executor: 'constant-vus', vus: 100, duration: segundos + 's', exec: 'sinPausa' } },
};
export const options = { scenarios: escenarios[__ENV.MODO], insecureSkipTLSVerify: true, setupTimeout: '2m',
  summaryTrendStats: ['med', 'p(95)', 'max', 'count'] };

// k6 no envía varios archivos en un mismo campo, por eso el cuerpo se arma aquí
const LIMITE = 'limite-de-la-prueba-de-carga';
const parte = (nombre, archivo, tipo, contenido) => `--${LIMITE}\r\nContent-Disposition: form-data; name="${nombre}"; filename="${archivo}"\r\nContent-Type: ${tipo}\r\n\r\n${contenido}\r\n`;
const formulario = (datos) => parte('datos', 'datos.json', 'application/json', JSON.stringify(datos))
  + datos.documentos.map((d) => parte('archivos', `documento${d}.pdf`, 'application/pdf', DOCUMENTO)).join('') + `--${LIMITE}--\r\n`;

const con = (token) => ({ headers: { Authorization: `Bearer ${token}` }, timeout: '40s' });

export function setup() {
  const ingresos = [];
  const personas = __ENV.MODO === 'inscripcion' ? PERSONAS : 100;
  for (let i = 1; i <= personas; i++) {
    ingresos.push({ method: 'POST', url: `${API}/sesion`, params: { headers: { 'Content-Type': 'application/json' } },
      body: JSON.stringify({ correo: `carga${i}@uteq.edu.ec`, clave: __ENV.CLAVE }) });
  }
  const tokens = http.batch(ingresos).map((r) => r.json('token'));
  if (tokens.some((t) => !t)) throw new Error('No todas las cuentas pudieron ingresar');
  const convocatoria = http.get(`${API}/convocatorias/${__ENV.CONVOCATORIA}`, con(tokens[0])).json();
  const condiciones = http.get(`${API}/postulaciones/condiciones?idConvocatoria=${__ENV.CONVOCATORIA}`, con(tokens[0])).json();
  return { tokens, carrera: condiciones.carreras[0].id, ofertas: convocatoria.ofertas.map((o) => o.id),
    tipos: convocatoria.version.documentos.filter((d) => d.obligatorio).map((d) => d.id) };
}

export function postular(d) {
  const persona = exec.scenario.iterationInTest;
  const token = d.tokens[persona];
  http.get(`${API}/convocatorias/${__ENV.CONVOCATORIA}`, con(token));
  http.get(`${API}/postulaciones/condiciones?idConvocatoria=${__ENV.CONVOCATORIA}`, con(token));
  sleep(1 + Math.random() * 2);
  const datos = { idOferta: d.ofertas[persona % d.ofertas.length], idCarrera: d.carrera, semestre: 6, porcentajeMalla: 60, calificacion: 9, horasDisponibles: 10,
    practicaLaboral: false, documentos: d.tipos };
  // Quien recibe un error lo intenta de nuevo. Si el primer envío sí se había registrado, el sistema se lo dice y no lo repite
  const opciones = con(token);
  opciones.headers['Content-Type'] = `multipart/form-data; boundary=${LIMITE}`;
  for (let intento = 1; intento <= 4; intento++) {
    const r = http.post(`${API}/postulaciones`, formulario(datos), opciones);
    envio.add(r.timings.duration);
    const yaEstaba = intento > 1 && r.status === 409;
    enviosConError.add(r.status !== 201 && !yaEstaba);
    if (r.status === 201 || yaEstaba) {
      registradas.add(1);
      return;
    }
    console.warn(`Persona ${persona}, intento ${intento}: ${r.status} ${r.error} ${String(r.body).slice(0, 150)}`);
    sleep(2);
  }
  sinRegistrar.add(1);
}

function consultarEstado(token) {
  const r = http.get(`${API}/postulaciones`, con(token));
  consulta.add(r.timings.duration);
  consultasConError.add(!check(r, { 'consulta atendida': (x) => x.status === 200 }));
}

export function consultar(d) {
  consultarEstado(d.tokens[exec.vu.idInTest % d.tokens.length]);
  sleep(0.5 + Math.random());
}

export function sinPausa(d) {
  consultarEstado(d.tokens[exec.vu.idInTest % d.tokens.length]);
}

export function handleSummary(datos) {
  const v = (nombre) => (datos.metrics[nombre] ? datos.metrics[nombre].values : {});
  return { '/salida/resultado.json': JSON.stringify({ registradas: v('registradas').count || 0, sinRegistrar: v('sin_registrar').count || 0,
    enviosConError: v('envios_con_error').rate || 0, consultasConError: v('consultas_con_error').rate || 0, envio: v('envio'), consulta: v('consulta') }) };
}
