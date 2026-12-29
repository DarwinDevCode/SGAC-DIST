package ec.edu.uteq.sgac.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import ec.edu.uteq.sgac.comun.pruebas.ServicioDePrueba;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.http.clients.read-timeout=500ms", "sgac.gateway.limite-de-ingresos=5", "sgac.gateway.limite-por-usuario=30"})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class GatewayTest {
  private static final ServicioDePrueba ACCESO = new ServicioDePrueba();
  private static final HttpClient CLIENTE = HttpClient.newHttpClient();

  @LocalServerPort int puerto;

  @DynamicPropertySource
  static void propiedades(DynamicPropertyRegistry r) {
    r.add("sgac.gateway.servicios.acceso.url", ACCESO::url);
    r.add("sgac.seguridad.clave-publica", () -> LlavesDePrueba.publica().toUri().toString());
  }

  @BeforeEach
  void normal() {
    ACCESO.responder(200, "{\"ok\":true}", 0);
  }

  @Test
  @Order(1)
  @DisplayName("Lleva la solicitud al servicio con el token de quien la hace")
  void ruta() {
    String token = LlavesDePrueba.token(1, "ADMINISTRADOR");
    var r = pedir("GET", "/api/v1/periodos", token);
    assertThat(r.statusCode()).isEqualTo(200);
    assertThat(r.body()).isEqualTo("{\"ok\":true}");
    assertThat(ACCESO.ultimaAutorizacion()).isEqualTo("Bearer " + token);
    String traza = r.headers().firstValue("X-Traza").orElseThrow();
    assertThat(ACCESO.ultimaTraza()).as("el servicio continúa la misma traza").contains(traza);
  }

  @Test
  @Order(2)
  @DisplayName("Sin un token válido no se llega al servicio, salvo en las rutas públicas")
  void token() {
    int antes = ACCESO.recibidas();
    assertThat(pedir("GET", "/api/v1/cuentas", null).statusCode()).isEqualTo(401);
    assertThat(pedir("GET", "/api/v1/cuentas", LlavesDePrueba.tokenFalsificado(1, "ADMINISTRADOR")).statusCode()).isEqualTo(401);
    assertThat(pedir("GET", "/api/v1/cuentas", LlavesDePrueba.token(1, null)).statusCode()).as("token sin rol").isEqualTo(403);
    assertThat(ACCESO.recibidas()).isEqualTo(antes);
    assertThat(pedir("GET", "/api/v1/sesion/configuracion", null).statusCode()).isEqualTo(200);
  }

  @Test
  @Order(3)
  @DisplayName("Las rutas internas y las no declaradas no existen desde fuera")
  void rutasInternas() {
    int antes = ACCESO.recibidas();
    String token = LlavesDePrueba.token(2, "ADMINISTRADOR");
    for (String ruta : new String[] {"/interno/personas/1", "/api/v1/otra", "/api/v1/sesionx", "/api/v1/periodos/../../../interno/x", "/actuator/env"}) {
      assertThat(pedir("GET", ruta, token).statusCode()).as(ruta).isIn(400, 404);
    }
    assertThat(ACCESO.recibidas()).isEqualTo(antes);
  }

  @Test
  @Order(4)
  @DisplayName("Limita los ingresos por dirección e indica cuándo volver a intentar")
  void limiteDeIngresos() {
    for (int i = 0; i < 5; i++) assertThat(pedir("POST", "/api/v1/sesion", null).statusCode()).isEqualTo(200);
    var r = pedir("POST", "/api/v1/sesion", null);
    assertThat(r.statusCode()).isEqualTo(429);
    assertThat(r.headers().firstValue("Retry-After")).isPresent();
    assertThat(r.body()).contains("demasiadas solicitudes");
  }

  @Test
  @Order(5)
  @DisplayName("El límite de una persona no afecta a otra que usa la misma dirección")
  void limitePorUsuario() {
    String una = LlavesDePrueba.token(50, "ESTUDIANTE");
    // En un equipo lento el cupo se repone un poco durante la prueba: se cuenta hasta que lo rechace
    int admitidas = 0;
    while (admitidas < 100 && pedir("GET", "/api/v1/periodos", una).statusCode() == 200) admitidas++;
    assertThat(admitidas).isBetween(30, 99);
    assertThat(pedir("GET", "/api/v1/periodos", LlavesDePrueba.token(51, "ESTUDIANTE")).statusCode()).isEqualTo(200);
  }

  @Test
  @Order(6)
  @DisplayName("Si el servicio no responde a tiempo, contesta 503 pronto y no repite la solicitud")
  void servicioLento() {
    String token = LlavesDePrueba.token(60, "ADMINISTRADOR");
    ACCESO.responder(200, "{}", 3000);
    int antes = ACCESO.recibidas();
    Instant inicio = Instant.now();
    var r = pedir("GET", "/api/v1/periodos", token);
    assertThat(r.statusCode()).isEqualTo(503);
    assertThat(r.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
    assertThat(Duration.between(inicio, Instant.now())).isLessThan(Duration.ofSeconds(2));
    assertThat(ACCESO.recibidas() - antes).isEqualTo(1);
  }

  @Test
  @Order(6)
  @DisplayName("Si se corta la conexión, repite un GET una vez, pero nunca un POST")
  void conexionCortada() {
    String token = LlavesDePrueba.token(61, "ADMINISTRADOR");
    ACCESO.cortar(1);
    assertThat(pedir("GET", "/api/v1/periodos", token).statusCode()).isEqualTo(200);
    ACCESO.cortar(1);
    int antes = ACCESO.recibidas();
    assertThat(pedir("POST", "/api/v1/periodos", token).statusCode()).isEqualTo(503);
    assertThat(ACCESO.recibidas() - antes).isEqualTo(1);
  }

  @Test
  @Order(7)
  @DisplayName("Tras muchas fallas el circuito se abre y el servicio deja de recibir solicitudes")
  void circuitoAbierto() {
    String token = LlavesDePrueba.token(70, "ADMINISTRADOR");
    ACCESO.responder(200, "{}", 1500);
    java.util.stream.IntStream.range(0, 24).parallel().forEach(i -> pedir("POST", "/api/v1/periodos", token));
    ACCESO.responder(200, "{}", 0);
    int antes = ACCESO.recibidas();
    assertThat(pedir("GET", "/api/v1/periodos", token).statusCode()).isEqualTo(503);
    assertThat(ACCESO.recibidas()).isEqualTo(antes);
  }

  private HttpResponse<String> pedir(String metodo, String ruta, String token) {
    try {
      var s = HttpRequest.newBuilder(new URI("http://localhost:" + puerto + ruta))
          .method(metodo, metodo.equals("POST") ? HttpRequest.BodyPublishers.ofString("{}") : HttpRequest.BodyPublishers.noBody()).header("Content-Type", "application/json");
      if (token != null) s.header("Authorization", "Bearer " + token);
      return CLIENTE.send(s.build(), HttpResponse.BodyHandlers.ofString());
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
