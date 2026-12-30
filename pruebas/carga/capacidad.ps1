# Mide cuántas solicitudes por segundo atiende un ambiente que está en otro equipo (RNF-020). El procedimiento está en docs/desarrollo/MEDICIONES.md.
# Uso: pruebas\carga\capacidad.ps1 -Url https://SERVIDOR:8643 -Convocatoria 1
param([Parameter(Mandatory)][string]$Url, [Parameter(Mandatory)][int]$Convocatoria, [int]$Segundos = 20)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path (Split-Path $PSScriptRoot)
$salida = New-Item -ItemType Directory -Force "$raiz\tmp\carga"
Remove-Item "$salida\resultado.json" -ErrorAction SilentlyContinue
$env:CLAVE = (Get-Content "$raiz\.env" -Encoding UTF8 | Where-Object { $_ -match '^SGAC_DEMO_CLAVE=' }) -replace '^SGAC_DEMO_CLAVE='
try {
  docker run --rm -e CLAVE -e MODO=capacidad -e "URL=$Url" -e "CONVOCATORIA=$Convocatoria" -e "SEGUNDOS=$Segundos" -v "$PSScriptRoot`:/guiones:ro" -v "$salida`:/salida" grafana/k6:2.4.0 run --quiet /guiones/postulaciones.js
} finally { Remove-Item env:CLAVE }
if (-not (Test-Path "$salida\resultado.json")) { throw 'k6 no entregó resultados' }
$r = (Get-Content "$salida\resultado.json" -Raw | ConvertFrom-Json)
"{0:N0} solicitudes por segundo; el 95 % tarda {1:N0} ms; {2:N2} % de errores" -f ($r.consulta.count / $Segundos), $r.consulta.'p(95)', (100 * $r.consultasConError)
