#!/bin/sh
# Genera, solo si faltan, la clave que firma los tokens y el certificado de desarrollo de Nginx.
# Quedan en volúmenes de Docker: nunca en el repositorio. La clave privada solo la recibe Acceso.
set -eu
umask 022
if [ ! -s /privada/privada.pem ]; then
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out /privada/privada.pem 2>/dev/null
  rm -f /publica/publica.pem
  echo "Clave de los tokens generada"
fi
[ -s /publica/publica.pem ] || openssl pkey -in /privada/privada.pem -pubout -out /publica/publica.pem
if [ ! -s /tls/servidor.crt ]; then
  openssl req -x509 -newkey rsa:2048 -nodes -days 365 -subj "/CN=localhost" \
    -addext "subjectAltName=DNS:localhost,IP:127.0.0.1" -keyout /tls/servidor.key -out /tls/servidor.crt 2>/dev/null
  echo "Certificado de desarrollo generado"
fi
# Los servicios no se ejecutan como root; cada volumen se monta solo en quien lo necesita
chmod 0444 /privada/privada.pem /publica/publica.pem
chown 101:101 /tls/servidor.key /tls/servidor.crt
