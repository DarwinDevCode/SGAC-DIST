package ec.edu.uteq.sgac.concurso.normativa;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Feriados y suspensiones que no cuentan en los plazos (CU-12; RF-057). Un cambio solo afecta a los plazos que se calculen después: las fechas ya publicadas no se mueven. */
@Service
public class CalendarioNoLaborable {

  @Schema(name = "TipoDeDiaNoLaborable", enumAsRef = true)
  public enum Tipo { FERIADO, SUSPENSION }

  @Schema(name = "DiaRegistrado")
  public record Dia(int id, Tipo tipo, String descripcion, LocalDate desde, LocalDate hasta) {}

  /** @param hasta nulo si es un solo día */
  @Schema(name = "EdicionDeDiaNoLaborable")
  public record Edicion(Tipo tipo, String descripcion, LocalDate desde, @Schema(nullable = true) LocalDate hasta) {}

  private final JdbcClient jdbc;

  CalendarioNoLaborable(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  public List<Dia> listar(int anio) {
    return jdbc.sql("""
        SELECT id_dia AS id, tipo, descripcion, fecha_inicio AS desde, fecha_fin AS hasta FROM normativa.dia_no_laborable
         WHERE :anio BETWEEN extract(year FROM fecha_inicio) AND extract(year FROM fecha_fin) ORDER BY fecha_inicio, id_dia""").param("anio", anio).query(Dia.class).list();
  }

  @Transactional
  public Dia registrar(Edicion d) {
    int id = comprobado(d, 0, "INSERT INTO normativa.dia_no_laborable (tipo, descripcion, fecha_inicio, fecha_fin) VALUES (:tipo, :descripcion, :desde, :hasta) RETURNING id_dia");
    return obtener(id);
  }

  @Transactional
  public Dia corregir(int id, Edicion d) {
    obtener(id);
    comprobado(d, id, "UPDATE normativa.dia_no_laborable SET tipo = :tipo, descripcion = :descripcion, fecha_inicio = :desde, fecha_fin = :hasta WHERE id_dia = :id RETURNING id_dia");
    return obtener(id);
  }

  @Transactional
  public void eliminar(int id) {
    obtener(id);
    jdbc.sql("DELETE FROM normativa.dia_no_laborable WHERE id_dia = :id").param("id", id).update();
  }

  private int comprobado(Edicion d, int id, String sentencia) {
    LocalDate hasta = d.hasta() == null ? d.desde() : d.hasta();
    var e = new Errores().si(d.tipo() == null, "tipo", "Elige el tipo.").texto(d.descripcion(), 150, "descripcion", "Escribe la descripción.").si(d.desde() == null, "desde", "Indica la fecha.")
        .si(d.desde() != null && hasta.isBefore(d.desde()), "hasta", "El fin no puede ser anterior al inicio.");
    e.lanzar();
    e.si(jdbc.sql("""
        SELECT EXISTS (SELECT 1 FROM normativa.dia_no_laborable WHERE tipo = :tipo AND id_dia <> :id AND daterange(fecha_inicio, fecha_fin, '[]') && daterange(:desde::date, :hasta::date, '[]'))""")
        .param("tipo", d.tipo().name()).param("id", id).param("desde", d.desde()).param("hasta", hasta).query(Boolean.class).single(), "desde", "Ya hay un registro de este tipo en esas fechas.").lanzar();
    return jdbc.sql(sentencia).param("tipo", d.tipo().name()).param("descripcion", d.descripcion().strip()).param("desde", d.desde()).param("hasta", hasta).param("id", id).query(Integer.class).single();
  }

  private Dia obtener(int id) {
    return jdbc.sql("SELECT id_dia AS id, tipo, descripcion, fecha_inicio AS desde, fecha_fin AS hasta FROM normativa.dia_no_laborable WHERE id_dia = :id").param("id", id).query(Dia.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("El registro ya no existe."));
  }
}
