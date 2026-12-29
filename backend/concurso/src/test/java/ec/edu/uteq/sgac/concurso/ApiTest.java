package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApiTest extends PruebaDeConcurso {

  @Test
  @DisplayName("La API coincide con el contrato que usa el frontend")
  void contrato() {
    Contratos.comprobarApi("concurso.openapi.json", obtener("/v3/api-docs", null).cuerpo().toString());
  }
}
