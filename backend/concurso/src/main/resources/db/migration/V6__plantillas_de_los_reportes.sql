-- Reportes en PDF (RF-040, RF-041). El de horas lo genera Ayudantías: la plantilla le llega con un evento
INSERT INTO normativa.plantilla_documento (tipo, numero_version, vigente, contenido) VALUES ('REPORTE_HORAS', 1, true, $horas$<html xmlns="http://www.w3.org/1999/xhtml" lang="es">
<head>
<title>Reporte de actividades y horas</title>
<style>
@page { size: A4; margin: 20mm 18mm 18mm; @bottom-right { content: counter(page) " de " counter(pages); font-family: Helvetica; font-size: 8pt; } }
body { font-family: Helvetica, sans-serif; font-size: 9.5pt; line-height: 1.4; color: #000; }
.institucion { text-align: center; font-size: 11pt; font-weight: bold; }
.unidad { text-align: center; }
h1 { font-size: 13pt; text-align: center; margin: 14pt 0 12pt; }
h2 { font-size: 10.5pt; margin: 16pt 0 4pt; page-break-after: avoid; }
table { width: 100%; border-collapse: collapse; }
thead { display: table-header-group; }
tr { page-break-inside: avoid; }
.datos td { padding: 2pt 0; vertical-align: top; }
.datos td:first-child { width: 30%; }
.cuadro { margin-top: 8pt; }
.cuadro th, .cuadro td { border: 0.6pt solid #000; padding: 4pt 5pt; text-align: left; vertical-align: top; }
.cuadro th { font-size: 8.5pt; }
.cuadro .n { text-align: right; }
.menor { font-size: 8.5pt; }
.total { margin-top: 10pt; text-align: right; font-size: 11pt; font-weight: bold; }
</style>
</head>
<body>
<div class="institucion">Universidad Técnica Estatal de Quevedo</div>
<div class="unidad">{unidad}</div>
<h1>Reporte de actividades y horas de ayudantía</h1>
<table class="datos">
<tr><td>Ayudante de cátedra</td><td>{estudiante}</td></tr>
<tr><td>Asignatura</td><td>{asignatura}</td></tr>
<tr><td>Carrera</td><td>{carrera}</td></tr>
<tr><td>Período académico</td><td>{periodo}</td></tr>
<tr data-si="docente"><td>Docente responsable</td><td>{docente}</td></tr>
<tr><td>Actividades aprobadas</td><td>Del {desde} al {hasta}</td></tr>
<tr><td>Generado el</td><td>{generado}</td></tr>
</table>
<p data-si="sinActividades">No hay actividades aprobadas en estas fechas.</p>
<table class="cuadro" data-si="actividades">
<thead><tr><th>Fecha</th><th>Horario</th><th>Actividad</th><th>Evidencias</th><th class="n">Horas</th></tr></thead>
<tbody><tr data-cada="actividades"><td>{fecha}</td><td>{horario}</td><td>{tema}<div class="menor">{tipo}</div></td><td class="menor">{evidencias}</td><td class="n">{horas}</td></tr></tbody>
</table>
<div class="total">Total de horas: {total}</div>
</body>
</html>$horas$);
INSERT INTO normativa.plantilla_documento (tipo, numero_version, vigente, contenido) VALUES ('REPORTE_RESULTADOS', 1, true, $resultados$<html xmlns="http://www.w3.org/1999/xhtml" lang="es">
<head>
<title>Resultados del concurso</title>
<style>
@page { size: A4; margin: 20mm 18mm 18mm; @bottom-right { content: counter(page) " de " counter(pages); font-family: Helvetica; font-size: 8pt; } }
body { font-family: Helvetica, sans-serif; font-size: 9.5pt; line-height: 1.4; color: #000; }
.institucion { text-align: center; font-size: 11pt; font-weight: bold; }
.unidad { text-align: center; }
h1 { font-size: 13pt; text-align: center; margin: 14pt 0 12pt; }
h2 { font-size: 10.5pt; margin: 16pt 0 4pt; page-break-after: avoid; }
table { width: 100%; border-collapse: collapse; }
thead { display: table-header-group; }
tr { page-break-inside: avoid; }
.datos td { padding: 2pt 0; vertical-align: top; }
.datos td:first-child { width: 30%; }
.cuadro { margin-top: 8pt; }
.cuadro th, .cuadro td { border: 0.6pt solid #000; padding: 4pt 5pt; text-align: left; vertical-align: top; }
.cuadro th { font-size: 8.5pt; }
.cuadro .n { text-align: right; }
.menor { font-size: 8.5pt; }
.total { margin-top: 10pt; text-align: right; font-size: 11pt; font-weight: bold; }
</style>
</head>
<body>
<div class="institucion">Universidad Técnica Estatal de Quevedo</div>
<div class="unidad">{unidad}</div>
<h1>Resultados del concurso de ayudantes de cátedra</h1>
<table class="datos">
<tr><td>Convocatoria</td><td>{convocatoria}</td></tr>
<tr><td>Carrera</td><td>{carrera}</td></tr>
<tr><td>Período académico</td><td>{periodo}</td></tr>
<tr data-si="resolucion"><td>Resultados publicados con</td><td>{resolucion}</td></tr>
<tr><td>Generado el</td><td>{generado}</td></tr>
</table>
<div data-cada="asignaturas">
<h2>{asignatura}</h2>
<div class="menor">Cupos: {cupos}</div>
<table class="cuadro" data-si="puestos">
<thead><tr><th class="n">Puesto</th><th>Postulante</th><th class="n" data-cada="componentes">{nombre} (sobre {maximo})</th><th class="n">Total</th><th>Resultado</th></tr></thead>
<tbody><tr data-cada="puestos"><td class="n">{posicion}</td><td>{estudiante}<div class="menor" data-si="criterio">Empate resuelto por: {criterio}</div></td><td class="n" data-cada="puntajes">{puntaje}</td><td class="n">{total}</td><td>{resultado}</td></tr></tbody>
</table>
<p data-si="ausentes">No se presentaron a la oposición: <span data-cada="ausentes">{nombre}. </span></p>
<p data-si="desierto">El concurso de la asignatura se declaró desierto.</p>
</div>
</body>
</html>$resultados$);
