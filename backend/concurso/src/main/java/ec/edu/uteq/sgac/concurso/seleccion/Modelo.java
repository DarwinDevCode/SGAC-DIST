package ec.edu.uteq.sgac.concurso.seleccion;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Modelo de evaluación de una versión normativa: qué se califica, quién y con qué tablas (RN-06, RN-08, RN-23). */
@Repository
class Modelo {

  /** UNICA: la registra un integrante por la comisión. PROMEDIO: califica cada uno; es la prueba de oposición. */
  @Schema(name = "ModoDeCalificacion", enumAsRef = true)
  public enum Modo { UNICA, PROMEDIO }

  /** Cómo se obtienen los puntos: de una tabla, de una tabla por cada valor, por cada unidad o directamente. */
  @Schema(name = "CalculoDeRubro", enumAsRef = true)
  public enum Calculo { RANGO, RANGO_ACUMULADO, POR_UNIDAD, DIRECTO }

  @Schema(name = "ComponenteDeEvaluacion")
  public record Componente(int id, String nombre, BigDecimal puntajeMaximo, Modo modo, List<Rubro> rubros) {}

  @Schema(name = "RubroDeEvaluacion")
  public record Rubro(int id, String nombre, Calculo calculo, BigDecimal puntajeMaximo, @Schema(nullable = true) BigDecimal puntosPorUnidad,
      @Schema(nullable = true) Integer ventanaMeses, List<Rango> rangos) {}

  @Schema(name = "RangoDeRubro")
  public record Rango(BigDecimal desde, BigDecimal hasta, BigDecimal puntos) {}

  private final JdbcClient jdbc;

  Modelo(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  List<Componente> deVersion(int idVersion) {
    record FilaRango(int idRubro, BigDecimal desde, BigDecimal hasta, BigDecimal puntos) {}
    record FilaRubro(int idComponente, String componente, BigDecimal maximoComponente, Modo modo, int id, String nombre, Calculo calculo, BigDecimal maximo, BigDecimal porUnidad, Integer ventana) {}
    Map<Integer, List<Rango>> rangos = new LinkedHashMap<>();
    jdbc.sql("""
        SELECT g.id_rubro, g.desde, g.hasta, g.puntos FROM normativa.rango_rubro g JOIN normativa.rubro USING (id_rubro) JOIN normativa.componente_evaluacion USING (id_componente)
         WHERE id_version = :version ORDER BY g.id_rubro, g.desde DESC""").param("version", idVersion).query(FilaRango.class).list()
        .forEach(g -> rangos.computeIfAbsent(g.idRubro(), x -> new ArrayList<>()).add(new Rango(g.desde(), g.hasta(), g.puntos())));
    Map<Integer, Componente> componentes = new LinkedHashMap<>();
    jdbc.sql("""
        SELECT c.id_componente, c.nombre AS componente, c.puntaje_maximo AS maximo_componente, c.modo_calificacion AS modo, r.id_rubro AS id, r.nombre, r.tipo_calculo AS calculo,
               r.puntaje_maximo AS maximo, r.puntos_por_unidad AS por_unidad, r.ventana_meses AS ventana
          FROM normativa.componente_evaluacion c JOIN normativa.rubro r USING (id_componente) WHERE c.id_version = :version ORDER BY c.orden, r.literal""")
        .param("version", idVersion).query(FilaRubro.class).list()
        .forEach(f -> componentes.computeIfAbsent(f.idComponente(), id -> new Componente(id, f.componente(), f.maximoComponente(), f.modo(), new ArrayList<>())).rubros()
            .add(new Rubro(f.id(), f.nombre(), f.calculo(), f.maximo(), f.porUnidad(), f.ventana(), rangos.getOrDefault(f.id(), List.of()))));
    return List.copyOf(componentes.values());
  }
}
