package ec.edu.uteq.sgac.gateway;

import ec.edu.uteq.sgac.comun.errores.RespuestaProblema;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Limita las solicitudes por minuto. Con sesión se cuentan por persona y sin sesión, por dirección; los ingresos y registros
 * tienen además un límite propio. Las cuentas están en memoria porque hay un solo gateway (ADR-006).
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
class Limites extends OncePerRequestFilter {

  /** @param capacidad solicitudes admitidas por minuto */
  private record Clave(String grupo, String quien, int capacidad) {}

  private final Map<Clave, Bucket> cubetas = new ConcurrentHashMap<>();
  private final PropiedadesGateway limites;
  private final JsonMapper json;

  Limites(PropiedadesGateway limites, JsonMapper json) {
    this.limites = limites;
    this.json = json;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest s) {
    return !s.getRequestURI().startsWith("/api/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest s, HttpServletResponse r, FilterChain cadena) throws ServletException, IOException {
    ConsumptionProbe resultado = cubeta(clave(s)).tryConsumeAndReturnRemaining(1);
    if (resultado.isConsumed()) {
      cadena.doFilter(s, r);
      return;
    }
    long segundos = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(resultado.getNanosToWaitForRefill()));
    r.setHeader("Retry-After", String.valueOf(segundos));
    RespuestaProblema.escribir(r, json, HttpStatus.TOO_MANY_REQUESTS, "Hay demasiadas solicitudes seguidas. Espera un momento e inténtalo de nuevo.");
  }

  private Clave clave(HttpServletRequest s) {
    String ruta = s.getRequestURI();
    boolean ingreso = s.getMethod().equals("POST") && (ruta.equals("/api/v1/sesion") || ruta.equals("/api/v1/cuentas/estudiantes"));
    if (ingreso) return new Clave("ingreso", s.getRemoteAddr(), limites.limiteDeIngresos());
    return UsuarioActual.siHay().map(u -> new Clave("usuario", String.valueOf(u.id()), limites.limitePorUsuario()))
        .orElseGet(() -> new Clave("direccion", s.getRemoteAddr(), limites.limitePorDireccion()));
  }

  private Bucket cubeta(Clave c) {
    return cubetas.computeIfAbsent(c, k -> Bucket.builder().addLimit(l -> l.capacity(k.capacidad()).refillGreedy(k.capacidad(), Duration.ofMinutes(1))).build());
  }

  /** Quien no ha hecho solicitudes en el último minuto vuelve a tener el cupo completo: olvidarlo no cambia nada y libera memoria. */
  @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
  void limpiar() {
    cubetas.entrySet().removeIf(e -> e.getValue().getAvailableTokens() >= e.getKey().capacidad());
  }
}
