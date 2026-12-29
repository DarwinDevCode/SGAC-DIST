# ADR-006 · Spring Cloud Gateway y corte de fallas

**Estado:** Propuesta · 24/12/2026

## Contexto

El cliente no debe conocer cuatro direcciones ni quedar esperando a un servicio caído. El ingreso necesita protección contra intentos repetidos.

## Decisión

Spring Cloud Gateway como única entrada a la API, detrás de Nginx. Valida el token, limita solicitudes, reparte entre las instancias de Concurso y aplica tiempos de espera y *circuit breaker*. Solo reintenta los GET.

Los límites se guardan en memoria, porque hay un solo *gateway*. La autorización de negocio **no** se hace aquí.

## Alternativas

- **Solo Nginx:** suficiente para enrutar, pero sin validar tokens ni limitar por usuario de forma sencilla.
- **Kong o Traefik:** otra herramienta por aprender para lo mismo.
- **Sin *gateway*:** expone cada servicio y repite la configuración.

## Consecuencias

- El tiempo de espera también debe cubrir la resolución de nombres de un contenedor detenido. Se medirá en el incremento 1.
- Es un punto único de fallo, aceptado mientras haya un solo servidor.

## Relación

RF-001, RNF-005, RNF-014 · *gateway*, balanceo, *circuit breaker*.
