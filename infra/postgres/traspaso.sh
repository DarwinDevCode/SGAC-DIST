#!/bin/sh
# Pone los datos de la réplica en el lugar de la base principal. Lo ejecuta infra/replica.ps1 en dos pasos.
set -eu
cd /principal/18
case "$1" in
apartar)
  # Con la principal detenida y antes de promover. La carpeta que queda impide que la principal arranque: habría dos versiones de los datos
  if [ -s docker/PG_VERSION ]; then
    mv docker "anterior-$(date +%Y%m%d-%H%M%S)"
    mkdir docker
    echo 'La réplica se está promoviendo. Ejecuta de nuevo infra\replica.ps1 -Promover' > docker/LEEME
  fi
  ;;
traspasar)
  # Con la réplica promovida y detenida
  [ -s /replica/18/docker/PG_VERSION ] || { echo 'La réplica no tiene datos'; exit 1; }
  [ ! -e /replica/18/docker/standby.signal ] || { echo 'La réplica no se promovió'; exit 1; }
  [ ! -e /replica/18/docker/postmaster.pid ] || { echo 'La réplica no se detuvo bien'; exit 1; }
  [ ! -s docker/PG_VERSION ] || { echo 'La base principal todavía tiene sus datos'; exit 1; }
  rm -rf nueva
  cp -a /replica/18/docker nueva
  rm -rf docker
  mv nueva docker
  ;;
vaciar)
  rm -rf /replica/18
  ;;
esac
