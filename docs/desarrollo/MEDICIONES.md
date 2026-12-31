# Mediciones

Cada resultado se obtuvo con los guiones del repositorio. Equipo: portátil de 16 procesadores lógicos con Docker Desktop (6,8 GB de memoria); el generador de carga corre en el mismo equipo.

## Postulaciones (29/12/2026, `pruebas\carga\carga.ps1`)

| Requisito | Medición | Resultado |
|---|---|---|
| RNF-013: 350 postulaciones, 100 personas a la vez, menos de 1 % de errores | Servicios recién iniciados, tres PDF de 300 KB por persona y otras 50 consultando | **Cumple.** 0 % de errores. Envío: mediana 689 ms; 95 %, 2,9 s |
| RNF-012: el 95 % de las consultas de estado en menos de 300 ms con 50 personas | 50 personas consultando | **Cumple.** 20 ms. Mientras llegan las 350 postulaciones y con los servicios recién iniciados sube a 697 ms |
| RNF-014: seguir atendiendo sin una instancia | `docker kill` a una de las dos cuando iban 100 postulaciones | **Cumple.** Las 350 quedan registradas una sola vez y con sus documentos. En dos corridas, 0 % y 4,4 % de los envíos vieron un error antes de reintentar |
| RNF-020: dos instancias atienden 1,6 veces lo que una | Un procesador por instancia, 100 conexiones sin pausa | **Sin medir de forma concluyente: limitación del ambiente local.** 1,38 veces (487 y 354 por segundo). En un solo equipo las instancias comparten procesador con el *gateway*, la base y el generador de carga |

Lo que la carga permitió corregir en el *gateway*:

- Repartir por turnos acumulaba las solicitudes en la instancia más lenta, y dos rendían menos que una. Ahora recibe la solicitud la que tiene menos en curso.
- Las conexiones cortadas de la instancia terminada abrían el circuito y dejaban sin servicio a la otra. Ahora el circuito solo cuenta las esperas agotadas y la falta de conexión.
- Un envío no pasaba a la otra instancia si la conexión se rechazaba, porque la causa llegaba dentro de otra excepción.

Una instancia terminada a la fuerza puede dejar en el disco algún archivo sin registro. No afecta a ninguna postulación.

## Selección, resultados y recuperación (29/12/2026)

| Requisito | Medición | Resultado |
|---|---|---|
| RNF-022: publicar 350 resultados en menos de 3 segundos | `incremento-5.ps1`, 35 asignaturas | **Cumple.** 0,12 s. Los 350 avisos quedan listos en 2,9 s |
| Actas por lotes | 210 actas; una instancia terminada a la fuerza a mitad de otro lote igual | Dos instancias, 57 por segundo; una, 39. Todas se completan y queda una por asignatura |
| Base del concurso detenida | `replica.ps1` | Se vuelve a consultar en 5,2 s y a guardar 6 s después de promover la réplica. No se pierde ningún dato confirmado |
| RNF-015: restaurar un respaldo | `respaldo.ps1`, cuatro bases con pocos datos | Copia en 12 s y restauración en 59 s, con los mismos datos y archivos |

La prueba de carga se repitió con estos cambios. No hubo errores en las 350 postulaciones (el 95 % tarda 3,8 s) y el 95 % de las consultas tarda 22 ms.

## Listados con el volumen de diez años (30/12/2026, `pruebas\carga\volumen.ps1`)

RNF-021 pide que los listados respondan en menos de 2 segundos con unas 200.000 postulaciones. La prueba crea 210.000 postulaciones, 420.000 documentos, 6.000 ayudantías, 360.000 actividades y 420.000 avisos, y mide el 95 % de 40 consultas en páginas distintas de cada listado.

| Listado | Registros | 95 % |
|---|---:|---:|
| Administrador: cuentas, y por nombre | 21.011 y 1.111 | 71 y 169 ms |
| Coordinador: postulaciones de su carrera, y por nombre | 7.000 y 998 | 74 y 72 ms |
| Coordinador: ayudantías | 200 | 30 ms |
| Coordinador: historial de estudiantes, y por nombre | 701 y 100 | 48 y 195 ms |
| Coordinador: reporte de resultados en PDF | 1 | 124 ms |
| Decano: ayudantías | 1.200 | 90 ms |
| Decano: certificados por autorizar | 1.140 | 144 ms |
| Decano: historial de estudiantes | 4.201 | 99 ms |
| Docente: ayudantías | 200 | 135 ms |
| Docente: actividades | 12.000 | 159 ms |
| Estudiante: avisos | 420 | 14 ms |

**Cumple.** Los demás listados tardan menos de 50 ms. Las consultas se hicieron una a una; con muchas personas a la vez la referencia es la prueba de carga anterior.

Límite conocido: con las 360.000 actividades a nombre de una sola docente, su listado pasó de 3 segundos. Es un reparto que no ocurre en la Facultad, donde una docente tendría unas pocas decenas por período.

## Uso y accesibilidad (30/12/2026)

Tres recorridos completos en un navegador real, usando solo el teclado: crear la cuenta y postular; registrar una actividad que después aprueba la docente; y designar un reemplazo en el orden de la calificación final. Se hacen en Chrome y en Edge, a 1280 y a 360 píxeles de ancho, con `pruebas\extremo\extremo.ps1`.

| Requisito | Resultado |
|---|---|
| RNF-010: Chrome y Edge, desde 360 píxeles | **Cumple** en los dos. Ninguna pantalla se desplaza a lo ancho. Firefox no está instalado en el equipo y queda sin comprobar |
| RNF-024: WCAG 2.1, niveles A y AA | 29 pantallas revisadas con axe-core en cada navegador y tamaño, sin fallas. Una revisión automática no detecta todos los problemas: falta probar con un lector de pantalla |

La revisión encontró dos problemas, ya corregidos: el nombre accesible del enlace de la marca no coincidía con su texto visible, y a 360 píxeles la tabla de horas se desplazaba a lo ancho sin que el teclado pudiera llegar a ella.

## Cobertura de las pruebas (31/12/2026)

Medida con JaCoCo sobre las 248 pruebas del servidor. Se obtiene con `mvnw verify`, en `backend/cobertura/target/reporte`.

| Módulo | Líneas | Ramas |
|---|---:|---:|
| `comun` | 91,4 % | 76,0 % |
| `gateway` | 96,0 % | 86,4 % |
| `acceso` | 90,2 % | 75,1 % |
| `concurso` | 97,9 % | 83,5 % |
| `ayudantias` | 96,7 % | 79,3 % |
| `avisos` | 94,5 % | 73,9 % |
| **Total** | **95,6 %** | **80,4 %** |

**Meta del 80 %: se cumple por líneas en todos los módulos.** Por ramas, cuatro quedan por debajo: `comun`, `avisos`, `acceso` y `ayudantias`. No se escribieron pruebas para subir esa cifra. Lo que menos se recorre es la carga de datos ficticios, que solo comprueban las pruebas con el sistema en marcha, y las respuestas a errores poco frecuentes.

### Pantallas

Medida con `@vitest/coverage-v8` sobre las 94 pruebas de pantallas, con `npm run cobertura`. Cuenta todo el código, también el que ninguna prueba abre; quedan fuera los tipos generados desde los contratos.

| Parte | Líneas | Ramas |
|---|---:|---:|
| `sesion` | 90,8 % | 85,1 % |
| `paginas/estudiante` | 90,1 % | 81,2 % |
| `paginas/cierre` | 89,0 % | 69,4 % |
| `ui` | 86,8 % | 91,3 % |
| `paginas/revision` | 84,3 % | 84,1 % |
| `paginas/seleccion` | 81,8 % | 75,8 % |
| `paginas/seguimiento` | 78,6 % | 74,1 % |
| `paginas/coordinador` | 78,5 % | 67,2 % |
| `api` | 76,4 % | 85,3 % |
| `paginas/historial` | 66,7 % | 88,7 % |
| `paginas/comun` | 62,6 % | 59,3 % |
| `paginas/gestor` | 51,4 % | 39,7 % |
| `paginas/acceso` | 46,9 % | 76,1 % |
| `paginas/administrador` | 43,0 % | 32,2 % |
| `marco` (cabecera y menú) | 7,4 % | 19,0 % |
| Rutas y arranque | 1,5 % | — |
| **Total** | **71,4 %** | **68,4 %** |

**Las pantallas no llegan al 80 %.** Lo que menos se prueba es el marco, el administrador, el acceso y el gestor normativo: sobre todo listados y formularios sencillos, cuyas reglas comprueba el servidor. Los recorridos en el navegador pasan por el marco, crear la cuenta e iniciar sesión, pero no suman en esta medición. No se escribieron pruebas para subir la cifra.

## Verificación final (30/12/2026, desde un clon limpio)

| Medición | Resultado |
|---|---|
| 350 postulaciones de 100 personas a la vez | 0 % de errores. Envío: mediana 82 ms; 95 %, 1,7 s |
| Lo mismo, con una instancia terminada a la fuerza | 0 % de errores y ninguna postulación perdida o repetida |
| 50 personas consultando | 95 % en 20 ms |
| 350 resultados publicados | 0,12 s; avisos listos en 2,2 s |
| 210 actas | 76 por segundo con dos instancias y 48 con una |
| Respaldo y restauración | 10 s y 44 s |
| Base del concurso detenida | Se consulta en 4,9 s; se guarda 8 s después de promover la réplica |
| Listados con diez años de datos | El más lento, 262 ms |

## RNF-020: limitación del ambiente local y cómo medirlo en el servidor

En la segunda corrida, dos instancias atendieron 1,21 veces lo que una (1.045 y 863 solicitudes por segundo). El resultado describe al portátil y no al sistema: todo corre en un solo equipo y lo que comparten las instancias se satura antes que ellas. En la verificación final del 30/12/2026 fueron 1,78 veces (2.397 y 1.345), por encima de la meta. Tres corridas con resultados tan distintos no permiten darlo por cumplido. El requisito queda **pendiente de comprobar en un servidor**, con el generador de carga en otro equipo.

Hace falta un servidor con al menos 8 procesadores, un segundo equipo en la misma red con Docker y una copia del repositorio en cada uno. La clave de las cuentas ficticias (`SGAC_DEMO_CLAVE` en `.env`) debe ser la misma en ambos.

1. En el servidor: `pruebas\carga\carga.ps1 -Preparar`. Crea un ambiente aparte en el puerto 8643, con 350 cuentas ficticias y un procesador por instancia, y muestra el número de la convocatoria y el comando para detener una instancia.
2. En el otro equipo, dos veces: `pruebas\carga\capacidad.ps1 -Url https://SERVIDOR:8643 -Convocatoria N`. La primera vez Java termina de compilar su código; vale la segunda.
3. En el servidor, detener una instancia con el comando que se mostró.
4. En el otro equipo, repetir el paso 2. Cumple si las solicitudes por segundo con dos instancias son al menos 1,6 veces las de una.
5. En el servidor: `pruebas\carga\carga.ps1 -Eliminar`.

Si no se cumple, `docker stats` durante la medición muestra qué contenedor llegó a su límite.
