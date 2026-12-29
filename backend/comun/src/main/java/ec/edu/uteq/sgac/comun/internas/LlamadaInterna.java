package ec.edu.uteq.sgac.comun.internas;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Consulta a otro servicio con un tiempo máximo y un circuit breaker: si el otro no responde, quien espera recibe
 * pronto un {@link ServicioNoDisponible} y no se acumulan solicitudes. Reenvía el token de quien hace la operación.
 */
public class LlamadaInterna {
  private static final Logger REGISTRO = LoggerFactory.getLogger(LlamadaInterna.class);

  private final RestClient cliente;
  private final CircuitBreaker circuito;

  public LlamadaInterna(String servicio, RestClient.Builder constructor, String url, Duration espera) {
    var fabrica = new JdkClientHttpRequestFactory(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(espera).build());
    // Este tiempo cubre la solicitud completa, incluida la conexión
    fabrica.setReadTimeout(espera);
    this.cliente = constructor.clone().baseUrl(url).requestFactory(fabrica).build();
    this.circuito = CircuitBreaker.of(servicio, CircuitBreakerConfig.custom()
        .slidingWindowSize(10).minimumNumberOfCalls(5).failureRateThreshold(50)
        .waitDurationInOpenState(Duration.ofSeconds(15)).permittedNumberOfCallsInHalfOpenState(2).build());
    circuito.getEventPublisher().onStateTransition(e -> REGISTRO.warn("Circuito hacia {}: {}", servicio, e.getStateTransition()));
  }

  /** @param token credencial del usuario, para que el otro servicio aplique sus permisos */
  public <T> T consultar(String token, Class<T> tipo, String ruta, Object... variables) {
    try {
      return circuito.executeSupplier(() -> Objects.requireNonNull(
          cliente.get().uri(ruta, variables).headers(h -> h.setBearerAuth(token)).retrieve().body(tipo), "respuesta vacía"));
    } catch (CallNotPermittedException | RestClientException | NullPointerException e) {
      REGISTRO.warn("No se pudo consultar {} a {}: {}", ruta, circuito.getName(), e.getMessage());
      throw new ServicioNoDisponible(circuito.getName(), e);
    }
  }

  public static class ServicioNoDisponible extends RuntimeException {
    ServicioNoDisponible(String servicio, Throwable causa) {
      super("El servicio " + servicio + " no está disponible", causa);
    }
  }
}
