package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** CU-30: corregir una calificación cuando la asignatura ya se cerró (RF-061, RN-27). */
class CorreccionesTest extends PruebaDeSeleccion {
  private static final String MOTIVO = "La nota se copió de otra asignatura.";
  private int primera;
  private int segunda;

  /** La primera gana por dos puntos: 10 y 10 en la nota, 19 y 17 en la oposición. */
  @BeforeEach
  void cerrado() {
    forzar("UPDATE seleccion.oferta SET cupos = 1 WHERE id_oferta = " + oferta);
    primera = admitida();
    segunda = admitida();
    calificar(primera, "9.6", "10", "4", "5");
    calificar(segunda, "9.6", "9.5", "3.5", "4");
    terminarInscripcion();
  }

  @Test
  @DisplayName("Cambia el ganador, conserva los valores anteriores y pide otra acta; antes de publicar no hay evento ni resolución")
  void antesDePublicar() {
    assertThat(corregir(comision.getFirst(), primera, "8", MOTIVO, null, List.of(segunda, primera)).detalle()).startsWith("La calificación de esta asignatura no está cerrada");
    cerrar();
    int actas = actas();

    var previa = enviar(SELECCION + "/postulaciones/" + primera + "/correcciones/previa", comision.getFirst(), cuerpo("8", null, null, List.of(), List.of()));
    assertThat(previa.cuerpo().get("puestos").valueStream().map(p -> p.get("idPostulacion").asInt() + " " + p.get("resultado").asString())).containsExactly(segunda + " GANADORA", primera + " NO_GANADORA");
    assertThat(List.of(estado(primera), estado(segunda))).as("la vista previa no guarda nada").containsExactly("GANADORA", "NO_GANADORA");
    assertThat(correcciones(primera)).isZero();

    assertThat(corregir(comision.getFirst(), primera, "8", " ", null, List.of(segunda, primera)).error("motivo")).startsWith("Escribe el motivo");
    assertThat(corregir(comision.getFirst(), primera, "8", MOTIVO, null, List.of(primera, segunda)).detalle()).startsWith("El orden de mérito cambió");
    var r = corregir(comision.getFirst(), primera, "8", MOTIVO, null, List.of(segunda, primera));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(List.of(estado(primera), estado(segunda))).containsExactly("NO_GANADORA", "GANADORA");
    var registradas = r.cuerpo().get("correcciones");
    assertThat(registradas.valueStream().map(c -> c.get("valorAnterior").asString() + " > " + c.get("valorNuevo").asString()).toList())
        .anyMatch(t -> t.equals("10 puntos (9,6) > 7 puntos (8)")).anyMatch(t -> t.startsWith("Puesto 1, ") && t.endsWith("no ganador"));
    assertThat(registradas.get(0).get("resolucion").isNull()).isTrue();
    assertThat(correcciones(segunda)).as("también cambió su puesto").isEqualTo(1);
    assertThat(actas()).isEqualTo(actas + 1);
    assertThat(eventos()).isEmpty();

    unaAsignatura();
    assertThat(enviar("/api/v1/convocatorias/" + convocatoria + "/resultados", coordinador, Map.of("resolucion", resolucion("H-" + convocatoria))).estado()).isEqualTo(200);
    assertThat(vista(primera).get("historial").valueStream().map(h -> h.get("estado").asString())).as("el estudiante no ve los cambios anteriores a la publicación")
        .contains("NO_GANADORA").doesNotContain("GANADORA");
  }

  @Test
  @DisplayName("Con los resultados publicados exige la resolución, avisa a los afectados y el estudiante ve el nuevo resultado")
  void despuesDePublicar() {
    cerrar();
    unaAsignatura();
    assertThat(enviar("/api/v1/convocatorias/" + convocatoria + "/resultados", coordinador, Map.of("resolucion", resolucion("P-" + convocatoria))).estado()).isEqualTo(200);
    assertThat(corregir(comision.getFirst(), primera, "8", MOTIVO, null, List.of(segunda, primera)).error("resolucion.numero")).isNotEmpty();
    var r = corregir(comision.getFirst(), primera, "8", MOTIVO, resolucion("K-" + convocatoria), List.of(segunda, primera));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("correcciones").get(0).get("resolucion").asString()).isEqualTo("Consejo Directivo K-" + convocatoria);

    JsonNode datos = eventos().getFirst();
    String ejemplo = "eventos/resultados.corregidos.v1.json";
    Contratos.comprobarEvento(ejemplo, ((ObjectNode) json.readTree(Contratos.leer(ejemplo))).set("datos", datos).toString());
    assertThat(datos.get("afectadas").valueStream().map(JsonNode::asInt)).containsExactly(primera, segunda);
    var vista = vista(segunda);
    assertThat(vista.get("historial").valueStream().map(h -> h.get("estado").asString())).as("la corrección pública sí se ve").contains("NO_GANADORA", "GANADORA");
    assertThat(vista.get("estado").asString()).isEqualTo("GANADORA");
    assertThat(vista.get("resultado").get("posicion").asInt()).isEqualTo(1);
  }

  @Test
  @DisplayName("Si la corrección produce un empate, la comisión indica el criterio")
  void empate() {
    // La misma oposición que la segunda y una nota menor: al corregir la nota quedan iguales en todo
    calificarMeritos(comision.getFirst(), primera, "8", "9.5");
    comision.forEach(i -> calificarOposicion(i, primera, "9.5", "3.5", "4"));
    assertThat(cerrar(List.of(segunda, primera), List.of()).estado()).isEqualTo(200);
    var previa = enviar(SELECCION + "/postulaciones/" + primera + "/correcciones/previa", comision.getFirst(), cuerpo("9.6", null, null, List.of(), List.of())).cuerpo();
    assertThat(previa.get("empates")).hasSize(1);
    int criterio = previa.get("criterios").get(0).get("id").asInt();
    assertThat(corregir(comision.getFirst(), primera, "9.6", MOTIVO, null, List.of(primera, segunda)).error("desempates[0]")).startsWith("Elige el criterio");
    var r = enviar(SELECCION + "/postulaciones/" + primera + "/correcciones", comision.getFirst(),
        cuerpo("9.6", MOTIVO, null, List.of(primera, segunda), List.of(Map.of("idPostulacion", primera, "idCriterio", criterio))));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(estado(primera)).isEqualTo("GANADORA");
  }

  @Test
  @DisplayName("Solo corrige la comisión, cada integrante su parte de la oposición, y debe haber un cambio")
  void permisos() {
    cerrar();
    assertThat(corregir(coordinador, primera, "8", MOTIVO, null, List.of(segunda, primera)).estado()).isEqualTo(404);
    assertThat(corregir(comision.getFirst(), primera, "9.6", MOTIVO, null, List.of(primera, segunda)).detalle()).startsWith("La calificación es la misma");
    var r = enviar(SELECCION + "/postulaciones/" + primera + "/correcciones", comision.get(1), deOposicion("9.5"));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("correcciones").valueStream().map(c -> c.get("detalle").asString()).toList()).anyMatch(d -> d.startsWith("Oposición"));
    assertThat(PROPIETARIO.sql("SELECT count(DISTINCT puntos) FROM seleccion.calificacion WHERE id_postulacion = %d AND id_rubro = %d".formatted(primera, rubro(oposicion, "a"))).query(Integer.class).single()).isEqualTo(2);
  }

  @Test
  @DisplayName("La oposición que calificó un integrante reemplazado la corrige quien ocupa hoy su cargo, y se conserva quién la puso")
  void deUnReemplazado() {
    cerrar();
    int anterior = PROPIETARIO.sql("SELECT id_integrante FROM seleccion.integrante_comision WHERE id_convocatoria = %d AND id_usuario = %d".formatted(convocatoria, personas.get(1))).query(Integer.class).single();
    int nuevo = docente();
    forzar("UPDATE seleccion.integrante_comision SET hasta = now(), motivo_reemplazo = 'Licencia', documento_reemplazo = 'Oficio 12' WHERE id_integrante = " + anterior);
    forzar("INSERT INTO seleccion.integrante_comision (id_convocatoria, id_cargo, id_usuario, desde, id_reemplaza_a) SELECT id_convocatoria, id_cargo, %d, now(), id_integrante FROM seleccion.integrante_comision WHERE id_integrante = %d"
        .formatted(nuevo, anterior));
    String token = LlavesDePrueba.token(nuevo, "DOCENTE");
    assertThat(componente(obtener(SELECCION + "/postulaciones/" + primera, token).cuerpo(), oposicion).get("corregible").asBoolean()).isTrue();
    var r = enviar(SELECCION + "/postulaciones/" + primera + "/correcciones", token, deOposicion("9.5"));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("correcciones").get(r.cuerpo().get("correcciones").size() - 1).get("autor").asString()).endsWith("Apellido" + nuevo);
    assertThat(PROPIETARIO.sql("SELECT count(*) FILTER (WHERE id_integrante = %d) || ' ' || count(*) FROM seleccion.calificacion WHERE id_postulacion = %d AND id_rubro = %d"
        .formatted(anterior, primera, rubro(oposicion, "a"))).query(String.class).single()).isEqualTo("1 3");
    assertThat(enviar(SELECCION + "/postulaciones/" + primera + "/correcciones", comision.get(1), deOposicion("9")).estado()).as("quien fue reemplazado ya no entra").isEqualTo(404);
  }

  private Map<String, Object> deOposicion(String material) {
    Map<String, Object> c = new HashMap<>(cuerpo("8", MOTIVO, null, List.of(primera, segunda), List.of()));
    c.put("idComponente", oposicion);
    c.put("rubros", List.of(rubroCon(rubro(oposicion, "a"), dato(material)), rubroCon(rubro(oposicion, "b"), dato("4")), rubroCon(rubro(oposicion, "c"), dato("5"))));
    return c;
  }

  private void cerrar() {
    var r = cerrar(List.of(primera, segunda), List.of());
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
  }

  private Map<String, Object> cuerpo(String nota, String motivo, Object resolucion, List<Integer> orden, List<Map<String, Integer>> desempates) {
    Map<String, Object> c = new HashMap<>();
    c.put("idComponente", meritos);
    c.put("rubros", List.of(rubroCon(rubro(meritos, "a"), dato(nota)), rubroCon(rubro(meritos, "b"), dato("9.5"))));
    c.put("motivo", motivo);
    c.put("resolucion", resolucion);
    c.put("orden", orden);
    c.put("desempates", desempates);
    return c;
  }

  private Respuesta corregir(String quien, int id, String nota, String motivo, Object resolucion, List<Integer> orden) {
    return enviar(SELECCION + "/postulaciones/" + id + "/correcciones", quien, cuerpo(nota, motivo, resolucion, orden, List.of()));
  }

  private static Map<String, Object> resolucion(String numero) {
    return Map.of("organo", "Consejo Directivo", "numero", numero, "fecha", HOY.toString());
  }

  private JsonNode vista(int id) {
    int estudiante = PROPIETARIO.sql("SELECT id_estudiante FROM seleccion.postulacion WHERE id_postulacion = " + id).query(Integer.class).single();
    return obtener("/api/v1/postulaciones/" + id, LlavesDePrueba.token(estudiante, "ESTUDIANTE")).cuerpo();
  }

  private static String estado(int id) {
    return PROPIETARIO.sql("SELECT estado FROM seleccion.postulacion WHERE id_postulacion = " + id).query(String.class).single();
  }

  private static int correcciones(int id) {
    return PROPIETARIO.sql("SELECT count(*) FROM seleccion.correccion WHERE id_postulacion = " + id).query(Integer.class).single();
  }

  private int actas() {
    return PROPIETARIO.sql("SELECT count(*) FROM soporte.evento WHERE tipo = 'acta.pedida' AND id_entidad = " + oferta).query(Integer.class).single();
  }

  private List<JsonNode> eventos() {
    return PROPIETARIO.sql("SELECT datos->>'datos' FROM soporte.evento WHERE tipo = '%s' AND id_entidad = %d".formatted(Topologia.RESULTADOS_CORREGIDOS, convocatoria)).query(String.class).list()
        .stream().map(json::readTree).toList();
  }
}
