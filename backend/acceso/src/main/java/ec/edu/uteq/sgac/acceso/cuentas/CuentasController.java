package ec.edu.uteq.sgac.acceso.cuentas;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cuentas")
@Tag(name = "Cuentas")
@PreAuthorize("hasRole('ADMINISTRADOR')")
class CuentasController {

  @Schema(name = "RegistroEstudiante")
  record RegistroEstudiante(String cedula, String nombres, String apellidos, String correo, String clave, String confirmacion) {}

  @Schema(name = "EdicionCuenta")
  record EdicionCuenta(String cedula, String nombres, String apellidos, String correo) {
    DatosCuenta datos() {
      return new DatosCuenta(cedula, nombres, apellidos, correo);
    }
  }

  @Schema(name = "CambioEstado")
  record CambioEstado(@NotNull(message = "Indica el estado.") Boolean activa) {}

  @Schema(name = "ClaveTemporal")
  record ClaveTemporal(String claveTemporal) {}

  private final Cuentas cuentas;
  private final Historial historial;

  CuentasController(Cuentas cuentas, Historial historial) {
    this.cuentas = cuentas;
    this.historial = historial;
  }

  @PostMapping("/estudiantes")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("permitAll()")
  void registrarEstudiante(@RequestBody RegistroEstudiante r) {
    cuentas.registrarEstudiante(new DatosCuenta(r.cedula(), r.nombres(), r.apellidos(), r.correo()), r.clave(), r.confirmacion());
  }

  @GetMapping
  Pagina<Cuentas.Cuenta> buscar(@RequestParam(defaultValue = "") String texto, @RequestParam(defaultValue = "") String rol,
      @RequestParam(required = false) Boolean activa, @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "10") int tamano) {
    return cuentas.buscar(texto, rol, activa, pagina, tamano);
  }

  @GetMapping("/{id}")
  Cuentas.Cuenta obtener(@PathVariable int id) {
    return cuentas.obtener(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  Cuentas.CuentaCreada crear(@RequestBody EdicionCuenta d) {
    return cuentas.crear(d.datos());
  }

  @PutMapping("/{id}")
  Cuentas.Cuenta actualizar(@PathVariable int id, @RequestBody EdicionCuenta d) {
    return cuentas.actualizar(id, d.datos());
  }

  @PutMapping("/{id}/estado")
  Cuentas.Cuenta cambiarEstado(@PathVariable int id, @Valid @RequestBody CambioEstado c) {
    return cuentas.cambiarEstado(id, c.activa());
  }

  @PostMapping("/{id}/clave")
  ClaveTemporal restablecerClave(@PathVariable int id) {
    return new ClaveTemporal(cuentas.restablecerClave(id));
  }

  @PostMapping("/{id}/roles")
  Cuentas.Cuenta agregarRol(@PathVariable int id, @RequestBody Cuentas.NuevoRol rol) {
    return cuentas.agregarRol(id, rol);
  }

  @DeleteMapping("/{id}/roles/{idAsignacion}")
  Cuentas.Cuenta retirarRol(@PathVariable int id, @PathVariable int idAsignacion) {
    return cuentas.retirarRol(id, idAsignacion);
  }

  @GetMapping("/{id}/historial")
  List<Historial.Entrada> historial(@PathVariable int id) {
    return historial.de(id);
  }
}
