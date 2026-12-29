package ec.edu.uteq.sgac.comun.seguridad;

import java.util.Optional;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Quien hace la solicitud, según el token ya validado. Lleva un solo rol activo con su ámbito (ADR-004). */
public record UsuarioActual(int id, String rol, Integer idAsignacion, Integer idUnidad, Integer idCarrera, String token) {

  public static Optional<UsuarioActual> siHay() {
    if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken a) {
      return Optional.of(de(a.getToken()));
    }
    return Optional.empty();
  }

  public static UsuarioActual obligatorio() {
    return siHay().orElseThrow(() -> new IllegalStateException("La operación necesita un usuario autenticado"));
  }

  static UsuarioActual de(Jwt t) {
    return new UsuarioActual(Integer.parseInt(t.getSubject()), t.getClaimAsString(Claims.ROL), entero(t, Claims.ASIGNACION),
        entero(t, Claims.UNIDAD), entero(t, Claims.CARRERA), t.getTokenValue());
  }

  private static Integer entero(Jwt t, String nombre) {
    return t.getClaim(nombre) instanceof Number n ? n.intValue() : null;
  }

  /** Nombres de los datos propios del SGAC dentro del token. */
  public static final class Claims {
    public static final String ROL = "rol";
    public static final String ASIGNACION = "asignacion";
    public static final String UNIDAD = "unidad";
    public static final String CARRERA = "carrera";

    private Claims() {}
  }
}
