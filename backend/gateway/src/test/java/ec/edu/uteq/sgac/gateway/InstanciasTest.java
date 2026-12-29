package ec.edu.uteq.sgac.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import ec.edu.uteq.sgac.comun.pruebas.ServicioDePrueba;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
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

/** Reparto entre dos instancias de un servicio (RNF-014, RNF-020). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"spring.http.clients.read-timeout=500ms", "sgac.gateway.espera-de-archivos=3s"})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class InstanciasTest {
  private static final ServicioDePrueba UNA = new ServicioDePrueba();
  private static final ServicioDePrueba OTRA = new ServicioDePrueba();
  private static final HttpClient CLIENTE = HttpClient.newHttpClient();
  private static final String TOKEN = LlavesDePrueba.token(1, "ESTUDIANTE");

  @LocalServerPort int puerto;

  @DynamicPropertySource
  static void propiedades(DynamicPropertyRegistry r) {
    r.add("sgac.gateway.servicios.concurso.url", () -> UNA.url() + "," + OTRA.url());
    r.add("sgac.seguridad.clave-publica", () -> LlavesDePrueba.publica().toUri().toString());
  }

  @BeforeEach
  void normal() {
    for (var s : List.of(UNA, OTRA)) s.responder(200, "{}", 0);
  }

  @Test
  @Order(1)
  @DisplayName("Reparte las solicitudes por turnos")
  void porTurnos() {
    for (int i = 0; i < 10; i++) assertThat(pedir("GET", "application/json")).isEqualTo(200);
    assertThat(UNA.recibidas()).isEqualTo(5);
    assertThat(OTRA.recibidas()).isEqualTo(5);
  }

  @Test
  @Order(2)
  @DisplayName("Una carga de archivos tiene más tiempo que las demás solicitudes")
  void esperaDeArchivos() {
    for (var s : List.of(UNA, OTRA)) s.responder(200, "{}", 1000);
    assertThat(pedir("POST", "multipart/form-data; boundary=x")).isEqualTo(200);
    assertThat(pedir("POST", "application/json")).isEqualTo(503);
  }

  @Test
  @Order(3)
  @DisplayName("Si una instancia se detiene, la otra atiende todo, también las escrituras, y cada una se recibe una sola vez")
  void unaDetenida() {
    UNA.detener();
    int antes = OTRA.recibidas();
    for (int i = 0; i < 6; i++) {
      assertThat(pedir("GET", "application/json")).isEqualTo(200);
      assertThat(pedir("POST", "application/json")).isEqualTo(200);
    }
    assertThat(OTRA.recibidas() - antes).isEqualTo(12);
  }

  @Test
  @Order(4)
  @DisplayName("Si no queda ninguna, contesta 503")
  void ninguna() {
    OTRA.detener();
    assertThat(pedir("POST", "application/json")).isEqualTo(503);
  }

  private int pedir(String metodo, String tipo) {
    try {
      var cuerpo = metodo.equals("POST") ? HttpRequest.BodyPublishers.ofString("{\"dato\":1}") : HttpRequest.BodyPublishers.noBody();
      return CLIENTE.send(HttpRequest.newBuilder(new URI("http://localhost:" + puerto + "/api/v1/postulaciones")).method(metodo, cuerpo)
          .header("Content-Type", tipo).header("Authorization", "Bearer " + TOKEN).build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
