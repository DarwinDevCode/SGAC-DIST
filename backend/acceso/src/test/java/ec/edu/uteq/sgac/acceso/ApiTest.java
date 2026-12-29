package ec.edu.uteq.sgac.acceso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApiTest extends PruebaDeAcceso {

  @Test
  @DisplayName("La API coincide con el contrato que usa el frontend")
  void contrato() {
    Contratos.comprobarApi("acceso.openapi.json", obtener("/v3/api-docs", null).cuerpo().toString());
  }

  @Test
  @DisplayName("Se informa el estado del servicio sin detalles internos")
  void salud() {
    var r = obtener("/actuator/health/readiness", null);
    assertThat(r.estado()).isEqualTo(200);
    assertThat(r.cuerpo().toString()).isEqualTo("{\"status\":\"UP\"}");
    assertThat(obtener("/actuator/env", admin).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("Una solicitud mal formada recibe un error claro y no uno interno")
  void solicitudMalFormada() {
    assertThat(obtener("/api/v1/cuentas/abc", admin).estado()).isEqualTo(400);
    assertThat(obtener("/api/v1/no-existe", admin).estado()).isEqualTo(404);
    assertThat(enviar("/api/v1/sesion", null, "texto").estado()).isEqualTo(400);
  }
}
