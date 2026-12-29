#!/bin/sh
# Inicia la réplica de la base del concurso. La primera vez copia la base principal completa; después solo recibe los cambios.
set -eu
if [ ! -s "$PGDATA/PG_VERSION" ]; then
  # La copia se hace aparte: si se interrumpe, no queda una base a medias
  parcial="$(dirname "$PGDATA")/copia"
  rm -rf "$parcial"
  pg_basebackup -h bd-concurso -U replicador -D "$parcial" -X stream -R -c fast
  rm -rf "$PGDATA"
  mv "$parcial" "$PGDATA"
fi
exec postgres "$@"
