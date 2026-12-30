# Comprueba la designación: dos a la vez para un cupo, con Concurso detenido, y qué pasa si el resultado se corrige después.
# Crea un ambiente aparte (proyecto sgac-incremento6) y lo elimina al terminar: no toca el sistema en marcha. Tarda cerca de dos minutos.
# Uso: pruebas\distribuidas\incremento-6.ps1
#      pruebas\distribuidas\incremento-6.ps1 -Conservar    no elimina el ambiente
param([switch]$Conservar)
$env:COMPOSE_PROJECT_NAME = 'sgac-incremento6'
$env:PUERTO_HTTPS = '9043'
$env:PUERTO_HTTP = '8688'
$env:SGAC_PERFILES = 'demo'
$env:COMPOSE_PROFILES = ''
. "$PSScriptRoot\comun.ps1"
$base = 'https://localhost:9043'
$sel = '/api/v1/seleccion'
$ruta = '/api/v1/ayudantias'
function New-Designacion($Propuesta) {
  @{ idPostulacion = $Propuesta.idPostulacion; idModalidad = $Propuesta.idModalidad; horasSemanales = $Propuesta.horasSemanales; idDocente = $Propuesta.idDocente; fechaInicio = $Propuesta.fechaInicio }
}

try {
  Write-Host 'Preparación: un concurso con resultados publicados'
  Invoke-Compose up -d --wait
  $coordinador = Get-Token 'jorge.salazar@uteq.edu.ec'
  $presidente = Get-Token 'alonso.murillo@uteq.edu.ec'
  $laura = Get-Token 'laura.paredes@uteq.edu.ec'
  $maria = Get-Token 'maria.rios@uteq.edu.ec'
  $carlos = Get-Token 'carlos.andrade@uteq.edu.ec'
  $script:token = $coordinador
  $convocatoria = New-Convocatoria 1
  $oferta = $convocatoria.ofertas[0].id
  $null = Set-Comision $convocatoria.id
  [IO.File]::WriteAllText("$temporal\bueno.pdf", '%PDF-1.4 documento de prueba')
  $tipos = @($convocatoria.version.documentos | Where-Object { $_.obligatorio } | ForEach-Object { $_.id })
  $ids = @()
  foreach ($quien in $maria, $carlos) {
    $script:token = $quien
    $carrera = (Invoke-Api GET "/api/v1/postulaciones/condiciones?idConvocatoria=$($convocatoria.id)").Cuerpo.carreras[0].id
    $ids += (Invoke-Api POST '/api/v1/postulaciones' $null (Get-Envio 'a' $oferta $carrera $tipos)).Cuerpo.id
  }
  Set-Forzado "UPDATE seleccion.postulacion SET estado = 'ADMITIDA' WHERE id_oferta = $oferta; INSERT INTO seleccion.oposicion (id_postulacion, tema, fecha_hora, lugar, citado_en, id_registrado_por) SELECT id_postulacion, 'Tema', now() - interval '1 hour', 'Aula 1', now() - interval '10 days', (SELECT id_usuario FROM seguridad.usuario WHERE correo = 'laura.paredes@uteq.edu.ec') FROM seleccion.postulacion WHERE id_oferta = $oferta"
  Stop-Inscripcion $convocatoria.id
  $meritos = Get-Componente 'UNICA'; $oposicion = Get-Componente 'PROMEDIO'
  $ma = Get-Rubro 'UNICA' 'a'; $mb = Get-Rubro 'UNICA' 'b'
  $oa = Get-Rubro 'PROMEDIO' 'a'; $ob = Get-Rubro 'PROMEDIO' 'b'; $oc = Get-Rubro 'PROMEDIO' 'c'
  $script:token = $presidente
  $estados = @(foreach ($id in $ids) { (Invoke-Api PUT "$sel/postulaciones/$id/calificaciones/$meritos" @((New-Rubro $ma '9'), (New-Rubro $mb $(if ($id -eq $ids[0]) { '9.5' } else { '8.5' })))).Estado })
  foreach ($quien in $presidente, $laura, $coordinador) {
    $script:token = $quien
    foreach ($id in $ids) { $estados += (Invoke-Api PUT "$sel/postulaciones/$id/calificaciones/$oposicion" @((New-Rubro $oa '9'), (New-Rubro $ob '4'), (New-Rubro $oc '5'))).Estado }
  }
  $script:token = $presidente
  $estados += (Invoke-Api POST "$sel/ofertas/$oferta/cierre" @{ orden = $ids; desempates = @() }).Estado
  $script:token = $coordinador
  $resolucion = @{ organo = 'Consejo Directivo'; numero = 'PRUEBA-R'; fecha = (Get-Date).ToString('yyyy-MM-dd') }
  $estados += (Invoke-Api POST "/api/v1/convocatorias/$($convocatoria.id)/resultados" @{ resolucion = $resolucion }).Estado
  Assert-Que 'El concurso se califica, se cierra y se publica' (-not ($estados | Where-Object { $_ -ne 200 })) ($estados -join ' ')
  Assert-Que 'La ganadora aparece por designar, con los catálogos que llegaron solos' (Wait-Hasta { (Invoke-Api GET "$ruta/por-designar").Cuerpo.total -eq 1 })

  Write-Host 'Designación con Concurso detenido'
  Invoke-Compose stop concurso
  $script:token = $maria
  Assert-Que 'La estudiante aún no es ayudante' ((Invoke-Api GET $ruta).Cuerpo.total -eq 0)
  $script:token = $coordinador
  $propuesta = (Invoke-Api GET "$ruta/por-designar/$($ids[0])").Cuerpo
  Assert-Que 'Se propone al docente responsable y las horas de la convocatoria' ($propuesta.idDocente -and $propuesta.horasSemanales -eq 5 -and -not $propuesta.impedimento) $propuesta
  $r = Send-ALaVez POST $ruta @($coordinador, $coordinador) (New-Designacion $propuesta)
  Assert-Que 'Dos designaciones a la vez de la misma persona: se registra una' ($r -eq '201 404') $r
  $script:token = $maria
  $suya = (Invoke-Api GET $ruta).Cuerpo
  Assert-Que 'La estudiante ve su ayudantía activa' ($suya.total -eq 1 -and $suya.contenido[0].estado -eq 'ACTIVA') $suya.total
  $id = $suya.contenido[0].id
  $script:token = $coordinador
  $cambio = (Invoke-Api GET "$ruta/$id").Cuerpo.cambio
  $r = Invoke-Api POST "$ruta/$id/docentes" @{ idDocente = $cambio.docentes[0].id; desde = $cambio.desde; motivo = 'Licencia' }
  Assert-Que 'El coordinador cambia al docente responsable' ($r.Estado -eq 200 -and $r.Cuerpo.docentes.Count -eq 2) "$($r.Estado) $($r.Cuerpo.detail)"
  $r = Invoke-Api GET '/api/v1/convocatorias'
  Assert-Que 'Concurso seguía detenido y lo informa' ($r.Estado -eq 503) $r.Estado
  Invoke-Compose up -d --wait concurso

  Write-Host 'Corrección del resultado después de designar'
  $script:token = $presidente
  $correccion = @{ idComponente = $meritos; rubros = @((New-Rubro $ma '7.2'), (New-Rubro $mb '7.2')); motivo = 'La nota se copió mal del historial.'; orden = @($ids[1], $ids[0]); desempates = @(); resolucion = $resolucion }
  $null = Wait-Hasta { (Invoke-Api GET '/api/v1/seleccion').Estado -eq 200 } 40
  $r = Invoke-Api POST "$sel/postulaciones/$($ids[0])/correcciones" $correccion
  Assert-Que 'La comisión corrige la nota y cambia el ganador' ($r.Estado -eq 200) "$($r.Estado) $($r.Cuerpo.detail) $($r.Cuerpo.errores)"
  $script:token = $coordinador
  Assert-Que 'La ayudantía lo indica al coordinador' (Wait-Hasta { (Invoke-Api GET "$ruta/$id").Cuerpo.resultadoCorregido })
  $propuesta = (Invoke-Api GET "$ruta/por-designar/$($ids[1])").Cuerpo
  Assert-Que 'El nuevo ganador espera un cupo libre' ($propuesta.impedimento -match 'cupos') $propuesta.impedimento
  $r = Invoke-Api POST $ruta (New-Designacion $propuesta)
  Assert-Que 'No se designa a más personas que cupos' ($r.Estado -eq 409) $r.Estado

  Write-Host 'Dos ganadores a la vez para un solo cupo'
  $null = Get-Dato ayudantias "SET session_replication_role = replica; DELETE FROM ayudantia.asignacion_docente; DELETE FROM ayudantia.ayudantia; UPDATE seleccion.postulacion SET estado = 'GANADORA'"
  $p = @()
  foreach ($x in 0, 1) {
    $d = New-Designacion $propuesta; $d.idPostulacion = $ids[$x]
    [IO.File]::WriteAllText("$temporal\d$x.json", ($d | ConvertTo-Json), (New-Object Text.UTF8Encoding($false)))
    if ($x) { $p += '--next' }
    $p += @('-k', '-s', '-m', '20', '-X', 'POST', '-H', "Authorization: Bearer $coordinador", '-H', 'Content-Type: application/json', '--data-binary', "@$temporal\d$x.json", '-w', '%{http_code}\n', '-o', "$temporal\rd$x.json", "$base$ruta")
  }
  $r = (@(& curl.exe -Z --parallel-immediate @p) | Sort-Object) -join ' '
  Assert-Que 'Solo una se registra' ($r -eq '201 409' -and (Get-Dato ayudantias 'SELECT count(*) FROM ayudantia.ayudantia') -eq '1') $r

  Write-Host 'Ayudantías detenido'
  Invoke-Compose stop ayudantias
  Assert-Que 'Lo demás sigue funcionando' ((Invoke-Api GET '/api/v1/convocatorias').Estado -eq 200 -and (Invoke-Api GET $ruta).Estado -eq 503)
  Test-Descartes
} finally {
  # Solo elimina el ambiente de la prueba
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-incremento6' -and -not $Conservar) { Invoke-Compose down -v }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'COMPOSE_PROFILES' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
