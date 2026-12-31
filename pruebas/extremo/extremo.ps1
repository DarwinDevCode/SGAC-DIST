# Recorre los flujos del estudiante, la ayudante, la docente y el coordinador en Chrome y Edge, a 1280 y 360 px, solo con el teclado, y revisa la accesibilidad de cada pantalla.
# Crea un ambiente aparte (proyecto sgac-extremo) y lo elimina al terminar: no toca el sistema en marcha. Necesita Node 22 y las imágenes ya construidas. Tarda cerca de dos minutos.
# Uso: pruebas\extremo\extremo.ps1
#      pruebas\extremo\extremo.ps1 -Conservar    no elimina el ambiente
param([switch]$Conservar)
$env:COMPOSE_PROJECT_NAME = 'sgac-extremo'
$env:PUERTO_HTTPS = '8843'
$env:PUERTO_HTTP = '8488'
$env:SGAC_PERFILES = 'demo'
$env:COMPOSE_PROFILES = ''
. "$PSScriptRoot\..\distribuidas\comun.ps1"
$codigo = 1

# Una ayudantía terminada por renuncia y dos candidatos ficticios a ocupar su cupo
function New-Terminada([int]$Postulacion) {
  $id = New-Ayudantia $Postulacion 'maria.rios@uteq.edu.ec' $asignatura -30 60
  $n = 2000000 + $Postulacion * 10
  $null = Get-Dato ayudantias @"
INSERT INTO seguridad.usuario VALUES ($n + 1, NULL, 'Candidato', 'Primero', 'c$($n)1@uteq.edu.ec', 'ACTIVO', 1), ($n + 2, NULL, 'Candidato', 'Segundo', 'c$($n)2@uteq.edu.ec', 'ACTIVO', 1);
INSERT INTO academico.estudiante VALUES ($n + 1, NULL, 1), ($n + 2, NULL, 1);
INSERT INTO seleccion.postulacion VALUES ($n + 1, 1000000 + $Postulacion, $n + 1, false, 'NO_GANADORA', 1), ($n + 2, 1000000 + $Postulacion, $n + 2, false, 'NO_GANADORA', 1);
INSERT INTO seleccion.resultado VALUES ($n + 1, 32, 2, 1), ($n + 2, 30, 3, 1);
WITH r AS (INSERT INTO soporte.resolucion (organo, numero, fecha) VALUES ('Consejo Directivo', 'PRUEBA-$Postulacion', current_date) RETURNING id_resolucion),
     t AS (INSERT INTO ayudantia.terminacion (id_ayudantia, id_causal, fecha, id_resolucion, id_registrada_por) SELECT $id, 9002, current_date - 1, id_resolucion, $n + 1 FROM r RETURNING id_ayudantia)
UPDATE ayudantia.ayudantia SET estado = 'FINALIZADA_ANTICIPADA' WHERE id_ayudantia IN (SELECT id_ayudantia FROM t);
"@
  $id
}

try {
  Write-Host 'Preparación: una convocatoria abierta, una ayudantía activa y cuatro cupos por reemplazar'
  if (-not (Test-Path "$PSScriptRoot\node_modules")) { cmd /c "npm --prefix `"$PSScriptRoot`" ci --no-audit --no-fund 2>&1" | Select-Object -Last 1 }
  Invoke-Compose up -d --wait
  $listo = Wait-Hasta { [int](Get-Dato ayudantias 'SELECT count(*) FROM academico.asignatura') -gt 0 -and [int](Get-Dato ayudantias 'SELECT count(*) FROM seguridad.usuario') -ge 5 -and [int](Get-Dato concurso 'SELECT count(*) FROM academico.responsable_asignatura') -gt 0 }
  if (-not $listo) { throw 'Los datos ficticios no llegaron a los servicios.' }
  $script:token = Get-Token 'jorge.salazar@uteq.edu.ec'
  $env:SGAC_CONVOCATORIA = (New-Convocatoria 1).id
  $asignatura = Set-BaseDeAyudantias 9001
  $null = Get-Dato ayudantias "INSERT INTO normativa.causal_terminacion VALUES (9002, 9001, 'FINALIZACION', 'Renuncia', 1)"
  $env:SGAC_TERMINADAS = (900011..900014 | ForEach-Object { New-Terminada $_ }) -join ' '
  $env:SGAC_AYUDANTIA = New-Ayudantia 900001 'maria.rios@uteq.edu.ec' $asignatura -30 60
  $env:SGAC_BASE = $base
  $env:SGAC_CLAVE = $conf['SGAC_DEMO_CLAVE']
  Push-Location $PSScriptRoot
  cmd /c 'npx playwright test 2>&1'
  $codigo = $LASTEXITCODE
  Pop-Location
} finally {
  # Solo elimina el ambiente de la prueba
  if ($env:COMPOSE_PROJECT_NAME -eq 'sgac-extremo' -and -not $Conservar) { Invoke-Compose down -v }
  Remove-Item -Recurse $temporal -ErrorAction SilentlyContinue
  'COMPOSE_PROJECT_NAME', 'PUERTO_HTTPS', 'PUERTO_HTTP', 'SGAC_PERFILES', 'COMPOSE_PROFILES', 'SGAC_CONVOCATORIA', 'SGAC_TERMINADAS', 'SGAC_AYUDANTIA', 'SGAC_BASE', 'SGAC_CLAVE' | ForEach-Object { Remove-Item "env:$_" -ErrorAction SilentlyContinue }
}
if ($codigo) { Write-Host 'Algún recorrido falló: en pruebas\extremo\resultados están la captura y la traza' -ForegroundColor Red; exit 1 }
Write-Host 'Todo bien'
