# B1 · Arquitectura propuesta

**Fecha:** 24/12/2026, actualizado el 28/12/2026 · **Estado:** propuesta. La alternativa B se confirmará cuando respondan el grupo y el docente (PA-01 a PA-03)
**Documentos relacionados:** [diseño de datos](B1_diseno_datos.md) · [trazabilidad](B1_matriz_trazabilidad.md) · [decisiones (ADR)](adr/README.md) · [plan](B2_estrategia_desarrollo.md) · [preguntas abiertas](B2_preguntas_abiertas.md)

## 1. Alternativas

| | A · Monolito modular con un servicio de avisos | B · Cuatro servicios de grano grueso | C · Servicios por capacidad |
|---|---|---|---|
| Descripción | Una aplicación con los diez módulos y una base; los avisos van aparte, por mensajería | Acceso, Concurso, Ayudantías y Avisos, con base propia, *gateway* y RabbitMQ | La división del PFC completada para la ERS: identidad, catálogos, normativa, postulaciones, evaluación, seguimiento, notificaciones y documentos |
| Origen | DIS-03 y su pendiente P-4 | Análisis A1, sección 3 | ADR-003 del PFC |
| Bases de datos | 2 | 4 | 8 |

### Matriz de decisión

Puntuación de 1 a 5. La cobertura, la demostración distribuida, la consistencia y la complejidad pesan más porque de ellas depende cumplir con los dos responsables a tiempo.

| Criterio | Peso | A | B | C | Razón de las diferencias |
|---|---:|---:|---:|---:|---|
| Cobertura de requisitos | 15 | 5 | 5 | 3 | C consume en infraestructura el tiempo de los RF |
| Demostración distribuida | 20 | 2 | 4 | 5 | En A solo los avisos están distribuidos |
| Coherencia con el dominio | 10 | 4 | 5 | 3 | C separa postular de evaluar, que comparten invariantes |
| Consistencia de los datos | 15 | 5 | 4 | 2 | C obliga a coordinar admisión y calificación entre servicios |
| Seguridad | 10 | 5 | 4 | 3 | Más puntos donde autorizar |
| Complejidad | 15 | 5 | 3 | 1 | Piezas, pruebas y despliegues |
| Recursos | 5 | 5 | 4 | 2 | Memoria de cada JVM y cada base |
| Continuidad | 5 | 5 | 4 | 2 | Cambio respecto de lo conocido |
| Evolución | 5 | 4 | 5 | 4 | Correo y variante de investigación |
| **Total sobre 500** | **100** | **425** | **415** | **290** | |

**La suma favorece por poco a A, y hay que decirlo.** Para el tutor laboral, A es la solución más simple y sería la recomendada si fuera el único responsable.

Se elige **B** porque A no alcanza el mínimo del segundo responsable. El plan del PFC pide para E3 «base de datos propia por servicio, replicación y procesamiento distribuido **de los datos del concurso**», y en A esos datos siguen en un solo componente. B lo cumple con los límites que el dominio ya tiene y sin separar nada que necesite una transacción común.

**La elección todavía no es definitiva:**

- Se confirmará con la respuesta del grupo y del docente (PA-01 a PA-03).
- Si el repositorio nuevo no se usara en la asignatura, **se volverá a evaluar la alternativa A**. Sin ese segundo responsable, la demostración distribuida pierde el peso que hoy inclina la decisión.
- Lo mismo ocurriría si el docente aceptara A.

El incremento 1 no empieza antes, porque la elección define su base.

## 2. Arquitectura elegida

### 2.1 Contexto

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart LR
  P["Personas<br/>Estudiante, ayudante, docente, comisión,<br/>coordinador, decano, gestor, administrador"]
  S["SGAC"]
  M["Servicio de correo<br/>(solo si se autoriza, S10)"]
  P -->|HTTPS| S
  S -.->|SMTP, desactivado| M
```

No hay conexión con el SGA (RES-01).

### 2.2 Contenedores

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart TB
  N["Navegador<br/>Angular"] --> W["Web<br/>Nginx: TLS y archivos estáticos"] --> G["Gateway<br/>Spring Cloud Gateway"]
  G --> A["Acceso"] --> DA[("BD acceso")]
  G --> C["Concurso<br/>(2 instancias)"] --> DC[("BD concurso")]
  G --> Y["Ayudantías"] --> DY[("BD ayudantías")]
  G --> V["Avisos"] --> DV[("BD avisos")]
```

Los cuatro servicios se comunican entre sí mediante eventos:

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart LR
  A["Acceso"] -.-> Q["RabbitMQ<br/>sgac.eventos"]
  C["Concurso"] -.-> Q
  Y["Ayudantías"] -.-> Q
  Q -.-> C2["Concurso"]
  Q -.-> Y2["Ayudantías"]
  Q -.-> V["Avisos"]
```

Acceso solo publica, Avisos solo consume, y Concurso y Ayudantías hacen ambas cosas. No aparecen las dos llamadas síncronas de la sección 3, los volúmenes de archivos de Concurso y Ayudantías ni la réplica de la BD del concurso.

### 2.3 Responsabilidades

| Componente | Responsabilidad | RF | Datos que posee |
|---|---|---|---|
| **Web** | Sirve el cliente, termina TLS y reenvía `/api` al *gateway* | – | Ninguno |
| **Gateway** | Entrada única a la API. Valida el token, limita solicitudes, enruta, reparte entre instancias y corta llamadas a servicios caídos | RF-001 en parte | Ninguno |
| **Acceso** | Cuentas, sesiones, roles con ámbito y catálogos académicos. Único que emite tokens | 001 a 008, 053 | Esquemas `seguridad` y `academico` |
| **Concurso** | Normativa, convocatoria, postulación y selección hasta publicar | 009 a 017, 020 a 026, 041, 050 a 052, 054 a 061 | `normativa` y `seleccion` |
| **Ayudantías** | Desde la designación hasta el certificado | 027 a 040, 062, 063 | `ayudantia` |
| **Avisos** | Bandeja interna, correo activable y alertas técnicas | 018, 019 | `aviso` |

RF-042 (historial) lo componen Concurso y Ayudantías, y la pantalla une ambas partes. RF-053 involucra a Avisos solo si se autoriza el correo.

### 2.4 Componentes internos

Los cuatro servicios comparten la misma estructura. Dentro de Concurso, los módulos conservan las reglas de dependencia de DIS-03:

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart LR
  API["API REST"] --> SEL["Selección"]
  SEL --> POS["Postulación"] --> CON["Convocatoria"] --> NOR["Normativa y<br/>motor de cálculo"]
  SEL --> SOP["Soporte: auditoría, bandeja<br/>de salida, archivos, PDF"]
```

| Servicio | Módulos |
|---|---|
| Acceso | sesión, cuentas, catálogos |
| Concurso | normativa, convocatoria, postulación, selección |
| Ayudantías | designación, seguimiento, cierre |
| Avisos | bandeja, correo, vigilancia |

Una biblioteca común contiene solo piezas técnicas: sobre de eventos, bandejas de salida y entrada, errores, seguridad, archivos y PDF. **No contiene entidades ni reglas de negocio.** Las reglas entre módulos se comprueban con ArchUnit.

### 2.5 Despliegue

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart TB
  subgraph H["Un equipo con Docker Compose"]
    subgraph e["Red entrada"]
      W["web :443"]
      G["gateway"]
    end
    subgraph s["Red servicios"]
      A["acceso"]
      C["concurso<br/>(2 instancias)"]
      Y["ayudantias"]
      V["avisos"]
      Q["rabbitmq"]
    end
    subgraph d["Una red interna por base"]
      DA[("bd-acceso")]
      DC[("bd-concurso")]
      DR[("bd-concurso-replica")]
      DY[("bd-ayudantias")]
      DV[("bd-avisos")]
    end
  end
  W --> G --> s
  A --> DA
  C --> DC
  C -.->|consultas| DR
  DC -.->|replicación| DR
  Y --> DY
  V --> DV
```

Solo `web` publica un puerto. Cada base tiene su red, su usuario y su contraseña. En el servidor de la Facultad el despliegue es el mismo con otras variables.

## 3. Comunicación síncrona

La API pública usa el prefijo `/api/v1`, recursos en plural, paginación `page` y `size`, y errores `application/problem+json` (RFC 9457), como el contrato del taller AD-GA-TL-04. Cada servicio publica su OpenAPI.

| Servicio | Recursos principales |
|---|---|
| Acceso | `sesion`, `cuentas`, `periodos`, `unidades`, `carreras`, `asignaturas`, `responsables` |
| Concurso | `versiones-normativas`, `dias-no-laborables`, `convocatorias`, `postulaciones`, `comisiones`, `concursos` |
| Ayudantías | `ayudantias`, `actividades`, `informes`, `certificados` |
| Avisos | `avisos` |

**Entre servicios hay dos llamadas síncronas:**

| Llamada | Cuándo | Si no hay respuesta |
|---|---|---|
| Concurso o Ayudantías → Acceso | Reciben a una persona cuyo dato aún no llegó por eventos (una cuenta creada hace segundos) | Se rechaza esa operación; las demás siguen con las copias locales |
| Acceso → Concurso | El administrador cambia la **carrera** de una asignatura y hay que saber si tiene ofertas (RF-007) | Se rechaza el cambio y se pide intentarlo más tarde ([diseño de datos](B1_diseno_datos.md), sección 5) |

Ambas usan rutas `/interno/**`, que no se exponen en el *gateway*, el token del usuario, 2 s de espera y *circuit breaker*. No se encadenan: quien responde solo consulta su propia base.

## 4. Comunicación asíncrona

RabbitMQ con un *topic exchange* `sgac.eventos`. Cada consumidor tiene su cola duradera, tres reintentos con espera creciente y una cola de descartes.

**Sobre del evento**, compatible con el formato del PFC: `idEvento` (UUID), `tipo`, `version`, `fechaHora`, `productor`, `secuencia`, `datos` y la cabecera `traceparent`.

| Evento | Publica | Consume | Para qué |
|---|---|---|---|
| `cuenta.actualizada` | Acceso | Concurso, Ayudantías, Avisos | Nombre, correo, estado y roles con ámbito |
| `catalogo.actualizado` | Acceso | Concurso, Ayudantías | Período, unidad, carrera, asignatura y docente responsable |
| `oferta.carrera-anterior` | Concurso | Avisos | RF-007. Aviso a los administradores: una asignatura con ofertas cambió de carrera |
| `convocatoria.modificada` | Concurso | Avisos | RF-058 |
| `postulacion.estado-cambiado` | Concurso | Avisos | RF-018 |
| `documento.observado` | Concurso | Avisos | RF-018 |
| `oposicion.citada` | Concurso | Avisos | RF-018, RF-022 |
| `resultados.publicados` | Concurso | Avisos, **Ayudantías** | RF-026. Lleva ofertas, cupos, orden de mérito y condiciones de la versión normativa |
| `resultado.corregido` | Concurso | Avisos, Ayudantías | RF-061 |
| `plantilla.actualizada` | Concurso | Ayudantías | RNF-027 |
| `informe.revisado` | Ayudantías | Avisos | RF-018, RF-033 |
| `incumplimiento.registrado` | Ayudantías | Avisos | RF-034 |
| `ayudantia.terminada` | Ayudantías | Concurso, Avisos | RN-05, RN-16 |

El emisor incluye los destinatarios. Avisos no conoce el proceso ni consulta otras bases.

**Trabajo en segundo plano (RNF-022).** Los PDF en lote usan una cola de trabajo por servicio (`concurso.documentos`, `ayudantias.documentos`). Las instancias disponibles se reparten los mensajes; agregar una instancia agrega capacidad sin cambiar código.

### Flujo de publicación y designación

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
sequenceDiagram
  actor CO as Coordinador
  participant C as Concurso
  participant Q as RabbitMQ
  participant V as Avisos
  participant Y as Ayudantías
  CO->>C: Publicar con la resolución
  C->>C: Una transacción: estado, auditoría y evento
  C-->>CO: Publicado
  C-)Q: resultados.publicados
  Q-)V: Copia para avisos
  V->>V: Un aviso por postulante
  Q-)Y: Copia para ayudantías
  Y->>Y: Guarda ganadores, orden y condiciones
  CO->>Y: Designar al ganador
  Y->>Y: Comprueba cupo, horas y una activa por período
  Y-->>CO: Ayudantía activa
```

## 5. Consistencia

**Principio:** toda regla que no admite excepciones se comprueba en una sola base y una sola transacción. Ningún caso de uso escribe en dos servicios, por lo que no hacen falta sagas. La única regla que depende de datos de otro servicio es la del cambio de carrera de una asignatura, que se consulta a Concurso (sección 3).

| Regla | Servicio | Garantía |
|---|---|---|
| Una postulación por convocatoria (RN-04) | Concurso | Restricción de la base |
| Admitir solo con requisitos y aval | Concurso | Misma transacción |
| Resultados solo con resolución (RN-12) | Concurso | Misma transacción |
| Designar solo a ganadores publicados | Ayudantías | Copia local del resultado; sin ella no se puede designar |
| Una ayudantía activa por período (RN-13) y cupos | Ayudantías | Bloqueo y comprobación en la base |
| Certificado con informe favorable y autorización (RN-20) | Ayudantías | Misma transacción |

**Dónde se acepta un retraso** (normalmente segundos; más si RabbitMQ o un servicio están caídos):

| Dato retrasado | Efecto | Cómo se controla |
|---|---|---|
| Avisos | Llegan después | Aceptado por RNF-022 |
| Nombre o ámbito cambiado | Se ve el valor anterior | Se corrige al llegar el evento |
| Resultado recién publicado | El coordinador aún no puede designar | La pantalla lo indica; no se permite avanzar sin el dato |
| Carrera recién cambiada de una asignatura | Concurso podría ofertarla todavía con la carrera anterior | Al recibir el cambio, Concurso avisa a los administradores, sin deshacer nada ([diseño de datos](B1_diseno_datos.md), sección 5) |
| Pérdida de una ayudantía (RN-05) | El estudiante podría postular en ese intervalo | Se vuelve a comprobar al admitir, que ocurre después |

**Garantías de entrega.** El evento se guarda en la transacción del cambio y se publica después, en lotes y con confirmación del intermediario. Puede llegar repetido, así que cada consumidor registra lo que ya procesó. La `secuencia` del emisor evita que un cambio antiguo reemplace a uno nuevo.

**CAP y PACELC por servicio:**

| Servicio | Ante una partición | En operación normal |
|---|---|---|
| Acceso, Concurso, Ayudantías (datos propios) | Consistencia: sin su base, rechazan la escritura | Consistencia antes que latencia |
| Copias locales de otros servicios | Disponibilidad: siguen con el último dato | Latencia antes que consistencia |
| Avisos | Disponibilidad: el proceso continúa y el aviso espera | Latencia |
| Réplica de la BD del concurso | Disponibilidad para consultas | Latencia; puede ir levemente atrasada |

## 6. Seguridad

- **Autenticación.** Acceso comprueba la contraseña (Argon2), bloquea temporalmente tras varios fallos y responde siempre el mismo mensaje. Emite un token de 15 minutos firmado con clave privada y una renovación en *cookie* `HttpOnly`. El token vive en la memoria del navegador, no en `localStorage`.
- **Rol activo.** El token lleva **un** rol base con su ámbito. Cambiar de rol pide otro token sin volver a ingresar.
- **Roles contextuales.** No viajan en el token. Concurso comprueba si la persona integra **esa** comisión y Ayudantías si es ayudante de **esa** ayudantía. Desaparecen con el registro que los origina, sin sincronizar nada.
- **Propagación.** El *gateway* reenvía el token y cada servicio lo valida con la clave pública. Ningún servicio confía en otro solo por estar en la red.
- **Ámbito.** Toda consulta filtra por carrera, unidad o registro propio (RNF-019). Un registro ajeno responde 404.
- **Auditoría.** Los disparadores del modelo escriben el valor anterior y el nuevo en la misma transacción. El usuario se pasa como variable limitada a la transacción.
- **Documentos personales.** Se guardan en un volumen propio con nombre generado, sin servicios externos. Se comprueban tipo real, tamaño y huella, y solo se descargan a través del servicio que conoce el permiso.
- **Secretos.** Solo en variables de entorno o archivos montados. Cada servicio recibe los suyos y no arranca si falta alguno.

## 7. Manejo de fallos

| Falla | Qué deja de funcionar | Qué sigue |
|---|---|---|
| Avisos | La bandeja | Todo el proceso; los avisos esperan en la cola |
| RabbitMQ | El envío de eventos | Todas las operaciones con datos ya recibidos; los eventos esperan en la bandeja de salida |
| Acceso | Ingresos y renovaciones | Las sesiones abiertas, hasta que venza su token |
| Ayudantías | Designación y seguimiento | La convocatoria y la postulación |
| Una instancia de Concurso | Nada, salvo solicitudes en curso | La otra instancia atiende |
| Concurso (las dos instancias) | Convocatoria, postulación y selección. En Acceso, solo el cambio de carrera de una asignatura, que se rechaza | Ingreso, cuentas, los demás cambios de catálogos, y las ayudantías ya designadas o con resultados recibidos |
| BD del concurso | Las escrituras del concurso y el cambio de carrera de una asignatura | Consultas desde la réplica; se promueve con un procedimiento manual |
| *Gateway* o servidor | Todo | Reinicio automático; es un punto único de fallo aceptado con un solo equipo |

El *gateway* espera 3 s como máximo (30 s en las cargas de archivos), reintenta solo los GET y abre el circuito tras fallas repetidas. Las escrituras no se reintentan solas. Las dos llamadas entre servicios esperan 2 s, menos que el *gateway*, para que el usuario reciba el mensaje del servicio y no un error genérico.

**Límite honesto de las réplicas.** En un solo equipo protegen de la caída de un proceso, no del servidor, y pueden no mejorar el rendimiento, porque comparten procesador, memoria y disco. La meta de 1,6 veces de RNF-020 se medirá con límite de CPU por instancia y se informará el resultado, sea cual sea.

## 8. Observabilidad

- Registros en JSON con fecha, servicio, operación, usuario (identificador) e identificador de traza, sin datos personales.
- Una misma traza sigue la solicitud por el *gateway*, los servicios y los eventos.
- `/actuator/health` para Compose y el *gateway*.
- Alerta (RNF-025): Avisos revisa cada minuto la salud de los servicios y las colas de descartes; tras tres fallos seguidos avisa a los administradores. Si el caído es Avisos, queda el estado del contenedor y su registro.
- Perfil opcional `observabilidad`, con un contenedor de Grafana para ver trazas y métricas en desarrollo y en la demostración.

## 9. Tecnologías

Versiones comprobadas el 24/12/2026 en Maven Central, Docker Hub, npm y endoflife.date. Se fijarán al crear el proyecto.

| Pieza | Versión | Propósito | Alternativa descartada y motivo | Licencia | Respecto de SGAC-FINAL |
|---|---|---|---|---|---|
| Java (Temurin) | 21 | Lenguaje | Java 25: sin una necesidad que lo pida | GPLv2 con excepción | Se mantiene |
| Spring Boot | 4.1.4 | Servicios | 3.5 y 4.0: sin soporte abierto en 2027. 4.2: publicada hace tres semanas | Apache 2.0 | Se actualiza (4.0.2) |
| Spring Cloud | 2025.1.6 | *Gateway* y *circuit breaker* | Nginx solo: no valida tokens ni limita por usuario | Apache 2.0 | Se agrega |
| Bucket4j | 8.23 | Límite de solicitudes | Limitador con Redis: agrega una pieza | Apache 2.0 | Se agrega |
| Spring Security | La de Boot | Tokens y Argon2 | jjwt: innecesaria. Keycloak: ADR-004 | Apache 2.0 | Se adapta |
| PostgreSQL | 18.7 | Datos | 17: el modelo se probó en 18 | PostgreSQL | Se mantiene |
| Flyway | La de Boot | Migraciones | Liquibase: sin ventaja | Apache 2.0 | Se mantiene |
| Spring Data JPA y JdbcClient | La de Boot | Persistencia; JDBC para consultas y bandejas | Solo JPA: poco práctico para reportes | Apache 2.0 | Se adapta |
| RabbitMQ | 4.4.2 | Eventos y colas de trabajo | Kafka: volumen mínimo. Redis: menos garantías | MPL 2.0 | Se agrega |
| Angular | 21.2 | Cliente | 22: obliga a migrar el cascarón ahora | MIT | Se mantiene |
| Nginx | 1.30 | TLS y estáticos | Caddy: menos conocido en servidores institucionales | BSD-2 | Se agrega |
| openhtmltopdf | 1.4.1 | PDF desde plantillas HTML | OpenPDF directo: el formato queda en el código | LGPL 2.1 | Reemplaza a OpenPDF |
| springdoc | 3.x | OpenAPI | Contrato a mano: se desactualiza | Apache 2.0 | Se agrega |
| Docker Compose | v2 | Entorno y despliegue | Kubernetes: un solo servidor | Apache 2.0 | Se agrega |
| Testcontainers | 2.0 | Pruebas con PostgreSQL y RabbitMQ reales | H2: no ejecuta los disparadores | MIT | Se agrega |
| ArchUnit | 1.5 | Reglas entre módulos | Revisión manual | Apache 2.0 | Se agrega |
| Playwright | 1.66 | Pruebas de extremo a extremo | Cypress: menos navegadores | Apache 2.0 | Se agrega |
| Grafana otel-lgtm | Por fijar | Trazas en desarrollo | Varios contenedores separados | AGPL 3.0 (sin modificar, solo desarrollo) | Se agrega |

**No se usan** Redis, MinIO ni Cloudinary. Así se evitan los cambios de licencia que detectó DIS-03. Docker Desktop se usa en el equipo de desarrollo; el servidor solo necesita Docker Engine.

**Soporte:** Spring Boot 4.1 recibe correcciones abiertas hasta el 31/07/2027 y Angular 21, hasta junio de 2027. La actualización posterior debe quedar en el manual de entrega.
