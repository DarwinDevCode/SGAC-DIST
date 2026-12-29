package ec.edu.uteq.sgac.acceso.cuentas;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Lo que otro servicio consulta cuando recibe a una persona cuyo evento aún no le llega. El gateway no publica esta ruta. */
@Hidden
@RestController
class CuentasInternas {
  private final EventosCuenta eventos;

  CuentasInternas(EventosCuenta eventos) {
    this.eventos = eventos;
  }

  /** Cada persona solo puede pedir su propia cuenta: se usa su mismo token. */
  @GetMapping("/interno/cuentas/{id}")
  @PreAuthorize("#id.toString() == authentication.name")
  EventosCuenta.DatosEvento cuenta(@PathVariable Integer id) {
    return eventos.estado(id);
  }
}
