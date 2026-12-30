# Funciones que comparten las pruebas distribuidas. Se carga desde ellas; no hace nada por sí sola.
$ErrorActionPreference = 'Stop'
$raiz = Split-Path (Split-Path $PSScriptRoot)
Set-Location $raiz
$conf = @{}
Get-Content .env -Encoding UTF8 | Where-Object { $_ -match '^([A-Z_]+)=(.*)$' } | ForEach-Object { $conf[$Matches[1]] = $Matches[2] }
$base = "https://localhost:$(if ($env:PUERTO_HTTPS) { $env:PUERTO_HTTPS } else { $conf['PUERTO_HTTPS'] })"
$temporal = New-Item -ItemType Directory -Force "$raiz\tmp\distribuidas"
$script:token = ''
$script:fallas = 0

# Envía una solicitud y devuelve estado, cuerpo y segundos
function Invoke-Api([string]$Metodo, [string]$Ruta, $Cuerpo, [string[]]$Extra = @()) {
  $parametros = @('-k', '-s', '-X', $Metodo, "$base$Ruta", '-o', "$temporal\respuesta.json", '-w', '%{http_code} %{time_total}', '-m', '20', '-D', "$temporal\cabeceras.txt") + $Extra
  if ($script:token) { $parametros += @('-H', "Authorization: Bearer $($script:token)") }
  if ($null -ne $Cuerpo) {
    [IO.File]::WriteAllText("$temporal\solicitud.json", (ConvertTo-Json -InputObject $Cuerpo -Depth 6), (New-Object Text.UTF8Encoding($false)))
    $parametros += @('-H', 'Content-Type: application/json', '--data-binary', "@$temporal\solicitud.json")
  }
  Remove-Item "$temporal\respuesta.json" -ErrorAction SilentlyContinue
  $r = (& curl.exe @parametros) -split ' '
  $script:traza = (Get-Content "$temporal\cabeceras.txt" -ErrorAction SilentlyContinue | Where-Object { $_ -match '^x-traza: ([0-9a-f]{32})$' } | ForEach-Object { $Matches[1] }) -join ''
  $texto = if (Test-Path "$temporal\respuesta.json") { [IO.File]::ReadAllText("$temporal\respuesta.json") } else { '' }
  [pscustomobject]@{ Estado = [int]$r[0]; Segundos = [double]::Parse($r[1], [Globalization.CultureInfo]::InvariantCulture); Cuerpo = $(try { $texto | ConvertFrom-Json } catch { $texto }) }
}
function Assert-Que([string]$Que, [bool]$Cumple, $Detalle = '') {
  if ($Cumple) { Write-Host "  BIEN   $Que" } else { Write-Host "  FALLA  $Que  $Detalle" -ForegroundColor Red; $script:fallas++ }
}
function Wait-Hasta([scriptblock]$Condicion, [int]$Segundos = 45) {
  $fin = (Get-Date).AddSeconds($Segundos)
  while ((Get-Date) -lt $fin) { if (& $Condicion) { return $true }; Start-Sleep -Milliseconds 500 }
  return $false
}
function Get-Dato([string]$Base, [string]$Sql) {
  $filas = docker compose exec -T "bd-$Base" psql -U propietario -d $Base -v ON_ERROR_STOP=1 -tAc $Sql
  if ($LASTEXITCODE) { throw "La consulta falló en la base $($Base): $Sql" }
  $filas -join "`n"
}
function Invoke-Compose {
  $anterior = $ErrorActionPreference
  $ErrorActionPreference = 'Continue'
  $salida = @(docker compose @args 2>&1 | ForEach-Object { "$_" })
  $fallo = $LASTEXITCODE
  $ErrorActionPreference = $anterior
  if ($fallo -and $args[0] -eq 'up') { throw "El ambiente no se levantó: $($salida[-1])" }
}

# Inicia sesión con una cuenta ficticia y devuelve su token
function Get-Token([string]$Correo) {
  $script:token = ''
  $s = Invoke-Api POST '/api/v1/sesion' @{ correo = $Correo; clave = $conf['SGAC_DEMO_CLAVE'] }
  if ($s.Estado -ne 200) { throw "No se pudo iniciar sesión como $($Correo): $($s.Estado). ¿El sistema está en marcha con datos ficticios?" }
  $s.Cuerpo.token
}

function Test-Descartes {
  $colas = @(docker compose exec -T rabbitmq rabbitmqctl list_queues -q name messages | Where-Object { $_ -match 'descartes' })
  Assert-Que 'Las colas de descartes están vacías' ($colas.Count -gt 0 -and -not ($colas | Where-Object { $_ -notmatch '\s0$' })) ($colas -join '; ')
}

# Parámetros de curl para enviar una postulación. $Datos es el nombre de un archivo temporal, distinto si se envían varias a la vez
function Get-Envio([string]$Datos, [int]$Oferta, [int]$Carrera, [int[]]$Tipos, [string]$Archivo = "$temporal\bueno.pdf") {
  $d = @{ idOferta = $Oferta; idCarrera = $Carrera; semestre = 6; porcentajeMalla = 62.5; calificacion = 9.1; horasDisponibles = 10; practicaLaboral = $false; documentos = @($Tipos) }
  [IO.File]::WriteAllText("$temporal\$Datos.json", ($d | ConvertTo-Json -Depth 4), (New-Object Text.UTF8Encoding($false)))
  @('-F', "datos=@$temporal\$Datos.json;type=application/json") + @($Tipos | ForEach-Object { '-F'; "archivos=@$Archivo;type=application/pdf" })
}

# Convocatorias que creó la prueba, para borrarlas al final
$creadas = New-Object Collections.Generic.List[int]

# Publica una convocatoria con las primeras asignaturas de la carrera y devuelve su detalle. Usa el token del coordinador.
# Una asignatura no puede estar en dos convocatorias del período: $Omitir salta las que ya se usaron
function New-Convocatoria([int]$Asignaturas = 2, [int]$Omitir = 0) {
  $hoy = (Get-Date).ToString('yyyy-MM-dd')
  $o = (Invoke-Api GET '/api/v1/convocatorias/opciones').Cuerpo
  $c = @{ tipo = 'EXTRAORDINARIA'; idPeriodo = ($o.periodos | Where-Object { $_.vigente }).id; inscripcionDesde = $hoy; revision = 0; calendario = @()
    inscripcionHasta = (Invoke-Api GET "/api/v1/convocatorias/cierre-propuesto?desde=$hoy").Cuerpo.hasta; oposicionPrevista = (Get-Date).AddDays(30).ToString('yyyy-MM-dd')
    ofertas = @($o.asignaturas | Select-Object -Skip $Omitir -First $Asignaturas | ForEach-Object { @{ idAsignatura = $_.id; idModalidad = $o.version.modalidades[0].id; horasSemanales = 5; cupos = 1 } }) }
  $r = Invoke-Api POST '/api/v1/convocatorias' $c
  if ($r.Estado -ne 201) { throw "No se pudo crear la convocatoria: $($r.Estado) $($r.Cuerpo.detail)" }
  $creadas.Add($r.Cuerpo.id)
  $ruta = "/api/v1/convocatorias/$($r.Cuerpo.id)"
  [IO.File]::WriteAllText("$temporal\bases.pdf", '%PDF-1.4 bases de prueba')
  $c.revision = (Invoke-Api PUT "$ruta/bases" $null @('-F', "archivo=@$temporal\bases.pdf;type=application/pdf")).Cuerpo.revision
  $r = Invoke-Api POST "$ruta/publicacion" $c
  if ($r.Estado -ne 200) { throw "No se pudo publicar la convocatoria: $($r.Estado) $($r.Cuerpo.detail)" }
  $r.Cuerpo
}

# Una convocatoria publicada no se puede borrar desde el sistema. Aquí se borran solo las que creó la prueba, con sus postulaciones y archivos
function Remove-Convocatorias {
  if (-not $creadas.Count) { return }
  $ids = $creadas -join ','
  $archivos = "SELECT id_archivo_bases FROM seleccion.convocatoria WHERE id_convocatoria IN ($ids) UNION SELECT d.id_archivo FROM seleccion.documento_postulacion d JOIN seleccion.postulacion USING (id_postulacion) JOIN seleccion.oferta USING (id_oferta) WHERE id_convocatoria IN ($ids)"
  $claves = @((Get-Dato concurso "SELECT clave FROM soporte.archivo WHERE id_archivo IN ($archivos)") -split "`n" | Where-Object { $_ -match '^[a-z]+/[0-9a-f-]{36}$' })
  $eventos = (Get-Dato concurso "SELECT string_agg(quote_literal(uid), ',') FROM soporte.evento WHERE (datos->'datos'->>'idConvocatoria')::int IN ($ids) OR (datos->'datos'->>'idPostulacion')::int IN (SELECT id_postulacion FROM seleccion.postulacion JOIN seleccion.oferta USING (id_oferta) WHERE id_convocatoria IN ($ids))").Trim()
  if ($eventos) { $null = Get-Dato avisos "DELETE FROM soporte.aviso WHERE id_evento IN ($eventos)" }
  $null = Get-Dato concurso @"
SET session_replication_role = replica;
CREATE TEMP TABLE a AS $archivos;
CREATE TEMP TABLE p AS SELECT id_postulacion FROM seleccion.postulacion JOIN seleccion.oferta USING (id_oferta) WHERE id_convocatoria IN ($ids);
DELETE FROM seleccion.verificacion_requisito WHERE id_postulacion IN (SELECT id_postulacion FROM p);
DELETE FROM seleccion.aval_docente WHERE id_postulacion IN (SELECT id_postulacion FROM p);
DELETE FROM seleccion.documento_postulacion WHERE id_postulacion IN (SELECT id_postulacion FROM p);
DELETE FROM seleccion.postulacion WHERE id_postulacion IN (SELECT id_postulacion FROM p);
DELETE FROM seleccion.oferta WHERE id_convocatoria IN ($ids);
DELETE FROM seleccion.modificacion_convocatoria WHERE id_convocatoria IN ($ids);
DELETE FROM seleccion.convocatoria WHERE id_convocatoria IN ($ids);
DELETE FROM soporte.archivo WHERE id_archivo IN (SELECT id_archivo_bases FROM a);
"@
  if ($claves.Count) { docker compose exec -T -w /archivos concurso rm -f @claves }
  $creadas.Clear()
}

# --- Concurso. Solo en un ambiente aparte: mueve fechas y estados que el sistema no deja cambiar ---

function Set-Comision([int]$Convocatoria) {
  $c = (Invoke-Api GET "/api/v1/convocatorias/$Convocatoria/comision").Cuerpo
  $quienes = 'Murillo', 'Paredes', 'Salazar'
  $i = 0
  $integrantes = @($c.cargos | ForEach-Object { $q = $quienes[$i++]; @{ idCargo = $_.id; idUsuario = @($c.candidatos | Where-Object { $_.nombre -match $q })[0].id } })
  Invoke-Api PUT "/api/v1/convocatorias/$Convocatoria/comision" @{ resolucion = @{ organo = 'Consejo Directivo'; numero = "PRUEBA-$Convocatoria"; fecha = (Get-Date).ToString('yyyy-MM-dd') }; integrantes = $integrantes }
}
# El calendario real toma semanas: la prueba mueve las fechas y admite las postulaciones directamente en su propia base
function Set-Forzado([string]$Sql) { $null = Get-Dato concurso "SET session_replication_role = replica; $Sql" }
function Stop-Inscripcion([int]$Convocatoria) { Set-Forzado "UPDATE seleccion.convocatoria SET inscripcion_desde = current_date - 10, inscripcion_hasta = current_date - 1, oposicion_prevista = current_date WHERE id_convocatoria = $Convocatoria" }
function Get-Rubro([string]$Modo, [string]$Literal) { [int](Get-Dato concurso "SELECT id_rubro FROM normativa.rubro JOIN normativa.componente_evaluacion USING (id_componente) WHERE modo_calificacion = '$Modo' AND literal = '$Literal'") }
function Get-Componente([string]$Modo) { [int](Get-Dato concurso "SELECT id_componente FROM normativa.componente_evaluacion WHERE modo_calificacion = '$Modo'") }
function New-Rubro([int]$Id, $Valor) { @{ idRubro = $Id; datos = @(@{ valor = $Valor }) } }
# Envía lo mismo dos veces a la vez, con dos personas, y devuelve los dos estados
function Send-ALaVez([string]$Metodo, [string]$Ruta, [string[]]$Personas, $Cuerpo) {
  [IO.File]::WriteAllText("$temporal\igual.json", (ConvertTo-Json -InputObject $Cuerpo -Depth 6), (New-Object Text.UTF8Encoding($false)))
  $p = @()
  foreach ($quien in $Personas) {
    if ($p.Count) { $p += '--next' }
    $p += @('-k', '-s', '-m', '20', '-X', $Metodo, '-H', "Authorization: Bearer $quien", '-H', 'Content-Type: application/json', '--data-binary', "@$temporal\igual.json", '-w', '%{http_code}\n', '-o', "$temporal\r$($p.Count).json", "$base$Ruta")
  }
  (@(& curl.exe -Z --parallel-immediate @p) | Sort-Object) -join ' '
}

# --- Ayudantías. Solo en un ambiente aparte: crea directamente en su base lo que habría llegado con los resultados de un concurso ---

# Registra una versión del reglamento con su modalidad y la causal indicada, y devuelve una asignatura de la carrera del coordinador
function Set-BaseDeAyudantias([int]$Causal) {
  $null = Get-Dato ayudantias "INSERT INTO normativa.version_normativa VALUES (9001, 'Prueba', 25, 1, 'MENSUAL', 2, 1); INSERT INTO normativa.modalidad VALUES (9001, 9001, 'Docencia', 5, 10, false, 1); INSERT INTO normativa.causal_terminacion VALUES ($Causal, 9001, 'PERDIDA', 'Incumplimiento reiterado', 1)"
  [int](Get-Dato ayudantias "SELECT min(id_asignatura) FROM academico.asignatura WHERE id_carrera = (SELECT id_carrera FROM seguridad.usuario_rol JOIN seguridad.usuario USING (id_usuario) WHERE correo = 'jorge.salazar@uteq.edu.ec' AND id_carrera IS NOT NULL LIMIT 1)")
}
function Get-Fecha([int]$Dias) { (Get-Date).Date.AddDays($Dias).ToString('yyyy-MM-dd') }
# Crea en la base de Ayudantías una ayudantía activa con todo lo que habría llegado en los resultados, y devuelve su identificador
function New-Ayudantia([int]$Postulacion, [string]$Correo, [int]$Asignatura, [int]$Desde, [int]$Hasta) {
  $creada = Get-Dato ayudantias @"
INSERT INTO academico.periodo_academico VALUES (1000000 + $Postulacion, 'Prueba $Postulacion', '$(Get-Fecha $Desde)', '$(Get-Fecha $Hasta)', false, 1);
INSERT INTO seleccion.convocatoria SELECT 1000000 + $Postulacion, 1000000 + $Postulacion, id_carrera, 9001, 'Prueba', 'RESULTADOS_PUBLICADOS', 1 FROM academico.asignatura WHERE id_asignatura = $Asignatura;
INSERT INTO seleccion.oferta VALUES (1000000 + $Postulacion, 1000000 + $Postulacion, $Asignatura, 9001, 6.5, 1, 'CONSOLIDADA', 1);
INSERT INTO seleccion.postulacion SELECT $Postulacion, 1000000 + $Postulacion, id_usuario, false, 'GANADORA', 1 FROM seguridad.usuario WHERE correo = '$Correo';
INSERT INTO seleccion.resultado VALUES ($Postulacion, 35, 1, 1);
WITH d AS (SELECT id_usuario FROM seguridad.usuario WHERE correo = 'laura.paredes@uteq.edu.ec'),
     a AS (INSERT INTO ayudantia.ayudantia (id_postulacion, id_modalidad, horas_semanales, fecha_inicio, id_designada_por) SELECT $Postulacion, 9001, 6.5, '$(Get-Fecha $Desde)', id_usuario FROM d RETURNING id_ayudantia)
INSERT INTO ayudantia.asignacion_docente (id_ayudantia, id_docente, desde) SELECT id_ayudantia, id_usuario, '$(Get-Fecha $Desde)' FROM a, d RETURNING id_ayudantia;
"@
  [int](@($creada -split "`n") -match '^\d+$')[-1]
}
