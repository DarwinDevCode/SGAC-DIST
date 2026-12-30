# Tiempo de respuesta de los listados con diez años de datos de toda la universidad (RNF-021).
# Crea un ambiente aparte (proyecto sgac-volumen), genera los datos directamente en las bases y lo elimina al terminar.
# 30 carreras y 20 períodos: 600 convocatorias, 6.000 concursos, 210.000 postulaciones, 6.000 ayudantías y 360.000 actividades.
# La docente ficticia tiene las 200 ayudantías de una carrera; las demás son de otros docentes.
# Conviene detener antes el sistema. Uso: pruebas\carga\volumen.ps1 [-Conservar]
param([switch]$Conservar)
$env:COMPOSE_PROJECT_NAME = 'sgac-volumen'
$env:PUERTO_HTTPS = '8743'
$env:PUERTO_HTTP = '8388'
$env:SGAC_PERFILES = 'demo'
. "$PSScriptRoot\..\distribuidas\comun.ps1"

# Repite cada consulta en páginas distintas y devuelve el percentil 95, en milisegundos
function Measure-Consulta([string]$Que, [string]$Ruta, [switch]$SinPaginas) {
  $primera = Invoke-Api GET $Ruta
  $total = if ($SinPaginas) { @($primera.Cuerpo).Count } else { [int]$primera.Cuerpo.total }
  $ultima = [math]::Max(0, [math]::Floor(($total - 1) / 20))
  $parametros = @('-k', '-s', '-m', '20', '-H', "Authorization: Bearer $($script:token)")
  $conector = if ($Ruta.Contains('?')) { '&' } else { '?' }
  $parametros += foreach ($i in 0..39) {
    $pagina = if ($i % 4 -eq 0) { [math]::Floor($ultima * $i / 39) } else { $i % 8 }
    '-o'; 'NUL'; if ($SinPaginas) { "$base$Ruta" } else { "$base$Ruta$($conector)tamano=20&pagina=$([math]::Min($pagina, $ultima))" }
  }
  $tiempos = @(& curl.exe @parametros -w '%{http_code} %{time_total}\n' | Where-Object { $_ })
  $malas = @($tiempos | Where-Object { $_ -notmatch '^200 ' }).Count
  $ms = @($tiempos | ForEach-Object { [double]::Parse($_.Split(' ')[1], [Globalization.CultureInfo]::InvariantCulture) * 1000 } | Sort-Object)
  $p95 = [math]::Round($ms[[math]::Ceiling($ms.Count * 0.95) - 1])
  Assert-Que ("{0,-58} {1,8} registros  {2,5} ms" -f $Que, $total, $p95) ($primera.Estado -eq 200 -and -not $malas -and $p95 -lt 2000) "$($primera.Estado), $malas respuestas con error"
}

try {
  Write-Host 'Preparación del ambiente'
  Invoke-Compose up -d --wait
  $listo = Wait-Hasta { [int](Get-Dato ayudantias 'SELECT count(*) FROM academico.asignatura') -gt 0 -and [int](Get-Dato concurso 'SELECT count(*) FROM academico.asignatura') -gt 0 } 90
  Assert-Que 'Los catálogos llegaron a los servicios' $listo
  $carrera = [int](Get-Dato acceso "SELECT id_carrera FROM academico.carrera WHERE codigo = 'SOF'")
  $unidad = [int](Get-Dato acceso "SELECT id_unidad FROM academico.carrera WHERE codigo = 'SOF'")
  $personas = (Get-Dato acceso "SELECT string_agg(id_usuario::text, ' ' ORDER BY correo) FROM seguridad.usuario WHERE correo IN ('jorge.salazar@uteq.edu.ec', 'laura.paredes@uteq.edu.ec', 'maria.rios@uteq.edu.ec')") -split ' '
  $jorge, $laura, $maria = $personas

  # La primera carrera es la del coordinador y del Decano ficticios, y la primera estudiante es la ficticia: así sus listados tienen volumen real
  $c = "CASE WHEN c = 1 THEN $carrera ELSE 1000 + c END"
  $catalogos = @"
SET session_replication_role = replica;
INSERT INTO academico.unidad_academica SELECT 1000 + u, 'Facultad de prueba ' || u, true, 1 FROM generate_series(2, 5) u;
INSERT INTO academico.carrera SELECT 1000 + c, CASE WHEN c <= 6 THEN $unidad ELSE 1000 + (c - 1) / 6 + 1 END, 'V' || c, 'Carrera de prueba ' || c, true, 1 FROM generate_series(2, 30) c;
INSERT INTO academico.asignatura SELECT 10000 + c * 100 + a, $c, 'V' || c || '-' || a, 'Asignatura de prueba ' || c || '.' || a, 1 + a % 8, true, 1 FROM generate_series(1, 30) c, generate_series(1, 10) a;
INSERT INTO academico.periodo_academico SELECT 1000 + p, 'Período de prueba ' || p, date '2016-10-01' + p * 180, date '2016-10-01' + p * 180 + 150, false, 1 FROM generate_series(1, 20) p;
"@
  $usuarios = "INSERT INTO seguridad.usuario (id_usuario, nombres, apellidos, correo, estado, secuencia_origen) SELECT 100000 + i, 'Persona ' || i, 'De Prueba', 'volumen' || i || '@uteq.edu.ec', 'ACTIVO', 1 FROM generate_series(1, 21000) i;"
  # Diez estudiantes por carrera y período participan en varios concursos; la 0 es la estudiante ficticia
  $estudiante = "CASE WHEN (n - 1) % 35 = 0 AND c = 1 AND a = 1 THEN $maria ELSE 100001 + ((c * 700 + (p * 35 + n + a * 3) % 700) % 21000) END"
  $origen = 'FROM generate_series(1, 30) c, generate_series(1, 20) p'
  $convocatoria = '100000 + (c - 1) * 20 + p'
  $oferta = '100000 + ((c - 1) * 20 + p - 1) * 10 + a'
  $postulacion = '1000000 + (((c - 1) * 20 + p - 1) * 10 + a - 1) * 35 + n'

  if ([int](Get-Dato concurso 'SELECT count(*) FROM seleccion.postulacion') -lt 200000) {
  Write-Host 'Generación de los datos'
  $null = Get-Dato acceso "SET session_replication_role = replica; INSERT INTO seguridad.usuario (id_usuario, cedula, nombres, apellidos, correo, clave_hash, estado) OVERRIDING SYSTEM VALUE SELECT 100000 + i, 'VOLUMEN' || i, 'Persona ' || i, 'De Prueba', 'volumen' || i || '@uteq.edu.ec', 'x', 'ACTIVO' FROM generate_series(1, 21000) i; INSERT INTO seguridad.usuario_rol (id_usuario, id_rol) SELECT 100000 + i, (SELECT id_rol FROM seguridad.rol WHERE codigo = 'ESTUDIANTE') FROM generate_series(1, 21000) i; ANALYZE"
  $null = Get-Dato concurso @"
$catalogos
$usuarios
INSERT INTO academico.estudiante SELECT 100000 + i, NULL, 1 FROM generate_series(1, 21000) i;
INSERT INTO soporte.archivo (id_archivo, clave, nombre_original, tipo_mime, tamano_bytes, sha256, id_subido_por) OVERRIDING SYSTEM VALUE SELECT 10000000 + i, 'volumen/' || i, 'documento.pdf', 'application/pdf', 1000, repeat('0', 64), $jorge FROM generate_series(0, 420000) i;
INSERT INTO soporte.resolucion (id_resolucion, organo, numero, fecha) OVERRIDING SYSTEM VALUE VALUES (100000, 'Consejo Directivo', 'V-1', '2026-01-01');
INSERT INTO seleccion.convocatoria (id_convocatoria, id_periodo, id_carrera, id_version, nombre, estado, inscripcion_desde, inscripcion_hasta, oposicion_prevista, id_archivo_bases, publicada_en, id_resolucion_resultados) OVERRIDING SYSTEM VALUE
  SELECT $convocatoria, 1000 + p, $c, (SELECT min(id_version) FROM normativa.version_normativa), 'Convocatoria de prueba ' || p, 'RESULTADOS_PUBLICADOS', d, d + 7, d + 20, 10000000, d, 100000 $origen, LATERAL (SELECT date '2016-10-01' + p * 180 AS d) x;
INSERT INTO seleccion.oferta (id_oferta, id_convocatoria, id_asignatura, id_modalidad, horas_semanales, cupos, estado, consolidada_en, id_consolidada_por) OVERRIDING SYSTEM VALUE
  SELECT $oferta, $convocatoria, 10000 + c * 100 + a, (SELECT min(id_modalidad) FROM normativa.modalidad), 6, 1, 'CONSOLIDADA', now(), $jorge $origen, generate_series(1, 10) a;
INSERT INTO seleccion.postulacion (id_postulacion, id_oferta, id_estudiante, id_carrera, semestre, porcentaje_malla, calificacion_asignatura, horas_disponibles, estado, enviada_en) OVERRIDING SYSTEM VALUE
  SELECT $postulacion, $oferta, $estudiante, $c, 6, 60, 9, 10, CASE WHEN n = 1 THEN 'GANADORA' ELSE 'NO_GANADORA' END, date '2016-10-02' + p * 180 $origen, generate_series(1, 10) a, generate_series(1, 35) n ON CONFLICT DO NOTHING;
INSERT INTO seleccion.resultado (id_postulacion, puntaje_total, posicion) SELECT id_postulacion, 40 - (id_postulacion - 1000001) % 35, (id_postulacion - 1000001) % 35 + 1 FROM seleccion.postulacion WHERE id_postulacion > 1000000;
INSERT INTO seleccion.documento_postulacion (id_postulacion, id_tipo_documento, id_archivo, estado, id_revisor, revisado_en) SELECT 1000000 + (i + 1) / 2, (SELECT min(id_tipo_documento) FROM normativa.tipo_documento) + i % 2, 10000000 + i, 'APROBADO', $jorge, now() FROM generate_series(1, 420000) i;
INSERT INTO seleccion.integrante_comision (id_convocatoria, id_cargo, id_usuario) SELECT $convocatoria, (SELECT min(id_cargo) FROM normativa.cargo_comision), $laura FROM generate_series(1, 1) c, generate_series(1, 20) p;
ANALYZE
"@
  $null = Get-Dato ayudantias @"
$catalogos
$usuarios
INSERT INTO academico.estudiante SELECT 100000 + i, NULL, 1 FROM generate_series(1, 21000) i;
INSERT INTO normativa.version_normativa VALUES (9001, 'Reglamento de prueba', 25, 1, 'MENSUAL', 2, 1);
INSERT INTO normativa.modalidad VALUES (9001, 9001, 'Docencia de prueba', 5, 10, false, 1);
INSERT INTO seleccion.convocatoria SELECT $convocatoria, 1000 + p, $c, 9001, 'Convocatoria de prueba ' || p, 'RESULTADOS_PUBLICADOS', 1 $origen;
INSERT INTO seleccion.oferta SELECT $oferta, $convocatoria, 10000 + c * 100 + a, 9001, 6, 1, 'CONSOLIDADA', 1 $origen, generate_series(1, 10) a;
INSERT INTO seleccion.postulacion SELECT $postulacion, $oferta, $estudiante, false, CASE WHEN n = 1 THEN 'GANADORA' ELSE 'NO_GANADORA' END, 1 $origen, generate_series(1, 10) a, generate_series(1, 35) n;
INSERT INTO seleccion.resultado SELECT id_postulacion, 40 - (id_postulacion - 1000001) % 35, (id_postulacion - 1000001) % 35 + 1, 1 FROM seleccion.postulacion WHERE id_postulacion > 1000000;
INSERT INTO ayudantia.ayudantia (id_ayudantia, id_postulacion, id_modalidad, horas_semanales, fecha_inicio, estado, id_designada_por) OVERRIDING SYSTEM VALUE
  SELECT $oferta, 1000000 + ($oferta - 100001) * 35 + 1, 9001, 6, date '2016-10-01' + p * 180, CASE WHEN p = 20 THEN 'ACTIVA' ELSE 'FINALIZADA' END, $jorge $origen, generate_series(1, 10) a;
INSERT INTO ayudantia.asignacion_docente (id_ayudantia, id_docente, desde) SELECT id_ayudantia, CASE WHEN id_ayudantia <= 100200 THEN $laura ELSE 100001 + (id_ayudantia - 100001) / 200 END, fecha_inicio FROM ayudantia.ayudantia;
INSERT INTO ayudantia.actividad (id_ayudantia, id_tipo_actividad, fecha, hora_inicio, hora_fin, modalidad, tema, estado, id_docente, revisada_en)
  SELECT id_ayudantia, (SELECT min(id_tipo_actividad) FROM ayudantia.tipo_actividad), fecha_inicio + i * 2, '08:00', '10:00', 'PRESENCIAL', 'Tema ' || i, 'APROBADA', CASE WHEN id_ayudantia <= 100200 THEN $laura ELSE 100001 + (id_ayudantia - 100001) / 200 END, now() FROM ayudantia.ayudantia, generate_series(1, 60) i;
INSERT INTO ayudantia.informe_final (id_ayudantia, id_docente, favorable) SELECT id_ayudantia, CASE WHEN id_ayudantia <= 100200 THEN $laura ELSE 100001 + (id_ayudantia - 100001) / 200 END, true FROM ayudantia.ayudantia WHERE estado = 'FINALIZADA';
ANALYZE
"@
  $null = Get-Dato avisos "SET session_replication_role = replica; $usuarios INSERT INTO soporte.aviso (id_usuario, titulo, mensaje) SELECT CASE WHEN i % 1000 = 0 THEN $maria ELSE 100000 + i % 21000 END, 'Resultado', 'Aviso de prueba' FROM generate_series(1, 420000) i; ANALYZE"
  }
  Assert-Que 'Quedan 210.000 postulaciones y 360.000 actividades' ([int](Get-Dato concurso 'SELECT count(*) FROM seleccion.postulacion') -gt 200000 -and [int](Get-Dato ayudantias 'SELECT count(*) FROM ayudantia.actividad') -eq 360000)

  Write-Host 'Percentil 95 de 40 consultas en páginas distintas'
  $script:token = Get-Token 'marco.cedeno@uteq.edu.ec'
  Measure-Consulta 'Administrador: cuentas' '/api/v1/cuentas'
  Measure-Consulta 'Administrador: cuentas por nombre' '/api/v1/cuentas?texto=persona%2012'
  $script:token = Get-Token 'jorge.salazar@uteq.edu.ec'
  Measure-Consulta 'Coordinador: convocatorias' '/api/v1/convocatorias' -SinPaginas
  Measure-Consulta 'Coordinador: postulaciones de su carrera' '/api/v1/revision/postulaciones'
  Measure-Consulta 'Coordinador: postulaciones por nombre' '/api/v1/revision/postulaciones?buscar=persona%2012'
  Measure-Consulta 'Coordinador: ayudantías' '/api/v1/ayudantias'
  Measure-Consulta 'Coordinador: historial de estudiantes' '/api/v1/historial'
  Measure-Consulta 'Coordinador: historial por nombre' '/api/v1/historial?texto=persona%2012'
  Measure-Consulta 'Coordinador: reporte de resultados' '/api/v1/convocatorias/100001/resultados/reporte' -SinPaginas
  $script:token = Get-Token 'alonso.murillo@uteq.edu.ec'
  Measure-Consulta 'Decano: convocatorias de seis carreras' '/api/v1/convocatorias' -SinPaginas
  Measure-Consulta 'Decano: ayudantías' '/api/v1/ayudantias'
  Measure-Consulta 'Decano: certificados por autorizar' '/api/v1/ayudantias/certificados?situacion=POR_AUTORIZAR'
  Measure-Consulta 'Decano: historial de estudiantes' '/api/v1/historial'
  $script:token = Get-Token 'laura.paredes@uteq.edu.ec'
  Measure-Consulta 'Docente: concursos de su comisión' '/api/v1/seleccion' -SinPaginas
  Measure-Consulta 'Docente: ayudantías' '/api/v1/ayudantias'
  Measure-Consulta 'Docente: actividades' '/api/v1/ayudantias/actividades'
  Measure-Consulta 'Docente: reporte de horas' '/api/v1/ayudantias/100001/reporte-de-horas?desde=2017-01-01&hasta=2017-12-31' -SinPaginas
  $script:token = Get-Token 'maria.rios@uteq.edu.ec'
  Measure-Consulta 'Estudiante: postulaciones' '/api/v1/postulaciones'
  Measure-Consulta 'Estudiante: avisos' '/api/v1/avisos'
} finally {
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-volumen' -and -not $Conservar) { Invoke-Compose down -v }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien' -ForegroundColor Green
