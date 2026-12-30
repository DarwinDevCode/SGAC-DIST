package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** CU-14: cambiar una convocatoria publicada (RF-058). */
class ModificacionesTest extends PruebaDePostulaciones {
  private static final String MOTIVO = "Resolución del Consejo de Facultad";
  private String ruta;

  @BeforeEach
  void ruta() {
    ruta = "/api/v1/convocatorias/" + convocatoria;
  }

  @Test
  @DisplayName("Prorroga dejando los días de la citación antes de la oposición, guarda el motivo y lo anterior, y avisa a quienes siguen participando")
  void prorroga() {
    postular(token, datos(), documentos());
    LocalDate fin = LocalDate.parse(ver().get("inscripcionHasta").asString());
    assertThat(prorrogar(fin, MOTIVO).error("inscripcionHasta")).startsWith("Debe ser posterior al fin actual");
    forzar("UPDATE seleccion.convocatoria SET oposicion_prevista = '%s' WHERE id_convocatoria = %d".formatted(fin.plusDays(8), convocatoria));
    assertThat(prorrogar(fin.plusDays(2), MOTIVO).error("inscripcionHasta")).isEqualTo("Deja al menos 7 días antes de la oposición o corrige antes esa fecha.");
    assertThat(prorrogar(fin.plusDays(1), " ").error("motivo")).isNotEmpty();
    var r = prorrogar(fin.plusDays(1), " " + MOTIVO + " ").cuerpo();
    assertThat(r.get("inscripcionHasta").asString()).isEqualTo(fin.plusDays(1).toString());
    var m = r.get("modificaciones").get(0);
    assertThat(m.get("tipo").asString()).isEqualTo("PRORROGA");
    assertThat(m.get("motivo").asString()).isEqualTo(MOTIVO);
    assertThat(m.get("anterior").asString()).startsWith("Fin de inscripción: ").isNotEqualTo(m.get("nuevo").asString());
    var avisos = avisos();
    assertThat(avisos).as("los intentos fallidos no avisan").hasSize(1);
    assertThat(destinatarios(avisos.getFirst())).containsExactly(estudiante);
  }

  @Test
  @DisplayName("Una prórroga reabre la inscripción que ya había terminado")
  void reabrir() {
    fechas(HOY.minusDays(9).toString(), HOY.minusDays(1).toString());
    assertThat(postular(token, datos(), documentos()).estado()).isEqualTo(409);
    assertThat(prorrogar(HOY, MOTIVO).cuerpo().get("etapa").asString()).isEqualTo("INSCRIPCION_ABIERTA");
    assertThat(postular(token, datos(), documentos()).estado()).isEqualTo(201);
  }

  @Test
  @DisplayName("No se prorroga cuando ya hay alguien citado, aunque la fecha deje tiempo")
  void conCitaciones() {
    int id = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    fechas(HOY.minusDays(9).toString(), HOY.minusDays(1).toString());
    assertThat(ver().get("prorrogable").asBoolean()).isTrue();
    forzar("INSERT INTO seleccion.oposicion (id_postulacion, tema, fecha_hora, lugar, id_registrado_por) VALUES (%d, 'Tema', now() + interval '9 days', 'Aula 1', %d)".formatted(id, docente));
    assertThat(prorrogar(HOY, MOTIVO).detalle()).isEqualTo("Ya hay citaciones registradas: prorrogar alteraría su orden.");
    assertThat(ver().get("prorrogable").asBoolean()).isFalse();
  }

  @Test
  @DisplayName("No se prorroga cuando el concurso de una asignatura ya terminó")
  void concursoTerminado() {
    fechas(HOY.minusDays(9).toString(), HOY.minusDays(1).toString());
    forzar("UPDATE seleccion.oferta SET estado = 'DESIERTA', consolidada_en = now(), id_consolidada_por = 1 WHERE id_oferta = " + oferta);
    assertThat(prorrogar(HOY, MOTIVO).detalle()).startsWith("El concurso de una asignatura ya terminó");
  }

  @Test
  @DisplayName("Corrige la oposición, los cupos y el calendario, y deja una línea por cada dato que cambió")
  void correccion() {
    var c = correccion(HOY.plusDays(25), 3, List.of(Map.of("nombre", " Publicación de resultados ", "fecha", HOY.plusDays(30).toString())));
    var r = enviar(ruta + "/correccion", coordinador, c).cuerpo();
    assertThat(r.get("oposicionPrevista").asString()).isEqualTo(HOY.plusDays(25).toString());
    assertThat(r.get("ofertas").valueStream().filter(o -> o.get("id").asInt() == oferta).findFirst().orElseThrow().get("cupos").asInt()).isEqualTo(3);
    assertThat(r.get("calendario").get(0).get("nombre").asString()).isEqualTo("Publicación de resultados");
    assertThat(r.get("modificaciones").size()).isEqualTo(3);
    assertThat(enviar(ruta + "/correccion", coordinador, c).detalle()).as("partía de datos antiguos").startsWith("La convocatoria cambió");
    c.put("revision", ver().get("revision").asInt());
    assertThat(enviar(ruta + "/correccion", coordinador, c).detalle()).isEqualTo("No hay cambios que guardar.");

    var mala = correccion(HOY, 0, List.of());
    var errores = enviar(ruta + "/correccion", coordinador, mala);
    assertThat(errores.error("oposicionPrevista")).isNotEmpty();
    assertThat(errores.error("cupos[" + oferta + "]")).isNotEmpty();
    assertThat(avisos()).hasSize(1);
  }

  @Test
  @DisplayName("Retirar una asignatura anula sus postulaciones con el motivo y avisa solo a esas personas")
  void retiro() {
    int id = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    int otra = ver().get("ofertas").valueStream().map(o -> o.get("id").asInt()).filter(o -> o != oferta).findFirst().orElseThrow();
    int otro = estudiante(carrera);
    int suya = postular(LlavesDePrueba.token(otro, "ESTUDIANTE"), con(datos(), "idOferta", otra), documentos()).cuerpo().get("id").asInt();
    var r = enviar(ruta + "/retiro", coordinador, Map.of("idOferta", oferta, "motivo", MOTIVO)).cuerpo();
    assertThat(r.get("etapa").asString()).as("queda otra asignatura").isEqualTo("INSCRIPCION_ABIERTA");
    var mia = obtener(RUTA + "/" + id, token).cuerpo();
    assertThat(mia.get("estado").asString()).isEqualTo("ANULADA");
    assertThat(mia.get("motivoEstado").asString()).isEqualTo(MOTIVO);
    assertThat(estadoDe(suya)).isEqualTo("ENVIADA");
    assertThat(destinatarios(avisos().getFirst())).containsExactly(estudiante);
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, id)).as("un solo aviso por el retiro").isEmpty();
    assertThat(postular(token, datos(), documentos()).estado()).isEqualTo(409);
    assertThat(enviar(ruta + "/retiro", coordinador, Map.of("idOferta", oferta, "motivo", MOTIVO)).estado()).isEqualTo(409);
    assertThat(enviar(ruta + "/retiro", coordinador, Map.of("idOferta", 999_999, "motivo", MOTIVO)).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("Anular retira todas las asignaturas y ya no admite más cambios")
  void anulacion() {
    int id = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    assertThat(enviar(ruta + "/anulacion", coordinador, Map.of("motivo", MOTIVO)).cuerpo().get("etapa").asString()).isEqualTo("ANULADA");
    assertThat(estadoDe(id)).isEqualTo("ANULADA");
    assertThat(obtener(ruta, token).cuerpo().get("etapa").asString()).as("el estudiante también lo ve").isEqualTo("ANULADA");
    assertThat(prorrogar(HOY.plusDays(15), MOTIVO).detalle()).isEqualTo("La convocatoria está anulada.");
    assertThat(avisos()).hasSize(1);
  }

  @Test
  @DisplayName("Solo el coordinador de la carrera cambia la convocatoria, y no después de publicar los resultados")
  void permisos() {
    var d = Map.of("motivo", MOTIVO);
    assertThat(enviar(ruta + "/anulacion", token, d).estado()).isEqualTo(403);
    assertThat(enviar(ruta + "/anulacion", coordinador(carrera()), d).estado()).isEqualTo(404);
    forzar("UPDATE seleccion.convocatoria SET estado = 'RESULTADOS_PUBLICADOS', id_resolucion_resultados = (SELECT min(id_resolucion) FROM soporte.resolucion) WHERE id_convocatoria = " + convocatoria);
    assertThat(enviar(ruta + "/anulacion", coordinador, d).detalle()).startsWith("Los resultados ya se publicaron");
  }

  @Test
  @DisplayName("Si se retira la asignatura mientras alguien postula, la postulación se rechaza o queda anulada")
  void simultaneos() {
    for (int i = 0; i < 8; i++) {
      convocatoriaAbierta();
      ruta();
      var envio = CompletableFuture.supplyAsync(() -> postular(token, datos(), documentos()));
      assertThat(enviar(ruta + "/retiro", coordinador, Map.of("idOferta", oferta, "motivo", MOTIVO)).estado()).isEqualTo(200);
      var r = envio.join();
      assertThat(r.estado()).isIn(201, 409);
      if (r.estado() == 201) {
        assertThat(estadoDe(r.cuerpo().get("id").asInt())).isEqualTo("ANULADA");
        assertThat(destinatarios(avisos().getFirst())).containsExactly(estudiante);
      }
    }
  }

  private JsonNode ver() {
    return obtener(ruta, coordinador).cuerpo();
  }

  private Respuesta prorrogar(LocalDate hasta, String motivo) {
    return enviar(ruta + "/prorroga", coordinador, Map.of("inscripcionHasta", hasta.toString(), "motivo", motivo));
  }

  private Map<String, Object> correccion(LocalDate oposicion, int cupos, List<Map<String, String>> calendario) {
    return new HashMap<>(Map.of("oposicionPrevista", oposicion.toString(), "cupos", List.of(Map.of("idOferta", oferta, "cupos", cupos)), "calendario", calendario, "motivo", MOTIVO, "revision", ver().get("revision").asInt()));
  }

  private static String estadoDe(int postulacion) {
    return PROPIETARIO.sql("SELECT estado FROM seleccion.postulacion WHERE id_postulacion = :id").param("id", postulacion).query(String.class).single();
  }

  private static List<Integer> destinatarios(JsonNode aviso) {
    return aviso.get("destinatarios").valueStream().map(JsonNode::asInt).toList();
  }

  private List<JsonNode> avisos() {
    String ejemplo = "eventos/convocatoria.modificada.v1.json";
    return PROPIETARIO.sql("SELECT datos->>'datos' FROM soporte.evento WHERE tipo = :tipo AND (datos->'datos'->>'idConvocatoria')::integer = :id ORDER BY id_evento")
        .param("tipo", Topologia.CONVOCATORIA_MODIFICADA).param("id", convocatoria).query(String.class).list().stream().map(json::readTree)
        .peek(d -> {
          if (!d.get("destinatarios").isEmpty()) Contratos.comprobarEvento(ejemplo, ((ObjectNode) json.readTree(Contratos.leer(ejemplo))).set("datos", d).toString());
        }).toList();
  }
}
