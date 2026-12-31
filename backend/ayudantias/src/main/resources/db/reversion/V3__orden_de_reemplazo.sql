-- Se pierde el registro de los candidatos que no aceptaron; la auditoría lo conserva
DROP TRIGGER tg_validar_orden_de_reemplazo ON ayudantia.ayudantia;
DROP TABLE ayudantia.candidato_descartado;
DROP FUNCTION ayudantia.fn_validar_orden_de_reemplazo();
DROP FUNCTION ayudantia.fn_siguiente_reemplazo(integer);
