DROP TRIGGER tg_informar_plantilla ON normativa.plantilla_documento;
DROP FUNCTION normativa.fn_informar_plantilla();
DELETE FROM normativa.plantilla_documento WHERE tipo = 'CERTIFICADO';
