package ec.edu.uteq.sgac.comun.eventos;

import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Guarda el evento en la misma transacción del cambio que lo origina. Si la transacción se deshace, el evento no existe;
 * si se confirma, se publicará aunque RabbitMQ esté caído en ese momento.
 *
 * <p>La secuencia es el número de la fila. Para que dos cambios del mismo registro queden en orden,
 * hay que modificar el registro antes de llamar a {@link #registrar}: su bloqueo ordena las transacciones.
 */
public class BandejaSalida {
  /** Dentro de «datos» se guarda también la traza, porque el modelo no tiene una columna para ella. */
  static final String TRAZA = "traza";
  static final String DATOS = "datos";

  private final JdbcClient jdbc;
  private final JsonMapper json;
  private final TrazaActual traza;

  public BandejaSalida(JdbcClient jdbc, JsonMapper json, TrazaActual traza) {
    this.jdbc = jdbc;
    this.json = json;
    this.traza = traza;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void registrar(String tipo, String entidad, int idEntidad, Object datos) {
    Map<String, Object> contenido = new HashMap<>();
    contenido.put(DATOS, datos);
    traza.traceparent().ifPresent(t -> contenido.put(TRAZA, t));
    jdbc.sql("INSERT INTO soporte.evento (tipo, entidad, id_entidad, datos) VALUES (:tipo, :entidad, :id, :datos::jsonb)")
        .param("tipo", tipo).param("entidad", entidad).param("id", idEntidad).param("datos", json.writeValueAsString(contenido))
        .update();
  }
}
