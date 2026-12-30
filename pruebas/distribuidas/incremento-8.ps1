# Comprueba el cierre: una pérdida registrada con Concurso detenido inhabilita al volver, los certificados se autorizan en grupo y una plantilla nueva se usa sin tocar los servicios.
# Crea un ambiente aparte (proyecto sgac-incremento8) y lo elimina al terminar: no toca el sistema en marcha. Tarda cerca de dos minutos.
# Uso: pruebas\distribuidas\incremento-8.ps1
#      pruebas\distribuidas\incremento-8.ps1 -Conservar    no elimina el ambiente
param([switch]$Conservar)
$env:COMPOSE_PROJECT_NAME = 'sgac-incremento8'
$env:PUERTO_HTTPS = '9243'
$env:PUERTO_HTTP = '8888'
$env:SGAC_PERFILES = 'demo'
$env:COMPOSE_PROFILES = ''
. "$PSScriptRoot\comun.ps1"
$base = 'https://localhost:9243'
$ruta = '/api/v1/ayudantias'
$hoy = (Get-Date).Date
function Get-Fecha([int]$Dias) { $hoy.AddDays($Dias).ToString('yyyy-MM-dd') }
# Crea en la base de Ayudantías una ayudantía activa con todo lo que habría llegado en los resultados, y devuelve su identificador
function New-Ayudantia([int]$Postulacion, [string]$Correo, [int]$Desde, [int]$Hasta) {
  $creada = Get-Dato ayudantias @"
INSERT INTO academico.periodo_academico VALUES (1000000 + $Postulacion, 'Prueba $Postulacion', '$(Get-Fecha $Desde)', '$(Get-Fecha $Hasta)', false, 1);
INSERT INTO seleccion.convocatoria SELECT 1000000 + $Postulacion, 1000000 + $Postulacion, id_carrera, 9001, 'Prueba', 'RESULTADOS_PUBLICADOS', 1 FROM academico.asignatura WHERE id_asignatura = $asignatura;
INSERT INTO seleccion.oferta VALUES (1000000 + $Postulacion, 1000000 + $Postulacion, $asignatura, 9001, 6.5, 1, 'CONSOLIDADA', 1);
INSERT INTO seleccion.postulacion SELECT $Postulacion, 1000000 + $Postulacion, id_usuario, false, 'GANADORA', 1 FROM seguridad.usuario WHERE correo = '$Correo';
INSERT INTO seleccion.resultado VALUES ($Postulacion, 35, 1, 1);
WITH d AS (SELECT id_usuario FROM seguridad.usuario WHERE correo = 'laura.paredes@uteq.edu.ec'),
     a AS (INSERT INTO ayudantia.ayudantia (id_postulacion, id_modalidad, horas_semanales, fecha_inicio, id_designada_por) SELECT $Postulacion, 9001, 6.5, '$(Get-Fecha $Desde)', id_usuario FROM d RETURNING id_ayudantia)
INSERT INTO ayudantia.asignacion_docente (id_ayudantia, id_docente, desde) SELECT id_ayudantia, id_usuario, '$(Get-Fecha $Desde)' FROM a, d RETURNING id_ayudantia;
"@
  [int](@($creada -split "`n") -match '^\d+$')[-1]
}
function Get-Certificado([int]$Id, [string]$Archivo) {
  $null = & curl.exe -k -s -m 20 -H "Authorization: Bearer $($script:token)" -o "$temporal\$Archivo" "$base$ruta/$Id/certificado"
  (Get-FileHash "$temporal\$Archivo").Hash
}

try {
  Write-Host 'Preparación: una ayudantía en curso y dos de un período que ya terminó'
  Invoke-Compose up -d --wait
  $coordinador = Get-Token 'jorge.salazar@uteq.edu.ec'
  $decano = Get-Token 'alonso.murillo@uteq.edu.ec'
  $laura = Get-Token 'laura.paredes@uteq.edu.ec'
  $maria = Get-Token 'maria.rios@uteq.edu.ec'
  $carlos = Get-Token 'carlos.andrade@uteq.edu.ec'
  $script:token = $coordinador
  $primera = New-Convocatoria 1
  $segunda = New-Convocatoria 1 1
  [IO.File]::WriteAllText("$temporal\bueno.pdf", '%PDF-1.4 documento de prueba')
  $tipos = @($primera.version.documentos | Where-Object { $_.obligatorio } | ForEach-Object { $_.id })
  $script:token = $maria
  $condiciones = "/api/v1/postulaciones/condiciones?idConvocatoria=$($segunda.id)"
  $carrera = (Invoke-Api GET $condiciones).Cuerpo.carreras[0].id
  $postulacion = [int](Invoke-Api POST '/api/v1/postulaciones' $null (Get-Envio 'a' $primera.ofertas[0].id $carrera $tipos)).Cuerpo.id
  Set-Forzado "UPDATE seleccion.postulacion SET estado = 'GANADORA' WHERE id_postulacion = $postulacion"
  $causal = [int](Get-Dato concurso "SELECT min(id_causal) FROM normativa.causal_terminacion WHERE tipo = 'PERDIDA'")
  $listo = Wait-Hasta { (Get-Dato ayudantias "SELECT (SELECT count(*) FROM normativa.plantilla_documento WHERE tipo = 'CERTIFICADO' AND vigente) = 1 AND (SELECT count(*) FROM academico.asignatura) > 0 AND (SELECT count(*) FROM seguridad.usuario WHERE correo IN ('maria.rios@uteq.edu.ec', 'carlos.andrade@uteq.edu.ec', 'laura.paredes@uteq.edu.ec', 'jorge.salazar@uteq.edu.ec', 'alonso.murillo@uteq.edu.ec')) = 5") -eq 't' }
  Assert-Que 'La plantilla del certificado llegó sola a Ayudantías, igual que las personas y los catálogos' $listo
  $asignatura = [int](Get-Dato ayudantias "SELECT min(id_asignatura) FROM academico.asignatura WHERE id_carrera = (SELECT id_carrera FROM seguridad.usuario_rol JOIN seguridad.usuario USING (id_usuario) WHERE correo = 'jorge.salazar@uteq.edu.ec' AND id_carrera IS NOT NULL LIMIT 1)")
  $null = Get-Dato ayudantias "INSERT INTO normativa.version_normativa VALUES (9001, 'Prueba', 25, 1, 'MENSUAL', 2, 1); INSERT INTO normativa.modalidad VALUES (9001, 9001, 'Docencia', 5, 10, false, 1); INSERT INTO normativa.causal_terminacion VALUES ($causal, 9001, 'PERDIDA', 'Incumplimiento reiterado', 1)"
  $enCurso = New-Ayudantia $postulacion 'maria.rios@uteq.edu.ec' -30 60
  $terminadas = @((New-Ayudantia 9101 'maria.rios@uteq.edu.ec' -200 -100), (New-Ayudantia 9102 'carlos.andrade@uteq.edu.ec' -200 -100))

  Write-Host 'Pérdida con Concurso y Avisos detenidos'
  Invoke-Compose stop concurso avisos
  $script:token = $laura
  $r = foreach ($i in 1..3) { Invoke-Api POST "$ruta/$enCurso/incumplimientos" @{ fecha = Get-Fecha (-$i); descripcion = "No asistió a la tutoría $i" } }
  Assert-Que 'El tercer incumplimiento supera los que se toleran' ($r[1].Cuerpo.causalDePerdida -eq $false -and $r[2].Cuerpo.causalDePerdida -eq $true) $r[2].Cuerpo
  $datos = @{ idCausal = $causal; fecha = Get-Fecha 0; resolucion = @{ organo = 'Consejo Directivo'; numero = 'PRUEBA-P'; fecha = Get-Fecha 0 } }
  [IO.File]::WriteAllText("$temporal\t.json", ($datos | ConvertTo-Json), (New-Object Text.UTF8Encoding($false)))
  $p = @()
  foreach ($x in 0, 1) {
    if ($x) { $p += '--next' }
    $p += @('-k', '-s', '-m', '20', '-H', "Authorization: Bearer $coordinador", '-F', "datos=@$temporal\t.json;type=application/json", '-w', '%{http_code}\n', '-o', "$temporal\rt$x.json", "$base$ruta/$enCurso/terminacion")
  }
  $r = (@(& curl.exe -Z --parallel-immediate @p) | Sort-Object) -join ' '
  Assert-Que 'Dos terminaciones a la vez: se registra una' ($r -eq '201 409') $r

  Write-Host 'Certificados de un período que terminó'
  $script:token = $laura
  foreach ($id in $terminadas) {
    $null = Get-Dato ayudantias "INSERT INTO ayudantia.actividad (id_ayudantia, id_tipo_actividad, fecha, hora_inicio, hora_fin, modalidad, tema) VALUES ($id, 1, '$(Get-Fecha -150)', '08:00', '10:30', 'PRESENCIAL', 'Tutoría')"
  }
  $pendientes = (Invoke-Api GET "$ruta/actividades?estado=PENDIENTE").Cuerpo.contenido
  $estados = @((Invoke-Api POST "$ruta/actividades/revision" @{ decision = 'APROBADA'; actividades = @($pendientes | ForEach-Object { @{ id = $_.id; revision = $_.revision } }) }).Estado)
  foreach ($id in $terminadas) { $estados += (Invoke-Api PUT "$ruta/$id/informe-final" @{ favorable = $true; comentario = 'Cumplió.' }).Estado }
  Assert-Que 'La docente valida las horas y registra los informes finales' (($estados -join ' ') -eq '204 200 200') ($estados -join ' ')
  $r = Send-ALaVez POST "$ruta/certificados" @($decano, $decano) @{ ayudantias = $terminadas; resolucion = $null }
  Assert-Que 'El Decano autoriza los dos certificados juntos, y dos veces a la vez se guarda una' ($r -eq '204 409' -and (Get-Dato ayudantias 'SELECT count(*) FROM ayudantia.certificado') -eq '2') $r
  $script:token = $maria
  $r = Send-ALaVez POST "$ruta/$($terminadas[0])/certificado" @($maria, $maria) $null
  $codigos = [int](Get-Dato ayudantias "SELECT count(*) FROM soporte.archivo WHERE clave LIKE 'certificados/%'")
  Assert-Que 'La ayudante lo pide dos veces a la vez y se genera uno' ($r -eq '200 200' -and $codigos -eq 1) "$r, $codigos archivos"
  $huella = Get-Certificado $terminadas[0] 'c1.pdf'
  Assert-Que 'Lo descarga con Concurso detenido' ([IO.File]::ReadAllText("$temporal\c1.pdf").StartsWith('%PDF'))

  Write-Host 'Concurso y Avisos vuelven'
  Invoke-Compose up -d --wait concurso avisos
  $script:token = $maria
  Assert-Que 'La pérdida inhabilita a la estudiante para postular' (Wait-Hasta { (Invoke-Api GET $condiciones).Cuerpo.motivo -match 'perdiste una ayudant' } 60) (Invoke-Api GET $condiciones).Cuerpo
  $r = Invoke-Api POST '/api/v1/postulaciones' $null (Get-Envio 'b' $segunda.ofertas[0].id $carrera $tipos)
  Assert-Que 'El servidor rechaza su postulación' ($r.Estado -eq 409) "$($r.Estado) $($r.Cuerpo.detail)"
  $llego = Wait-Hasta { @((Invoke-Api GET '/api/v1/avisos').Cuerpo.contenido | Where-Object { $_.enlace -eq "/estudiante/ayudantias/$($enCurso)?ver=cierre" }).Count -eq 1 }
  Assert-Que 'Recibe un solo aviso de la terminación' $llego
  foreach ($quien in @{ t = $coordinador; s = 'coordinador' }, @{ t = $decano; s = 'decano' }) {
    $script:token = $quien.t
    $n = @((Invoke-Api GET '/api/v1/avisos').Cuerpo.contenido | Where-Object { $_.enlace -eq "/$($quien.s)/ayudantias/$($enCurso)?ver=cierre" }).Count
    Assert-Que "Los tres incumplimientos llegan al $($quien.s)" ($n -eq 3) $n
  }

  Write-Host 'Cambia la plantilla del certificado'
  $null = Get-Dato concurso "UPDATE normativa.plantilla_documento SET vigente = false WHERE tipo = 'CERTIFICADO'; INSERT INTO normativa.plantilla_documento (tipo, numero_version, vigente, contenido) SELECT tipo, 2, true, replace(contenido, 'Se certifica que', 'La Facultad certifica que') FROM normativa.plantilla_documento WHERE tipo = 'CERTIFICADO'"
  $null = Wait-Hasta { (Get-Dato ayudantias "SELECT string_agg(numero_version::text, ',') FROM normativa.plantilla_documento WHERE tipo = 'CERTIFICADO' AND vigente") -eq '2' }
  $script:token = $carlos
  $r = Invoke-Api POST "$ruta/$($terminadas[1])/certificado"
  $versiones = Get-Dato ayudantias "SELECT string_agg(numero_version::text, ' ' ORDER BY id_ayudantia) FROM ayudantia.certificado JOIN normativa.plantilla_documento USING (id_plantilla)"
  Assert-Que 'El siguiente certificado usa la nueva y el emitido conserva la suya' ($r.Estado -eq 200 -and $versiones -eq '1 2') "$($r.Estado) $versiones"
  Invoke-Compose up -d --wait --no-deps --force-recreate ayudantias
  $script:token = $maria
  $null = Wait-Hasta { (Invoke-Api GET $ruta).Estado -eq 200 } 40
  Assert-Que 'El primero sigue siendo el mismo archivo después de volver a crear el servicio' ((Get-Certificado $terminadas[0] 'c2.pdf') -eq $huella)
  Test-Descartes
} finally {
  # Solo elimina el ambiente de la prueba
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-incremento8' -and -not $Conservar) { Invoke-Compose down -v }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'COMPOSE_PROFILES' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
