-- Las plantillas son datos (RNF-027). Quien cambia la vigente no tiene que publicar nada más: el cambio llega solo a Ayudantías, que emite los certificados
CREATE FUNCTION normativa.fn_informar_plantilla() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  INSERT INTO soporte.evento (tipo, entidad, id_entidad, datos) VALUES ('plantilla.actualizada', 'normativa.plantilla_documento', NEW.id_plantilla, jsonb_build_object('datos',
    jsonb_build_object('idPlantilla', NEW.id_plantilla, 'tipo', NEW.tipo, 'numeroVersion', NEW.numero_version, 'contenido', NEW.contenido, 'vigente', NEW.vigente)));
  RETURN NULL;
END $$;
CREATE TRIGGER tg_informar_plantilla AFTER INSERT OR UPDATE ON normativa.plantilla_documento FOR EACH ROW EXECUTE FUNCTION normativa.fn_informar_plantilla();

-- Certificado de cumplimiento (RF-039)
INSERT INTO normativa.plantilla_documento (tipo, numero_version, vigente, contenido) VALUES ('CERTIFICADO', 1, true, $cert$<html xmlns="http://www.w3.org/1999/xhtml" lang="es">
<head>
<title>Certificado de ayudantía de cátedra</title>
<style>
@page { size: A4; margin: 28mm 24mm 22mm; }
body { font-family: Helvetica, sans-serif; font-size: 11pt; line-height: 1.6; color: #000; }
.institucion { text-align: center; font-size: 13pt; font-weight: bold; }
.unidad { text-align: center; }
h1 { font-size: 16pt; text-align: center; margin: 34pt 0 26pt; }
p { margin: 0 0 14pt; text-align: justify; }
.nombre { text-align: center; font-size: 14pt; font-weight: bold; margin: 4pt 0 16pt; }
table { width: 100%; border-collapse: collapse; margin: 6pt 0 20pt; }
td { border-bottom: 0.6pt solid #000; padding: 5pt 2pt; vertical-align: top; }
td:first-child { width: 36%; }
.codigo { margin-top: 40pt; font-size: 9pt; }
</style>
</head>
<body>
<div class="institucion">Universidad Técnica Estatal de Quevedo</div>
<div class="unidad">{unidad}</div>
<h1>Certificado de ayudantía de cátedra</h1>
<p>Se certifica que</p>
<div class="nombre">{estudiante}</div>
<p>cumplió como ayudante de cátedra de la asignatura {asignatura}, de la carrera {carrera}, con un informe final favorable de su docente responsable.</p>
<table>
<tr><td>Período académico</td><td>{periodo}</td></tr>
<tr><td>Desde</td><td>{desde}</td></tr>
<tr><td>Hasta</td><td>{hasta}</td></tr>
<tr><td>Horas validadas</td><td>{horas}</td></tr>
<tr><td>Docente responsable</td><td>{docente}</td></tr>
<tr><td>Emisión autorizada por</td><td>{autoridad}, el {fechaAutorizacion}</td></tr>
<tr data-si="resolucion"><td>Resolución</td><td>{resolucion}</td></tr>
</table>
<p>Emitido el {fechaEmision}.</p>
<div class="codigo">Código del certificado: {codigo}</div>
</body>
</html>$cert$);
