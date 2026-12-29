#!/bin/sh
# Crea la cuenta con la que trabaja el servicio. Solo se ejecuta al iniciar una base vacía.
# La cuenta dueña de las tablas queda para las migraciones; esta no puede cambiar la estructura ni la auditoría.
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v usuario="$USUARIO_SERVICIO" -v clave="$CLAVE_SERVICIO" -v base="$POSTGRES_DB" <<'SQL'
CREATE ROLE sgac_aplicacion NOLOGIN;
CREATE ROLE :"usuario" LOGIN PASSWORD :'clave' IN ROLE sgac_aplicacion;
REVOKE ALL ON DATABASE :"base" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"base" TO sgac_aplicacion;
SQL
