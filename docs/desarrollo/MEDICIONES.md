# Mediciones

Cada resultado se obtuvo con los guiones del repositorio. Equipo: portátil de 16 procesadores lógicos con Docker Desktop (6,8 GB de memoria); el generador de carga corre en el mismo equipo.

## Postulaciones (29/12/2026, `pruebas\carga\carga.ps1`)

| Requisito | Medición | Resultado |
|---|---|---|
| RNF-013: 350 postulaciones, 100 personas a la vez, menos de 1 % de errores | Servicios recién iniciados, tres PDF de 300 KB por persona y otras 50 consultando | **Cumple.** 0 % de errores. Envío: mediana 689 ms; 95 %, 2,9 s |
| RNF-012: el 95 % de las consultas de estado en menos de 300 ms con 50 personas | 50 personas consultando | **Cumple.** 20 ms. Mientras llegan las 350 postulaciones y con los servicios recién iniciados sube a 697 ms |
| RNF-014: seguir atendiendo sin una instancia | `docker kill` a una de las dos cuando iban 100 postulaciones | **Cumple.** Las 350 quedan registradas una sola vez y con sus documentos. En dos corridas, 0 % y 4,4 % de los envíos vieron un error antes de reintentar |
| RNF-020: dos instancias atienden 1,6 veces lo que una | Un procesador por instancia, 100 conexiones sin pausa | **No cumple en este equipo.** 1,38 veces (487 y 354 por segundo). Con las instancias comparten procesador el *gateway*, la base y el generador de carga. Se repetirá en un servidor, si se asigna |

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

La prueba de carga se repitió con estos cambios. No hubo errores en las 350 postulaciones (el 95 % tarda 3,8 s) y el 95 % de las consultas tarda 22 ms. RNF-020 sigue sin cumplirse en este equipo: 1,21 veces. Cada configuración atendió más que en la medición anterior (1.045 solicitudes por segundo con dos instancias y 863 con una), y lo que comparten las instancias se satura antes.
