package ec.edu.uteq.sgac.comun.internas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uteq.sgac.comun.internas.LlamadaInterna.ServicioNoDisponible;
import ec.edu.uteq.sgac.comun.pruebas.ServicioDePrueba;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class LlamadaInternaTest {
  private final ServicioDePrueba otro = new ServicioDePrueba();
  private final LlamadaInterna llamada = new LlamadaInterna("otro", RestClient.builder(), otro.url(), Duration.ofMillis(300));

  @Test
  void entregaLaRespuestaYReenviaElToken() {
    otro.responder(200, "{\"valor\":7}", 0);
    // Con tiempo de sobra: la primera lectura de JSON carga clases y aquí no se mide la espera
    var sinPrisa = new LlamadaInterna("otro", RestClient.builder(), otro.url(), Duration.ofSeconds(10));
    assertThat(sinPrisa.consultar("abc", Map.class, "/interno/{id}", 5)).containsEntry("valor", 7);
    assertThat(otro.ultimaAutorizacion()).isEqualTo("Bearer abc");
  }

  @Test
  void noEsperaMasDelTiempoMaximo() {
    otro.responder(200, "{}", 3000);
    Instant inicio = Instant.now();
    assertThatThrownBy(this::consultar).isInstanceOf(ServicioNoDisponible.class);
    assertThat(Duration.between(inicio, Instant.now())).isLessThan(Duration.ofMillis(1500));
  }

  @Test
  void trasVariosErroresElCircuitoSeAbreYYaNoLlama() {
    otro.responder(500, "{}", 0);
    for (int i = 0; i < 5; i++) assertThatThrownBy(this::consultar).isInstanceOf(ServicioNoDisponible.class);
    int hechas = otro.recibidas();
    otro.responder(200, "{}", 0);
    assertThatThrownBy(this::consultar).isInstanceOf(ServicioNoDisponible.class);
    assertThat(otro.recibidas()).isEqualTo(hechas);
  }

  private void consultar() {
    llamada.consultar("abc", Map.class, "/interno/1");
  }
}
