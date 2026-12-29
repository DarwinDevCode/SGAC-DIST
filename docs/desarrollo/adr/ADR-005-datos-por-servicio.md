# ADR-005 · Una base por servicio con copias locales

**Estado:** Propuesta · 24/12/2026 · Los cambios C-1 a C-5 de [B1 · Diseño de datos](../B1_diseno_datos.md) se aprobaron el 25/12/2026; C-6 no. La decisión depende de ADR-001

## Contexto

El modelo normalizado v1.1 tiene 60 tablas y sus reglas se apoyan en claves foráneas y disparadores. Treinta claves cruzarían los límites entre servicios.

## Decisión

Cada servicio tiene su PostgreSQL. Conserva sus tablas sin rediseñarlas y mantiene copias de solo lectura de las tablas ajenas que usa, con el mismo esquema y nombre. Las copias se actualizan por eventos con número de secuencia.

## Alternativas

- **Una base compartida o un esquema por servicio:** conserva todas las claves, pero acopla los servicios por los datos y no cumple con «base propia por servicio».
- **Identificadores sin copia, consultando por REST:** cada pantalla dependería de Acceso, y se perderían las claves foráneas y varias reglas.

## Consecuencias

- Las reglas del modelo siguen funcionando casi sin cambios.
- Un dato copiado puede estar atrasado unos segundos.
- Acceso no guarda copias de otros servicios. La regla que impide cambiar de carrera una asignatura ofertada se conserva con una consulta a Concurso y deja de estar protegida por la base.
- Hace falta una operación que vuelva a publicar todo, para cargas iniciales y restauraciones.
- Restaurar un respaldo deja las cuatro bases en momentos ligeramente distintos; se corrige con esa operación.

## Relación

RN-04, RN-12, RN-13, RNF-003, RNF-015 · base por servicio, consistencia eventual, CAP/PACELC.
