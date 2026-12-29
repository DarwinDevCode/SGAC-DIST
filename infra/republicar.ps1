# Pide que se envíen de nuevo las cuentas, los catálogos y los resultados publicados, para un servicio que se agregó después o que perdió su copia.
# Uso: infra\republicar.ps1    (pide el correo y la contraseña de un administrador)
$ErrorActionPreference = 'Stop'
$puerto = (Get-Content (Join-Path (Split-Path $PSScriptRoot) '.env') | Where-Object { $_ -match '^PUERTO_HTTPS=' }).Split('=')[1]
$cuenta = Get-Credential -Message 'Correo y contraseña de un administrador del SGAC'
$datos = @{ correo = $cuenta.UserName; clave = $cuenta.GetNetworkCredential().Password } | ConvertTo-Json -Compress
# Los datos van por la entrada estándar: así no quedan a la vista en la lista de procesos
$OutputEncoding = New-Object Text.UTF8Encoding($false)
$sesion = $datos | & curl.exe -k -s -X POST "https://localhost:$puerto/api/v1/sesion" -H 'Content-Type: application/json' --data-binary '@-' | ConvertFrom-Json
if (-not $sesion.token) { throw "No se pudo iniciar sesión. $($sesion.detail)" }
function Send-DeNuevo([string]$Ruta) {
  $r = "header = `"Authorization: Bearer $($sesion.token)`"" | & curl.exe -k -s -X POST "https://localhost:$puerto/api/v1/$Ruta/republicacion" -K - | ConvertFrom-Json
  if ($null -eq $r.eventos) { throw "No se pudo completar. $($r.detail)" }
  $r.eventos
}
$cuentas = Send-DeNuevo 'mantenimiento'
$resultados = Send-DeNuevo 'convocatorias/resultados'
Write-Host "Se enviaron $cuentas cuentas y catálogos, y los resultados de $resultados convocatorias. Los demás servicios los reciben en unos segundos."
