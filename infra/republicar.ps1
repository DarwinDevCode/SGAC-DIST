# Pide a Acceso que envíe de nuevo las cuentas y los catálogos, para un servicio que se agregó después o que perdió su copia.
# Uso: infra\republicar.ps1    (pide el correo y la contraseña de un administrador)
$ErrorActionPreference = 'Stop'
$puerto = (Get-Content (Join-Path (Split-Path $PSScriptRoot) '.env') | Where-Object { $_ -match '^PUERTO_HTTPS=' }).Split('=')[1]
$cuenta = Get-Credential -Message 'Correo y contraseña de un administrador del SGAC'
$datos = @{ correo = $cuenta.UserName; clave = $cuenta.GetNetworkCredential().Password } | ConvertTo-Json -Compress
# Los datos van por la entrada estándar: así no quedan a la vista en la lista de procesos
$OutputEncoding = New-Object Text.UTF8Encoding($false)
$sesion = $datos | & curl.exe -k -s -X POST "https://localhost:$puerto/api/v1/sesion" -H 'Content-Type: application/json' --data-binary '@-' | ConvertFrom-Json
if (-not $sesion.token) { throw "No se pudo iniciar sesión. $($sesion.detail)" }
$r = "header = `"Authorization: Bearer $($sesion.token)`"" | & curl.exe -k -s -X POST "https://localhost:$puerto/api/v1/mantenimiento/republicacion" -K - | ConvertFrom-Json
if ($null -eq $r.eventos) { throw "No se pudo completar. $($r.detail)" }
Write-Host "Se enviaron $($r.eventos) registros. Los demás servicios los reciben en unos segundos."
