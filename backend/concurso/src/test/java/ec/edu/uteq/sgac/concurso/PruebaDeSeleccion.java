package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import tools.jackson.databind.JsonNode;

/** Un concurso con su comisión de tres integrantes. Las postulaciones llegan admitidas sin repetir la revisión, que ya tiene sus pruebas. */
abstract class PruebaDeSeleccion extends PruebaDePostulaciones {
  protected static final String SELECCION = "/api/v1/seleccion";
  protected int meritos;
  protected int oposicion;
  /** Presidente, integrante y secretario. */
  protected final List<String> comision = new ArrayList<>();
  protected final List<Integer> personas = new ArrayList<>();

  @BeforeEach
  void comision() {
    meritos = componente("UNICA");
    oposicion = componente("PROMEDIO");
    String ruta = "/api/v1/convocatorias/" + convocatoria + "/comision";
    List<Map<String, Object>> integrantes = new ArrayList<>();
    obtener(ruta, coordinador).cuerpo().get("cargos").forEach(c -> {
      int d = docente();
      personas.add(d);
      comision.add(LlavesDePrueba.token(d, "DOCENTE"));
      integrantes.add(Map.of("idCargo", c.get("id").asInt(), "idUsuario", d));
    });
    var r = cambiar(ruta, coordinador, Map.of("resolucion", Map.of("organo", "Consejo Directivo", "numero", "C-" + convocatoria, "fecha", HOY.toString()), "integrantes", integrantes));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
  }

  private static int componente(String modo) {
    return PROPIETARIO.sql("SELECT id_componente FROM normativa.componente_evaluacion WHERE id_version = 1 AND modo_calificacion = :modo").param("modo", modo).query(Integer.class).single();
  }

  protected static int rubro(int componente, String literal) {
    return PROPIETARIO.sql("SELECT id_rubro FROM normativa.rubro WHERE id_componente = :c AND literal = :l").param("c", componente).param("l", literal).query(Integer.class).single();
  }

  /** Postulación admitida de otro estudiante. */
  protected int admitida() {
    int quien = estudiante(carrera);
    var r = postular(LlavesDePrueba.token(quien, "ESTUDIANTE"), datos(), documentos());
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    int id = r.cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'ADMITIDA' WHERE id_postulacion = " + id);
    return id;
  }

  /** Como si la oposición ya se hubiera tomado. */
  protected void opositar(int id) {
    forzar("INSERT INTO seleccion.oposicion (id_postulacion, tema, fecha_hora, lugar, citado_en, id_registrado_por) VALUES (%d, 'Tema', now() - interval '1 hour', 'Aula 1', now() - interval '10 days', %d)"
        .formatted(id, personas.getFirst()));
  }

  protected static Map<String, Object> dato(Object valor) {
    return Map.of("valor", valor);
  }

  protected static Map<String, Object> rubroCon(int idRubro, Object... datos) {
    return Map.of("idRubro", idRubro, "datos", List.of(datos));
  }

  protected Respuesta calificarMeritos(String quien, int id, String nota, String... promedios) {
    return cambiar(SELECCION + "/postulaciones/" + id + "/calificaciones/" + meritos, quien, List.of(rubroCon(rubro(meritos, "a"), dato(nota)),
        rubroCon(rubro(meritos, "b"), List.of(promedios).stream().map(PruebaDeSeleccion::dato).toArray())));
  }

  protected Respuesta calificarOposicion(String quien, int id, String material, String exposicion, String respuestas) {
    return cambiar(SELECCION + "/postulaciones/" + id + "/calificaciones/" + oposicion, quien,
        List.of(rubroCon(rubro(oposicion, "a"), dato(material)), rubroCon(rubro(oposicion, "b"), dato(exposicion)), rubroCon(rubro(oposicion, "c"), dato(respuestas))));
  }

  protected static JsonNode componente(JsonNode evaluacion, int id) {
    return evaluacion.get("componentes").valueStream().filter(c -> c.get("componente").get("id").asInt() == id).findFirst().orElseThrow();
  }

  protected void terminarInscripcion() {
    fechas(HOY.minusDays(10).toString(), HOY.minusDays(1).toString());
  }

  /** Deja la convocatoria solo con la asignatura de la prueba. */
  protected void unaAsignatura() {
    forzar("DELETE FROM seleccion.oferta WHERE id_convocatoria = %d AND id_oferta <> %d".formatted(convocatoria, oferta));
  }

  protected void calificar(int id, String nota, String material, String exposicion, String respuestas) {
    calificarMeritos(comision.getFirst(), id, nota, "9.5");
    opositar(id);
    comision.forEach(i -> assertThat(calificarOposicion(i, id, material, exposicion, respuestas).estado()).isEqualTo(200));
  }

  protected Respuesta cerrar(List<Integer> orden, List<Map<String, Integer>> desempates) {
    return enviar(SELECCION + "/ofertas/" + oferta + "/cierre", comision.getFirst(), Map.of("orden", orden, "desempates", desempates));
  }
}
