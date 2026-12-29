package ec.edu.uteq.sgac.gateway;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.filter.CircuitBreakerFilterFunctions.circuitBreaker;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.cloud.gateway.server.mvc.common.MvcUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.RequestPredicate;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Lleva cada solicitud a su servicio (ADR-006). Solo existen las rutas declaradas en la configuración: las internas,
 * que empiezan con /interno, no se pueden alcanzar desde fuera.
 */
@Configuration
class Rutas {
  private static final Logger REGISTRO = LoggerFactory.getLogger(Rutas.class);
  private static final String RESPALDO = "/servicio-no-disponible";

  @Bean
  RouterFunction<ServerResponse> rutasDeServicios(PropiedadesGateway p) {
    RouterFunctions.Builder todas = RouterFunctions.route();
    p.servicios().forEach((nombre, s) -> todas.add(route(nombre)
        .route(dirigidaA(s), http())
        .before(uri(s.url()))
        .filter(circuitBreaker(c -> c.setId(nombre).setFallbackUri(URI.create("forward:" + RESPALDO))))
        .filter(Rutas::repetirConsulta)
        .build()));
    return todas.build();
  }

  /**
   * Repite una vez un GET si se corta la conexión, por ejemplo cuando el servicio se reinicia. Un POST no se repite porque podría
   * registrar algo dos veces. Si se agotó la espera tampoco: el servicio está lento y repetir aumentaría su carga.
   */
  private static ServerResponse repetirConsulta(ServerRequest solicitud, HandlerFunction<ServerResponse> servicio) throws Exception {
    try {
      return servicio.handle(solicitud);
    } catch (ResourceAccessException e) {
      Throwable causa = e.getMostSpecificCause();
      boolean seAgotoLaEspera = causa instanceof HttpTimeoutException || causa instanceof InterruptedIOException;
      if (solicitud.method() != HttpMethod.GET || seAgotoLaEspera) throw e;
      return servicio.handle(solicitud);
    }
  }

  private static RequestPredicate dirigidaA(PropiedadesGateway.Servicio s) {
    return s.rutas().stream().map(r -> path("/api/v1/" + r).or(path("/api/v1/" + r + "/**"))).reduce(RequestPredicate::or).orElseThrow();
  }

  @Bean
  Customizer<Resilience4JCircuitBreakerFactory> circuitos() {
    var configuracion = CircuitBreakerConfig.custom().slidingWindowSize(20).minimumNumberOfCalls(10).failureRateThreshold(50)
        .waitDurationInOpenState(Duration.ofSeconds(10)).permittedNumberOfCallsInHalfOpenState(3).build();
    return f -> {
      f.configureDefault(id -> new Resilience4JConfigBuilder(id).circuitBreakerConfig(configuracion).build());
      f.getCircuitBreakerRegistry().getEventPublisher().onEntryAdded(e -> e.getAddedEntry().getEventPublisher()
          .onStateTransition(t -> REGISTRO.warn("Circuito hacia {}: {}", t.getCircuitBreakerName(), t.getStateTransition())));
    };
  }

  @RestController
  static class Respaldo {
    @RequestMapping(RESPALDO)
    ResponseEntity<ProblemDetail> noDisponible(jakarta.servlet.http.HttpServletRequest solicitud) {
      Object causa = solicitud.getAttribute(MvcUtils.CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);
      REGISTRO.warn("Un servicio no respondió: {}", String.valueOf(causa));
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_PROBLEM_JSON).header("Retry-After", "10")
          .body(ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "El servicio no está disponible en este momento. Inténtalo en unos minutos."));
    }
  }
}
