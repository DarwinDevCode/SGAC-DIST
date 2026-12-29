package ec.edu.uteq.sgac.acceso.cuentas;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Convierte la auditoría de una cuenta en una lista legible para el administrador (RNF-003). */
@Service
public class Historial {

  /** @param autor nulo si no lo hizo una persona con sesión iniciada, como en el registro propio */
  @Schema(name = "EntradaHistorial")
  public record Entrada(OffsetDateTime fecha, @Schema(nullable = true) String autor, String operacion, String detalle) {}

  private static final List<String> DATOS = List.of("nombres", "apellidos", "cedula", "correo");

  private final RepositorioCuentas repositorio;
  private final JsonMapper json;

  Historial(RepositorioCuentas repositorio, JsonMapper json) {
    this.repositorio = repositorio;
    this.json = json;
  }

  @Transactional(readOnly = true)
  public List<Entrada> de(int id) {
    if (repositorio.fila(id).isEmpty()) throw ReglaException.noEncontrado("La cuenta no existe.");
    return repositorio.cambios(id).stream().flatMap(c -> entradas(id, c)).toList();
  }

  private Stream<Entrada> entradas(int id, RepositorioCuentas.Cambio c) {
    boolean alta = c.operacion().equals("INSERT");
    if (c.tabla().equals("seguridad.usuario_rol")) {
      String rol = c.ambito() == null ? c.rol() : c.rol() + " · " + c.ambito();
      return Stream.of(entrada(c, alta ? "Rol agregado" : "Rol retirado", rol));
    }
    if (alta) return Stream.of(entrada(c, "Cuenta creada", ""));
    JsonNode nuevo = json.readTree(c.nuevo());
    Stream.Builder<Entrada> r = Stream.builder();
    if (nuevo.has("estado")) {
      r.add(entrada(c, nuevo.get("estado").asString().equals(RepositorioCuentas.ACTIVO) ? "Cuenta reactivada" : "Cuenta desactivada", ""));
    }
    if (nuevo.has("clave_hash")) {
      boolean propia = c.idAutor() != null && c.idAutor() == id && !(nuevo.has("debe_cambiar_clave") && nuevo.get("debe_cambiar_clave").asBoolean());
      r.add(entrada(c, propia ? "Contraseña cambiada" : "Contraseña restablecida", ""));
    }
    String datos = DATOS.stream().filter(nuevo::has).map(d -> d.equals("cedula") ? "cédula" : d).collect(Collectors.joining(", "));
    if (!datos.isEmpty()) r.add(entrada(c, "Datos actualizados", datos));
    return r.build();
  }

  private static Entrada entrada(RepositorioCuentas.Cambio c, String operacion, String detalle) {
    return new Entrada(c.fecha(), c.autor(), operacion, detalle);
  }
}
