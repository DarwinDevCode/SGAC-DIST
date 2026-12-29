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
