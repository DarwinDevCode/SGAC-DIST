# DIS-03 · Arquitectura del SGAC

**Versión 2.0 · 30/12/2026 · Autor: Darwin Joel Sánchez Vera**

Describe el sistema construido. Reemplaza a la propuesta DIS-03 v1.2 del 24/12/2026, que planteaba un monolito modular. **Está pendiente de revisión: no ha sido aprobada por el tutor ni por el docente.** También está en [PDF](DIS-03_Arquitectura_v2.0.pdf), con el formato de los demás entregables.

| Versión | Fecha | Cambio |
|---|---|---|
| 1.0 a 1.2 | 09/12 a 24/12/2026 | Propuesta de monolito modular con un procesador de tareas |
| 2.0 | 30/12/2026 | Cuatro servicios con base propia, *gateway* y mensajería. Se describe lo implementado y su evidencia |

## 1. Propósito y punto de partida

El SGAC lleva las ayudantías de cátedra de la Facultad, desde la convocatoria hasta el certificado. Este documento explica en qué partes se divide, cómo se comunican, qué pasa cuando una falla y por qué se eligió así.

| Condición | Consecuencia |
|---|---|
| Sin conexión con el SGA (RES-01) | Los datos académicos se registran en el propio sistema |
| Hasta 350 postulaciones por convocatoria y 100 personas a la vez (RNF-013) | El pico está en la inscripción: es la parte que tiene dos instancias |
| Documentos personales de estudiantes | Autorización por rol y ámbito, auditoría y archivos fuera del alcance público |
| El reglamento cambia | Reglas, puntajes, plazos y plantillas son datos con versión |
| Un servidor de la Facultad, sin licencias de pago (RNF-016) | Contenedores y software libre |
| Un desarrollador | Pocas piezas: cuatro servicios y no uno por capacidad |

## 2. Qué cambió respecto de la versión 1.2

| | Versión 1.2 | Versión 2.0 | Motivo |
|---|---|---|---|
| Estilo | Monolito modular | Cuatro servicios de grano grueso | El sistema también se usa en Aplicaciones Distribuidas, que pide base por servicio, replicación y procesamiento distribuido ([ADR-001](desarrollo/adr/ADR-001-estilo-y-descomposicion.md)) |
| Datos | Una base | Una por servicio | Aislar permisos y fallos ([ADR-005](desarrollo/adr/ADR-005-datos-por-servicio.md)) |
| Mensajes y tareas | Redis o Valkey | RabbitMQ | Confirmaciones, reintentos y cola de descartes ([ADR-003](desarrollo/adr/ADR-003-comunicacion-y-eventos.md)) |
| Sesión | En un almacén compartido | *Token* firmado que cada servicio comprueba | Autorizar sin consultar a otro servicio ([ADR-004](desarrollo/adr/ADR-004-identidad-y-autorizacion.md)) |
| Correo | Opcional | No implementado | El servicio no está autorizado (S10) |

La división cuesta más operación que un monolito: más contenedores, copias de datos y retrasos de segundos entre servicios. Si el sistema solo se usara en la Facultad, el monolito seguiría siendo la opción más simple. La comparación completa, con su puntaje, está en [B1](desarrollo/B1_arquitectura.md#1-alternativas).

## 3. Contexto

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart LR
  P["Estudiante, ayudante, docente,<br/>comisión, coordinador, decano,<br/>gestor normativo, administrador"]
  S["SGAC"]
  P -->|HTTPS| S
```

No se conecta con ningún otro sistema. Las sesiones de los consejos, el sorteo, la exposición y las firmas ocurren fuera; el SGAC registra sus resultados.

## 4. Contenedores

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart TB
  N["Navegador<br/>Angular"] -->|HTTPS| W["Web<br/>Nginx"] --> G["Gateway"]
  G --> A["Acceso"] --> DA[("BD acceso")]
  G --> C["Concurso<br/>(2 instancias)"] --> DC[("BD concurso")]
  G --> Y["Ayudantías"] --> DY[("BD ayudantías")]
  G --> V["Avisos"] --> DV[("BD avisos")]
  C -.->|solo lectura, si falla la principal| DR[("Réplica")]
  DC -.->|replicación| DR
```

Los servicios se avisan los cambios por RabbitMQ:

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

| Pieza | Responsabilidad | Requisitos |
|---|---|---|
| Web | HTTPS, archivos de la aplicación y reenvío de `/api` | RNF-005 |
| *Gateway* | Entrada única: comprueba el *token*, limita solicitudes, reparte entre instancias y corta las llamadas a un servicio caído | RNF-001, 014 |
| Acceso | Cuentas, sesión, roles con ámbito y catálogos académicos | RF-001 a 008, 053 |
| Concurso | Reglamento, convocatoria, postulación, selección y resultados. Vigila a los demás | RF-009 a 017, 020 a 026, 041, 050 a 052, 054 a 061 |
| Ayudantías | Desde la designación hasta el certificado | RF-027 a 040, 062, 063 |
| Avisos | Bandeja de avisos y alertas | RF-018 |
| RabbitMQ | Eventos entre servicios y cola de actas | RNF-018, 022 |
| Réplica | Copia al instante de la base del concurso. Opcional | RNF-014, 015 |

El historial del estudiante (RF-042) reúne en pantalla la parte de Concurso y la de Ayudantías.

## 5. Componentes de cada servicio

Todos tienen la misma organización: un paquete por asunto, y en cada uno la entrada HTTP, las reglas y las consultas. La biblioteca `comun` tiene solo piezas técnicas (seguridad, errores, eventos, archivos, PDF) y ninguna regla del proceso.

| Servicio | Paquetes principales |
|---|---|
| Acceso | sesión, cuentas, catálogos |
| Concurso | normativa, convocatorias, modificaciones, postulaciones, revisión, comisión, selección, resultados, actas, historial, vigilancia |
| Ayudantías | designación, seguimiento, cierre, reportes |
| Avisos | avisos, eventos |

ArchUnit comprueba en cada compilación que un paquete no use a otro que no le corresponde.

## 6. Comunicación

**Directa.** API REST en `/api/v1`, con errores en el formato RFC 9457. Los contratos están en [`contratos`](../contratos) y una prueba falla si el código se aparta de ellos. Entre servicios hay solo dos llamadas, con 2 segundos de espera y *circuit breaker*:

| Llamada | Cuándo | Si falla |
|---|---|---|
| Concurso o Ayudantías → Acceso | Llega una persona cuyo registro aún no se recibió | Se rechaza esa operación |
| Acceso → Concurso | Se cambia la carrera de una asignatura y hay que saber si tiene ofertas | Se rechaza ese cambio |

**Por eventos.** El servicio guarda el cambio y su evento en la misma transacción; después lo envía hasta que RabbitMQ lo confirma. Quien lo recibe anota su identificador, así que repetirlo no tiene efecto, y compara la `secuencia` para no aplicar uno antiguo sobre otro más reciente. Un mensaje que falla se reintenta y, si no se puede procesar, pasa a una cola de descartes que genera una alerta.

| Evento | De | Para |
|---|---|---|
| `cuenta.actualizada`, `catalogo.actualizado` | Acceso | Concurso y Ayudantías; las cuentas, también a Avisos |
| `convocatoria.modificada`, `postulacion.estado-cambiado`, `documento.observado`, `oposicion.citada` | Concurso | Avisos |
| `resultados.publicados`, `resultado.corregido` | Concurso | Ayudantías y Avisos |
| `plantilla.actualizada` | Concurso | Ayudantías |
| `oferta.carrera-anterior` | Concurso | Avisos |
| `informe.revisado`, `incumplimiento.registrado` | Ayudantías | Avisos |
| `ayudantia.terminada` | Ayudantías | Concurso y Avisos |

De la publicación a la designación:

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

Después de publicar, el coordinador puede designar aunque Concurso esté detenido: Ayudantías ya tiene los ganadores, su orden y las condiciones del reglamento. Por lo mismo, un reemplazo se resuelve sin Concurso: Ayudantías sigue el orden de la calificación final (RN-17).

## 7. Datos y consistencia

Ninguna operación escribe en dos servicios, por eso no hay transacciones distribuidas. Las reglas que no admiten excepciones se comprueban en una sola base y una sola transacción: una postulación por convocatoria, un solo cierre por asignatura, no designar a más personas que cupos, una ayudantía activa por período y el orden de los reemplazos.

Lo que un servicio necesita de otro lo guarda como copia de solo lectura. Puede ir unos segundos atrasada:

| Copia atrasada | Efecto |
|---|---|
| Nombre, rol o carrera | Se ve el valor anterior por un momento |
| Resultado recién publicado | La designación aparece unos segundos después |
| Pérdida de una ayudantía | El estudiante podría alcanzar a postular; se vuelve a comprobar al admitir |

En términos de CAP, cada servicio prefiere la consistencia en sus datos propios (sin su base no guarda) y la disponibilidad en las copias (sigue con el último dato). En operación normal, los datos propios priorizan la consistencia y los avisos, la rapidez de respuesta.

El modelo completo está en los documentos BD-01 a BD-10; su reparto entre servicios, en [B1 · Diseño de datos](desarrollo/B1_diseno_datos.md).

## 8. Fallos

| Falla | Se detiene | Continúa | Evidencia |
|---|---|---|---|
| Avisos | La bandeja | Todo el proceso. Los avisos llegan después | `incremento-4.ps1` |
| RabbitMQ | El envío de cambios entre servicios | Todas las operaciones | `incremento-1.ps1`, `incremento-2.ps1` |
| Acceso | Nuevos ingresos | Las sesiones abiertas, hasta 15 minutos | `incremento-7.ps1` |
| Una instancia de Concurso | Nada | La otra atiende; 200 consultas sin errores | `incremento-3.ps1` |
| Todo Concurso | Convocatorias y selección | Ingreso y ayudantías, con designación, certificados y reportes | `incremento-6.ps1` a `incremento-9.ps1` |
| Ayudantías | Seguimiento | Convocatorias y postulaciones | `incremento-6.ps1` |
| Base del concurso | Guardar en Concurso | Consultar en la réplica. Se guarda de nuevo al promoverla | `replica.ps1` |
| Web, *gateway* o el servidor | Todo | Nada: es el punto único de fallo aceptado con un solo equipo | — |

El *gateway* espera 3 segundos (30 en las cargas de archivos). Repite una consulta solo si se cortó la conexión y pasa un envío a la otra instancia solo si nunca llegó a la primera: así nada se registra dos veces.

## 9. Seguridad

- Contraseñas con Argon2 y bloqueo de 15 minutos tras 5 intentos. El mensaje de ingreso fallido es siempre el mismo.
- *Token* de 15 minutos firmado por Acceso. Los demás servicios solo tienen la clave pública. La renovación va en una *cookie* que el código de la página no puede leer.
- Cada servicio comprueba el rol y el ámbito en cada solicitud. Lo ajeno responde 404. Integrar una comisión o ser ayudante no viaja en el *token*: se consulta en la base.
- Cada archivo se comprueba por su contenido, se guarda con un nombre generado y se descarga solo a través del servicio.
- Cada cambio queda en la auditoría con el valor anterior y el nuevo, quién lo hizo y desde dónde.
- Solo Web publica puertos. Cada base tiene su red, su usuario y su contraseña.
- Las contraseñas del sistema están en `.env`, fuera del repositorio.

## 10. Despliegue

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#fff','primaryTextColor':'#000','primaryBorderColor':'#000','lineColor':'#000','clusterBkg':'#fff','clusterBorder':'#000','edgeLabelBackground':'#fff','actorBkg':'#fff','actorBorder':'#000','actorLineColor':'#000','signalColor':'#000','signalTextColor':'#000'}}}%%
flowchart TB
  subgraph H["Un servidor con Docker Compose"]
    subgraph e["Red entrada"]
      W["web :443"]
    end
    subgraph s["Red servicios"]
      G["gateway"]
      A["acceso"]
      C["concurso (2)"]
      Y["ayudantias"]
      V["avisos"]
      Q["rabbitmq"]
    end
    subgraph d["Una red por base"]
      DA[("bd-acceso")]
      DC[("bd-concurso")]
      DY[("bd-ayudantias")]
      DV[("bd-avisos")]
      DR[("réplica, opcional")]
    end
  end
  R["Otro equipo:<br/>respaldo diario"]
  W --> G --> A & C & Y & V
  A --> DA
  C --> DC -.-> DR
  Y --> DY
  V --> DV
  d -.-> R
```

La instalación, el certificado, el respaldo y qué hacer ante cada alerta están en el [manual de despliegue](MANUAL_DESPLIEGUE.md).

## 11. Tecnologías

| Pieza | Versión |
|---|---|
| Java, Spring Boot, Spring Cloud | 21, 4.1.4, 2025.1.6 |
| PostgreSQL, Flyway | 18.7, la de Spring Boot |
| RabbitMQ | 4.4.2 |
| Angular | 21.2 |
| Nginx | 1.30 |
| openhtmltopdf | 1.5.8 |
| Pruebas: Testcontainers, ArchUnit, k6 | 2.0, 1.5, 2.4 |
| Pruebas: JaCoCo, @vitest/coverage-v8, Playwright, axe-core | 0.8.16, 4.1.12, 1.66.1, 4.14.1 |

Las alternativas descartadas y las licencias están en [ADR-010](desarrollo/adr/ADR-010-stack-y-versiones.md). Todas las piezas son libres.

## 12. Requisitos no funcionales

| Requisito | Resultado |
|---|---|
| RNF-012: 95 % de las consultas en menos de 300 ms con 50 personas | 20 ms |
| RNF-013: 350 postulaciones y 100 personas a la vez | Sin errores |
| RNF-014: seguir sin una instancia | 200 consultas sin errores |
| RNF-015: restaurar un respaldo | Menos de un minuto con pocos datos |
| RNF-020: dos instancias rinden 1,6 veces una | **Sin comprobar.** En un solo equipo se midió 1,21, 1,38 y 1,78, según la corrida. Hay un procedimiento para medirlo en el servidor |
| RNF-021: listados en menos de 2 s con diez años de datos | El más lento, 0,3 s |
| RNF-022: publicar 350 resultados en menos de 3 s | 0,12 s |
| RNF-024: WCAG 2.1 AA | 29 pantallas sin fallas en la revisión automática |
| RNF-026: migraciones reversibles | Las 15 se revierten y se vuelven a aplicar |

Cómo se obtuvo cada cifra está en [MEDICIONES](desarrollo/MEDICIONES.md).

## 13. Limitaciones conocidas

1. **Un solo servidor.** Las réplicas protegen de la caída de un proceso, no del equipo. Si el servidor falla, hay que restaurar el respaldo en otro.
2. **Sin correo.** Los avisos solo se ven dentro del sistema (S10) y la contraseña olvidada la restablece el administrador.
3. **Nadie vigila a Concurso.** Es quien vigila a los demás; si se detienen sus dos instancias no llega ninguna alerta.
4. **Archivos en el disco del servidor.** Para repartir Concurso entre varios equipos haría falta un almacenamiento compartido.
5. **Límite de solicitudes por instancia del *gateway*.** Con más de un *gateway*, cada uno contaría por separado.
6. **Rendimiento medido en un portátil.** Las cifras del servidor serán distintas.
7. **Firefox, un lector de pantalla y un servidor Linux** no se han probado.
8. **Retención de datos.** No hay borrado automático: falta que la Facultad defina el plazo.

## 14. Evolución posible

- **Correo:** un consumidor nuevo en Avisos, sin tocar los demás servicios.
- **SGA:** Concurso y Ayudantías reciben los catálogos por eventos y no saben cómo se registraron. Si se autoriza una integración, solo cambia Acceso (RNF-023).
- **Ayudantías de investigación:** otra versión del reglamento cubre las reglas; el seguimiento necesitaría cambios.
- **Más carga:** subir `SGAC_CONCURSO_INSTANCIAS`.

## Documentos relacionados

[Decisiones de arquitectura](desarrollo/adr/README.md) · [Cambios posteriores](desarrollo/CAMBIOS.md) · [Trazabilidad](desarrollo/B1_matriz_trazabilidad.md) · [Demostración](DEMOSTRACION.md) · [Informe final](desarrollo/INFORME_FINAL.md)
