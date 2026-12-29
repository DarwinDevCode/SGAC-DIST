package ec.edu.uteq.sgac.acceso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** CU-01 · Iniciar sesión (RF-001 y RF-053). */
class SesionTest extends PruebaDeAcceso {

  @Test
  @DisplayName("Con datos válidos entrega un token con un solo rol y una cookie que la página no puede leer")
  void ingresoValido() {
    var r = ingresar(estudiante().toUpperCase(), CLAVE);
    assertThat(r.estado()).isEqualTo(200);
    assertThat(r.cuerpo().get("roles")).hasSize(1);
    assertThat(r.cuerpo().get("roles").get(0).get("rol").asString()).isEqualTo("ESTUDIANTE");
    assertThat(r.cuerpo().toString()).doesNotContain("argon2");
    assertThat(r.original().getHeader("Set-Cookie")).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/sesion");
  }

  @Test
  @DisplayName("El rechazo es idéntico si el correo no existe, la contraseña falla, la cuenta está desactivada o está bloqueada")
  void rechazoIndistinguible() {
    String desactivada = estudiante();
    cambiar("/api/v1/cuentas/" + idDe(desactivada) + "/estado", admin, Map.of("activa", false));
    String bloqueada = estudiante();
    for (int i = 0; i < 5; i++) ingresar(bloqueada, "otra");

    var respuestas = List.of(ingresar("nadie@uteq.edu.ec", CLAVE), ingresar(estudiante(), "otra"), ingresar(desactivada, CLAVE), ingresar(bloqueada, CLAVE));

    assertThat(respuestas).allMatch(r -> r.estado() == 401).extracting(r -> r.cuerpo().toString()).containsOnly(respuestas.getFirst().cuerpo().toString());
  }

  @Test
  @DisplayName("El bloqueo termina a los 15 minutos y un ingreso correcto reinicia el conteo")
  void bloqueoTemporal() {
    String correo = estudiante();
    for (int i = 0; i < 4; i++) ingresar(correo, "otra");
    assertThat(ingresar(correo, CLAVE).estado()).isEqualTo(200);
    for (int i = 0; i < 5; i++) ingresar(correo, "otra");
    assertThat(ingresar(correo, CLAVE).estado()).isEqualTo(401);
    Integer minutos = PROPIETARIO.sql("SELECT round(extract(epoch FROM bloqueado_hasta - now()) / 60)::int FROM seguridad.usuario WHERE correo = :c")
        .param("c", correo).query(Integer.class).single();
    assertThat(minutos).isEqualTo(15);
    PROPIETARIO.sql("UPDATE seguridad.usuario SET bloqueado_hasta = now() - interval '1 second' WHERE correo = :c").param("c", correo).update();
    assertThat(ingresar(correo, CLAVE).estado()).isEqualTo(200);
  }

  @Test
  @DisplayName("Veinte intentos simultáneos no superan los cinco permitidos")
  void intentosSimultaneos() {
    String correo = estudiante();
    IntStream.range(0, 20).parallel().forEach(i -> ingresar(correo, "otra"));
    assertThat(PROPIETARIO.sql("SELECT intentos_fallidos FROM seguridad.usuario WHERE correo = :c").param("c", correo).query(Integer.class).single()).isEqualTo(5);
  }

  @Test
  @DisplayName("Renovar comprueba de nuevo la cuenta: si se desactiva o cambia la contraseña, la sesión termina")
  void renovacion() {
    String correo = estudiante();
    Cookie cookie = cookie(ingresar(correo, CLAVE));
    assertThat(renovar(cookie).estado()).isEqualTo(200);
    assertThat(renovar().estado()).isEqualTo(401);

    var nueva = cambiar("/api/v1/sesion/clave", renovar(cookie).texto("token"), Map.of("actual", CLAVE, "clave", "otra-distinta", "confirmacion", "otra-distinta"));
    assertThat(nueva.estado()).isEqualTo(200);
    assertThat(renovar(cookie).estado()).as("sesión abierta con la contraseña anterior").isEqualTo(401);
    assertThat(renovar(cookie(nueva)).estado()).isEqualTo(200);

    cambiar("/api/v1/cuentas/" + idDe(correo) + "/estado", admin, Map.of("activa", false));
    assertThat(renovar(cookie(nueva)).estado()).isEqualTo(401);
  }

  @Test
  @DisplayName("Con la contraseña temporal solo se puede definir una nueva")
  void claveTemporal() {
    String correo = estudiante();
    String temporal = enviar("/api/v1/cuentas/" + idDe(correo) + "/clave", admin, null).texto("claveTemporal");
    assertThat(ingresar(correo, CLAVE).estado()).isEqualTo(401);
    var r = ingresar(correo, temporal);
    assertThat(r.cuerpo().get("debeCambiarClave").asBoolean()).isTrue();
    assertThat(r.cuerpo().get("roles")).isEmpty();
    String token = r.texto("token");
    assertThat(cambiar("/api/v1/sesion/rol", token, Map.of("idAsignacion", 1)).estado()).isEqualTo(403);
    assertThat(cambiar("/api/v1/sesion/clave", token, Map.of("actual", "no-es", "clave", "nueva-segura", "confirmacion", "nueva-segura")).error("actual")).isNotEmpty();
    assertThat(cambiar("/api/v1/sesion/clave", token, Map.of("actual", temporal, "clave", temporal, "confirmacion", temporal)).error("clave")).contains("distinta");
    assertThat(cambiar("/api/v1/sesion/clave", token, Map.of("actual", temporal, "clave", "corta", "confirmacion", "corta")).error("clave")).contains("8");
    String usuario = correo.split("@")[0];
    assertThat(cambiar("/api/v1/sesion/clave", token, Map.of("actual", temporal, "clave", "x-" + usuario, "confirmacion", "x-" + usuario)).error("clave")).contains("correo");
    var nueva = cambiar("/api/v1/sesion/clave", token, Map.of("actual", temporal, "clave", "nueva-segura", "confirmacion", "nueva-segura"));
    assertThat(nueva.cuerpo().get("debeCambiarClave").asBoolean()).isFalse();
    assertThat(nueva.cuerpo().get("roles")).hasSize(1);
  }

  @Test
  @DisplayName("Quien tiene varios roles trabaja con uno a la vez, con su ámbito, y puede cambiar a otro suyo")
  void variosRoles() {
    String correo = estudiante();
    int id = idDe(correo);
    int carrera = carrera(unidad());
    enviar("/api/v1/cuentas/" + id + "/roles", admin, Map.of("rol", "COORDINADOR", "idCarrera", carrera));
    var r = ingresar(correo, CLAVE);
    var coordinador = r.cuerpo().get("roles").valueStream().filter(x -> x.get("rol").asString().equals("COORDINADOR")).findFirst().orElseThrow();
    var estudiante = r.cuerpo().get("roles").valueStream().filter(x -> x.get("rol").asString().equals("ESTUDIANTE")).findFirst().orElseThrow();
    int asignacion = coordinador.get("idAsignacion").asInt();

    var otro = pedir(HttpMethod.PUT, "/api/v1/sesion/rol", r.texto("token"), Map.of("idAsignacion", estudiante.get("idAsignacion").asInt()), cookie(r));
    var c = pedir(HttpMethod.PUT, "/api/v1/sesion/rol", otro.texto("token"), Map.of("idAsignacion", asignacion), cookie(otro));
    assertThat(c.cuerpo().get("idAsignacionActiva").asInt()).isEqualTo(asignacion);
    assertThat(datos(c.texto("token"))).contains("\"rol\":\"COORDINADOR\"", "\"carrera\":" + carrera);
    assertThat(renovar(cookie(c)).cuerpo().get("idAsignacionActiva").asInt()).isEqualTo(asignacion);

    // Un rol de otra persona no se puede activar, y uno retirado desaparece al renovar
    assertThat(pedir(HttpMethod.PUT, "/api/v1/sesion/rol", c.texto("token"), Map.of("idAsignacion", 1), cookie(c)).estado()).isEqualTo(403);
    pedir(HttpMethod.DELETE, "/api/v1/cuentas/" + id + "/roles/" + asignacion, admin, null);
    assertThat(datos(renovar(cookie(c)).texto("token"))).contains("\"rol\":\"ESTUDIANTE\"");
  }

  @Test
  @DisplayName("Se rechazan los tokens falsificados, vencidos, de otro emisor o de otro uso")
  void tokensInvalidos() {
    int id = idDe(CORREO_ADMIN);
    assertThat(obtener("/api/v1/cuentas", admin).estado()).isEqualTo(200);
    for (String t : List.of(LlavesDePrueba.tokenFalsificado(id, "ADMINISTRADOR"), admin.substring(0, admin.length() - 6) + "AAAAAA", "no-es-un-token",
        LlavesDePrueba.token(id, "ADMINISTRADOR", c -> c.issuedAt(Instant.now().minusSeconds(900)).expiresAt(Instant.now().minusSeconds(600))),
        LlavesDePrueba.token(id, "ADMINISTRADOR", c -> c.issuer("otro")),
        LlavesDePrueba.token(id, "ADMINISTRADOR", c -> c.audience(List.of("sgac-renovacion"))))) {
      assertThat(obtener("/api/v1/cuentas", t).estado()).isEqualTo(401);
    }
    assertThat(renovar(new Cookie("sgac_renovacion", admin)).estado()).as("un token de acceso no sirve para renovar").isEqualTo(401);
  }

  @Test
  @DisplayName("Cerrar sesión elimina la cookie")
  void cierre() {
    var r = pedir(HttpMethod.DELETE, "/api/v1/sesion", null, null);
    assertThat(r.estado()).isEqualTo(204);
    assertThat(r.original().getHeader("Set-Cookie")).contains("Max-Age=0");
  }

  @Test
  @DisplayName("El primer administrador se crea con las variables de entorno y debe cambiar su contraseña")
  void primerAdministrador() {
    var r = ingresar(CORREO_ADMIN, CLAVE_ADMIN);
    assertThat(r.estado()).isEqualTo(200);
    assertThat(r.cuerpo().get("debeCambiarClave").asBoolean()).isTrue();
  }

  private Respuesta renovar(Cookie... cookie) {
    return pedir(HttpMethod.POST, "/api/v1/sesion/renovacion", null, null, cookie);
  }

  private static Cookie cookie(Respuesta r) {
    return new Cookie("sgac_renovacion", r.original().getCookie("sgac_renovacion").getValue());
  }

  private static String datos(String token) {
    return new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]));
  }
}
