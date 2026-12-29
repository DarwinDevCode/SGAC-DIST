/** El enrutador entrega undefined cuando la dirección no trae el parámetro. Se usa como «transform» del input. */
export const textoDeRuta = (valor: string | undefined): string => valor ?? '';
