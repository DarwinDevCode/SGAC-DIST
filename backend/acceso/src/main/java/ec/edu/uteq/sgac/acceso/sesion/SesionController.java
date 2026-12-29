package ec.edu.uteq.sgac.acceso.sesion;

import ec.edu.uteq.sgac.acceso.cuentas.PropiedadesAcceso;
import ec.edu.uteq.sgac.acceso.cuentas.RolAsignado;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(SesionController.RUTA)
@Tag(name = "Sesión")
class SesionController {
  static final String RUTA = "/api/v1/sesion";
  static final String COOKIE = "sgac_renovacion";

  @Schema(name = "Ingreso")
  record Ingreso(String correo, String clave) {}

  @Schema(name = "CambioRol")
  record CambioRol(int idAsignacion) {}

  @Schema(name = "CambioClave")
  record CambioClave(String actual, String clave, String confirmacion) {}

  /** @param segundosVigencia tiempo que dura el token de acceso */
  @Schema(name = "SesionIniciada")
  record SesionIniciada(String token, long segundosVigencia, int idUsuario, String nombres, String apellidos, String correo,
      boolean debeCambiarClave, List<RolAsignado> roles, @Schema(nullable = true) Integer idAsignacionActiva) {}

  @Schema(name = "ConfiguracionAcceso")
  record Configuracion(String dominioCorreo, int longitudMinimaClave) {}

  private final Sesiones sesiones;
  private final Tokens tokens;
  private final PropiedadesAcceso propiedades;

  SesionController(Sesiones sesiones, Tokens tokens, PropiedadesAcceso propiedades) {
    this.sesiones = sesiones;
    this.tokens = tokens;
    this.propiedades = propiedades;
  }

  @PostMapping
  ResponseEntity<SesionIniciada> ingresar(@RequestBody Ingreso i) {
    return responder(sesiones.ingresar(i.correo(), i.clave()));
  }

  @PostMapping("/renovacion")
  ResponseEntity<SesionIniciada> renovar(@Parameter(hidden = true) @CookieValue(name = COOKIE, required = false) String renovacion) {
    return responder(sesiones.renovar(renovacion));
  }

  @PutMapping("/rol")
  ResponseEntity<SesionIniciada> cambiarRol(@RequestBody CambioRol c, @Parameter(hidden = true) @CookieValue(name = COOKIE, required = false) String renovacion) {
    return responder(sesiones.cambiarRol(UsuarioActual.obligatorio().id(), renovacion, c.idAsignacion()));
  }

  @PutMapping("/clave")
  ResponseEntity<SesionIniciada> cambiarClave(@RequestBody CambioClave c) {
    return responder(sesiones.cambiarClave(UsuarioActual.obligatorio().id(), c.actual(), c.clave(), c.confirmacion()));
  }

  @DeleteMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  ResponseEntity<Void> cerrar() {
    return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
  }

  @GetMapping("/configuracion")
  Configuracion configuracion() {
    return new Configuracion(propiedades.dominioCorreo(), propiedades.longitudMinimaClave());
  }

  private ResponseEntity<SesionIniciada> responder(Sesiones.Sesion s) {
    var c = s.cuenta();
    var cuerpo = new SesionIniciada(s.token(), tokens.segundosDeVigencia(), c.id(), c.nombres(), c.apellidos(), c.correo(),
        c.debeCambiarClave(), s.roles(), s.rolActivo() == null ? null : s.rolActivo().idAsignacion());
    return ResponseEntity.ok()
        .header(HttpHeaders.SET_COOKIE, cookie(tokens.renovacion(s.renovacion()), Duration.between(Instant.now(), s.renovacion().vence())))
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .body(cuerpo);
  }

  /** El código de la página no puede leerla y el navegador solo la envía a esta ruta y desde este mismo sitio. */
  private static String cookie(String valor, Duration duracion) {
    return ResponseCookie.from(COOKIE, valor).httpOnly(true).secure(true).sameSite("Strict").path(RUTA).maxAge(duracion).build().toString();
  }
}
