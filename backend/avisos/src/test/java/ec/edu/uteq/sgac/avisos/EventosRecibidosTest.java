package ec.edu.uteq.sgac.avisos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.Infraestructura;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest(properties = "spring.rabbitmq.listener.simple.retry.initial-interval=50ms")
@Import(Infraestructura.class)
class EventosRecibidosTest {
  @Autowired RabbitTemplate rabbit;
  @Autowired JdbcClient jdbc;
  @Autowired JsonMapper json;

  @Test
  @DisplayName("Acepta el evento del contrato que publica Acceso")
  void contrato() {
    ObjectNode e = evento(14, 128, "Rosa Elena");
    publicar(e);
    await().atMost(Duration.ofSeconds(10)).until(() -> "Rosa Elena".equals(nombres(14)));
    assertThat(jdbc.sql("SELECT correo || ' ' || estado || ' ' || secuencia_origen FROM seguridad.usuario WHERE id_usuario = 14").query(String.class).single())
        .isEqualTo("rosa.mora@uteq.edu.ec ACTIVO 128");
  }

  @Test
  @DisplayName("Un evento repetido se aplica una sola vez")
  void repetido() {
    ObjectNode e = evento(20, 10, "Primero");
    publicar(e);
    await().until(() -> "Primero".equals(nombres(20)));
    jdbc.sql("UPDATE seguridad.usuario SET nombres = 'Marca', secuencia_origen = 0 WHERE id_usuario = 20").update();
    publicar(e);
    publicar(evento(21, 1, "Testigo"));
    await().until(() -> "Testigo".equals(nombres(21)));
    assertThat(nombres(20)).as("si se hubiera aplicado de nuevo, la marca no estaría").isEqualTo("Marca");
    assertThat(jdbc.sql("SELECT count(*) FROM soporte.evento_recibido WHERE uid = :uid").param("uid", UUID.fromString(e.get("idEvento").asString())).query(Integer.class).single()).isOne();
  }

  @Test
  @DisplayName("Un cambio que llega tarde no reemplaza a uno más reciente")
  void desordenado() {
    publicar(evento(30, 9, "Reciente"));
    publicar(evento(30, 5, "Antiguo"));
    publicar(evento(31, 1, "Testigo"));
    await().until(() -> "Testigo".equals(nombres(31)));
    assertThat(nombres(30)).isEqualTo("Reciente");
  }

  @Test
  @DisplayName("Un mensaje inválido pasa a la cola de descartes y no detiene a los siguientes")
  void descarte() {
    rabbit.send(Topologia.INTERCAMBIO, Topologia.CUENTA_ACTUALIZADA, MessageBuilder.withBody("esto no es un evento".getBytes(StandardCharsets.UTF_8)).build());
    publicar(evento(40, 1, "Siguiente"));
    await().atMost(Duration.ofSeconds(15)).until(() -> "Siguiente".equals(nombres(40)));
    Message m = rabbit.receive(Topologia.COLA_AVISOS + Topologia.DESCARTES, 5000);
    assertThat(m).isNotNull();
    assertThat(new String(m.getBody(), StandardCharsets.UTF_8)).isEqualTo("esto no es un evento");
  }

  @Test
  @DisplayName("El cambio de carrera de una asignatura ofertada deja un aviso a cada administrador, aunque el evento se repita")
  void carreraAnterior() {
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/oferta.carrera-anterior.v1.json"));
    e.put("idEvento", UUID.randomUUID().toString());
    ((ObjectNode) e.get("datos")).putArray("destinatarios").add(50).add(51);
    publicar(evento(50, 1, "Uno"));
    publicar(evento(51, 1, "Otro"));
    publicar(Topologia.OFERTA_CARRERA_ANTERIOR, e);
    publicar(Topologia.OFERTA_CARRERA_ANTERIOR, e);
    publicar(evento(52, 1, "Testigo"));
    await().until(() -> "Testigo".equals(nombres(52)));
    assertThat(jdbc.sql("SELECT mensaje FROM soporte.aviso WHERE id_usuario IN (50, 51) ORDER BY id_usuario").query(String.class).list()).hasSize(2).containsOnly(
        "La asignatura Estructuras de Datos cambió de carrera, pero su oferta en la convocatoria Convocatoria ordinaria 2026-2027 (II) quedó con la carrera anterior "
            + "(Ingeniería de Software). Revisa la oferta con el coordinador.");
  }

  @Test
  @DisplayName("Un documento observado deja un aviso con el enlace a la postulación")
  void documentoObservado() {
    publicar(evento(60, 1, "Estudiante"));
    var aviso = avisar(Topologia.DOCUMENTO_OBSERVADO, 60);
    assertThat(aviso.get("titulo")).isEqualTo("Un documento de tu postulación tiene una observación");
    assertThat(aviso.get("mensaje")).asString().startsWith("Revisa Horario de clases en tu postulación a Estructuras de Datos");
    assertThat(aviso.get("enlace")).isEqualTo("/estudiante/postulaciones/90");
    assertThat(aviso.get("correo_estado")).isEqualTo("NO_APLICA");
  }

  @Test
  @DisplayName("Un cambio de estado de la postulación deja un aviso")
  void estadoCambiado() {
    publicar(evento(61, 1, "Estudiante"));
    var aviso = avisar(Topologia.POSTULACION_ESTADO_CAMBIADO, 61);
    assertThat(aviso.get("titulo")).isEqualTo("Tu postulación fue admitida");
    assertThat(aviso.get("mensaje")).isEqualTo("Estructuras de Datos, Convocatoria ordinaria 2026-2027 (II).");
    assertThat(aviso.get("enlace")).isEqualTo("/estudiante/postulaciones/90");
  }

  @Test
  @DisplayName("Todo estado que Concurso notifica tiene su aviso")
  void estadosConAviso() {
    publicar(evento(62, 1, "Estudiante"));
    for (String estado : List.of("ADMITIDA", "NO_ADMITIDA", "DESISTIDA", "NO_SE_PRESENTO")) {
      ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/postulacion.estado-cambiado.v1.json"));
      e.put("idEvento", UUID.randomUUID().toString());
      ((ObjectNode) e.get("datos")).put("estado", estado).putArray("destinatarios").add(62);
      publicar(Topologia.POSTULACION_ESTADO_CAMBIADO, e);
    }
    await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("SELECT count(DISTINCT titulo) FROM soporte.aviso WHERE id_usuario = 62").query(Integer.class).single() == 4);
  }

  @Test
  @DisplayName("La citación llega con la fecha, el lugar y el tema")
  void citacion() {
    publicar(evento(63, 1, "Estudiante"));
    var aviso = avisar(Topologia.OPOSICION_CITADA, 63);
    assertThat(aviso.get("mensaje")).isEqualTo("Estructuras de Datos: 26/01/2027 a las 10:30, Aula 12, bloque B. Tema: Árboles binarios de búsqueda");
    assertThat(aviso.get("enlace")).isEqualTo("/estudiante/postulaciones/90");
  }

  @Test
  @DisplayName("Un cambio en la convocatoria deja un aviso con el dato nuevo")
  void convocatoriaModificada() {
    publicar(evento(71, 1, "Estudiante"));
    var aviso = avisar(Topologia.CONVOCATORIA_MODIFICADA, 71);
    assertThat(aviso.get("titulo")).isEqualTo("Se prorrogó la inscripción");
    assertThat(aviso.get("mensaje")).isEqualTo("Convocatoria ordinaria 2026-2027 (II). Fin de inscripción: 15/01/2027.");
    assertThat(aviso.get("enlace")).isEqualTo("/estudiante/convocatorias/12");
  }

  @Test
  @DisplayName("Al publicar resultados, cada postulante recibe solo el suyo")
  void resultados() {
    for (int id : new int[] {91, 92, 93}) publicar(evento(id, 1, "Estudiante"));
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/resultados.publicados.v1.json"));
    e.put("idEvento", UUID.randomUUID().toString());
    int quien = 91;
    for (var oferta : e.get("datos").get("ofertas")) for (var p : oferta.get("postulaciones")) ((ObjectNode) p).put("idEstudiante", quien++);
    publicar(Topologia.RESULTADOS_PUBLICADOS, e);
    publicar(Topologia.RESULTADOS_PUBLICADOS, e);
    var avisos = await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("SELECT * FROM soporte.aviso WHERE id_evento = :id ORDER BY id_usuario")
        .param("id", UUID.fromString(e.get("idEvento").asString())).query().listOfRows(), l -> l.size() == 3);
    assertThat(avisos).extracting(a -> a.get("titulo")).containsExactly("Ganaste el concurso de Estructuras de Datos", "Se publicó tu resultado en Estructuras de Datos", "El concurso de Base de Datos I quedó desierto");
    assertThat(avisos).extracting(a -> a.get("mensaje")).containsExactly("Convocatoria ordinaria 2026-2027 (II). Puesto 1 con 33,60 puntos.",
        "Convocatoria ordinaria 2026-2027 (II). Puesto 2 con 28,50 puntos. No obtuviste un cupo.", "Convocatoria ordinaria 2026-2027 (II). Puesto 1 con 19,25 puntos. No alcanzaste el puntaje mínimo.");
    assertThat(avisos).extracting(a -> a.get("enlace")).containsExactly("/estudiante/postulaciones/90", "/estudiante/postulaciones/91", "/estudiante/postulaciones/92");
  }

  @Test
  @DisplayName("Una corrección avisa solo a quienes les cambió el resultado")
  void correccion() {
    for (int id : new int[] {94, 95, 96}) publicar(evento(id, 1, "Estudiante"));
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/resultados.corregidos.v1.json"));
    e.put("idEvento", UUID.randomUUID().toString());
    int quien = 94;
    for (var oferta : e.get("datos").get("ofertas")) for (var p : oferta.get("postulaciones")) ((ObjectNode) p).put("idEstudiante", quien++);
    publicar(Topologia.RESULTADOS_CORREGIDOS, e);
    var avisos = await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("SELECT * FROM soporte.aviso WHERE id_evento = :id ORDER BY id_usuario")
        .param("id", UUID.fromString(e.get("idEvento").asString())).query().listOfRows(), l -> !l.isEmpty());
    assertThat(avisos).extracting(a -> a.get("id_usuario")).containsExactly(94, 95);
    assertThat(avisos.getFirst().get("titulo")).isEqualTo("Se corrigió tu resultado en Estructuras de Datos");
    assertThat(avisos.getFirst().get("mensaje")).isEqualTo("Convocatoria ordinaria 2026-2027 (II). Ahora tienes el puesto 1 con 33,60 puntos. Ganaste el concurso.");
  }

  @Test
  @DisplayName("Una alerta de operación deja un aviso sin enlace")
  void alerta() {
    publicar(evento(81, 1, "Administradora"));
    var aviso = avisar(Topologia.ALERTA_OPERACION, 81);
    assertThat(aviso.get("titulo")).isEqualTo("Hay avisos sin entregar");
    assertThat(aviso.get("enlace")).isNull();
  }

  @Test
  @DisplayName("La revisión de un informe de labores deja un aviso con su enlace")
  void informeRevisado() {
    publicar(evento(82, 1, "Ayudante"));
    var aviso = avisar(Topologia.INFORME_REVISADO, 82);
    assertThat(aviso.get("titulo")).isEqualTo("Tu informe de labores tiene una observación");
    assertThat(aviso.get("mensaje")).isEqualTo("Estructuras de Datos, del 01/01/2027 al 31/01/2027. Corrígelo y envíalo otra vez.");
    assertThat(aviso.get("enlace")).isEqualTo("/estudiante/ayudantias/4/informes/12");
  }

  @Test
  @DisplayName("RF-034: el incumplimiento avisa al coordinador y al Decano, cada uno con el enlace a su pantalla; quien es ambos recibe uno")
  void incumplimiento() {
    for (int id : new int[] {83, 84, 85}) publicar(evento(id, 1, "Autoridad"));
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/incumplimiento.registrado.v1.json"));
    e.put("idEvento", UUID.randomUUID().toString());
    ((ObjectNode) e.get("datos")).putArray("coordinadores").add(83).add(85);
    ((ObjectNode) e.get("datos")).putArray("decanos").add(84).add(85);
    publicar(Topologia.INCUMPLIMIENTO_REGISTRADO, e);
    var avisos = await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("SELECT id_usuario || ' ' || enlace FROM soporte.aviso WHERE id_evento = :id ORDER BY id_usuario")
        .param("id", UUID.fromString(e.get("idEvento").asString())).query(String.class).list(), l -> !l.isEmpty());
    assertThat(avisos).containsExactly("83 /coordinador/ayudantias/4?ver=cierre", "84 /decano/ayudantias/4?ver=cierre", "85 /coordinador/ayudantias/4?ver=cierre");
    assertThat(jdbc.sql("SELECT titulo || '. ' || mensaje FROM soporte.aviso WHERE id_usuario = 83").query(String.class).single())
        .isEqualTo("Incumplimiento de Rosa Mora. Estructuras de Datos, el 19/01/2027. Tiene 3 registrados. Supera los 2 que tolera el reglamento: es causal de pérdida.");
  }

  @Test
  @DisplayName("RF-035: el ayudante recibe la causa de la terminación")
  void ayudantiaTerminada() {
    publicar(evento(86, 1, "Ayudante"));
    var aviso = avisar(Topologia.AYUDANTIA_TERMINADA, 86);
    assertThat(aviso.get("titulo")).isEqualTo("Tu ayudantía de Estructuras de Datos terminó");
    assertThat(aviso.get("mensaje")).isEqualTo("Incumplimiento reiterado de las actividades, el 21/01/2027. Por ser una pérdida, no puedes postular mientras dure la inhabilitación.");
    assertThat(aviso.get("enlace")).isEqualTo("/estudiante/ayudantias/4?ver=cierre");
  }

  /** Publica el ejemplo del contrato para esa persona y devuelve su aviso. */
  private Map<String, Object> avisar(String tipo, int destinatario) {
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/" + tipo + ".v1.json"));
    e.put("idEvento", UUID.randomUUID().toString());
    ((ObjectNode) e.get("datos")).putArray("destinatarios").add(destinatario);
    publicar(tipo, e);
    return await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("SELECT * FROM soporte.aviso WHERE id_evento = :id").param("id", UUID.fromString(e.get("idEvento").asString()))
        .query().listOfRows(), l -> !l.isEmpty()).getFirst();
  }

  private ObjectNode evento(int id, long secuencia, String nombres) {
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/cuenta.actualizada.v1.json"));
    e.put("idEvento", UUID.randomUUID().toString()).put("secuencia", secuencia);
    ((ObjectNode) e.get("datos")).put("idUsuario", id).put("nombres", nombres);
    return e;
  }

  private void publicar(ObjectNode e) {
    publicar(Topologia.CUENTA_ACTUALIZADA, e);
  }

  private void publicar(String tipo, ObjectNode e) {
    rabbit.send(Topologia.INTERCAMBIO, tipo, MessageBuilder.withBody(e.toString().getBytes(StandardCharsets.UTF_8)).build());
  }

  private String nombres(int id) {
    return jdbc.sql("SELECT nombres FROM seguridad.usuario WHERE id_usuario = :id").param("id", id).query(String.class).optional().orElse(null);
  }
}
