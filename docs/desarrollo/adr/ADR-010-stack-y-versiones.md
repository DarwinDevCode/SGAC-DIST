# ADR-010 · Stack y versiones

**Estado:** Propuesta · 24/12/2026

## Contexto

La preferencia es Java con Spring Boot, Angular y PostgreSQL. SGAC-FINAL usa Spring Boot 4.0.2, cuyo soporte abierto termina el 31/12/2026. El PFC usa 3.5.9, cuya línea quedó sin soporte abierto el 30/06/2026.

## Decisión

Java 21, **Spring Boot 4.1** con Spring Cloud 2025.1, PostgreSQL 18, RabbitMQ 4.4 y **Angular 21**. El detalle está en la sección 9 de [B1](../B1_arquitectura.md).

## Alternativas

- **Spring Boot 4.2:** soporte hasta finales de 2027, pero se publicó el 30/11/2026. Se evaluará el cambio al cierre.
- **Spring Boot 3.5:** igualaría al PFC con una línea sin correcciones abiertas.
- **Angular 22:** obligaría a migrar el cascarón sin beneficio inmediato.
- **Python o Node.js:** se perdería la experiencia y el código de referencia.

## Consecuencias

- Las librerías externas deben ser compatibles con Spring Boot 4; se comprobará en el primer incremento.
- Spring Boot 4.1 tiene soporte abierto hasta julio de 2027 y Angular 21, hasta junio de 2027. La Facultad deberá planificar la actualización.

## Relación

RNF-016, RNF-017 · DA-12 y pendiente P-1 de DIS-03.
