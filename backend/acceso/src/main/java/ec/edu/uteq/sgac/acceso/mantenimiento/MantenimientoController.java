package ec.edu.uteq.sgac.acceso.mantenimiento;

import ec.edu.uteq.sgac.acceso.catalogos.EventosCatalogo;
import ec.edu.uteq.sgac.acceso.catalogos.EventosCatalogo.Catalogo;
import ec.edu.uteq.sgac.acceso.cuentas.EventosCuenta;
import ec.edu.uteq.sgac.acceso.cuentas.RepositorioCuentas;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.function.IntConsumer;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Vuelve a publicar todo el estado de Acceso. Sirve para reconstruir las copias de un servicio nuevo o restaurado (ADR-005). */
@RestController
@RequestMapping("/api/v1/mantenimiento")
@Tag(name = "Mantenimiento")
@PreAuthorize("hasRole('ADMINISTRADOR')")
class MantenimientoController {

  @Schema(name = "Republicacion")
  record Republicacion(int eventos) {}

  private final EventosCatalogo catalogos;
  private final EventosCuenta cuentas;
  private final RepositorioCuentas repositorio;
  private final TransactionTemplate transaccion;

  MantenimientoController(EventosCatalogo catalogos, EventosCuenta cuentas, RepositorioCuentas repositorio, PlatformTransactionManager t) {
    this.catalogos = catalogos;
    this.cuentas = cuentas;
    this.repositorio = repositorio;
    this.transaccion = new TransactionTemplate(t);
  }

  @PostMapping("/republicacion")
  Republicacion republicar() {
    int total = 0;
    for (Catalogo c : Catalogo.values()) {
      // Los responsables se refieren a docentes, que viajan con sus cuentas
      if (c == Catalogo.RESPONSABLE) total += cadaUno(repositorio.todas(), cuentas::publicar);
      total += cadaUno(catalogos.todos(c), id -> catalogos.publicar(c, id));
    }
    return new Republicacion(total);
  }

  /** Una transacción por registro, para no mantener bloqueado todo el catálogo. */
  private int cadaUno(List<Integer> ids, IntConsumer publicar) {
    ids.forEach(id -> transaccion.executeWithoutResult(t -> publicar.accept(id)));
    return ids.size();
  }
}
