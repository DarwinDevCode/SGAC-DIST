# ADR-007 · Archivos en volumen propio y PDF desde plantillas

**Estado:** Propuesta · 24/12/2026

## Contexto

Los estudiantes suben documentos personales. SGAC-FINAL los envía a Cloudinary; la ERS pide que el sistema funcione en un servidor de la Facultad sin costos de licencia (RNF-016) y proteja los datos personales (RNF-004).

## Decisión

- Concurso y Ayudantías guardan sus archivos en un volumen propio, a través de una interfaz que permite cambiar el almacenamiento.
- Se comprueban tipo real, tamaño y huella. El nombre en disco es generado.
- Los PDF se producen desde plantillas HTML guardadas como datos. Los lotes van a una cola de trabajo.

## Alternativas

- **Cloudinary u otro servicio externo:** exige autorización institucional que no consta.
- **MinIO:** una pieza más; DIS-03 ya advirtió los cambios en su versión comunitaria.
- **Un servicio de documentos:** separaría el archivo de su permiso de acceso.

## Consecuencias

- El respaldo debe incluir los volúmenes.
- Las dos instancias de Concurso comparten el volumen, posible mientras estén en el mismo equipo. En varios servidores haría falta otro almacenamiento, sin tocar el resto.

## Relación

RF-012, RF-025, RF-039, RNF-004, RNF-006, RNF-022, RNF-027 · procesamiento distribuido · DA-09.
