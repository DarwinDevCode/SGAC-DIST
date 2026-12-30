# Ensayo de respaldo y restauración (RNF-015): copia el sistema, elimina todos los datos, restaura y comprueba que sigue trabajando.
# Crea un ambiente aparte (proyecto sgac-respaldo) y lo elimina al terminar: no toca el sistema en marcha. Tarda cerca de dos minutos.
$env:COMPOSE_PROJECT_NAME = 'sgac-respaldo'
$env:PUERTO_HTTPS = '8743'
$env:PUERTO_HTTP = '8388'
$env:SGAC_PERFILES = 'demo'
$env:SGAC_CONCURSO_INSTANCIAS = '1'
. "$PSScriptRoot\comun.ps1"
$base = 'https://localhost:8743'
$copias = "$raiz\tmp\respaldo"

# Cantidad de filas de cada tabla. La auditoría y los eventos se comparan aparte, porque el sistema sigue escribiendo en ellos
function Get-Conteo([string]$Base) {
  $tablas = (Get-Dato $Base "SELECT string_agg(format('SELECT %L AS t, count(*) FROM %I.%I', schemaname || '.' || tablename, schemaname, tablename), ' UNION ALL ' ORDER BY schemaname, tablename) FROM pg_tables WHERE schemaname NOT IN ('pg_catalog', 'information_schema') AND tablename NOT IN ('evento', 'evento_recibido', 'sesion', 'auditoria')")
  Get-Dato $Base "$tablas ORDER BY 1"
}
function Get-Huellas { (docker compose exec -T -w /archivos concurso sh -c 'find . -type f | sort | xargs sha256sum') -join "`n" }

try {
  Write-Host 'Preparación del ambiente'
  Invoke-Compose up -d --wait
  $script:token = Get-Token 'jorge.salazar@uteq.edu.ec'
  $convocatoria = New-Convocatoria
  $script:token = Get-Token 'maria.rios@uteq.edu.ec'
  $detalle = (Invoke-Api GET "/api/v1/convocatorias/$($convocatoria.id)").Cuerpo
  $tipos = @($detalle.version.documentos | Where-Object { $_.obligatorio } | ForEach-Object { $_.id })
  $carrera = (Invoke-Api GET "/api/v1/postulaciones/condiciones?idConvocatoria=$($convocatoria.id)").Cuerpo.carreras[0].id
  [IO.File]::WriteAllText("$temporal\datos.json", (@{ idOferta = $detalle.ofertas[0].id; idCarrera = $carrera; semestre = 6; porcentajeMalla = 62.5; calificacion = 9.1; horasDisponibles = 10; practicaLaboral = $false; documentos = $tipos } | ConvertTo-Json))
  [IO.File]::WriteAllText("$temporal\bueno.pdf", '%PDF-1.4 documento de prueba')
  $p = Invoke-Api POST '/api/v1/postulaciones' $null (@('-F', "datos=@$temporal\datos.json;type=application/json") + @($tipos | ForEach-Object { '-F'; "archivos=@$temporal\bueno.pdf;type=application/pdf" }))
  Assert-Que 'Hay una convocatoria publicada y una postulación con sus documentos' ($p.Estado -eq 201) $p.Estado
  $null = Wait-Hasta { (Get-Dato acceso 'SELECT count(*) FROM soporte.evento WHERE procesado_en IS NULL') -eq '0' }

  Write-Host 'Respaldo con el sistema en marcha'
  $antes = @{}
  foreach ($b in 'acceso', 'concurso', 'ayudantias', 'avisos') { $antes[$b] = Get-Conteo $b }
  $huellas = Get-Huellas
  & "$raiz\infra\respaldar.ps1" -Destino $copias
  $copia = (Get-ChildItem $copias -Directory | Select-Object -Last 1).FullName
  Assert-Que 'La copia tiene las cuatro bases, los archivos y sus huellas' (@(Get-ChildItem $copia -File).Count -eq 7)
  Assert-Que 'El sistema siguió atendiendo' ((Invoke-Api GET '/api/v1/postulaciones').Estado -eq 200)

  Write-Host 'Se pierden todos los datos y se restaura la copia'
  # Un registro posterior a la copia: no debe quedar
  $script:token = Get-Token 'marco.cedeno@uteq.edu.ec'
  $sof = (Invoke-Api GET '/api/v1/carreras').Cuerpo | Where-Object { $_.codigo -eq 'SOF' }
  $null = Invoke-Api POST '/api/v1/asignaturas' @{ idCarrera = $sof.id; codigo = 'POST-1'; nombre = 'Posterior a la copia'; nivel = 1 }
  Invoke-Compose down -v
  & "$raiz\infra\restaurar.ps1" -Copia $copia -SinPreguntar
  foreach ($b in 'acceso', 'concurso', 'ayudantias', 'avisos') { Assert-Que "La base de $b tiene lo mismo que antes" ((Get-Conteo $b) -eq $antes[$b]) (Compare-Object ($antes[$b] -split "`n") ((Get-Conteo $b) -split "`n") | Out-String) }
  Assert-Que 'Los archivos son idénticos' ((Get-Huellas) -eq $huellas -and $huellas)

  Write-Host 'El sistema restaurado sigue trabajando'
  $script:token = Get-Token 'maria.rios@uteq.edu.ec'
  $r = Invoke-Api GET "/api/v1/postulaciones/$($p.Cuerpo.id)"
  Assert-Que 'El estudiante encuentra su postulación y descarga un documento' ($r.Estado -eq 200 -and (Invoke-Api GET "/api/v1/postulaciones/$($p.Cuerpo.id)/documentos/$($r.Cuerpo.documentos[0].id)").Cuerpo -match '^%PDF') $r.Estado
  $r = Invoke-Api POST "/api/v1/postulaciones/$($p.Cuerpo.id)/desistimiento" @{ motivo = 'Prueba' }
  Assert-Que 'Puede desistir: la cuenta del servicio conserva sus permisos' ($r.Estado -eq 200) $r.Estado
  $script:token = Get-Token 'marco.cedeno@uteq.edu.ec'
  $r = Invoke-Api POST '/api/v1/mantenimiento/republicacion'
  Assert-Que 'Se envían de nuevo las cuentas y los catálogos' ($r.Estado -eq 200) $r.Estado
  $r = Invoke-Api POST '/api/v1/asignaturas' @{ idCarrera = $sof.id; codigo = 'REST-1'; nombre = 'Creada tras restaurar'; nivel = 1 }
  Assert-Que 'Un cambio nuevo llega a Concurso' ($r.Estado -eq 201 -and (Wait-Hasta { (Get-Dato concurso "SELECT count(*) FROM academico.asignatura WHERE codigo = 'REST-1'") -eq '1' })) $r.Estado
  Test-Descartes

  Write-Host 'Una copia dañada'
  [IO.File]::AppendAllText("$copia\acceso.dump", 'x')
  $mensaje = try { & "$raiz\infra\restaurar.ps1" -Copia $copia -SinPreguntar; '' } catch { $_.Exception.Message }
  Assert-Que 'Se rechaza sin tocar los datos' ($mensaje -match 'dañada: acceso.dump' -and (Invoke-Api GET '/api/v1/periodos').Estado -eq 200) $mensaje
} finally {
  # Solo elimina el ambiente de la prueba
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-respaldo') { Invoke-Compose down -v }
  Remove-Item -Recurse $copias, $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'SGAC_CONCURSO_INSTANCIAS' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
