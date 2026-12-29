CREATE ROLE sgac_aplicacion NOLOGIN;
CREATE ROLE servicio LOGIN PASSWORD 'solo-para-pruebas' IN ROLE sgac_aplicacion;
