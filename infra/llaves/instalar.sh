#!/bin/sh
# Pone en el volumen de Nginx el certificado que recibe en /origen. Lo ejecuta infra\certificado.ps1.
set -eu
cert=/origen/servidor.crt
clave=/origen/servidor.key
if [ "$(openssl x509 -in $cert -noout -pubkey)" != "$(openssl pkey -in $clave -passin pass: -pubout)" ]; then
  echo "El certificado y la clave no son pareja, o la clave tiene contraseña." >&2; exit 1
fi
openssl x509 -in $cert -noout -checkend 0 >/dev/null || { echo "El certificado ya venció." >&2; exit 1; }
cp $cert $clave /tls/
chown 101:101 /tls/servidor.key /tls/servidor.crt
chmod 0400 /tls/servidor.key
