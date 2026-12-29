package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** CU-27: cerrar la calificación (RF-024, RN-09, RN-10). El mínimo del reglamento es 25 y las ofertas de prueba tienen un cupo. */
class CierreTest extends PruebaDeSeleccion {

  @BeforeEach
  void unCupo() {
    forzar("UPDATE seleccion.oferta SET cupos = 1 WHERE id_oferta = " + oferta);
  }

  @Test
  @DisplayName("Con todo calificado declara al ganador, y el estudiante solo ve que fue calificado")
  void ganador() {
    int propia = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'ADMITIDA' WHERE id_postulacion = " + propia);
    int otra = admitida();
    calificar(propia, "9.6", "10", "4", "5");
    calificar(otra, "8", "10", "4", "4");
    terminarInscripcion();
    var vista = ver();
    assertThat(ids(vista)).containsExactly(propia, otra);
    var primero = vista.get("puestos").get(0);
    assertThat(primero.get("total").decimalValue()).as("10 + 1 de méritos y 19 de oposición").isEqualByComparingTo("30");
    assertThat(primero.get("resultado").asString()).isEqualTo("GANADORA");

    var r = cerrar(List.of(propia, otra), List.of());
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("estado").asString()).isEqualTo("CONSOLIDADA");
    assertThat(r.cuerpo().get("puestos").get(1).get("resultado").asString()).isEqualTo("NO_GANADORA");
    assertThat(calificarMeritos(comision.getFirst(), otra, "10", "10").detalle()).isEqualTo("La calificación de esta asignatura ya se cerró.");
    assertThat(cerrar(List.of(propia, otra), List.of()).estado()).isEqualTo(409);

    var vistaEstudiante = obtener(RUTA + "/" + propia, token).cuerpo();
    assertThat(vistaEstudiante.get("estado").asString()).isEqualTo("CALIFICADA");
    assertThat(vistaEstudiante.get("historial").valueStream().map(h -> h.get("estado").asString())).doesNotContain("GANADORA");
    assertThat(obtener(RUTA, token).cuerpo().get("contenido").get(0).get("estado").asString()).isEqualTo("CALIFICADA");
    assertThat(obtener("/api/v1/convocatorias/" + convocatoria, token).cuerpo().get("ofertas").valueStream().map(o -> o.get("estado").asString())).containsOnly("ACTIVA");
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, propia)).isEmpty();
  }

  @Test
  @DisplayName("No se cierra con la inscripción abierta, postulaciones sin revisar o calificaciones incompletas")
  void impedimentos() {
    int id = admitida();
    postular(token, datos(), documentos());
    opositar(id);
    calificarOposicion(comision.getFirst(), id, "9", "4", "5");
    assertThat(ver().get("impedimentos").valueStream().map(JsonNode::asString)).containsExactly("La inscripción sigue abierta.", "Hay 1 postulación sin revisar.",
        "Méritos: falta completar la calificación de 1 postulante.", "Oposición: falta completar la calificación de 1 postulante.");
    assertThat(ver().get("puestos").isEmpty()).isTrue();
    assertThat(cerrar(List.of(id), List.of()).estado()).isEqualTo(409);
  }

  @Test
  @DisplayName("Un empate que persiste lo ordena la comisión e indica el criterio")
  void empate() {
    int a = admitida();
    int b = admitida();
    int c = admitida();
    Stream.of(a, b).forEach(x -> calificar(x, "9.6", "10", "4", "4"));
    calificar(c, "8", "10", "4", "4");
    terminarInscripcion();
    var vista = ver();
    assertThat(vista.get("empates").get(0).valueStream().map(JsonNode::asInt)).containsExactly(a, b);
    int criterio = vista.get("criterios").get(0).get("id").asInt();
    assertThat(cerrar(List.of(b, a, c), List.of()).error("desempates[0]")).startsWith("Elige el criterio");
    var desempate = List.of(Map.of("idPostulacion", a, "idCriterio", criterio));
    assertThat(cerrar(List.of(b, c, a), desempate).detalle()).startsWith("Las calificaciones cambiaron");
    var r = cerrar(List.of(b, a, c), desempate);
    assertThat(ids(r.cuerpo())).containsExactly(b, a, c);
    assertThat(r.cuerpo().get("puestos").get(0).get("criterio").asString()).contains("Art. 22");
    assertThat(r.cuerpo().get("puestos").get(2).get("criterio").isNull()).isTrue();
  }

  @Test
  @DisplayName("Con dos cupos ganan los dos primeros que alcanzan el mínimo")
  void dosCupos() {
    forzar("UPDATE seleccion.oferta SET cupos = 2 WHERE id_oferta = " + oferta);
    int a = admitida();
    int b = admitida();
    int c = admitida();
    calificar(a, "7.2", "6", "2", "2");
    calificar(b, "9", "10", "4", "4");
    calificar(c, "9.5", "10", "4", "4");
    terminarInscripcion();
    assertThat(resultados(cerrar(List.of(c, b, a), List.of()).cuerpo())).containsExactly("GANADORA", "GANADORA", "NO_GANADORA");
  }

  @Test
  @DisplayName("Si nadie alcanza el mínimo o nadie se presentó, el concurso queda desierto")
  void desierto() {
    int baja = admitida();
    int ausente = admitida();
    calificar(baja, "7.2", "6", "2", "2");
    opositar(ausente);
    enviar(SELECCION + "/postulaciones/" + ausente + "/inasistencia", comision.getFirst(), null);
    terminarInscripcion();
    var r = cerrar(List.of(baja), List.of()).cuerpo();
    assertThat(r.get("estado").asString()).isEqualTo("DESIERTA");
    assertThat(resultados(r)).containsExactly("DESIERTA");
  }

  @Test
  @DisplayName("Dos cierres simultáneos dejan un solo resultado")
  void simultaneos() {
    int id = admitida();
    calificar(id, "9.6", "10", "4", "4");
    terminarInscripcion();
    var estados = Stream.of(0, 1).map(i -> CompletableFuture.supplyAsync(() -> cambiarOrden(comision.get(i), List.of(id)))).toList().stream().map(CompletableFuture::join).sorted().toList();
    assertThat(estados).containsExactly(200, 409);
  }

  private int cambiarOrden(String quien, List<Integer> orden) {
    return enviar(SELECCION + "/ofertas/" + oferta + "/cierre", quien, Map.of("orden", orden)).estado();
  }

  private void terminarInscripcion() {
    fechas(HOY.minusDays(10).toString(), HOY.minusDays(1).toString());
  }

  private void calificar(int id, String nota, String material, String exposicion, String respuestas) {
    calificarMeritos(comision.getFirst(), id, nota, "9.5");
    opositar(id);
    comision.forEach(i -> assertThat(calificarOposicion(i, id, material, exposicion, respuestas).estado()).isEqualTo(200));
  }

  private JsonNode ver() {
    return obtener(SELECCION + "/ofertas/" + oferta + "/cierre", comision.getFirst()).cuerpo();
  }

  private Respuesta cerrar(List<Integer> orden, List<Map<String, Integer>> desempates) {
    return enviar(SELECCION + "/ofertas/" + oferta + "/cierre", comision.getFirst(), Map.of("orden", orden, "desempates", desempates));
  }

  private static Stream<Integer> ids(JsonNode vista) {
    return vista.get("puestos").valueStream().map(p -> p.get("idPostulacion").asInt());
  }

  private static Stream<String> resultados(JsonNode vista) {
    return vista.get("puestos").valueStream().map(p -> p.get("resultado").asString());
  }
}
