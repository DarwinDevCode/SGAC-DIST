package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** CU-29: resultados publicados con la resolución que los aprueba (RF-026). */
class PublicacionTest extends PruebaDeSeleccion {

  @Test
  @DisplayName("Sin cerrar la calificación o sin resolución no se publica")
  void requisitos() {
    assertThat(publicar(coordinador, resolucion("R-0")).detalle()).startsWith("La comisión todavía no cierra la calificación de:");
    terminarInscripcion();
    unaAsignatura();
    assertThat(cerrar(List.of(), List.of()).estado()).isEqualTo(200);
    var r = publicar(coordinador, Map.of());
    assertThat(r.estado()).isEqualTo(400);
    assertThat(r.cuerpo().get("errores").propertyNames()).contains("resolucion.numero", "resolucion.fecha", "resolucion.organo");
    assertThat(publicar(coordinador(carrera()), resolucion("R-0")).estado()).as("de otra carrera").isEqualTo(404);
    assertThat(publicar(comision.getFirst(), resolucion("R-0")).estado()).as("un docente").isEqualTo(403);
    assertThat(eventos()).isEmpty();
  }

  @Test
  @DisplayName("El estudiante ve su puntaje solo después de publicarse, y el evento lleva todo lo que necesita Ayudantías")
  void publicado() {
    forzar("UPDATE seleccion.oferta SET cupos = 1 WHERE id_oferta = " + oferta);
    int gana = admitida();
    int sigue = admitida();
    calificar(gana, "9.6", "10", "4", "5");
    calificar(sigue, "8", "9.5", "3.5", "4");
    terminarInscripcion();
    unaAsignatura();
    var cierre = cerrar(List.of(gana, sigue), List.of());
    assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);
    String suya = LlavesDePrueba.token(estudianteDe(sigue), "ESTUDIANTE");
    assertThat(obtener("/api/v1/postulaciones/" + sigue, suya).cuerpo().get("resultado").isNull()).isTrue();

    var r = publicar(coordinador, resolucion("R-" + convocatoria));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("etapa").asString()).isEqualTo("RESULTADOS_PUBLICADOS");
    JsonNode vista = obtener("/api/v1/postulaciones/" + sigue, suya).cuerpo();
    assertThat(vista.get("estado").asString()).isEqualTo("NO_GANADORA");
    assertThat(vista.get("resultado").get("posicion").asInt()).isEqualTo(2);
    assertThat(vista.get("resultado").get("puntajes")).hasSize(2);
    assertThat(vista.get("resultado").get("total").decimalValue()).isEqualByComparingTo(cierre.cuerpo().get("puestos").get(1).get("total").decimalValue());

    JsonNode datos = eventos().getFirst();
    String ejemplo = "eventos/resultados.publicados.v1.json";
    Contratos.comprobarEvento(ejemplo, ((ObjectNode) json.readTree(Contratos.leer(ejemplo))).set("datos", datos).toString());
    assertThat(datos.get("ofertas").get(0).get("postulaciones").valueStream().map(p -> p.get("id").asInt() + " " + p.get("estado").asString())).containsExactly(gana + " GANADORA", sigue + " NO_GANADORA");
    assertThat(publicar(coordinador, resolucion("R-" + convocatoria)).detalle()).isEqualTo("Los resultados ya se publicaron.");
    assertThat(eventos()).hasSize(1);
    String administrador = LlavesDePrueba.token(persona("ADMINISTRADOR", null), "ADMINISTRADOR");
    String publicado = "SELECT count(*) FROM soporte.evento WHERE tipo = '%s' AND id_entidad = %d AND procesado_en IS NOT NULL".formatted(Topologia.RESULTADOS_PUBLICADOS, convocatoria);
    await().until(() -> PROPIETARIO.sql(publicado).query(Integer.class).single() == 1);
    assertThat(enviar("/api/v1/convocatorias/resultados/republicacion", coordinador, null).estado()).isEqualTo(403);
    assertThat(enviar("/api/v1/convocatorias/resultados/republicacion", administrador, null).cuerpo().get("eventos").asInt()).isPositive();
    assertThat(eventos()).as("es el mismo evento").hasSize(1);
  }

  @Test
  @DisplayName("Publica 350 resultados en menos de 3 segundos (RNF-022)")
  void lote() {
    terminarInscripcion();
    unaAsignatura();
    assertThat(cerrar(List.of(), List.of()).estado()).isEqualTo(200);
    forzar("""
        WITH p AS (INSERT INTO seleccion.postulacion (id_oferta, id_estudiante, id_carrera, semestre, porcentaje_malla, calificacion_asignatura, horas_disponibles, estado)
                   SELECT %d, 900000 + n, %d, 6, 70, 8, 10, 'DESIERTA' FROM generate_series(1, 350) n RETURNING id_postulacion)
        INSERT INTO seleccion.resultado (id_postulacion, puntaje_total, posicion) SELECT id_postulacion, 20, row_number() OVER () FROM p""".formatted(oferta, carrera));
    Instant inicio = Instant.now();
    assertThat(publicar(coordinador, resolucion("L-" + convocatoria)).estado()).isEqualTo(200);
    assertThat(Duration.between(inicio, Instant.now())).isLessThan(Duration.ofSeconds(3));
    assertThat(eventos().getFirst().get("ofertas").get(0).get("postulaciones")).hasSize(350);
  }

  private void unaAsignatura() {
    forzar("DELETE FROM seleccion.oferta WHERE id_convocatoria = %d AND id_oferta <> %d".formatted(convocatoria, oferta));
  }

  private Respuesta publicar(String quien, Map<String, ?> pedido) {
    return enviar("/api/v1/convocatorias/" + convocatoria + "/resultados", quien, pedido);
  }

  private static Map<String, ?> resolucion(String numero) {
    return Map.of("resolucion", Map.of("organo", "Consejo Directivo", "numero", numero, "fecha", HOY.toString()));
  }

  private int estudianteDe(int postulacion) {
    return PROPIETARIO.sql("SELECT id_estudiante FROM seleccion.postulacion WHERE id_postulacion = :id").param("id", postulacion).query(Integer.class).single();
  }

  private List<JsonNode> eventos() {
    return PROPIETARIO.sql("SELECT datos->>'datos' FROM soporte.evento WHERE tipo = :tipo AND id_entidad = :id").param("tipo", Topologia.RESULTADOS_PUBLICADOS).param("id", convocatoria)
        .query(String.class).list().stream().map(json::readTree).toList();
  }
}
