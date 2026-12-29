package ec.edu.uteq.sgac.comun.errores;

import java.util.Map;
import org.springframework.http.HttpStatus;

/** Rechazo previsto de una operación, con un mensaje apto para el usuario y, si procede, los campos por corregir. */
public class ReglaException extends RuntimeException {
  private final HttpStatus estado;
  private final transient Map<String, String> errores;

  public ReglaException(HttpStatus estado, String mensaje, Map<String, String> errores) {
    super(mensaje);
    this.estado = estado;
    this.errores = Map.copyOf(errores);
  }

  public static ReglaException conflicto(String mensaje) {
    return new ReglaException(HttpStatus.CONFLICT, mensaje, Map.of());
  }

  public static ReglaException noEncontrado(String mensaje) {
    return new ReglaException(HttpStatus.NOT_FOUND, mensaje, Map.of());
  }

  public static ReglaException campos(Map<String, String> errores) {
    return new ReglaException(HttpStatus.BAD_REQUEST, "Revisa los campos marcados.", errores);
  }

  public HttpStatus estado() {
    return estado;
  }

  public Map<String, String> errores() {
    return errores;
  }
}
