# Comprueba la configuración y las consultas: un reglamento nuevo rige solo lo que se publica después, dos activaciones a la vez dejan una, y los reportes y el historial responden con un servicio detenido.
# Crea un ambiente aparte (proyecto sgac-incremento9) y lo elimina al terminar: no toca el sistema en marcha. Tarda cerca de dos minutos.
# Uso: pruebas\distribuidas\incremento-9.ps1
#      pruebas\distribuidas\incremento-9.ps1 -Conservar    no elimina el ambiente
param([switch]$Conservar)
$env:COMPOSE_PROJECT_NAME = 'sgac-incremento9'
$env:PUERTO_HTTPS = '9343'
$env:PUERTO_HTTP = '8988'
$env:SGAC_PERFILES = 'demo'
$env:COMPOSE_PROFILES = ''
. "$PSScriptRoot\comun.ps1"
$base = 'https://localhost:9343'
$normativa = '/api/v1/normativa'
function Get-Version([int]$Convocatoria) { [int](Get-Dato concurso "SELECT id_version FROM seleccion.convocatoria WHERE id_convocatoria = $Convocatoria") }
function Save-Pdf([string]$Ruta, [string]$Archivo) {
  $estado = & curl.exe -k -s -m 20 -H "Authorization: Bearer $($script:token)" -o "$temporal\$Archivo" -w '%{http_code}' "$base$Ruta"
  $estado -eq '200' -and [IO.File]::ReadAllText("$temporal\$Archivo").StartsWith('%PDF')
}

try {
  Write-Host 'Preparación: una convocatoria publicada con el reglamento actual y una postulación'
  Invoke-Compose up -d --wait
  $gestora = Get-Token 'gabriela.zambrano@uteq.edu.ec'
  $coordinador = Get-Token 'jorge.salazar@uteq.edu.ec'
  $decano = Get-Token 'alonso.murillo@uteq.edu.ec'
  $maria = Get-Token 'maria.rios@uteq.edu.ec'
  $script:token = $coordinador
  $primera = New-Convocatoria 1
  [IO.File]::WriteAllText("$temporal\bueno.pdf", '%PDF-1.4 documento de prueba')
  $tipos = @($primera.version.documentos | Where-Object { $_.obligatorio } | ForEach-Object { $_.id })
  $script:token = $maria
  $carrera = (Invoke-Api GET "/api/v1/postulaciones/condiciones?idConvocatoria=$($primera.id)").Cuerpo.carreras[0].id
  $r = Invoke-Api POST '/api/v1/postulaciones' $null (Get-Envio 'a' $primera.ofertas[0].id $carrera $tipos)
  if ($r.Estado -ne 201) { throw "No se pudo postular: $($r.Estado) $($r.Cuerpo.detail)" }
  $postulacion = [int]$r.Cuerpo.id

  Write-Host 'Reglamento nuevo'
  $script:token = $gestora
  $actual = Get-Version $primera.id
  $copias = @(1, 2 | ForEach-Object { (Invoke-Api POST "$normativa/reglamentos/$actual/copias" @{ nombre = "Reforma de prueba $_" }).Cuerpo.id })
  $activacion = @{ resolucion = @{ organo = 'Consejo Universitario'; numero = 'PRUEBA-R'; fecha = Get-Fecha 0 }; vigenteDesde = Get-Fecha 0 }
  [IO.File]::WriteAllText("$temporal\act.json", ($activacion | ConvertTo-Json), (New-Object Text.UTF8Encoding($false)))
  $p = @()
  foreach ($id in $copias) {
    if ($p.Count) { $p += '--next' }
    $p += @('-k', '-s', '-m', '20', '-H', "Authorization: Bearer $gestora", '-H', 'Content-Type: application/json', '--data-binary', "@$temporal\act.json", '-w', '%{http_code}\n', '-o', "$temporal\v$id.json", "$base$normativa/reglamentos/$id/activacion")
  }
  $r = (@(& curl.exe -Z --parallel-immediate @p) | Sort-Object) -join ' '
  $vigentes = Get-Dato concurso "SELECT count(*) FROM normativa.version_normativa WHERE estado = 'VIGENTE'"
  Assert-Que 'Dos versiones se activan a la vez y queda una sola vigente' ($r -eq '200 400' -and $vigentes -eq '1') "$r, $vigentes vigentes"
  $nueva = [int](Get-Dato concurso "SELECT normativa.fn_version_vigente('CATEDRA')")
  $script:token = $coordinador
  $segunda = New-Convocatoria 1 1
  Assert-Que 'La convocatoria siguiente usa la nueva y la publicada antes conserva la suya' ($nueva -in $copias -and (Get-Version $segunda.id) -eq $nueva -and (Get-Version $primera.id) -eq $actual) "$(Get-Version $primera.id) $(Get-Version $segunda.id)"

  Write-Host 'Días no laborables'
  $cierre = "/api/v1/convocatorias/cierre-propuesto?desde=2031-03-03"
  $antes = (Invoke-Api GET $cierre).Cuerpo.hasta
  $script:token = $gestora
  $r = Invoke-Api POST "$normativa/dias-no-laborables" @{ tipo = 'SUSPENSION'; descripcion = 'Prueba'; desde = '2031-03-04'; hasta = $null }
  $script:token = $coordinador
  $despues = @(1..4 | ForEach-Object { (Invoke-Api GET $cierre).Cuerpo.hasta } | Select-Object -Unique)
  Assert-Que 'El plazo se alarga un día laborable en las dos instancias' ($r.Estado -eq 201 -and $despues.Count -eq 1 -and $despues[0] -gt $antes) "$antes, $despues"

  Write-Host 'Reportes e historial'
  $causal = [int](Get-Dato concurso "SELECT min(id_causal) FROM normativa.causal_terminacion WHERE tipo = 'PERDIDA'")
  $listo = Wait-Hasta { (Get-Dato ayudantias "SELECT (SELECT count(*) FROM normativa.plantilla_documento WHERE tipo = 'REPORTE_HORAS' AND vigente) = 1 AND (SELECT count(*) FROM academico.asignatura) > 0 AND (SELECT count(*) FROM seguridad.usuario WHERE correo IN ('maria.rios@uteq.edu.ec', 'laura.paredes@uteq.edu.ec', 'jorge.salazar@uteq.edu.ec')) = 3") -eq 't' }
  Assert-Que 'La plantilla del reporte de horas llegó sola a Ayudantías' $listo
  $ayudantia = New-Ayudantia $postulacion 'maria.rios@uteq.edu.ec' (Set-BaseDeAyudantias $causal) -30 60
  $null = Get-Dato ayudantias "SET session_replication_role = replica; INSERT INTO ayudantia.actividad (id_ayudantia, id_tipo_actividad, fecha, hora_inicio, hora_fin, modalidad, tema, estado, id_docente, revisada_en) SELECT $ayudantia, 1, '$(Get-Fecha -5)', '08:00', '10:30', 'PRESENCIAL', 'Tutoría', 'APROBADA', id_docente, now() FROM ayudantia.asignacion_docente WHERE id_ayudantia = $ayudantia"
  $estudiante = [int](Get-Dato concurso "SELECT id_estudiante FROM seleccion.postulacion WHERE id_postulacion = $postulacion")
  $horas = "/api/v1/ayudantias/$ayudantia/reporte-de-horas?desde=$(Get-Fecha -30)&hasta=$(Get-Fecha 0)"
  $delConcurso = "/api/v1/historial/$estudiante"
  $deAyudantias = "/api/v1/ayudantias/historial/$estudiante"
  $script:token = $coordinador
  $r = @((Invoke-Api GET $delConcurso).Cuerpo.hechos.tipo) + @((Invoke-Api GET $deAyudantias).Cuerpo.tipo)
  Assert-Que 'El historial reúne la postulación y la designación' (($r -join ' ') -eq 'POSTULACION DESIGNACION') ($r -join ' ')
  $script:token = $decano
  Assert-Que 'El Decano busca al estudiante sin escribir las tildes' ((Invoke-Api GET '/api/v1/historial?texto=maria%20rios').Cuerpo.total -eq 1)

  Invoke-Compose stop concurso
  $script:token = $coordinador
  $r = "$((Invoke-Api GET $delConcurso).Estado) $((Invoke-Api GET $deAyudantias).Estado)"
  Assert-Que 'Con Concurso detenido se consulta lo ocurrido en la ayudantía' ($r -eq '503 200') $r
  $script:token = $maria
  Assert-Que 'La ayudante descarga su reporte de horas con Concurso detenido' (Save-Pdf $horas 'horas.pdf')
  Invoke-Compose up -d --wait concurso
  Invoke-Compose stop ayudantias
  $script:token = $coordinador
  $null = Wait-Hasta { (Invoke-Api GET $delConcurso).Estado -eq 200 }
  $r = "$((Invoke-Api GET $delConcurso).Estado) $((Invoke-Api GET $deAyudantias).Estado)"
  Assert-Que 'Con Ayudantías detenido se consultan las postulaciones' ($r -eq '200 503') $r
  Invoke-Compose up -d --wait ayudantias

  Set-Forzado "UPDATE seleccion.oferta SET estado = 'DESIERTA', consolidada_en = now(), id_consolidada_por = (SELECT id_usuario FROM seguridad.usuario WHERE correo = 'jorge.salazar@uteq.edu.ec') WHERE id_convocatoria = $($primera.id)"
  $reporte = "/api/v1/convocatorias/$($primera.id)/resultados/reporte"
  $r = foreach ($quien in $coordinador, $decano) { $script:token = $quien; Save-Pdf $reporte 'resultados.pdf' }
  Assert-Que 'El coordinador y el Decano descargan el reporte de resultados' ($r -notcontains $false) ($r -join ' ')
  $script:token = $maria
  Assert-Que 'Un estudiante no puede' ((Invoke-Api GET $reporte).Estado -eq 403)
  Test-Descartes
} finally {
  # Solo elimina el ambiente de la prueba
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-incremento9' -and -not $Conservar) { Invoke-Compose down -v }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'COMPOSE_PROFILES' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
