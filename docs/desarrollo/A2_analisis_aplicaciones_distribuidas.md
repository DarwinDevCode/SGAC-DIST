# A2 · Análisis de los trabajos de Aplicaciones Distribuidas

**Fecha:** 24/12/2026 · **Cuenta revisada:** DarwinDevCode

## 0. Hallazgo principal

El proyecto fin de curso (**PFC**) de la asignatura **ya es el SGAC**. Está en `AD_TA-PFC-E1`, lo desarrolla un grupo de tres personas y tiene arquitectura, decisiones aceptadas y una prueba de concepto en marcha. Eso cambia el punto de partida del encargo:

- Las exigencias de la asignatura no hay que adivinarlas del todo: el plan del PFC fija cuatro entregas.
- El PFC y la práctica laboral describen el mismo sistema con **requisitos distintos** (sección 6).
- «No construir dos soluciones» depende también de las otras dos personas del grupo y del docente (preguntas PA-01 a PA-03).

## 1. Inventario y criterio de selección

**Cómo se accedió.** `gh` no está instalado. Se usó la API pública de GitHub para los repositorios públicos y la sesión abierta en el navegador integrado para ver los privados y los de otras personas. No se modificó nada. Los clones están en `Practicas/referencias/ad/`, fuera de cualquier repositorio.

**Criterio.** Repositorios propios **creados** desde el 26/10/2026. Son 13, por debajo del límite de 15.

| Repositorio | Creado | Lenguaje | Clasificación | Analizado |
|---|---|---|---|---|
| SGAC_DIST | 09/11/2026 | – | Solo un README | Sí, sin contenido |
| REPO-TA-IND-01 | 13/11/2026 | TeX | Trabajo individual: Redis Cluster | Sí |
| **AD_TA-PFC-E1** | 20/11/2026 | Java | **Proyecto fin de curso (SGAC)** | Sí |
| Proyecto_claude | 21/11/2026 | – | Otro: producción de video | Descartado, no es de la asignatura |
| Repositorio privado propio | Desde el 26/10 | – | Vacío | No se clonó |
| EV---Unidad-I | 23/11/2026 | – | Vacío | Sin contenido |
| AP-U1-Sanchez-Darwin | 23/11/2026 | Python | Práctica: sockets, relojes lógicos | Sí |
| AD_FORM-IC-01 | 28/11/2026 | TeX | Estudio de caso: Khan Academy | Sí |
| GA-PRACTICA-BI | 01/12/2026 | – | Vacío, de otra asignatura | Descartado |
| GA-EXP-02--FORM | 04/12/2026 | TeX | Evaluación entre pares de exposiciones | Sí |
| AD-GA-TL-04 | 05/12/2026 | YAML, TeX | Taller: contrato OpenAPI | Sí |
| GA-SUM-03-PE-U2 | 09/12/2026 | – | Vacío | Sin contenido |
| EVALUACION-FRECUENTE | 21/12/2026 | TeX, YAML | Evaluación: caso AguaClara | Sí |

**Listados aparte, sin analizar:**

- *Forks* y organizaciones: ninguno.
- Como colaborador, creados desde el 26/10: nueve repositorios de tres compañeros. No se identifican aquí.
- Creados antes, con actividad posterior: `SGAC-FINAL` (se analiza en A3) y `UrbanFlet-TaxiFlow`.

> Antes de saber que pertenecían a otra persona, se leyó el inicio del README de las copias locales de dos de ellos. No se siguió ni se usó su contenido, salvo lo que el propio PFC cita de ellos.

## 2. Fichas

### AD_TA-PFC-E1 · Proyecto fin de curso

- **Problema:** el SGAC, con 12 RF y 12 RNF propios.
- **Conceptos:** microservicios por capacidad, base por servicio, *gateway*, identidad con OIDC, mensajería, *outbox*, consumidor idempotente, cola de descartes, *circuit breaker*, CAP/PACELC.
- **Tecnologías:** Java 21, Spring Boot 3.5.9, Spring Cloud 2025.0.3, Keycloak 26.8.2, RabbitMQ 4.2.2, PostgreSQL 17.7, Docker Compose. En E1, Python con FastAPI.
- **Ejecución:** `docker-compose.yml` (infraestructura) y `compose.poc.yml` (servicios), con un archivo `.env`.
- **Estado:** funcionan el *gateway*, Keycloak, Postulaciones, Notificaciones y RabbitMQ (ocho contenedores según `docs/verificacion-e2.md`). Elegibilidad solo existe en la versión de E1; Evaluación y Seguimiento no se han implementado. ADR-005 está «Propuesto» y ADR-004, «En revisión» en la rama `integracion/E2-revision`.
- **Rama `feat/GA-PE-U2-evaluaciones`:** práctica de la unidad 2 para otro PFC (BCCP), con un servicio en contenedores y tres experimentos medidos:
  - La imagen multietapa ocupa un 59 % menos que la de una etapa.
  - Tras terminar el proceso, el servicio se recupera en unos 5 s.
  - **Tres réplicas en un solo equipo rindieron un 32 % menos que una.**

### AP-U1-Sanchez-Darwin · TurnoJusto

- **Problema:** turnos de atención con un coordinador y tres ventanillas.
- **Conceptos:** *sockets* TCP, token, exclusión mutua, latidos, relojes de Lamport, orden total.
- **Ejecución:** Python 3.11 o superior, sin dependencias; `pruebas/escenarios.py`. Completo.

### REPO-TA-IND-01 · Redis Cluster

- **Conceptos:** particionado, replicación, conmutación por error, CAP/PACELC.
- **Ejecución:** seis contenedores de Redis. El experimento E1 midió unos 7 s hasta promover la réplica. Completo.

### AD-GA-TL-04 · Contrato de Postulaciones

- **Conceptos:** diseño REST con el contrato primero. OpenAPI 3.0.3 con siete operaciones, paginación y errores RFC 9457, más una colección de Postman. Completo.

### EVALUACION-FRECUENTE · AguaClara

- **Problema:** arquitectura de una empresa de agua con tres servidores y tres desarrolladores.
- **Conceptos:** comparación de monolito modular, SOA y microservicios síncronos y asíncronos; servicios de grano grueso, *outbox*, *bulkhead*, zonas de fallo.
- **Entregado:** documento y archivos Compose de cada servidor. Es un diseño, no un sistema ejecutable.
- **Relevancia:** defiende **pocos servicios de grano grueso** cuando el equipo es pequeño y descarta Kubernetes, Kafka y ESB.

### AD_FORM-IC-01 y GA-EXP-02--FORM

- El primero estudia la migración de Khan Academy de un monolito a servicios.
- El segundo evalúa exposiciones sobre SOAP/REST, gRPC, *sockets* y WebSocket, y computación en la nube. No contiene código.

## 3. Catálogo de conceptos trabajados

«Implementado» indica código que funciona; «analizado», solo documento. Las rutas sin otro repositorio son de `AD_TA-PFC-E1`.

| Grupo | Concepto | Nivel | Evidencia |
|---|---|---|---|
| Arquitectura | Monolito modular, SOA, microservicios | Analizado | `docs/adr/ADR-001-…md`; `EVALUACION-FRECUENTE/sections/inciso-a.tex` |
| | Servicios por capacidad | Implementado en parte | `docs/adr/ADR-003-…md`; `src/postulaciones`, `src/notificaciones` |
| | Base de datos por servicio | Implementado | `docker-compose.yml` |
| Comunicación síncrona | REST y OpenAPI | Implementado | `src/postulaciones/…/PostulacionesApi.java`; `AD-GA-TL-04/docs/api/openapi.yaml` |
| | *Sockets* TCP | Implementado | `AP-U1-Sanchez-Darwin/src/protocolo.py` |
| | gRPC | Analizado | `docs/adr/ADR-002-…md`; `GA-EXP-02--FORM/informe` |
| | WebSocket | Analizado | `GA-EXP-02--FORM/informe` |
| Comunicación asíncrona | RabbitMQ con *topic exchange* | Implementado | `src/notificaciones/…/Mensajeria.java` |
| Entrada | *Gateway*: rutas, JWT, límite de solicitudes | Implementado | `gateway/src/main/resources/application.yml`; `LimiteSolicitudes.java` |
| Tolerancia a fallos | *Circuit breaker*, tiempos de espera, reintento de GET | Implementado | `gateway/…/Resiliencia.java` |
| | Latidos y detección de caídas | Implementado | `AP-U1-Sanchez-Darwin/src/coordinador.py` |
| | Reinicio automático y *health checks* | Implementado y medido | `compose.poc.yml`; rama de la práctica PE-U2 |
| | *Bulkhead* | Analizado | `EVALUACION-FRECUENTE/sections/inciso-c.tex` |
| Consistencia | *Outbox* | Implementado | `src/postulaciones/…/PublicadorOutbox.java` |
| | Consumidor idempotente y cola de descartes | Implementado | `src/notificaciones/…/Avisos.java`, `Mensajeria.java` |
| | CAP y PACELC | Analizado | `docs/secciones/10-…tex`, `26-…tex`; `REPO-TA-IND-01/informe` |
| | Relojes de Lamport y orden total | Implementado | `AP-U1-Sanchez-Darwin/src/reloj_lamport.py`, `orden_total.py` |
| Replicación | Datos replicados con conmutación | Implementado con Redis | `REPO-TA-IND-01/experimento/02-e1-failover.md` |
| | Réplicas de un servicio con balanceo | Implementado y medido | Rama PE-U2 (Nginx, 1 y 3 réplicas) |
| Contenedores | Imagen multietapa, redes aisladas, Compose | Implementado | `src/*/Dockerfile`; `docker-compose.yml` |
| Seguridad | OIDC con Keycloak, JWT y JWKS | Implementado | `infra/keycloak/realm-sgac.json`; `Seguridad.java` |
| | Credenciales de cliente entre servicios | Diseñado | `docs/adr/ADR-006-…md` |
| Operación | Panel de contenedores (Portainer) | Usado | Rama PE-U2 |

**No aparecen implementados en los repositorios:** registro de servicios (Eureka, Consul), configuración centralizada, sagas, trazas distribuidas, métricas ni orquestación con Kubernetes. La caché distribuida solo aparece como objeto de estudio.

## 4. Matriz de pertinencia

El costo es relativo al resto del proyecto. «Pertinente» exige una necesidad concreta de la ERS.

| Concepto | ¿Clase? | ¿Pertinente para el SGAC? | Recomendación | Costo |
|---|---|---|---|---|
| Servicios por dominio | Sí | Selección y ayudantías tienen datos, usuarios y ritmo distintos | **Implementar**, de grano grueso | Alto |
| Base por servicio | Sí | Aísla permisos y fallos; la asignatura la exige | **Implementar** | Alto |
| REST con OpenAPI | Sí | El cliente Angular necesita una API | **Implementar** | Bajo |
| Mensajería con RabbitMQ | Sí | Avisos (RF-018), trabajo en segundo plano (RNF-022), extensión por eventos (RNF-018) | **Implementar** | Medio |
| *Outbox*, idempotencia y cola de descartes | Sí | Ningún aviso se pierde ni se duplica (DA-05) | **Implementar** | Medio |
| *Gateway* | Sí | Entrada única, validación del token y límites | **Implementar** | Medio |
| *Circuit breaker* y tiempos de espera | Sí | Un componente secundario caído no detiene la postulación (RNF-014) | **Implementar** en el *gateway* y en las dos llamadas entre servicios | Bajo |
| JWT con claves públicas | Sí | Cada servicio autoriza sin consultar a otro (RNF-001) | **Implementar** | Medio |
| Servidor de identidad (Keycloak) | Sí | Posible, pero duplica las cuentas y no resuelve ámbitos ni roles contextuales | **No implementar** (ADR-004) | – |
| Contenedores y Compose | Sí | RNF-016 y arranque con un comando | **Implementar** | Bajo |
| *Health checks* y reinicio | Sí | RNF-014, RNF-025 | **Implementar** | Bajo |
| Réplicas y balanceo | Sí | RNF-020, y continuidad si cae una instancia | **Implementar de forma acotada**: solo el servicio del concurso | Bajo |
| Réplica de la base de datos | Sí, con Redis | Conservar las postulaciones si falla la base; consultas de solo lectura | **Implementar de forma acotada**: solo la base del concurso | Medio |
| Procesamiento distribuido | En el plan de E3 | Actas y certificados en lote, repartidos entre instancias (RNF-022) | **Implementar de forma acotada** | Bajo |
| CAP y PACELC | Sí | Justifica qué dato es consistente y cuál puede retrasarse | **Implementar** como criterio de diseño | Bajo |
| Orden lógico de eventos | Sí, con Lamport | Que un evento atrasado no pise a uno nuevo | **Implementar de forma acotada**: número creciente por emisor | Bajo |
| Trazas y registros correlacionados | No | RNF-025; seguir una operación entre servicios | **Implementar de forma acotada** | Medio |
| Credenciales entre servicios | Diseñado | No hay llamadas entre servicios sin un usuario detrás | **No implementar** | – |
| gRPC y *sockets* | Sí | Casi no hay llamadas entre servicios | **No implementar** | – |
| WebSocket | Analizado | Ningún RF pide tiempo real | **No implementar** | – |
| Caché distribuida (Redis) | Como estudio | El volumen es pequeño y las reglas en uso son inmutables; basta la memoria de cada instancia | **No implementar** | – |
| Relojes de Lamport y orden total | Sí | Ninguna regla exige ordenar hechos de distintos servicios | **No implementar** | – |
| Sagas | No | Ningún caso de uso escribe en dos servicios a la vez | **No implementar** | – |
| Registro de servicios, configuración centralizada, Kubernetes | No | Un servidor y pocas instancias; basta el DNS de Docker | **No implementar** | – |

## 5. Qué espera el docente

### 5.1 Lo que consta en el PFC

El **enunciado y la rúbrica no están** en los repositorios ni en el equipo. El plan del PFC (`docs/secciones/13-plan-proyecto.tex`) resume las entregas así:

| Entrega | Fechas | Contenido |
|---|---|---|
| E1 | 23 al 29/11/2026 | Problema, requisitos, arquitectura inicial y esqueleto |
| E2 | **21 al 27/12/2026** | Servicios con API documentadas, contenedores por servicio e intermediario de mensajes |
| E3 | 18 al 24/01/2027 | Base propia por servicio, replicación y procesamiento distribuido de los datos del concurso |
| E4 | 15 al 21/02/2027 | Sistema final con aplicación web, pruebas de RNF, evaluación de calidad y defensa |

### 5.2 Inferencias

Lo siguiente **se infiere** de los trabajos; el enunciado prevalece:

- Se valoran las decisiones registradas como ADR, con alternativas y referencias.
- Se espera evidencia medida (datos crudos, repeticiones, amenazas a la validez), no solo capturas.
- Docker Compose y OpenAPI se repiten en casi todo lo práctico.
- El análisis CAP/PACELC aparece en trabajos individuales y grupales.
- El caso AguaClara premia elegir según las restricciones, no usar más tecnologías.

## 6. Diferencias entre el PFC y la ERS

| Tema | PFC | ERS v1.2 | Efecto |
|---|---|---|---|
| SGA | Servicio Elegibilidad con un SGA simulado | Sin ninguna integración (RES-01) | **No se traslada.** La verificación es manual (RF-016) |
| Convocatoria | Una asignatura | Varias, con cupos | Prevalece la ERS |
| Roles | Seis; sin gestor normativo | Seis base, dos contextuales | Prevalece la ERS |
| Horas semanales | Tope de 20 | Horas asignadas en la designación | Prevalece la ERS |
| Identificadores | UUID | Enteros del modelo v1.1 | Se respeta el modelo |
| Plataforma | Spring Boot 3.5, PostgreSQL 17 | – | La 3.5 no tiene soporte abierto desde el 30/06/2026 (ADR-010) |
| Cliente móvil | Diseñado con Ionic, sin construir | Web adaptable desde 360 px (RNF-010) | No se incluye; pregunta PA-01 |

La ERS ya relacionó los 12 RF de la asignatura con los suyos y dejó RNF-04, RNF-10 y RNF-11 del PFC en la documentación de la materia (D6 y D11).
