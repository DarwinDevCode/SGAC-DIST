# B2 · Estrategia de desarrollo

**Fecha:** 24/12/2026, actualizado el 28/12/2026 · **Estado:** propuesta. El incremento 1 espera la confirmación de la arquitectura. Nada de lo descrito se ha creado ni instalado.

## 1. Organización del repositorio

**Repositorio nuevo y desde cero.** Se llamará `sgac` y estará en `Practicas/SGAC-desarrollo/sgac`. Empieza como repositorio local, al iniciar el incremento 1. Cuando lo indiques, crearás en GitHub un repositorio privado vacío y se enlazará con la URL que entregues. Antes de eso no se crea ningún remoto ni se hace *push*.

**Repositorios de solo consulta.** Ninguno se modifica:

| Repositorio | Para qué se consulta | Qué puede pasar al nuevo |
|---|---|---|
| SGAC-FINAL | Referencia técnica (A3) | Ideas, patrones y fragmentos revisados; el cascarón, según ADR-009 |
| AD_TA-PFC-E1 | Lo que espera la asignatura: plan de entregas, conceptos y formato del sobre de eventos | **Ningún código**, porque es de autoría grupal. Tampoco se toca la entrega E2 (ADR-011) |

**Un solo repositorio.** Una persona mantiene todo, y un cambio de contrato suele tocar a quien publica, a quien consume y a la interfaz. Los servicios siguen siendo independientes: cada uno tiene su imagen, su base y su configuración.

```text
sgac/
├── backend/
│   ├── pom.xml            proyecto Maven con módulos
│   ├── comun/             solo piezas técnicas
│   ├── gateway/
│   ├── acceso/
│   ├── concurso/
│   ├── ayudantias/
│   └── avisos/
├── frontend/              cliente Angular
├── contratos/             OpenAPI y esquemas de eventos
├── infra/                 Nginx, PostgreSQL, RabbitMQ, respaldo
├── pruebas/               extremo a extremo, carga y fallas
├── docs/desarrollo/       este análisis y los ADR
├── compose.yml
└── .env.example           variables sin valores secretos
```

**Convenciones**

- Paquetes Java: `ec.edu.uteq.sgac.<servicio>.<modulo>`.
- Nombres del dominio en español, iguales a los de la ERS y la base.
- Mensajes al usuario tratando de tú, como el resto de la interfaz.
- Ramas: `main` siempre ejecutable y una rama corta por caso de uso, por ejemplo `cu-16-postular`.
- *Commits* pequeños que citan el caso de uso: `CU-16: valida el plazo de inscripción`.
- `.env` queda fuera del repositorio. Una revisión automática busca secretos antes de cada *commit*.

## 2. Entorno local

Requisitos: Docker Desktop con WSL 2 y Git. Para programar, además, JDK 21 y Node 22. Maven se usa con su *wrapper*.

El objetivo es levantar todo desde un clon limpio, después de copiar `.env.example` a `.env`, con:

```powershell
docker compose up -d --build
```

| Perfil | Agrega |
|---|---|
| (ninguno) | Web, *gateway*, cuatro servicios, cuatro bases y RabbitMQ |
| `demo` | Datos ficticios |
| `replicas` | Segunda instancia de Concurso y réplica de su base |
| `observabilidad` | Grafana con trazas y métricas |

**Hardware.** Mínimo previsto: 16 GB de RAM, 4 núcleos y 20 GB libres. El equipo actual (i5-13450HX, 24 GB, unos 93 GB libres) lo supera. El consumo se estima en unos 3 GB sin perfiles; es un cálculo previo que se medirá en el incremento 1.

## 3. Plan por incrementos

Cada incremento entrega una función usable y una parte de la demostración distribuida.

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart TB
  subgraph S["Concurso"]
    direction LR
    I1["1 Acceso"] --> I2["2 Convocatoria"] --> I3["3 Postulación"] --> I4["4 Revisión y<br/>admisión"] --> I5["5 Selección y<br/>publicación"]
  end
  subgraph Y["Ayudantía y mantenimiento"]
    direction LR
    I6["6 Designación"] --> I7["7 Seguimiento"] --> I8["8 Cierre"] --> I9["9 Configuración,<br/>reportes e historial"]
  end
  S --> Y
```

El orden es el del proceso: cada paso necesita los datos del anterior. Para no adelantar la configuración normativa (incremento 9), la versión vigente se carga como dato inicial desde el incremento 2, según permite D19.

**Fechas.** Son topes, no estimaciones de esfuerzo. Suponen que la arquitectura se confirma antes del 28/12/2026 y están fijadas por E3 (18 al 24/01), si el PFC adopta el sistema, y por el fin de la práctica (12/02). Escribir, compilar y probar un incremento me tomaría del orden de una a dos horas; el ritmo real lo marcan tus pruebas y tus observaciones. Si la confirmación llega después, las fechas de los incrementos se desplazan, pero E3 y el 12/02 no: habría que recortar según la sección 3.2.

| N.º | Incremento | CU | RF | Fecha tope |
|:-:|---|---|---|---|
| 1 | Acceso y base distribuida | 01, 04 a 09 | 001 a 008, 053 | 02/01/2027 |
| 2 | Convocatoria | 13, 15 | 009, 010 | 07/01 |
| 3 | Postulación | 16, 17, 19 | 011 a 013, 017, 059 | 13/01 |
| 4 | Revisión, admisión y avisos | 02, 03, 14, 18, 20 a 22 | 012, 014 a 016, 018, 019, 058 | 17/01 |
| 5 | Selección y publicación | 23 a 30 | 020 a 026, 054, 060, 061 | 24/01 |
| 6 | Designación | 31, 33 | 027, 062 | 27/01 |
| 7 | Seguimiento | 34 a 39 | 028 a 033 | 01/02 |
| 8 | Cierre | 32, 40 a 44 | 034 a 039, 063 | 05/02 |
| 9 | Configuración, reportes e historial | 10 a 12, 45 a 47 | 040 a 042, 050 a 052, 055 a 057 | 09/02 |
| D | Verificación y documentación final | – | RNF | 12/02 |

La columna de fechas no distingue lo imprescindible de lo que puede esperar; eso está en la sección 3.1.

RF-012 aparece dos veces: adjuntar documentos (3) y reemplazar uno observado (4). E4 (15 al 21/02) queda después de la práctica.

### 3.1 Qué es imprescindible en cada fecha

**E3 (18 al 24/01/2027)** solo aplica si el grupo adopta el sistema. Su contenido se toma del plan del PFC, «base de datos propia por servicio, replicación y procesamiento distribuido de los datos del concurso», y debe contrastarse con la rúbrica (PA-01). **El cierre de la práctica (12/02/2027)** se rige por las prioridades de la ERS.

**Por incremento**

| N.º | Imprescindible para E3 | Imprescindible para el 12/02 | Puede esperar o recortarse |
|:-:|---|---|---|
| 1 | CU-01, 04 y 06. Los catálogos pueden cargarse como datos | CU-01, 04 a 09 | – |
| 2 | CU-13 y 15 | CU-13 y 15 | – |
| 3 | CU-16 y 17 | CU-16 y 17 | CU-19 |
| 4 | CU-02, 03, 20, 21 y 22 | CU-02, 03, 18, 20, 21 y 22 | CU-14; correo (RF-019) |
| 5 | CU-23 a 27, 28 y 29 | CU-23 a 27 y 29 | CU-30 y reemplazo de integrantes (RF-060). CU-28 solo es recortable para la práctica |
| 6 | No | CU-31 | CU-33 |
| 7 | No | CU-34, 35, 36, 38 y 39 | CU-37 |
| 8 | No | CU-42, 43 y 44 | CU-32, 40 y 41 |
| 9 | No | CU-10, CU-11 (requisitos y documentos) y CU-45 | CU-12, 46 y 47; resto de CU-11 (RF-055 y RF-056) |
| D | Evidencias de E3 | Pruebas finales, manuales y DIS-03 v2.0 | – |

Para el 12/02, lo imprescindible son los 39 RF con esa prioridad en la ERS. Los 17 importantes también están en el plan, pero son los que pueden pasar a la versión 2 (D19). CU-28 (acta en PDF) es importante para la práctica y aun así necesario para E3, porque la generación de actas en lote es el procesamiento distribuido que se demuestra.

**Por pieza**

| Pieza | E3 | 12/02 | Observación |
|---|:-:|:-:|---|
| Base propia por servicio | Sí | Sí | La de Ayudantías, en E3, solo recibe los resultados publicados |
| *Gateway*, contenedores e identidad | Sí | Sí | Base de todo lo demás |
| Eventos, bandeja de salida e idempotencia | Sí | Sí | Sin ellos las copias no son fiables |
| Réplica de la base del concurso | **Sí** | No | Ningún requisito de la ERS la pide |
| Cola de documentos en lote | **Sí** | No | RNF-022 es importante |
| Segunda instancia de Concurso | **Sí** | No | Reparte el lote; RNF-020 es importante |
| Consulta de ofertas al cambiar la carrera | No | Sí | Conserva la regla actual del modelo |
| Tiempos de espera y *circuit breaker* | Conveniente | Sí | Protege la postulación si falla otro servicio |
| Cola de descartes con alerta | Conveniente | Conveniente | RNF-025 es importante |
| Trazas entre servicios | Conveniente | No | Los registros JSON sí se conservan |
| Panel de Grafana | No | No | Solo ayuda a mostrar las trazas |
| Respaldo y restauración | No | Conveniente | RNF-015 es importante; es lo último que recortaría de esta columna |

### 3.2 Qué se recorta primero

**Para llegar a E3.** Se decide el 17/01, al cerrar el incremento 4, en este orden:

1. Panel de Grafana y trazas.
2. CU-30, RF-060, CU-14 y CU-19.
3. Pantallas de los catálogos (CU-07 a CU-09) y CU-05: se usan datos cargados.
4. CU-18: la demostración sigue sin documentos observados.

Lo que se aplaza aquí y es imprescindible para la práctica (pasos 3 y 4) se completa antes del 12/02. **No se recorta** el recorrido de postular a publicar, la base por servicio, la réplica ni el procesamiento en lote.

**Para llegar al 12/02.** Se decide el 05/02, al cerrar el incremento 8. Primero la infraestructura que la ERS no exige y luego el orden de D19:

1. Panel de Grafana y trazas. La réplica y la segunda instancia dejan de mantenerse si E3 ya se entregó y la asignatura no las necesita para E4.
2. RF-057.
3. RF-055 y RF-056: la versión vigente se carga como dato.
4. RF-041, RF-042 y RF-031.
5. RF-062 y RF-063.
6. Los demás importantes, **según acuerdo con el tutor**, como indica D19.

No se recortan RF-050 a RF-052 ni RNF-008. Como varios importantes pertenecen a incrementos anteriores al 9, conviene dejarlos para el final de cada incremento.

### Incremento 1 · Acceso y base distribuida

- **Objetivo:** ingresar con un rol y administrar cuentas y catálogos sobre la infraestructura completa.
- **Componentes:** Web, *gateway*, Acceso, Avisos (solo recibe cuentas), RabbitMQ, frontend y biblioteca común.
- **Dependencias:** confirmación de la arquitectura (PA-01 a PA-03).
- **Aceptación:**
  - Un comando levanta todo desde un clon limpio.
  - El mensaje de acceso fallido es siempre el mismo.
  - Un rol sin permiso recibe 403 y un registro ajeno, 404.
  - Cada cambio queda en la auditoría.
  - Una asignatura con ofertas no cambia de carrera; sin ofertas, sí. Si Concurso no responde, el cambio se rechaza con un mensaje que pide intentarlo más tarde.
- **Pruebas propias:**
  - RabbitMQ detenido y reanudado; evento repetido; Acceso detenido con una sesión abierta; medición de memoria.
  - Cambio de carrera, con un servidor de prueba en lugar de Concurso: con ofertas, sin ofertas, respuesta tardía, error y circuito abierto. Editar otros datos de la asignatura no hace la consulta.
- **Límite hasta el incremento 2:** Concurso aún no existe, así que en la aplicación todo cambio de carrera se rechaza por falta de respuesta. El resto de los catálogos funciona.

### Incremento 2 · Convocatoria

- **Objetivo:** el coordinador publica y el estudiante consulta.
- **Componentes:** Concurso (normativa y convocatoria), copias de catálogos, Avisos (solo guarda el aviso del cambio de carrera; la bandeja se construye en el incremento 4), frontend.
- **Dependencias:** 1.
- **Aceptación:** no se publica una convocatoria incompleta y se listan los faltantes; queda ligada a la versión normativa; un coordinador no ve convocatorias de otra carrera.
- **Pruebas propias:** eventos de catálogo desordenados; dato faltante pedido a Acceso; cambio de carrera contra el Concurso real, con una oferta en borrador, tras borrarla, con una retirada de una convocatoria publicada y con Concurso detenido.
- **Prueba del caso límite:** con RabbitMQ detenido, se cambia la carrera de una asignatura sin ofertas y luego se oferta. Al reanudarlo, cada administrador tiene un solo aviso con la asignatura, la convocatoria y la carrera anterior, y la oferta sigue igual. Repetir el evento no crea otro.

### Incremento 3 · Postulación

- **Objetivo:** el estudiante postula con sus documentos y sigue su estado.
- **Componentes:** Concurso (postulación, archivos), segunda instancia, frontend.
- **Dependencias:** 2.
- **Aceptación:** una postulación por convocatoria aun con dos envíos simultáneos; se rechaza fuera de plazo y un archivo con extensión falsa; se puede desistir antes de la citación.
- **Pruebas propias:** 350 postulaciones y 100 usuarios; una instancia terminada durante la carga; comparación de una y dos instancias.

### Incremento 4 · Revisión, admisión y avisos

- **Objetivo:** decidir quién pasa al concurso e informar al estudiante.
- **Componentes:** Concurso, Avisos (bandeja), frontend.
- **Dependencias:** 3.
- **Aceptación:** no se admite sin requisitos cumplidos y aval favorable; un documento observado puede reemplazarse; cada cambio de RF-018 genera un solo aviso; el correo queda desactivado.
- **Pruebas propias:** Avisos detenido; mensaje inválido en la cola de descartes.

### Incremento 5 · Selección y publicación

- **Objetivo:** calificar, consolidar y publicar con resolución.
- **Componentes:** Concurso (selección, PDF), réplica de su base, Avisos, Ayudantías (recibe resultados).
- **Dependencias:** 4.
- **Aceptación:**
  - Cálculo, mínimo y desempate según la versión normativa.
  - No se consolida con calificaciones incompletas.
  - No se publica sin resolución.
  - Publicar con 350 postulantes responde en menos de 3 s y crea 350 avisos.
- **Pruebas propias:** cálculo contra casos resueltos a mano; lote de documentos con una y dos instancias; caída y promoción de la réplica.

### Incremento 6 · Designación

- **Objetivo:** convertir a un ganador en ayudante.
- **Componentes:** Ayudantías, frontend.
- **Dependencias:** 5.
- **Aceptación:** solo ganadores publicados; una ayudantía activa por período; cupos y horas dentro de lo permitido.
- **Pruebas propias:** dos designaciones simultáneas para un cupo; Concurso detenido mientras se designa.

### Incremento 7 · Seguimiento

- **Objetivo:** planificar, registrar y validar actividades e informes.
- **Componentes:** Ayudantías (archivos), Avisos, frontend.
- **Dependencias:** 6.
- **Aceptación:** las horas mostradas coinciden con las actividades aprobadas; el docente solo ve a sus ayudantes; un informe observado puede corregirse.
- **Pruebas propias:** Avisos detenido durante la revisión.

### Incremento 8 · Cierre

- **Objetivo:** terminar la ayudantía por cualquiera de sus vías y emitir el certificado.
- **Componentes:** Ayudantías (PDF), Concurso (recibe inhabilitaciones), Avisos, frontend.
- **Dependencias:** 7.
- **Aceptación:** sin informe favorable y autorización no hay certificado; la pérdida exige causal y resolución; solo se propone como reemplazo a quien cumple RN-17.
- **Pruebas propias:** la inhabilitación llega a Concurso y bloquea una postulación; certificados en lote.

### Incremento 9 · Configuración, reportes e historial

- **Objetivo:** que el gestor mantenga las reglas y la Facultad obtenga reportes.
- **Componentes:** Concurso (normativa), Ayudantías, frontend.
- **Dependencias:** 2 a 8.
- **Aceptación:** una versión en uso no se modifica; una nueva rige solo para convocatorias posteriores; los reportes coinciden con los registros.
- **Pruebas propias:** historial con un servicio detenido, mostrando la parte disponible.

## 4. Estrategia de pruebas

| Nivel | Qué comprueba | Herramienta |
|---|---|---|
| Unitarias | Cálculo, desempate, plazos y permisos | JUnit 5 |
| Interfaz | Componentes y guardas | Vitest |
| Integración | Reglas, disparadores y migraciones con PostgreSQL y RabbitMQ reales | Testcontainers |
| Arquitectura | Dependencias entre módulos | ArchUnit |
| Contrato | Respuestas contra OpenAPI; eventos contra su esquema, al publicar y al consumir | Validadores de esquema |
| Extremo a extremo | Flujos críticos con todos los servicios, en 360 px y escritorio | Playwright |
| Distribuidas | Caídas, repetidos, desorden, réplicas | Guiones sobre Compose |
| Carga | RNF-012, 013, 020 y 022 | k6 u otra equivalente |

**Cobertura objetivo:** 80 % de líneas en las clases con reglas de negocio y todas las RN de la versión 1 con al menos una prueba que las cumpla y otra que las incumpla. No se persigue un porcentaje en clases de configuración.

Las 233 comprobaciones del cascarón y las pruebas del modelo de datos sirven como lista de casos. Las mediciones guardarán datos crudos, equipo y número de repeticiones.

## 5. Riesgos

| N.º | Riesgo | Prob. | Impacto | Mitigación |
|:-:|---|:-:|:-:|---|
| 1 | La rúbrica pide algo no previsto (Keycloak, cliente móvil, número de servicios) | Media | Alto | PA-01 antes de programar |
| 2 | El grupo o el docente no aceptan este sistema como PFC | Media | Alto | PA-01 a PA-03 antes de programar; si no se usa en la asignatura, se vuelve a evaluar la alternativa A |
| 3 | El tutor observa el cambio respecto de DIS-03 | Media | Alto | ADR-002; informarle antes de empezar |
| 4 | Tiempo insuficiente | Media | Alto | Orden por prioridad y recorte de D19 |
| 5 | Copias atrasadas o distintas del original | Media | Medio | Secuencia, comprobación al admitir y nueva publicación completa |
| 6 | Reglas de la base que fallan al repartirla | Media | Medio | Ejecutar las pruebas del modelo en cada base en los incrementos 1 a 6 |
| 7 | Cambios tardíos en la base por la revisión del tutor | Media | Medio | Migraciones por servicio; PA-04 |
| 8 | Error en la emisión de tokens | Baja | Alto | Spring Security, pruebas de tokens vencidos, alterados y de otro rol |
| 9 | Consumo de recursos en el equipo | Baja | Medio | Límites de memoria y perfiles |
| 10 | Incompatibilidad de una librería con Spring Boot 4 | Baja | Medio | Comprobar todas en el incremento 1 |
| 11 | RNF-020 no se cumple en un solo equipo | Alta | Bajo | Informar la medición; repetirla en el servidor si se asigna |
| 12 | Pérdida del trabajo local | Baja | Alto | Repositorio privado en GitHub cuando entregues la URL; hasta entonces, copia en otro lugar que indiques |

## 6. Definición de terminado

Un caso de uso está terminado cuando:

1. Cumple los criterios de aceptación de sus RF y los flujos alternativos de DIS-01.
2. Aplica rol y ámbito en el servidor, con pruebas del acceso permitido y del denegado.
3. Lee los valores normativos de la versión vigente, sin constantes en el código.
4. Deja auditoría con el valor anterior y el nuevo.
5. Tiene pruebas y pasan todas, incluidas las de incrementos anteriores.
6. La pantalla usa la API real y resuelve carga, vacío y error, desde 360 px y con teclado.
7. OpenAPI, esquemas de eventos y migraciones, con su reversión, están actualizados.
8. No quedan secretos, datos fijos ni botones sin función.

Al cerrar cada incremento me detendré con lo que funciona, cómo probarlo, los resultados y las desviaciones.
