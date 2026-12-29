-- Acta de la comisión (RF-025). El formato es un dato: cambiarlo no exige publicar otra versión del sistema (RNF-027)
INSERT INTO normativa.plantilla_documento (tipo, numero_version, vigente, contenido) VALUES ('ACTA', 1, true, $acta$<html xmlns="http://www.w3.org/1999/xhtml" lang="es">
<head>
<title>Acta de la comisión de selección</title>
<style>
@page { size: A4; margin: 22mm 20mm 20mm; @bottom-right { content: counter(page) " de " counter(pages); font-family: Helvetica; font-size: 8pt; } }
body { font-family: Helvetica, sans-serif; font-size: 10pt; line-height: 1.45; color: #000; }
.institucion { text-align: center; font-size: 11pt; font-weight: bold; }
.unidad { text-align: center; }
h1 { font-size: 13pt; text-align: center; margin: 14pt 0 12pt; }
h2 { font-size: 10.5pt; margin: 14pt 0 4pt; }
table { width: 100%; border-collapse: collapse; }
thead { display: table-header-group; }
tr { page-break-inside: avoid; }
.datos td { padding: 2pt 0; vertical-align: top; }
.datos td:first-child { width: 34%; }
.puntajes th, .puntajes td { border: 0.6pt solid #000; padding: 4pt 5pt; text-align: left; vertical-align: top; }
.puntajes th { font-size: 9pt; }
.puntajes .n { text-align: right; }
.criterio { font-size: 8.5pt; }
.conclusion { margin-top: 12pt; font-weight: bold; }
.firma { page-break-inside: avoid; width: 62%; margin: 42pt auto 0; border-top: 0.6pt solid #000; padding-top: 4pt; text-align: center; }
</style>
</head>
<body>
<div class="institucion">Universidad Técnica Estatal de Quevedo</div>
<div class="unidad">{unidad}</div>
<h1>Acta de la comisión de selección de ayudantes de cátedra</h1>
<table class="datos">
<tr><td>Convocatoria</td><td>{convocatoria}</td></tr>
<tr><td>Carrera</td><td>{carrera}</td></tr>
<tr><td>Asignatura</td><td>{asignatura}</td></tr>
<tr><td>Cupos</td><td>{cupos}</td></tr>
<tr><td>Puntaje mínimo</td><td>{minimo}</td></tr>
<tr><td>Comisión designada por</td><td>{organo}, resolución {numero} del {fechaResolucion}</td></tr>
<tr><td>Cierre de la calificación</td><td>{cierre}</td></tr>
</table>
<div data-si="puestos">
<h2>Orden de mérito</h2>
<table class="puntajes">
<thead><tr><th class="n">Puesto</th><th>Postulante</th><th class="n" data-cada="componentes">{nombre} (sobre {maximo})</th><th class="n">Total</th><th>Resultado</th></tr></thead>
<tbody><tr data-cada="puestos"><td class="n">{posicion}</td><td>{estudiante}<div class="criterio" data-si="criterio">Empate resuelto por: {criterio}</div></td><td class="n" data-cada="puntajes">{puntaje}</td><td class="n">{total}</td><td>{resultado}</td></tr></tbody>
</table>
</div>
<div data-si="ausentes">
<h2>No se presentaron a la oposición</h2>
<div data-cada="ausentes">{nombre}</div>
</div>
<p class="conclusion">{conclusion}</p>
<div class="firma" data-cada="integrantes">{nombre}<br/>{cargo}</div>
</body>
</html>$acta$);
