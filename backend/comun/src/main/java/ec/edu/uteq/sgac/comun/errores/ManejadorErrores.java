package ec.edu.uteq.sgac.comun.errores;

import ec.edu.uteq.sgac.comun.datos.BaseSinCambios;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Convierte los errores en respuestas RFC 9457 sin exponer detalles internos. */
@RestControllerAdvice
public class ManejadorErrores extends ResponseEntityExceptionHandler {
  private static final Logger REGISTRO = LoggerFactory.getLogger(ManejadorErrores.class);

  @ExceptionHandler(ReglaException.class)
  ResponseEntity<ProblemDetail> regla(ReglaException e) {
    return respuesta(e.estado(), e.getMessage(), e.errores());
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ProblemDetail> sinPermiso(AccessDeniedException e) {
    return respuesta(HttpStatus.FORBIDDEN, "Tu rol no permite esta operación.", Map.of());
  }

  @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
  ResponseEntity<ProblemDetail> sinBase(Exception e) {
    REGISTRO.error("La base de datos no responde", e);
    return respuesta(HttpStatus.SERVICE_UNAVAILABLE, "El servicio no está disponible en este momento. Inténtalo en unos minutos.", Map.of());
  }

  @ExceptionHandler(TransactionSystemException.class)
  ResponseEntity<ProblemDetail> transaccion(TransactionSystemException e) {
    return BaseSinCambios.pasajero(e) ? sinBase(e) : inesperado(e);
  }

  /** Las reglas que protege la base llegan aquí si el servicio no las detectó antes, por ejemplo con dos solicitudes simultáneas. */
  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<ProblemDetail> base(DataAccessException e) {
    if (e instanceof CannotAcquireLockException) {
      return respuesta(HttpStatus.CONFLICT, "Otra persona está cambiando este registro. Inténtalo de nuevo.", Map.of());
    }
    if (BaseSinCambios.soloConsulta(e)) {
      REGISTRO.error("La base principal no responde y la réplica no admite cambios");
      return respuesta(HttpStatus.SERVICE_UNAVAILABLE, "Por ahora solo puedes consultar. Inténtalo de nuevo en unos minutos.", Map.of());
    }
    var regla = ErrorDeBase.de(e);
    if (regla.isPresent()) {
      // Solo la primera línea dice qué regla fue; las demás copian la fila, que puede tener datos personales
      REGISTRO.warn("La base rechazó el cambio: {}", e.getMostSpecificCause().getMessage().lines().findFirst().orElse(""));
      return respuesta(HttpStatus.CONFLICT, regla.get().mensaje(), Map.of());
    }
    return inesperado(e);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> inesperado(Exception e) {
    REGISTRO.error("Error no previsto", e);
    return respuesta(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error inesperado. Inténtalo de nuevo.", Map.of());
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders h, HttpStatusCode c, WebRequest r) {
    Map<String, String> errores = new LinkedHashMap<>();
    e.getBindingResult().getFieldErrors().forEach(f -> errores.putIfAbsent(f.getField(), f.getDefaultMessage()));
    return ResponseEntity.badRequest().body(problema(HttpStatus.BAD_REQUEST, "Revisa los campos marcados.", errores));
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e, HttpHeaders h, HttpStatusCode c, WebRequest r) {
    return ResponseEntity.badRequest().body(problema(HttpStatus.BAD_REQUEST, "La solicitud no tiene el formato esperado.", Map.of()));
  }

  @Override
  protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e, HttpHeaders h, HttpStatusCode c, WebRequest r) {
    return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(problema(HttpStatus.CONTENT_TOO_LARGE, "Los archivos superan el tamaño permitido.", Map.of()));
  }

  private static ResponseEntity<ProblemDetail> respuesta(HttpStatus estado, String detalle, Map<String, String> errores) {
    return ResponseEntity.status(estado).body(problema(estado, detalle, errores));
  }

  private static ProblemDetail problema(HttpStatus estado, String detalle, Map<String, String> errores) {
    ProblemDetail p = ProblemDetail.forStatusAndDetail(estado, detalle);
    if (!errores.isEmpty()) p.setProperty("errores", errores);
    return p;
  }
}
