package ec.edu.uteq.sgac.concurso.normativa;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reglas del reglamento, que se leen de su versión y no están escritas en el código (RN-23, RN-25). */
@Service
public class Versiones {

  /** Lo que una convocatoria toma del reglamento. */
  @Schema(name = "VersionNormativa")
  public record Version(int id, String nombre, int diasInscripcion, List<Requisito> requisitos, List<Documento> documentos, List<Modalidad> modalidades) {}

  @Schema(name = "Requisito")
  public record Requisito(int id, String literal, String descripcion, boolean obligatorio, boolean soloPracticaLaboral) {}

  @Schema(name = "DocumentoExigido")
  public record Documento(int id, String nombre, boolean obligatorio, int tamanoMaximoKb, List<String> formatos) {}

  @Schema(name = "Modalidad")
  public record Modalidad(int id, String nombre, BigDecimal horasMin, BigDecimal horasMax, boolean practicaLaboral) {}

  private static final String CATEDRA = "CATEDRA";

  private final JdbcClient jdbc;

  Versiones(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** La que rige hoy para las ayudantías de cátedra. */
  @Transactional(readOnly = true)
  public Optional<Version> vigente() {
    return jdbc.sql("SELECT normativa.fn_version_vigente(:tipo)").param("tipo", CATEDRA).query(Integer.class).optional().map(this::obtener);
  }

  @Transactional(readOnly = true)
  public Version exigirVigente() {
    return vigente().orElseThrow(() -> ReglaException.conflicto("No hay un reglamento vigente. Solicita al gestor normativo que active uno."));
  }

  @Transactional(readOnly = true)
  public Version obtener(int id) {
    List<Requisito> requisitos = jdbc.sql("""
        SELECT id_requisito AS id, literal, descripcion, obligatorio, condicion = 'PRACTICA_LABORAL' AS solo_practica_laboral
          FROM normativa.requisito WHERE id_version = :id ORDER BY literal""").param("id", id).query(Requisito.class).list();
    List<Documento> documentos = jdbc.sql("""
        SELECT d.id_tipo_documento, d.nombre, d.obligatorio, d.tamano_max_kb, array_agg(f.formato ORDER BY f.formato)
          FROM normativa.tipo_documento d JOIN normativa.formato_documento f USING (id_tipo_documento)
         WHERE d.id_version = :id GROUP BY d.id_tipo_documento ORDER BY d.orden, d.nombre""").param("id", id)
        .query((f, i) -> new Documento(f.getInt(1), f.getString(2), f.getBoolean(3), f.getInt(4), List.of((String[]) f.getArray(5).getArray()))).list();
    List<Modalidad> modalidades = jdbc.sql("SELECT id_modalidad AS id, nombre, horas_min, horas_max, practica_laboral FROM normativa.modalidad WHERE id_version = :id ORDER BY id_modalidad")
        .param("id", id).query(Modalidad.class).list();
    return jdbc.sql("SELECT nombre, dias_inscripcion FROM normativa.version_normativa WHERE id_version = :id").param("id", id)
        .query((f, i) -> new Version(id, f.getString(1), f.getInt(2), requisitos, documentos, modalidades)).single();
  }
}
