package ec.edu.uteq.sgac.ayudantias;

import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApiTest extends PruebaDeAyudantias {

  @Test
  @DisplayName("La API coincide con el contrato que usa el frontend")
  void contrato() {
    Contratos.comprobarApi("ayudantias.openapi.json", obtener("/v3/api-docs", null).cuerpo().toString());
  }
}
