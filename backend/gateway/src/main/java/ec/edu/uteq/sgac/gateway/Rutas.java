package ec.edu.uteq.sgac.gateway;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.filter.CircuitBreakerFilterFunctions.circuitBreaker;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.URI;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.cloud.gateway.server.mvc.common.MvcUtils;
import org.springframework.cloud.gateway.server.mvc.config.GatewayMvcProperties;
import org.springframework.cloud.gateway.server.mvc.handler.ProxyExchange;
import org.springframework.cloud.gateway.server.mvc.handler.RestClientProxyExchange;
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
import org.springframework.web.client.RestClient;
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
    p.servicios().forEach((nombre, s) -> {
      var instancias = new Instancias(s.url());
      todas.add(route(nombre)
          .route(dirigidaA(s), http())
          .filter(circuitBreaker(c -> c.setId(nombre).setFallbackUri(URI.create("forward:" + RESPALDO))))
          .filter((solicitud, servicio) -> repartir(instancias, solicitud, servicio))
          .build());
    });
    return todas.build();
  }

  /**
   * Atiende la solicitud con la instancia menos ocupada. Si no se puede conectar con ella, pasa a la siguiente: la solicitud no
   * llegó a ninguna parte. Si la conexión se corta después, solo se repite un GET, porque una escritura pudo haberse registrado. Si se
   * agotó la espera no se repite nada: aumentaría la carga de un servicio lento.
   */
  private static ServerResponse repartir(Instancias instancias, ServerRequest solicitud, HandlerFunction<ServerResponse> servicio) throws Exception {
    List<URI> turnos = instancias.enOrden();
    int intentos = Math.max(2, turnos.size());
    for (int i = 0; ; i++) {
      URI instancia = turnos.get(i % turnos.size());
      instancias.empieza(instancia);
      try {
        return servicio.handle(uri(instancia).apply(solicitud));
      } catch (ResourceAccessException e) {
        instancias.fallo(instancia);
        if (i + 1 >= intentos || !sePuedeRepetir(solicitud.method(), e)) throw e;
      } finally {
        instancias.termina(instancia);
      }
    }
  }

  private static boolean sePuedeRepetir(HttpMethod metodo, Throwable e) {
    return sinConexion(e) || (metodo == HttpMethod.GET && !seAgotoLaEspera(e));
  }

  private static boolean sinConexion(Throwable e) {
    return tieneCausa(e, ConnectException.class, NoRouteToHostException.class, HttpConnectTimeoutException.class);
  }

  private static boolean seAgotoLaEspera(Throwable e) {
    return tieneCausa(e, HttpTimeoutException.class, InterruptedIOException.class);
  }

  /** Se busca en toda la cadena: el cliente HTTP indica «conexión rechazada» con una excepción que a su vez tiene otra causa. */
  private static boolean tieneCausa(Throwable e, Class<?>... tipos) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      for (Class<?> tipo : tipos) if (tipo.isInstance(t)) return true;
    }
    return false;
  }

  /**
   * El circuito protege de un servicio lento o detenido. Una conexión cortada es de una instancia que terminó: si contara, dejaría sin
   * servicio a las demás.
   */
  private static boolean cuentaComoFalla(Throwable e) {
    return sinConexion(e) || seAgotoLaEspera(e) || !tieneCausa(e, IOException.class);
  }

  /** Las cargas de archivos esperan más: además de guardarse, tienen que terminar de llegar. */
  @Bean
  ProxyExchange intercambio(RestClient.Builder cliente, GatewayMvcProperties p, ClientHttpRequestFactoryBuilder<?> conexiones, HttpClientSettings ajustes,
      PropiedadesGateway g) {
    var normal = new RestClientProxyExchange(cliente.clone().build(), p);
    var archivos = new RestClientProxyExchange(cliente.clone().requestFactory(conexiones.build(ajustes.withReadTimeout(g.esperaDeArchivos()))).build(), p);
    return s -> (MediaType.MULTIPART_FORM_DATA.isCompatibleWith(s.getHeaders().getContentType()) ? archivos : normal).exchange(s);
  }

  private static RequestPredicate dirigidaA(PropiedadesGateway.Servicio s) {
    return s.rutas().stream().map(r -> path("/api/v1/" + r).or(path("/api/v1/" + r + "/**"))).reduce(RequestPredicate::or).orElseThrow();
  }

  @Bean
  Customizer<Resilience4JCircuitBreakerFactory> circuitos() {
    var configuracion = CircuitBreakerConfig.custom().slidingWindowSize(20).minimumNumberOfCalls(10).failureRateThreshold(50)
        .waitDurationInOpenState(Duration.ofSeconds(10)).permittedNumberOfCallsInHalfOpenState(3).recordException(Rutas::cuentaComoFalla).build();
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
