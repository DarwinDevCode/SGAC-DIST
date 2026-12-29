# ADR-002 · Qué cambia respecto de DIS-03

**Estado:** Propuesta · 24/12/2026

## Contexto

DIS-03 propuso un monolito modular con tareas en segundo plano. El encargo cita la versión 1.0; la vigente es la 1.2, que no cambió esa decisión. DIS-03 ya preveía (P-4) que Aplicaciones Distribuidas podría exigir un servicio separado.

## Decisión

| Decisión de DIS-03 | Ahora | Por qué |
|---|---|---|
| DA-01 Monolito modular | Cuatro servicios | ADR-001 |
| DA-02 Celery y Redis | RabbitMQ y consumidores en cada servicio | El stack es Java; una sola pieza cubre eventos y trabajo diferido |
| DA-03 Sesiones compartidas | Tokens firmados, sin sesiones en el servidor | Varios servicios deben reconocer al usuario |
| DA-05 Bandeja interna | También comunica servicios | Misma idea, mayor alcance |
| DA-09 WeasyPrint | openhtmltopdf | Biblioteca equivalente en Java |
| DA-10 Páginas del servidor | Cliente Angular | Existe el cascarón validado en el rediseño |
| Una base con seis esquemas | Cuatro bases con los mismos esquemas | ADR-005 |

**Se mantienen** DA-04, DA-06, DA-07, DA-08, DA-11, DA-12 y DA-13, además de la separación por módulos y los RNF.

## Alternativas

- Conservar DIS-03 sin cambios: no cumple con la asignatura.
- Hacer dos versiones, una para cada responsable: duplica el trabajo y está excluido por el encargo.

## Consecuencias

- DIS-03 debe actualizarse a la versión 2.0 al cerrar el proyecto y presentarse al tutor.
- **No consta que el tutor conozca o acepte este cambio.** Conviene informarle antes de programar (PA-03).

## Relación

RNF-016, RNF-018, RNF-022 · todos los conceptos de la matriz de trazabilidad.
