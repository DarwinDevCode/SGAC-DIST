# ADR-011 · Relación con el proyecto fin de curso

**Estado:** Propuesta · 24/12/2026, actualizada el 25/12/2026 · Depende de otras personas (PA-01 a PA-03)

## Contexto

El PFC de Aplicaciones Distribuidas ya es el SGAC, es grupal (tres personas) y entrega E2 esta semana. La práctica laboral es individual y se rige por la ERS.

## Decisión propuesta

1. Construir el SGAC en un repositorio nuevo, `sgac`, desde cero.
2. Tratar `AD_TA-PFC-E1` igual que SGAC-FINAL: **solo consulta**.
3. No intervenir en la entrega E2, que sigue a cargo del grupo.
4. Ofrecer el nuevo sistema al grupo desde E3, si el grupo y el docente están de acuerdo.

### Uso permitido de `AD_TA-PFC-E1`

| Permitido | No permitido |
|---|---|
| Consultar el plan de entregas | Modificar el repositorio: archivos, ramas, *issues* o configuración |
| Identificar los conceptos que espera la asignatura | Copiar o adaptar su código, que es de autoría grupal |
| Seguir el formato del sobre de eventos | Tocar la entrega E2 |

La tabla siguiente solo relaciona conceptos. No indica que se traslade código.

| Servicio del PFC | En el nuevo sistema |
|---|---|
| Postulaciones y Evaluación | Concurso |
| Seguimiento | Ayudantías |
| Notificaciones | Avisos |
| Keycloak | Acceso (ADR-004) |
| Elegibilidad con SGA simulado | No se traslada (RES-01) |

## Alternativas

- **Continuar el PFC como sistema de la práctica:** hereda el SGA simulado y requisitos distintos de la ERS, y mezcla la autoría de tres personas con un trabajo individual.
- **Dos sistemas separados:** duplica el esfuerzo y contradice el encargo.

## Consecuencias

- El sobre de eventos se mantiene compatible con el del PFC.
- Todo el código del repositorio nuevo se escribe en él. La autoría queda separada de la del grupo.
- Si el repositorio nuevo no se usa en la asignatura, el PFC sigue su camino y **se vuelve a evaluar la alternativa A** (ADR-001).
- Si el grupo lo adopta, habrá que acordar antes cómo participa cada persona.

## Relación

Todos los conceptos de la matriz de trazabilidad · decisiones D6 y D11 de la ERS.
