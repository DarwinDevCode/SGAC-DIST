# Comprueba el seguimiento con Acceso, Concurso y Avisos detenidos: dos registros y dos revisiones a la vez, un solo aviso al volver y evidencias que sobreviven al servicio.
# Crea un ambiente aparte (proyecto sgac-incremento7) y lo elimina al terminar: no toca el sistema en marcha. Tarda cerca de dos minutos.
# Uso: pruebas\distribuidas\incremento-7.ps1
#      pruebas\distribuidas\incremento-7.ps1 -Conservar    no elimina el ambiente
param([switch]$Conservar)
$env:COMPOSE_PROJECT_NAME = 'sgac-incremento7'
$env:PUERTO_HTTPS = '9143'
$env:PUERTO_HTTP = '8788'
$env:SGAC_PERFILES = 'demo'
$env:COMPOSE_PROFILES = ''
. "$PSScriptRoot\comun.ps1"
$base = 'https://localhost:9143'
$ruta = '/api/v1/ayudantias'
$hoy = (Get-Date).Date
$mes = $hoy.AddDays(1 - $hoy.Day).AddMonths(-1)
# Primer lunes del mes pasado
$lunes = $mes.AddDays((8 - [int]$mes.DayOfWeek) % 7)
function Get-Dia([int]$Mas) { $lunes.AddDays($Mas).ToString('yyyy-MM-dd') }
# Parámetros de curl para registrar una actividad con su evidencia
function Get-Registro([string]$Nombre, [string]$Dia, [string]$Inicio, [string]$Fin) {
  $d = @{ fecha = $Dia; horaInicio = $Inicio; horaFin = $Fin; modalidad = 'PRESENCIAL'; idTipoActividad = 1; tema = "Prueba $Nombre"; numAsistentes = 10 }
  [IO.File]::WriteAllText("$temporal\$Nombre.json", ($d | ConvertTo-Json), (New-Object Text.UTF8Encoding($false)))
  @('-F', "datos=@$temporal\$Nombre.json;type=application/json", '-F', "archivos=@$temporal\hoja.pdf;type=application/pdf")
}

try {
  Write-Host 'Preparación: una ayudantía que empezó el mes pasado'
  Invoke-Compose up -d --wait
  $laura = Get-Token 'laura.paredes@uteq.edu.ec'
  $maria = Get-Token 'maria.rios@uteq.edu.ec'
  [IO.File]::WriteAllText("$temporal\hoja.pdf", '%PDF-1.4 hoja de asistencia')
  $listo = Wait-Hasta { (Get-Dato ayudantias "SELECT (SELECT count(*) FROM academico.asignatura) > 0 AND (SELECT count(*) FROM seguridad.usuario WHERE correo IN ('maria.rios@uteq.edu.ec', 'laura.paredes@uteq.edu.ec')) = 2") -eq 't' }
  Assert-Que 'Las personas y los catálogos llegaron solos' $listo
  # El concurso y la designación se prueban en incremento-6. Aquí la ayudantía se crea directamente en su base, con fecha anterior
  $creada = Get-Dato ayudantias @"
INSERT INTO normativa.version_normativa VALUES (9001, 'Prueba', 25, 1, 'MENSUAL', 2, 1);
INSERT INTO normativa.modalidad VALUES (9001, 9001, 'Docencia', 5, 10, false, 1);
INSERT INTO academico.periodo_academico VALUES (9001, 'Prueba', '$($mes.ToString('yyyy-MM-dd'))', '$($hoy.AddDays(60).ToString('yyyy-MM-dd'))', false, 1);
INSERT INTO seleccion.convocatoria SELECT 9001, 9001, id_carrera, 9001, 'Prueba', 'RESULTADOS_PUBLICADOS', 1 FROM academico.asignatura ORDER BY id_asignatura LIMIT 1;
INSERT INTO seleccion.oferta SELECT 9001, 9001, id_asignatura, 9001, 6.5, 1, 'CONSOLIDADA', 1 FROM academico.asignatura ORDER BY id_asignatura LIMIT 1;
INSERT INTO seleccion.postulacion SELECT 9001, 9001, id_usuario, false, 'GANADORA', 1 FROM seguridad.usuario WHERE correo = 'maria.rios@uteq.edu.ec';
INSERT INTO seleccion.resultado VALUES (9001, 35, 1, 1);
WITH d AS (SELECT id_usuario FROM seguridad.usuario WHERE correo = 'laura.paredes@uteq.edu.ec'),
     a AS (INSERT INTO ayudantia.ayudantia (id_postulacion, id_modalidad, horas_semanales, fecha_inicio, id_designada_por) SELECT 9001, 9001, 6.5, '$($mes.ToString('yyyy-MM-dd'))', id_usuario FROM d RETURNING id_ayudantia)
INSERT INTO ayudantia.asignacion_docente (id_ayudantia, id_docente, desde) SELECT id_ayudantia, id_usuario, '$($mes.ToString('yyyy-MM-dd'))' FROM a, d RETURNING id_ayudantia;
"@
  $id = [int](@($creada -split "`n") -match '^\d+$')[-1]

  Write-Host 'Acceso, Concurso y Avisos detenidos: el seguimiento continúa'
  Invoke-Compose stop acceso concurso avisos
  $script:token = $maria
  $semana = @(@{ fecha = Get-Dia 0; horaInicio = '08:00'; horaFin = '10:00'; actividadPrevista = 'Tutoría'; lugar = 'Laboratorio 2' })
  $r = Invoke-Api PUT "$ruta/$id/planificacion/$(Get-Dia 0)" $semana
  Assert-Que 'La ayudante planifica una semana' ($r.Estado -eq 200 -and $r.Cuerpo.sesiones.Count -eq 1) "$($r.Estado) $($r.Cuerpo.detail)"
  $registro = Get-Registro 'a' (Get-Dia 0) '08:00' '10:00'
  $p = @()
  foreach ($x in 0, 1) {
    if ($x) { $p += '--next' }
    $p += @('-k', '-s', '-m', '20', '-H', "Authorization: Bearer $maria") + $registro + @('-w', '%{http_code}\n', '-o', "$temporal\ra$x.json", "$base$ruta/$id/actividades")
  }
  $r = (@(& curl.exe -Z --parallel-immediate @p) | Sort-Object) -join ' '
  Assert-Que 'La misma actividad enviada dos veces a la vez se registra una' ($r -match '^201 4\d\d$' -and (Get-Dato ayudantias 'SELECT count(*) FROM ayudantia.actividad') -eq '1') $r
  $r = Invoke-Api POST "$ruta/$id/actividades" $null (Get-Registro 'b' (Get-Dia 1) '08:00' '09:30')
  Assert-Que "Registra otra con su evidencia ($($r.Segundos) s)" ($r.Estado -eq 201 -and $r.Cuerpo.evidencias.Count -eq 1) "$($r.Estado) $($r.Cuerpo.detail)"
  $evidencia = "$ruta/actividades/$($r.Cuerpo.id)/evidencias/$($r.Cuerpo.evidencias[0].id)"

  $script:token = $laura
  $pendientes = (Invoke-Api GET "$ruta/actividades?estado=PENDIENTE").Cuerpo
  Assert-Que 'La docente ve las dos por validar' ($pendientes.total -eq 2) $pendientes.total
  $revision = @{ decision = 'APROBADA'; actividades = @($pendientes.contenido | ForEach-Object { @{ id = $_.id; revision = $_.revision } }) }
  $r = Send-ALaVez POST "$ruta/actividades/revision" @($laura, $laura) $revision
  Assert-Que 'Dos aprobaciones a la vez: se guarda una' ($r -eq '204 409') $r
  $script:token = $maria
  $avance = (Invoke-Api GET "$ruta/$id/avance").Cuerpo
  Assert-Que 'Las horas validadas son las aprobadas' ($avance.aprobadas -eq 3.5 -and $avance.planificadas -eq 2) $avance
  $informe = Invoke-Api POST "$ruta/$id/informes" @{ desde = $mes.ToString('yyyy-MM-dd'); resumen = 'Se dieron tutorías.' }
  Assert-Que 'Envía el informe del mes con las dos actividades' ($informe.Estado -eq 201 -and $informe.Cuerpo.actividades.Count -eq 2) "$($informe.Estado) $($informe.Cuerpo.detail) $($informe.Cuerpo.errores)"
  $script:token = $laura
  $r = Send-ALaVez POST "$ruta/informes/$($informe.Cuerpo.id)/revision" @($laura, $laura) @{ decision = 'APROBADO'; revision = $informe.Cuerpo.revision }
  Assert-Que 'Dos aprobaciones del informe a la vez: se guarda una' ($r -eq '200 409') $r

  Write-Host 'Avisos vuelve'
  Invoke-Compose start avisos
  $script:token = $maria
  # Se comprueba la misma lectura que lo encontró: al volver un servicio, el gateway puede tardar unos segundos más en dejar pasar todas las solicitudes
  $llego = Wait-Hasta { $script:avisos = @((Invoke-Api GET '/api/v1/avisos').Cuerpo.contenido | Where-Object { $_.titulo -match 'informe' }); $avisos.Count -gt 0 } 60
  Assert-Que 'La ayudante recibe un solo aviso, con su informe' ($llego -and $avisos.Count -eq 1 -and $avisos[0].enlace -eq "/estudiante/ayudantias/$id/informes/$($informe.Cuerpo.id)") ($avisos | ForEach-Object { $_.enlace })

  Write-Host 'El servicio se vuelve a crear'
  Invoke-Compose up -d --wait --no-deps --force-recreate ayudantias
  $script:token = $laura
  $null = Wait-Hasta { (Invoke-Api GET $ruta).Estado -eq 200 } 40
  $r = Invoke-Api GET $evidencia
  Assert-Que 'La evidencia sigue disponible y es la misma' ($r.Estado -eq 200 -and $r.Cuerpo -eq '%PDF-1.4 hoja de asistencia') $r.Estado
  Test-Descartes
} finally {
  # Solo elimina el ambiente de la prueba
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-incremento7' -and -not $Conservar) { Invoke-Compose down -v }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'COMPOSE_PROFILES' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($script:fallas) { Write-Host "$($script:fallas) comprobaciones fallaron" -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
