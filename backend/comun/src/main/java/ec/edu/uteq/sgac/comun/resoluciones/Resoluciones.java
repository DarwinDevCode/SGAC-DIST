package ec.edu.uteq.sgac.comun.resoluciones;

import ec.edu.uteq.sgac.comun.errores.Errores;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Resoluciones que se emiten fuera del sistema. Aquí queda su referencia: órgano, número y fecha (RF-020, RF-026). */
@Repository
public class Resoluciones {
  private static final int TEXTO_MAXIMO = 60;
  private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

  @Schema(name = "Resolucion")
  public record Resolucion(String organo, String numero, LocalDate fecha) {}

  private record Registrada(int id, LocalDate fecha) {}

  private final JdbcClient jdbc;

  Resoluciones(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public static void validar(Errores errores, Resolucion r) {
    errores.texto(r == null ? null : r.organo(), TEXTO_MAXIMO, "resolucion.organo", "Escribe el órgano que la emitió.")
        .texto(r == null ? null : r.numero(), TEXTO_MAXIMO, "resolucion.numero", "Escribe el número de la resolución.")
        .si(r == null || r.fecha() == null, "resolucion.fecha", "Indica la fecha de la resolución.")
        .si(r != null && r.fecha() != null && r.fecha().isAfter(LocalDate.now(ZONA)), "resolucion.fecha", "La fecha no puede ser futura.");
  }

  /**
   * Una resolución puede respaldar varios actos: si ya está registrada en la unidad, se usa la misma.
   *
   * @param idUnidad nula si no es de una facultad, como la que aprueba un reglamento
   * @param propia la que este registro usaba y nadie más, de modo que se puede corregir su fecha; nula si no hay
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public int registrar(Integer idUnidad, Resolucion r, Integer propia) {
    String organo = r.organo().strip();
    String numero = r.numero().strip();
    var nueva = jdbc.sql("""
        INSERT INTO soporte.resolucion (organo, numero, fecha, id_unidad) VALUES (:organo, :numero, :fecha, :unidad)
        ON CONFLICT (id_unidad, organo, numero) DO NOTHING RETURNING id_resolucion""")
        .param("organo", organo).param("numero", numero).param("fecha", r.fecha()).param("unidad", idUnidad).query(Integer.class).optional();
    if (nueva.isPresent()) return nueva.get();
    Registrada existente = jdbc.sql("SELECT id_resolucion AS id, fecha FROM soporte.resolucion WHERE id_unidad IS NOT DISTINCT FROM :unidad::integer AND organo = :organo AND numero = :numero")
        .param("unidad", idUnidad).param("organo", organo).param("numero", numero).query(Registrada.class).single();
    if (existente.fecha().equals(r.fecha())) return existente.id();
    new Errores().si(propia == null || propia != existente.id(), "resolucion.fecha", "Esta resolución ya está registrada con otra fecha.").lanzar();
    jdbc.sql("UPDATE soporte.resolucion SET fecha = :fecha WHERE id_resolucion = :id").param("fecha", r.fecha()).param("id", existente.id()).update();
    return existente.id();
  }
}
