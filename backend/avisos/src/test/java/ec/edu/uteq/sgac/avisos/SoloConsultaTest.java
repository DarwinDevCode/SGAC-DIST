package ec.edu.uteq.sgac.avisos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.Infraestructura;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Una base que solo admite consultas, como la réplica cuando la principal falla. */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.retry.initial-interval=50ms")
@AutoConfigureMockMvc
@Import(Infraestructura.class)
class SoloConsultaTest {
  private static final JdbcClient PROPIETARIO = Infraestructura.propietario();

  @Autowired MockMvc mvc;
  @Autowired RabbitTemplate rabbit;
  @Autowired JsonMapper json;

  @AfterEach
  void normal() {
    PROPIETARIO.sql("ALTER ROLE servicio RESET default_transaction_read_only").update();
  }

  @Test
  @DisplayName("Se puede consultar, los cambios se rechazan con un mensaje claro y los eventos esperan sin descartarse")
  void soloConsulta() throws Exception {
    PROPIETARIO.sql("ALTER ROLE servicio SET default_transaction_read_only = on").update();
    cortar();
    // La primera solicitud puede encontrar una conexión recién cortada
    assertThat(estado(MockMvcRequestBuilders.get("/api/v1/avisos"))).isIn(200, 503);
    await().atMost(Duration.ofSeconds(5)).until(() -> estado(MockMvcRequestBuilders.get("/api/v1/avisos")) == 200);
    var r = mvc.perform(MockMvcRequestBuilders.put("/api/v1/avisos/1/lectura").header("Authorization", "Bearer " + LlavesDePrueba.token(950, "ESTUDIANTE"))).andReturn().getResponse();
    assertThat(r.getStatus()).isEqualTo(503);
    assertThat(r.getContentAsString(StandardCharsets.UTF_8)).contains("Por ahora solo puedes consultar");

    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/cuenta.actualizada.v1.json"));
    e.put("idEvento", UUID.randomUUID().toString());
    ((ObjectNode) e.get("datos")).put("idUsuario", 951);
    rabbit.send(Topologia.INTERCAMBIO, Topologia.CUENTA_ACTUALIZADA, MessageBuilder.withBody(json.writeValueAsBytes(e)).build());
    Thread.sleep(2500);
    assertThat(copias()).isZero();
    normal();
    await().atMost(Duration.ofSeconds(10)).until(() -> copias() == 1);
    assertThat(rabbit.receive(Topologia.COLA_AVISOS + Topologia.DESCARTES)).isNull();
    assertThat(estado(MockMvcRequestBuilders.put("/api/v1/avisos/1/lectura"))).as("ya admite cambios: ese aviso no existe").isEqualTo(404);
  }

  private int estado(MockHttpServletRequestBuilder solicitud) throws Exception {
    return mvc.perform(solicitud.header("Authorization", "Bearer " + LlavesDePrueba.token(950, "ESTUDIANTE"))).andReturn().getResponse().getStatus();
  }

  private static int copias() {
    return PROPIETARIO.sql("SELECT count(*) FROM seguridad.usuario WHERE id_usuario = 951").query(Integer.class).single();
  }

  private static void cortar() {
    PROPIETARIO.sql("SELECT count(pg_terminate_backend(pid)) FROM pg_stat_activity WHERE usename = 'servicio'").query(Integer.class).single();
  }
}
