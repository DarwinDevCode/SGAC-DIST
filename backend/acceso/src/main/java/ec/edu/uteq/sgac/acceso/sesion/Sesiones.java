package ec.edu.uteq.sgac.acceso.sesion;

import ec.edu.uteq.sgac.acceso.cuentas.Claves;
import ec.edu.uteq.sgac.acceso.cuentas.PropiedadesAcceso;
import ec.edu.uteq.sgac.acceso.cuentas.RepositorioCuentas;
import ec.edu.uteq.sgac.acceso.cuentas.RepositorioCuentas.Credencial;
import ec.edu.uteq.sgac.acceso.cuentas.RolAsignado;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Ingreso, renovación y cambio de rol o de contraseña (CU-01; RF-001 y RF-053).
 *
 * <p>Las contraseñas se comprueban fuera de cualquier transacción: derivarlas toma décimas de segundo y no debe retener una conexión.
 */
@Service
class Sesiones {
  /** Es el mismo para un correo que no existe, una contraseña errónea y una cuenta desactivada o bloqueada. */
  static final String RECHAZO = "No pudimos iniciar tu sesión. Revisa tu correo y tu contraseña. Tras varios intentos fallidos, el ingreso se bloquea unos minutos.";
  private static final String VENCIDA = "Tu sesión venció. Inicia sesión de nuevo.";

  /** @param rolActivo nulo si debe cambiar su contraseña o no tiene roles */
  record Sesion(Credencial cuenta, List<RolAsignado> roles, RolAsignado rolActivo, String token, Tokens.Renovacion renovacion) {}

  private final RepositorioCuentas repositorio;
  private final Claves claves;
  private final Tokens tokens;
  private final PropiedadesAcceso propiedades;

  Sesiones(RepositorioCuentas repositorio, Claves claves, Tokens tokens, PropiedadesAcceso propiedades) {
    this.repositorio = repositorio;
    this.claves = claves;
    this.tokens = tokens;
    this.propiedades = propiedades;
  }

  Sesion ingresar(String correo, String clave) {
    String buscado = correo == null ? "" : correo.strip().toLowerCase(Locale.ROOT);
    String escrita = clave == null ? "" : clave;
    Credencial c = repositorio.registrarIntento(buscado, propiedades.intentosMaximos(), propiedades.bloqueo()).orElse(null);
    if (c == null || c.claveDerivada() == null) {
      claves.simularComprobacion(escrita);
      throw rechazo(RECHAZO);
    }
    if (!claves.coincide(escrita, c.claveDerivada()) || !c.activa()) throw rechazo(RECHAZO);
    repositorio.olvidarIntentos(c.id());
    return abrir(c, null, Instant.now().plus(propiedades.vigenciaSesion()));
  }

  /** Vuelve a comprobar la cuenta: una desactivación, un cambio de contraseña o un rol retirado surten efecto aquí. */
  Sesion renovar(String tokenRenovacion) {
    var r = leer(tokenRenovacion);
    return abrir(vigente(r), r.idAsignacion(), r.vence());
  }

  Sesion cambiarRol(int idUsuario, String tokenRenovacion, int idAsignacion) {
    var r = leer(tokenRenovacion);
    if (r.idUsuario() != idUsuario) throw rechazo(VENCIDA);
    Credencial c = vigente(r);
    if (repositorio.roles(idUsuario).stream().noneMatch(x -> x.idAsignacion() == idAsignacion)) {
      throw new ReglaException(HttpStatus.FORBIDDEN, "Ya no tienes ese rol.", Map.of());
    }
    return abrir(c, idAsignacion, r.vence());
  }

  Sesion cambiarClave(int idUsuario, String actual, String nueva, String confirmacion) {
    Credencial c = repositorio.credencial(idUsuario).filter(Credencial::activa).orElseThrow(() -> rechazo(VENCIDA));
    var errores = new Errores();
    claves.validar(errores, nueva, confirmacion, c.cedula(), c.correo());
    errores.si(actual == null || actual.isEmpty(), "actual", "Escribe tu contraseña actual.");
    errores.lanzar();
    // Cuenta como intento de ingreso: con una sesión ajena abierta no se puede adivinar la contraseña sin límite
    boolean correcta = repositorio.registrarIntento(c.correo(), propiedades.intentosMaximos(), propiedades.bloqueo()).isPresent()
        && claves.coincide(actual, c.claveDerivada());
    errores.si(!correcta, "actual", "La contraseña actual no es correcta.");
    errores.si(correcta && nueva.equals(actual), "clave", "Usa una contraseña distinta de la actual.");
    errores.lanzar();
    repositorio.guardarClave(idUsuario, claves.derivar(nueva), false);
    return abrir(repositorio.credencial(idUsuario).orElseThrow(), null, Instant.now().plus(propiedades.vigenciaSesion()));
  }

  private Tokens.Renovacion leer(String token) {
    if (token == null) throw rechazo(VENCIDA);
    return tokens.leerRenovacion(token).orElseThrow(() -> rechazo(VENCIDA));
  }

  private Credencial vigente(Tokens.Renovacion r) {
    return repositorio.credencial(r.idUsuario())
        .filter(c -> c.activa() && c.claveDerivada() != null && Tokens.huella(c.claveDerivada()).equals(r.huella()))
        .orElseThrow(() -> rechazo(VENCIDA));
  }

  private Sesion abrir(Credencial c, Integer idAsignacion, Instant vence) {
    List<RolAsignado> roles = c.debeCambiarClave() ? List.of() : repositorio.roles(c.id());
    RolAsignado activo = roles.stream().filter(r -> Objects.equals(r.idAsignacion(), idAsignacion)).findFirst()
        .orElse(roles.isEmpty() ? null : roles.getFirst());
    var renovacion = new Tokens.Renovacion(c.id(), activo == null ? null : activo.idAsignacion(), Tokens.huella(c.claveDerivada()), vence);
    return new Sesion(c, roles, activo, tokens.acceso(c.id(), activo), renovacion);
  }

  private static ReglaException rechazo(String mensaje) {
    return new ReglaException(HttpStatus.UNAUTHORIZED, mensaje, Map.of());
  }
}
