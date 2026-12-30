# Demostración del sistema distribuido

Muestra, con el sistema en marcha, los conceptos de Aplicaciones Distribuidas que usa el SGAC y la necesidad que resuelve cada uno. Dura unos 20 minutos.

## Preparación

El día anterior, con Docker encendido:

```powershell
infra\preparar.ps1 -Demo
docker compose up -d --build --wait
pruebas\distribuidas\demostracion.ps1 -Seguido
```

Si termina en «Todo bien», el equipo está listo. Deja abiertos el navegador en <https://localhost:8443> y una ventana de PowerShell.

## Orden

### 1. El proceso en pantalla (3 minutos)

Ingresa como `jorge.salazar@uteq.edu.ec` y muestra una convocatoria; después, como `maria.rios@uteq.edu.ec`, la misma convocatoria lista para postular. Explica con el diagrama de contenedores de [DIS-03](DIS-03_Arquitectura_v2.0.md#4-contenedores) por qué servicio pasó cada pantalla.

### 2. Nueve situaciones provocadas (10 minutos)

```powershell
pruebas\distribuidas\demostracion.ps1
```

Espera **Entrar** antes de cada paso, para explicar qué va a ocurrir. Cada comprobación dice BIEN o FALLA.

| Paso | Qué se provoca | Evidencia | Concepto |
|:-:|---|---|---|
| 1 | Se intenta llegar a la base de otro servicio | No existe para él. Tampoco tiene la clave que firma las sesiones | Servicios por dominio, base por servicio, contenedores |
| 2 | Se entra sin sesión y a una ruta interna | 401 y 404 | *Gateway*, identidad distribuida |
| 3 | Se cambia un nombre | El mismo identificador en los registros de cuatro servicios | Trazas |
| 4 | Se detiene RabbitMQ y se cambia otro nombre | Se guarda, el mensaje espera y llega solo al volver | Mensajería, bandeja de salida, consistencia eventual |
| 5 | Se envía todo dos veces | La cantidad de personas no cambia | Consumidor idempotente |
| 6 | Se envía un mensaje inválido | Se aparta y el siguiente se procesa | Reintentos y cola de descartes |
| 7 | Se detiene Ayudantías | 503 con un mensaje claro, cada vez más rápido; las convocatorias siguen | *Circuit breaker*, aislamiento de fallos |
| 8 | Una estudiante postula dos veces a la vez | 201 y 409 | Consistencia fuerte |
| 9 | Se termina a la fuerza una instancia de Concurso | 60 consultas sin errores | Réplicas de servicio y balanceo |

### 3. Trabajo en segundo plano y réplica de datos (5 minutos)

Crean un ambiente aparte y tardan un par de minutos. Es mejor ejecutarlos antes y mostrar el resultado.

| Comando | Qué se provoca | Evidencia | Concepto |
|---|---|---|---|
| `pruebas\distribuidas\incremento-5.ps1` | Se publican 350 resultados y se generan 210 actas dos veces: con dos instancias, y terminando una a la mitad | Un aviso por persona; una sola acta por asignatura; más actas por segundo con dos instancias | Procesamiento distribuido |
| `pruebas\distribuidas\replica.ps1` | Se detiene la base del concurso | Se consulta en la réplica; al promoverla, se vuelve a guardar sin perder datos confirmados | Réplica de datos, CAP |

### 4. Cierre (2 minutos)

Muestra las [mediciones](desarrollo/MEDICIONES.md) y las [limitaciones](DIS-03_Arquitectura_v2.0.md#13-limitaciones-conocidas). Conviene decir de entrada que **RNF-020 está sin comprobar**: en un solo equipo las dos instancias comparten procesador.

## Preguntas probables

| Pregunta | Respuesta |
|---|---|
| ¿Por qué no más servicios? | Postular y calificar comparten reglas que deben cumplirse en una sola transacción. Separarlos obligaría a coordinar dos bases |
| ¿Por qué no hay sagas? | Ninguna operación escribe en dos servicios |
| ¿Por qué RabbitMQ y no Kafka? | Son cientos de mensajes por convocatoria. Importan la confirmación, los reintentos y apartar lo defectuoso |
| ¿Qué se elige según CAP? | Consistencia en los datos propios; disponibilidad en las copias y en las consultas a la réplica |
| ¿Qué pasa si se cae el servidor? | Se detiene todo. Se restaura el respaldo en otro equipo |

## Última ejecución

_Se completa al terminar la verificación final._
