import type { ContenidoDelReglamento } from '../../api/tipos';

/** Los menores valores que admite un borrador: el gestor los reemplaza por los que apruebe la institución. */
export const reglamentoVacio = (nombre: string): ContenidoDelReglamento => ({
  nombre, puntajeMinimo: 0, maxPostulaciones: 1, maxAyudantias: 1, quorum: 1, diasInscripcion: 1, diasCitacion: 0, minutosExposicion: 1, minutosPreguntas: 0, periodicidad: 'MENSUAL', umbral: 0,
  mesesInhabilitacion: null, requisitos: [], documentos: [], componentes: [], desempate: [], modalidades: [], cargos: [], causales: [],
});

/** Cambia el literal de un requisito también en los documentos que lo respaldan. */
export function renombrarRequisito(c: ContenidoDelReglamento, i: number, literal: string): void {
  const anterior = c.requisitos[i].literal;
  c.requisitos[i].literal = literal;
  if (anterior && !c.requisitos.some((r) => r.literal === anterior)) for (const d of c.documentos) d.respalda = d.respalda.map((x) => (x === anterior ? literal : x));
}

export function quitarRequisito(c: ContenidoDelReglamento, i: number): void {
  const [quitado] = c.requisitos.splice(i, 1);
  if (!c.requisitos.some((r) => r.literal === quitado.literal)) for (const d of c.documentos) d.respalda = d.respalda.filter((x) => x !== quitado.literal);
}

/** Cambia el nombre de un componente también en los criterios de desempate que dependen de él. */
export function renombrarComponente(c: ContenidoDelReglamento, i: number, nombre: string): void {
  const anterior = c.componentes[i].nombre;
  c.componentes[i].nombre = nombre;
  if (anterior && !c.componentes.some((x) => x.nombre === anterior)) for (const d of c.desempate) if (d.componente === anterior) d.componente = nombre;
}

export function quitarComponente(c: ContenidoDelReglamento, i: number): void {
  const [quitado] = c.componentes.splice(i, 1);
  if (!c.componentes.some((x) => x.nombre === quitado.nombre)) for (const d of c.desempate) if (d.componente === quitado.nombre) d.componente = null;
}
