package ec.edu.uteq.sgac.comun.registros;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Deja una línea por solicitud, con el identificador de la traza: así se sigue una solicitud por todos los servicios (RNF-025).
 * No registra la consulta ni el cuerpo, que podrían tener datos personales.
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 2) // justo después del filtro de Spring que abre la traza
public class RegistroDeSolicitudes extends OncePerRequestFilter {
  /** Identificador que recibe quien hace la solicitud. Sirve para buscarla en los registros. */
  public static final String CABECERA = "X-Traza";
  /** La seguridad guarda aquí el número del usuario; al terminar la solicitud ya no está en el contexto. */
  public static final String USUARIO = "sgac.usuario";
  private static final Logger REGISTRO = LoggerFactory.getLogger(RegistroDeSolicitudes.class);

  @Override
  protected boolean shouldNotFilter(HttpServletRequest s) {
    return s.getRequestURI().startsWith("/actuator/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest s, HttpServletResponse r, FilterChain cadena) throws ServletException, IOException {
    long inicio = System.nanoTime();
    String traza = MDC.get("traceId");
    // Solo responde con ella el primer servicio que recibe la solicitud, para no repetir la cabecera
    if (traza != null && s.getHeader("traceparent") == null) r.setHeader(CABECERA, traza);
    boolean completa = false;
    try {
      cadena.doFilter(s, r);
      completa = true;
    } finally {
      var linea = REGISTRO.atInfo();
      if (s.getAttribute(USUARIO) != null) linea = linea.addKeyValue("usuario", s.getAttribute(USUARIO));
      linea.log("{} {} {} en {} ms", s.getMethod(), s.getRequestURI(), completa ? r.getStatus() : 500, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio));
    }
  }
}
