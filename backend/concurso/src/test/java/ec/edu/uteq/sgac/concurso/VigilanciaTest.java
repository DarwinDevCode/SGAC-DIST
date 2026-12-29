package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.concurso.vigilancia.Vigilancia;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Alerta a los administradores (RNF-025). */
class VigilanciaTest extends PruebaDeConcurso {
  @Autowired Vigilancia vigilancia;
  @Autowired AmqpAdmin admin;

  @BeforeEach
  void todoBien() {
    ACCESO.responder(200, "{}", 0);
    AVISOS.responder(200, "{}", 0);
    vaciar();
    vigilancia.revisar();
  }

  @AfterEach
  void vaciar() {
    AVISOS.responder(200, "{}", 0);
    admin.purgeQueue(Topologia.COLA_CONCURSO + Topologia.DESCARTES);
    PROPIETARIO.sql("DELETE FROM soporte.evento WHERE tipo = 'alerta.operacion'").update();
  }

  @Test
  @DisplayName("Avisa al tercer fallo seguido, una sola vez, y vuelve a contar si el servicio se recupera")
  void servicioCaido() {
    int administrador = persona("ADMINISTRADOR", null);
    AVISOS.responder(503, "{}", 0);
    revisar(2);
    AVISOS.responder(200, "{}", 0);
    revisar(1);
    AVISOS.responder(503, "{}", 0);
    revisar(2);
    assertThat(alertas()).as("nunca hubo tres seguidos").isEmpty();
    revisar(3);
    var alertas = alertas();
    assertThat(alertas).hasSize(1);
    assertThat(alertas.getFirst().get("titulo").asString()).isEqualTo("El servicio Avisos no responde");
    assertThat(alertas.getFirst().get("destinatarios").valueStream().map(JsonNode::asInt)).contains(administrador);
    AVISOS.responder(200, "{}", 0);
    revisar(1);
    AVISOS.responder(503, "{}", 0);
    revisar(3);
    assertThat(alertas()).as("el mismo problema no se repite en 24 horas").hasSize(1);
  }

  @Test
  @DisplayName("Un mensaje que nadie pudo procesar se avisa con su cola y su cantidad")
  void descartes() {
    persona("ADMINISTRADOR", null);
    rabbit.send(Topologia.INTERCAMBIO, Topologia.CUENTA_ACTUALIZADA, MessageBuilder.withBody("no es un evento".getBytes(StandardCharsets.UTF_8)).build());
    await().until(() -> admin.getQueueInfo(Topologia.COLA_CONCURSO + Topologia.DESCARTES).getMessageCount() == 1);
    revisar(3);
    var alerta = alertas().stream().filter(a -> a.get("problema").asString().equals("descartes:sgac.concurso")).findFirst().orElseThrow();
    assertThat(alerta.get("mensaje").asString()).startsWith("La cola sgac.concurso.descartes tiene 1 mensaje que Concurso no pudo procesar");
    String ejemplo = "eventos/alerta.operacion.v1.json";
    Contratos.comprobarEvento(ejemplo, ((ObjectNode) json.readTree(Contratos.leer(ejemplo))).set("datos", alerta).toString());
  }

  private void revisar(int veces) {
    for (int i = 0; i < veces; i++) vigilancia.revisar();
  }

  private List<JsonNode> alertas() {
    return PROPIETARIO.sql("SELECT datos->>'datos' FROM soporte.evento WHERE tipo = 'alerta.operacion' ORDER BY id_evento").query(String.class).list().stream().map(json::readTree).toList();
  }
}
