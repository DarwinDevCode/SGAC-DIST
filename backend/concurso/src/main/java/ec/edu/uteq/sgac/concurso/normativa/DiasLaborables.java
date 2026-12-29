package ec.edu.uteq.sgac.concurso.normativa;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Plazos en días laborables: no cuentan los fines de semana ni los días no laborables registrados (RF-057). */
@Service
public class DiasLaborables {

  @Schema(name = "DiaNoLaborable")
  public record DiaNoLaborable(LocalDate desde, LocalDate hasta, String descripcion) {}

  /** @param noLaborables los que caen dentro del plazo y lo alargan */
  @Schema(name = "CierrePropuesto")
  public record Cierre(LocalDate hasta, List<DiaNoLaborable> noLaborables) {}

  private final JdbcClient jdbc;

  DiasLaborables(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** El día de inicio es el primero del plazo si es laborable. */
  @Transactional(readOnly = true)
  public Cierre cierre(LocalDate desde, int dias) {
    // Se revisa un año: ningún plazo real en días laborables se extiende tanto
    LocalDate hasta = jdbc.sql("""
        SELECT dia::date FROM generate_series(:desde::date, :desde::date + 365, interval '1 day') dia
         WHERE extract(isodow FROM dia) < 6
           AND NOT EXISTS (SELECT 1 FROM normativa.dia_no_laborable n WHERE dia::date BETWEEN n.fecha_inicio AND n.fecha_fin)
         ORDER BY dia OFFSET :anteriores LIMIT 1""").param("desde", desde).param("anteriores", dias - 1).query(LocalDate.class).single();
    List<DiaNoLaborable> cruzados = jdbc.sql("""
        SELECT fecha_inicio AS desde, fecha_fin AS hasta, descripcion FROM normativa.dia_no_laborable
         WHERE daterange(fecha_inicio, fecha_fin, '[]') && daterange(:desde::date, :hasta::date, '[]') ORDER BY fecha_inicio""")
        .param("desde", desde).param("hasta", hasta).query(DiaNoLaborable.class).list();
    return new Cierre(hasta, cruzados);
  }

  /** Días laborables desde una fecha hasta otra, incluidas las dos. */
  @Transactional(readOnly = true)
  public int entre(LocalDate desde, LocalDate hasta) {
    return jdbc.sql("""
        SELECT count(*) FROM generate_series(:desde::date, :hasta::date, interval '1 day') dia
         WHERE extract(isodow FROM dia) < 6
           AND NOT EXISTS (SELECT 1 FROM normativa.dia_no_laborable n WHERE dia::date BETWEEN n.fecha_inicio AND n.fecha_fin)""")
        .param("desde", desde).param("hasta", hasta).query(Integer.class).single();
  }
}
