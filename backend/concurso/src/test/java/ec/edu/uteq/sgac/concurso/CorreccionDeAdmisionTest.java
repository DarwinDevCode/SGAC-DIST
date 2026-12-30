package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** CU-30: el coordinador corrige una verificación o una admisión ya decidida (RF-061, RN-27). */
class CorreccionDeAdmisionTest extends PruebaDeSeleccion {
  private static final String MOTIVO = "Se revisó el récord equivocado.";
  private int primera;
  private int segunda;

  @BeforeEach
  void admitidas() {
    primera = verificada();
    segunda = verificada();
  }

  @Test
  @DisplayName("Con el concurso abierto cambia la verificación y la admisión en los dos sentidos, conserva lo anterior y avisa cada vez")
  void concursoAbierto() {
    assertThat(corregir(coordinador, primera, List.of(), false, " ", null).error("motivo")).startsWith("Escribe el motivo");
    assertThat(corregir(coordinador, primera, List.of(), true, MOTIVO, null).detalle()).isEqualTo("No hay cambios que corregir.");
    assertThat(corregir(coordinador, primera, List.of(requisito("d", "NO_CUMPLE")), null, MOTIVO, null).detalle()).isEqualTo("No puede quedar admitida. El requisito d no está verificado como cumplido.");
    assertThat(corregir(coordinador, primera, List.of(requisito("d", null)), false, MOTIVO, null).error("requisitos[" + idRequisito("d") + "]")).isNotEmpty();
    assertThat(estado(primera)).isEqualTo("ADMITIDA");

    var r = corregir(coordinador, primera, List.of(requisito("d", "NO_CUMPLE")), false, MOTIVO, null);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("estado").asString()).isEqualTo("NO_ADMITIDA");
    assertThat(r.cuerpo().get("motivoEstado").asString()).isEqualTo(MOTIVO);
    assertThat(cambios(r.cuerpo())).containsExactlyInAnyOrder("Cumple > No cumple", "Admitida > No admitida");
    assertThat(corregir(coordinador, primera, List.of(), true, MOTIVO, null).estado()).as("sin corregir también el requisito").isEqualTo(409);

    r = corregir(coordinador, primera, List.of(requisito("d", "CUMPLE")), true, "El primero era el correcto.", null);
    assertThat(r.cuerpo().get("estado").asString()).isEqualTo("ADMITIDA");
    assertThat(r.cuerpo().get("motivoEstado").isNull()).isTrue();
    assertThat(r.cuerpo().get("correcciones").size()).isEqualTo(4);
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, primera).stream().map(e -> e.get("estado").asString())).containsExactly("NO_ADMITIDA", "ADMITIDA");

    var observacion = requisito("d", "CUMPLE");
    observacion.put("observacion", "Según el récord de diciembre.");
    assertThat(corregir(coordinador, primera, List.of(observacion), null, MOTIVO, null).estado()).isEqualTo(200);
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, primera)).as("si no cambia su estado no se le avisa").hasSize(2);
  }

  @Test
  @DisplayName("Con la asignatura cerrada sale del orden de mérito y los demás suben; quien no fue admitido ya no puede entrar")
  void concursoCerrado() {
    int fuera = verificada();
    corregir(coordinador, fuera, List.of(), false, MOTIVO, null);
    cerrada();
    var previa = enviar(ruta(primera) + "/previa", coordinador, cuerpo(List.of(requisito("d", "NO_CUMPLE")), false, null, null)).cuerpo();
    assertThat(previa.get(0).get("ahora").isNull()).isTrue();
    assertThat(previa.get(1).get("ahora").asString()).startsWith("Puesto 1, ").endsWith("ganador");
    assertThat(List.of(estado(primera), estado(segunda))).as("la vista previa no guarda nada").containsExactly("GANADORA", "NO_GANADORA");

    var r = corregir(coordinador, primera, List.of(requisito("d", "NO_CUMPLE")), false, MOTIVO, null);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(List.of(estado(primera), estado(segunda))).containsExactly("NO_ADMITIDA", "GANADORA");
    assertThat(cambios(r.cuerpo())).anyMatch(c -> c.startsWith("Puesto 1, ") && c.endsWith("Fuera del concurso"));
    assertThat(cambios(obtener(ruta(segunda).replace("/correcciones", ""), coordinador).cuerpo())).hasSize(1);
    assertThat(contar("resultados.corregidos")).as("aún no son públicos").isZero();

    assertThat(corregir(coordinador, fuera, List.of(), true, MOTIVO, null).detalle()).startsWith("La comisión ya cerró la calificación");
    assertThat(corregir(coordinador, segunda, List.of(requisito("d", "NO_CUMPLE")), false, MOTIVO, null).estado()).isEqualTo(200);
    assertThat(PROPIETARIO.sql("SELECT estado FROM seleccion.oferta WHERE id_oferta = " + oferta).query(String.class).single()).as("sin nadie más queda desierta").isEqualTo("DESIERTA");
  }

  @Test
  @DisplayName("Con los resultados publicados exige la resolución, envía el nuevo orden y el estudiante conserva su historial")
  void publicados() {
    cerrada();
    unaAsignatura();
    assertThat(enviar("/api/v1/convocatorias/" + convocatoria + "/resultados", coordinador, Map.of("resolucion", resolucion("P-"))).estado()).isEqualTo(200);
    assertThat(corregir(coordinador, primera, List.of(), false, MOTIVO, null).error("resolucion.numero")).isNotEmpty();
    var r = corregir(coordinador, primera, List.of(), false, MOTIVO, resolucion("K-"));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("correcciones").get(0).get("resolucion").asString()).startsWith("Consejo Directivo K-");
    JsonNode evento = json.readTree(PROPIETARIO.sql("SELECT datos->>'datos' FROM soporte.evento WHERE tipo = 'resultados.corregidos' AND id_entidad = " + convocatoria).query(String.class).single());
    assertThat(evento.get("ofertas").get(0).get("postulaciones").valueStream().map(p -> p.get("id").asInt() + " " + p.get("estado").asString())).containsExactly(segunda + " GANADORA");
    assertThat(evento.get("afectadas").valueStream().map(JsonNode::asInt)).as("a la persona excluida le llega el aviso de su estado").containsExactly(segunda);
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, primera)).hasSize(1);

    int estudiante = PROPIETARIO.sql("SELECT id_estudiante FROM seleccion.postulacion WHERE id_postulacion = " + primera).query(Integer.class).single();
    var vista = obtener(RUTA + "/" + primera, LlavesDePrueba.token(estudiante, "ESTUDIANTE")).cuerpo();
    assertThat(vista.get("resultado").isNull()).isTrue();
    assertThat(vista.get("historial").valueStream().map(h -> h.get("estado").asString()).toList()).startsWith("NO_ADMITIDA", "GANADORA", "CALIFICADA");
  }

  @Test
  @DisplayName("De quien no se presentó solo se corrige la verificación, y solo la corrige el coordinador de la carrera")
  void limites() {
    forzar("UPDATE seleccion.postulacion SET estado = 'NO_SE_PRESENTO' WHERE id_postulacion = " + primera);
    assertThat(corregir(coordinador, primera, List.of(), false, MOTIVO, null).detalle()).startsWith("No se presentó");
    assertThat(corregir(coordinador, primera, List.of(requisito("d", "NO_CUMPLE")), null, MOTIVO, null).cuerpo().get("estado").asString()).isEqualTo("NO_SE_PRESENTO");
    assertThat(corregir(coordinador(carrera()), segunda, List.of(), false, MOTIVO, null).estado()).isEqualTo(404);
    assertThat(corregir(comision.getFirst(), segunda, List.of(), false, MOTIVO, null).estado()).isEqualTo(403);
    int enviada = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    assertThat(corregir(coordinador, enviada, List.of(), false, MOTIVO, null).detalle()).startsWith("La postulación sigue en revisión");
  }

  /** Admitida con todo lo que el reglamento exige. */
  private int verificada() {
    int id = admitida();
    forzar("INSERT INTO seleccion.aval_docente (id_postulacion, id_docente, favorable) VALUES (%d, %d, true)".formatted(id, docente));
    forzar("INSERT INTO seleccion.verificacion_requisito (id_postulacion, id_requisito, resultado, id_verificador) SELECT %d, id_requisito, 'CUMPLE', %d FROM normativa.requisito WHERE id_version = 1 AND condicion = 'SIEMPRE'"
        .formatted(id, docente));
    return id;
  }

  private void cerrada() {
    forzar("UPDATE seleccion.oferta SET cupos = 1 WHERE id_oferta = " + oferta);
    calificar(primera, "9.6", "10", "4", "5");
    calificar(segunda, "9.6", "9.5", "3.5", "4");
    terminarInscripcion();
    var r = cerrar(List.of(primera, segunda), List.of());
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
  }

  private static int idRequisito(String literal) {
    return PROPIETARIO.sql("SELECT id_requisito FROM normativa.requisito WHERE id_version = 1 AND literal = :l").param("l", literal).query(Integer.class).single();
  }

  private static Map<String, Object> requisito(String literal, String resultado) {
    Map<String, Object> r = new HashMap<>();
    r.put("id", idRequisito(literal));
    r.put("resultado", resultado);
    return r;
  }

  private Map<String, Object> resolucion(String prefijo) {
    return Map.of("organo", "Consejo Directivo", "numero", prefijo + convocatoria, "fecha", HOY.toString());
  }

  private static Map<String, Object> cuerpo(List<Map<String, Object>> requisitos, Boolean admitida, String motivo, Object resolucion) {
    Map<String, Object> c = new HashMap<>();
    c.put("requisitos", new ArrayList<>(requisitos));
    c.put("admitida", admitida);
    c.put("motivo", motivo);
    c.put("resolucion", resolucion);
    return c;
  }

  private static String ruta(int id) {
    return "/api/v1/revision/postulaciones/" + id + "/correcciones";
  }

  private Respuesta corregir(String quien, int id, List<Map<String, Object>> requisitos, Boolean admitida, String motivo, Object resolucion) {
    return enviar(ruta(id), quien, cuerpo(requisitos, admitida, motivo, resolucion));
  }

  private static List<String> cambios(JsonNode detalle) {
    return detalle.get("correcciones").valueStream().map(c -> c.get("valorAnterior").asString() + " > " + c.get("valorNuevo").asString()).toList();
  }

  private static String estado(int id) {
    return PROPIETARIO.sql("SELECT estado FROM seleccion.postulacion WHERE id_postulacion = " + id).query(String.class).single();
  }

  private int contar(String tipo) {
    return PROPIETARIO.sql("SELECT count(*) FROM soporte.evento WHERE tipo = '%s' AND id_entidad = %d".formatted(tipo, convocatoria)).query(Integer.class).single();
  }
}
