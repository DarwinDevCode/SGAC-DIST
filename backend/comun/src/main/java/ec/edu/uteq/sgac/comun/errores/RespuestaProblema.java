package ec.edu.uteq.sgac.comun.errores;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import tools.jackson.databind.json.JsonMapper;

/** Escribe un error en el formato RFC 9457 desde los filtros, donde no llega el manejador de excepciones. */
public final class RespuestaProblema {

  private RespuestaProblema() {}

  public static void escribir(HttpServletResponse respuesta, JsonMapper json, HttpStatus estado, String detalle) throws IOException {
    respuesta.setStatus(estado.value());
    respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
    respuesta.getOutputStream().write(json.writeValueAsBytes(ProblemDetail.forStatusAndDetail(estado, detalle)));
  }
}
