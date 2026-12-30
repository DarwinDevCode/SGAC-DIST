package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** CU-10 a CU-12: versiones del reglamento y días no laborables (RF-050 a RF-057; RN-23 a RN-26). */
class NormativaTest extends PruebaDeConcurso {
  private static final String REGLAMENTOS = "/api/v1/normativa/reglamentos";
  private static final String DIAS = "/api/v1/normativa/dias-no-laborables";
  private final String gestor = LlavesDePrueba.token(persona("GESTOR_NORMATIVO", null), "GESTOR_NORMATIVO");

  /** Las demás pruebas usan la versión inicial. */
  @AfterEach
  void restaurar() {
    forzar("UPDATE normativa.version_normativa SET estado = 'BORRADOR', vigente_desde = NULL, vigente_hasta = NULL, id_resolucion = NULL WHERE id_version <> 1; "
        + "UPDATE normativa.version_normativa SET estado = 'VIGENTE', vigente_hasta = NULL WHERE id_version = 1");
    PROPIETARIO.sql("DELETE FROM normativa.dia_no_laborable WHERE descripcion LIKE 'Prueba%'").update();
  }

  @Test
  @DisplayName("Una copia trae todo el reglamento, se edita por partes y conserva lo que no cambió")
  void copiaYEdicion() {
    JsonNode original = obtener(REGLAMENTOS + "/1", gestor).cuerpo();
    JsonNode copia = copia("Reforma " + numero());
    assertThat(copia.get("etapa").asString()).isEqualTo("BORRADOR");
    assertThat(copia.get("origen").asString()).isEqualTo(original.get("contenido").get("nombre").asString());
    assertThat(copia.get("pendientes")).isEmpty();
    assertThat(sinNombre(copia)).isEqualTo(sinNombre(original));

    int id = copia.get("id").asInt();
    List<Integer> rubros = ids("SELECT id_rubro FROM normativa.rubro JOIN normativa.componente_evaluacion USING (id_componente) WHERE id_version = " + id);
    ObjectNode c = contenido(copia);
    c.put("umbral", 9);
    ((ObjectNode) c.get("requisitos").get(0)).put("descripcion", "Descripción nueva");
    ((ArrayNode) c.get("causales")).remove(0);
    var r = guardar(id, c, copia.get("huella").asString());
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(sinNombre(r.cuerpo())).isEqualTo(((ObjectNode) c.deepCopy()).without("nombre"));
    assertThat(ids("SELECT id_rubro FROM normativa.rubro JOIN normativa.componente_evaluacion USING (id_componente) WHERE id_version = " + id)).as("lo que no cambió no se reescribe").isEqualTo(rubros);

    var tarde = guardar(id, c.put("umbral", 4), copia.get("huella").asString());
    assertThat(tarde.estado()).isEqualTo(409);
    assertThat(tarde.detalle()).contains("cambió mientras lo editabas");
  }

  @Test
  @DisplayName("Los errores señalan la fila y lo que falta impide activar, no guardar")
  void validacion() {
    JsonNode copia = copia("Reforma " + numero());
    int id = copia.get("id").asInt();
    ObjectNode c = contenido(copia);
    ((ObjectNode) c.get("requisitos").get(1)).put("literal", c.get("requisitos").get(0).get("literal").asString());
    ((ObjectNode) c.get("componentes").get(0).get("rubros").get(0)).put("puntajeMaximo", 1.234);
    ((ObjectNode) c.get("documentos").get(0)).put("tamanoMaximoKb", 900000);
    c.putNull("quorum");
    var mal = guardar(id, c, copia.get("huella").asString());
    assertThat(mal.estado()).isEqualTo(400);
    assertThat(mal.error("requisitos[1].literal")).isEqualTo("Está repetido.");
    assertThat(mal.error("componentes[0].rubros[0].puntajeMaximo")).contains("dos decimales");
    assertThat(mal.error("documentos[0].tamanoMaximoKb")).contains("MB");
    assertThat(mal.error("quorum")).isNotEmpty();

    ObjectNode vacio = contenido(copia);
    vacio.putArray("causales");
    var r = guardar(id, vacio, copia.get("huella").asString());
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("pendientes").toString()).contains("causales");
    var activa = activar(id, HOY);
    assertThat(activa.estado()).isEqualTo(409);
    assertThat(activa.detalle()).contains("No hay causales");
    assertThat(enviar(REGLAMENTOS, gestor, contenido(copia)).error("nombre")).contains("Ya hay una versión");
  }

  @Test
  @DisplayName("RN-23 y RN-25: la nueva versión cierra a la anterior y solo rige para lo que se publique después")
  void activacion() {
    int carrera = carrera();
    int periodo = periodo();
    String coordinador = coordinador(carrera);
    int asignatura = asignatura(carrera);
    responsable(asignatura, periodo, docente());
    int otra = asignatura(carrera);
    responsable(otra, periodo, docente());
    int publicada = publicada(coordinador, periodo, asignatura).get("id").asInt();
    JsonNode borrador = borradorCompleto(coordinador, periodo, otra);

    JsonNode copia = copia("Reforma " + numero());
    int nueva = copia.get("id").asInt();
    assertThat(activar(nueva, LocalDate.of(2026, 1, 5)).error("vigenteDesde")).contains("elige una fecha posterior");
    assertThat(activar(nueva, HOY.minusDays(1)).error("vigenteDesde")).contains("desde hoy");
    assertThat(activar(nueva, null).error("vigenteDesde")).isNotEmpty();
    var r = activar(nueva, HOY);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("etapa").asString()).isEqualTo("VIGENTE");
    JsonNode anterior = obtener(REGLAMENTOS + "/1", gestor).cuerpo();
    assertThat(anterior.get("etapa").asString()).isEqualTo("DEROGADA");
    assertThat(anterior.get("vigenteHasta").asString()).isEqualTo(HOY.toString());

    assertThat(version(publicada)).isEqualTo(1);
    assertThat(version(borrador.get("id").asInt())).as("un borrador cambia al guardarse").isEqualTo(1);
    int modalidad = PROPIETARIO.sql("SELECT id_modalidad FROM normativa.modalidad WHERE id_version = :v AND nombre = 'Docencia'").param("v", nueva).query(Integer.class).single();
    var d = con(edicion(periodo, otra), "ofertas", List.of(con(oferta(otra), "idModalidad", modalidad)));
    var publicacion = enviar("/api/v1/convocatorias/" + borrador.get("id").asInt() + "/publicacion", coordinador, con(d, "revision", borrador.get("revision").asInt()));
    assertThat(publicacion.estado()).as(publicacion.cuerpo().toString()).isEqualTo(200);
    assertThat(version(borrador.get("id").asInt())).isEqualTo(nueva);

    var fija = guardar(nueva, contenido(r.cuerpo()), r.cuerpo().get("huella").asString());
    assertThat(fija.estado()).as("RN-24: activada no se modifica").isEqualTo(409);
    assertThat(pedir(HttpMethod.DELETE, REGLAMENTOS + "/" + nueva, gestor, null).estado()).isEqualTo(409);
  }

  @Test
  @DisplayName("Una versión puede activarse con anticipación y mientras tanto rige la anterior")
  void anticipada() {
    int nueva = copia("Reforma " + numero()).get("id").asInt();
    assertThat(activar(nueva, HOY.plusDays(30)).cuerpo().get("etapa").asString()).isEqualTo("PROXIMA");
    JsonNode lista = obtener(REGLAMENTOS, gestor).cuerpo();
    JsonNode actual = lista.valueStream().filter(v -> v.get("id").asInt() == 1).findFirst().orElseThrow();
    assertThat(actual.get("etapa").asString()).isEqualTo("VIGENTE");
    assertThat(actual.get("vigenteHasta").asString()).isEqualTo(HOY.plusDays(30).toString());
    assertThat(PROPIETARIO.sql("SELECT normativa.fn_version_vigente('CATEDRA')").query(Integer.class).single()).isEqualTo(1);
    assertThat(enviar(REGLAMENTOS + "/1/derogacion", gestor, Map.of("vigenteHasta", HOY.toString())).estado()).as("ya tiene fecha de cierre").isEqualTo(409);
  }

  @Test
  @DisplayName("CU-11: al derogar la única versión no se puede publicar hasta activar otra")
  void derogacion() {
    assertThat(enviar(REGLAMENTOS + "/1/derogacion", gestor, Map.of("vigenteHasta", HOY.minusDays(1).toString())).error("vigenteHasta")).isNotEmpty();
    assertThat(enviar(REGLAMENTOS + "/1/derogacion", gestor, Map.of("vigenteHasta", HOY.toString())).cuerpo().get("etapa").asString()).isEqualTo("DEROGADA");
    int carrera = carrera();
    var r = enviar("/api/v1/convocatorias", coordinador(carrera), edicion(periodo(), asignatura(carrera)));
    assertThat(r.estado()).isEqualTo(409);
    assertThat(r.detalle()).contains("No hay un reglamento vigente");
  }

  @Test
  @DisplayName("Un borrador se elimina; si otro se copió de él, no")
  void eliminacion() {
    int id = copia("Reforma " + numero()).get("id").asInt();
    var hijo = enviar(REGLAMENTOS + "/" + id + "/copias", gestor, Map.of("nombre", "Reforma " + numero()));
    assertThat(pedir(HttpMethod.DELETE, REGLAMENTOS + "/" + id, gestor, null).estado()).isEqualTo(409);
    assertThat(pedir(HttpMethod.DELETE, REGLAMENTOS + "/" + hijo.cuerpo().get("id").asInt(), gestor, null).estado()).isEqualTo(204);
    assertThat(pedir(HttpMethod.DELETE, REGLAMENTOS + "/" + id, gestor, null).estado()).isEqualTo(204);
    assertThat(obtener(REGLAMENTOS + "/" + id, gestor).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("CU-12: un feriado alarga el plazo de inscripción y no se registra dos veces")
  void diasNoLaborables() {
    LocalDate lunes = LocalDate.of(2032, 3, 1);
    String coordinador = coordinador(carrera());
    LocalDate sinFeriado = LocalDate.parse(obtener("/api/v1/convocatorias/cierre-propuesto?desde=" + lunes, coordinador).cuerpo().get("hasta").asString());
    var r = enviar(DIAS, gestor, dia("FERIADO", "Prueba de feriado", lunes.plusDays(1), lunes.plusDays(2)));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    LocalDate conFeriado = LocalDate.parse(obtener("/api/v1/convocatorias/cierre-propuesto?desde=" + lunes, coordinador).cuerpo().get("hasta").asString());
    assertThat(conFeriado).isEqualTo(cierre(lunes)).isAfter(sinFeriado);

    assertThat(enviar(DIAS, gestor, dia("FERIADO", "Prueba repetida", lunes.plusDays(2), lunes.plusDays(3))).error("desde")).contains("Ya hay un registro");
    assertThat(enviar(DIAS, gestor, dia("FERIADO", "Prueba", lunes, lunes.minusDays(1))).error("hasta")).isNotEmpty();
    String propio = DIAS + "/" + r.cuerpo().get("id").asInt();
    assertThat(cambiar(propio, gestor, dia("SUSPENSION", "Prueba corregida", lunes.plusDays(1), lunes.plusDays(1))).cuerpo().get("tipo").asString()).isEqualTo("SUSPENSION");
    assertThat(obtener(DIAS + "?anio=2032", gestor).cuerpo()).hasSize(1);
    assertThat(pedir(HttpMethod.DELETE, propio, gestor, null).estado()).isEqualTo(204);
    assertThat(obtener("/api/v1/convocatorias/cierre-propuesto?desde=" + lunes, coordinador).cuerpo().get("hasta").asString()).isEqualTo(sinFeriado.toString());
  }

  @Test
  @DisplayName("Solo el gestor normativo configura")
  void permisos() {
    String coordinador = coordinador(carrera());
    assertThat(obtener(REGLAMENTOS, coordinador).estado()).isEqualTo(403);
    assertThat(obtener(DIAS + "?anio=2026", coordinador).estado()).isEqualTo(403);
    assertThat(enviar(REGLAMENTOS + "/1/copias", coordinador, Map.of("nombre", "Otra")).estado()).isEqualTo(403);
  }

  private JsonNode copia(String nombre) {
    var r = enviar(REGLAMENTOS + "/1/copias", gestor, Map.of("nombre", nombre));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    return r.cuerpo();
  }

  private Respuesta guardar(int id, ObjectNode contenido, String huella) {
    return cambiar(REGLAMENTOS + "/" + id, gestor, Map.of("contenido", contenido, "huella", huella));
  }

  private Respuesta activar(int id, LocalDate desde) {
    var d = new java.util.HashMap<String, Object>(Map.of("resolucion", Map.of("organo", "Consejo Universitario", "numero", "CU-" + id, "fecha", HOY.toString())));
    d.put("vigenteDesde", desde == null ? null : desde.toString());
    return enviar(REGLAMENTOS + "/" + id + "/activacion", gestor, d);
  }

  private static Map<String, Object> dia(String tipo, String descripcion, LocalDate desde, LocalDate hasta) {
    return Map.of("tipo", tipo, "descripcion", descripcion, "desde", desde.toString(), "hasta", hasta.toString());
  }

  private static ObjectNode contenido(JsonNode reglamento) {
    return (ObjectNode) reglamento.get("contenido").deepCopy();
  }

  private static ObjectNode sinNombre(JsonNode reglamento) {
    return contenido(reglamento).without("nombre");
  }

  private static List<Integer> ids(String consulta) {
    return PROPIETARIO.sql(consulta + " ORDER BY 1").query(Integer.class).list();
  }

  private static int version(int convocatoria) {
    return PROPIETARIO.sql("SELECT id_version FROM seleccion.convocatoria WHERE id_convocatoria = :id").param("id", convocatoria).query(Integer.class).single();
  }
}
