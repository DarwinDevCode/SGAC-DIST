package ec.edu.uteq.sgac.comun.eventos;

import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Conserva la traza de la solicitud para que el evento, publicado más tarde, siga formando parte de ella (W3C traceparent). */
public class TrazaActual {
  static final String CABECERA = "traceparent";
  private final Tracer rastreador;
  private final Propagator propagador;

  public TrazaActual(Tracer rastreador, Propagator propagador) {
    this.rastreador = rastreador;
    this.propagador = propagador;
  }

  Optional<String> traceparent() {
    var contexto = rastreador.currentTraceContext().context();
    if (contexto == null) return Optional.empty();
    Map<String, String> cabeceras = new HashMap<>();
    propagador.inject(contexto, cabeceras, Map::put);
    return Optional.ofNullable(cabeceras.get(CABECERA));
  }

  /** Ejecuta la acción como continuación de la traza guardada. */
  void continuar(String traceparent, String nombre, Runnable accion) {
    if (traceparent == null) {
      accion.run();
      return;
    }
    var tramo = propagador.extract(Map.of(CABECERA, traceparent), Map::get).name(nombre).start();
    try (var alcance = rastreador.withSpan(tramo)) {
      accion.run();
    } catch (RuntimeException e) {
      tramo.error(e);
      throw e;
    } finally {
      tramo.end();
    }
  }
}
