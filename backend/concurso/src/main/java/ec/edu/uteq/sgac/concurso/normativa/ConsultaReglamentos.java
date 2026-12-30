package ec.edu.uteq.sgac.concurso.normativa;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.resoluciones.Resoluciones.Resolucion;
import io.swagger.v3.oas.annotations.media.Schema;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Versiones del reglamento de ayudantías de cátedra (CU-10; RF-050). */
@Service
public class ConsultaReglamentos {

  /** Depende de la fecha: una versión activada con anticipación es próxima hasta que empieza a regir, y una derogada rige hasta su último día. */
  @Schema(name = "EtapaDelReglamento", enumAsRef = true)
  public enum Etapa { BORRADOR, PROXIMA, VIGENTE, DEROGADA }

  /**
   * @param vigenteHasta primer día en que ya no rige
   * @param convocatorias las que se rigen por ella
   */
  @Schema(name = "ResumenDeReglamento")
  public record Resumen(int id, String nombre, Etapa etapa, @Schema(nullable = true) LocalDate vigenteDesde, @Schema(nullable = true) LocalDate vigenteHasta, int convocatorias) {}

  /**
   * @param origen la versión de la que se copió
   * @param pendientes lo que impide activarla
   * @param huella identifica el contenido que se leyó: al guardar se comprueba que nadie lo cambió mientras tanto
   */
  @Schema(name = "Reglamento")
  public record Detalle(int id, Etapa etapa, @Schema(nullable = true) LocalDate vigenteDesde, @Schema(nullable = true) LocalDate vigenteHasta, @Schema(nullable = true) Resolucion resolucion,
      @Schema(nullable = true) String origen, int convocatorias, Contenido contenido, List<String> pendientes, String huella) {}

  private record Fila(int id, Etapa etapa, LocalDate vigenteDesde, LocalDate vigenteHasta, String organo, String numero, LocalDate fecha, String origen, int convocatorias) {}

  private static final String ETAPA = """
      CASE WHEN v.estado = 'BORRADOR' THEN 'BORRADOR' WHEN v.vigente_desde > soporte.fn_fecha_local() THEN 'PROXIMA'
           WHEN v.vigente_hasta <= soporte.fn_fecha_local() THEN 'DEROGADA' ELSE 'VIGENTE' END AS etapa,
      v.vigente_desde, v.vigente_hasta, (SELECT count(*) FROM seleccion.convocatoria c WHERE c.id_version = v.id_version AND c.estado <> 'BORRADOR') AS convocatorias""";

  private final JdbcClient jdbc;
  private final TablasDelReglamento tablas;

  ConsultaReglamentos(JdbcClient jdbc, TablasDelReglamento tablas) {
    this.jdbc = jdbc;
    this.tablas = tablas;
  }

  /** Primero los borradores y después de la más reciente a la más antigua. */
  @Transactional(readOnly = true)
  public List<Resumen> listar() {
    return jdbc.sql("SELECT v.id_version AS id, v.nombre, " + ETAPA + " FROM normativa.version_normativa v WHERE v.tipo_ayudantia = 'CATEDRA' ORDER BY v.vigente_desde DESC NULLS FIRST, v.id_version DESC")
        .query(Resumen.class).list();
  }

  @Transactional(readOnly = true)
  public Detalle obtener(int id) {
    Fila f = jdbc.sql("SELECT v.id_version AS id, " + ETAPA + """
        , r.organo, r.numero, r.fecha, o.nombre AS origen FROM normativa.version_normativa v LEFT JOIN soporte.resolucion r USING (id_resolucion)
          LEFT JOIN normativa.version_normativa o ON o.id_version = v.id_version_origen WHERE v.id_version = :id""").param("id", id).query(Fila.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("El reglamento no existe."));
    Contenido contenido = tablas.leer(id);
    return new Detalle(id, f.etapa(), f.vigenteDesde(), f.vigenteHasta(), f.numero() == null ? null : new Resolucion(f.organo(), f.numero(), f.fecha()), f.origen(), f.convocatorias(), contenido,
        f.etapa() == Etapa.BORRADOR ? pendientes(id) : List.of(), huella(contenido));
  }

  /** Los comprueba la base, que tampoco deja activar una versión que los tenga (RN-26). */
  List<String> pendientes(int id) {
    return jdbc.sql("SELECT * FROM normativa.fn_errores_version(:id)").param("id", id).query(String.class).list();
  }

  static String huella(Contenido c) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(c.toString().getBytes(StandardCharsets.UTF_8)), 0, 16);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
