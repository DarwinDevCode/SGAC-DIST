# ADR-001 · Cuatro servicios de grano grueso

**Estado:** Propuesta · 24/12/2026 · Se confirmará con la respuesta del grupo y del docente (PA-01 a PA-03)

## Contexto

El SGAC debe cubrir 56 RF para la práctica laboral y mostrarse como sistema distribuido en la asignatura. Lo construye una persona hasta el 12/02/2027. El dominio tiene un corte claro: el concurso termina al publicar resultados y la ayudantía empieza después (A1, secciones 3 y 4).

## Decisión

Cuatro servicios: **Acceso**, **Concurso**, **Ayudantías** y **Avisos**. Por dentro, cada uno se organiza en módulos con reglas de dependencia comprobadas.

La configuración normativa queda en Concurso, porque publicar, admitir y consolidar la consultan en la misma transacción.

## Alternativas

- **Monolito modular con avisos aparte.** Suma 425 puntos frente a 415 de esta opción y es más simple. No distribuye los datos del concurso, que el plan del PFC pide para E3.
- **Ocho servicios por capacidad.** Muestra más piezas, pero separa postular de evaluar y obliga a coordinar reglas que hoy resuelve una transacción (290 puntos).

## Consecuencias

- Las reglas críticas quedan dentro de un solo servicio; no hacen falta sagas.
- Aumentan las piezas por operar: cuatro aplicaciones, cuatro bases, un intermediario y un *gateway*.
- **Condición de revisión:** si el repositorio nuevo no se usa en la asignatura, o si el docente acepta la primera alternativa, se vuelve a evaluar el monolito modular. La separación por módulos es válida en ambos casos.

## Relación

RNF-014, RNF-018, RNF-020 · servicios por dominio, tolerancia a fallos · reemplaza DA-01.
