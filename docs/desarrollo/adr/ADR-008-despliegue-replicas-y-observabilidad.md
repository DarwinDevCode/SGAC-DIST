# ADR-008 · Docker Compose, réplicas acotadas y trazas

**Estado:** Propuesta · 24/12/2026

## Contexto

El servidor no se conoce (S13) y se desarrolla en un equipo personal. RNF-020 pide que dos instancias atiendan 1,6 veces lo que una. En un solo equipo, las instancias comparten procesador, memoria y disco, por lo que esa mejora no está asegurada.

## Decisión

- Docker Compose para desarrollo, demostración y servidor.
- Dos instancias solo de **Concurso**, donde está el pico de inscripción.
- Una réplica de lectura solo de la **base del concurso**, activable por perfil.
- Registros JSON, trazas y *health checks* en todos; Grafana solo como perfil opcional.

## Alternativas

- **Kubernetes:** orquesta varios servidores que no existen.
- **Replicar todo:** duplica memoria sin una necesidad.
- **Conmutación automática de la base** (Patroni): necesita al menos tres nodos para decidir bien.

## Consecuencias

- Las réplicas en un equipo prueban continuidad, no mayor capacidad. El resultado de RNF-020 se informará tal como salga.
- Promover la réplica es manual y puede perder las últimas transacciones.
- El consumo de memoria se medirá en el primer incremento.

## Relación

RNF-013 a RNF-016, RNF-020, RNF-025 · replicación, balanceo, observabilidad · DA-11.
