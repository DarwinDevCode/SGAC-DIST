package ec.edu.uteq.sgac.acceso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Eventos que publica Acceso (ADR-003): bandeja de salida, orden y contrato. */
class EventosTest extends PruebaDeAcceso {
  private static final String COLA = "pruebas.acceso";

  @Autowired RabbitTemplate rabbit;
  @Autowired AmqpAdmin broker;

  @BeforeEach
  void escuchar() {
    broker.declareQueue(new Queue(COLA));
    for (String tipo : List.of(Topologia.CUENTA_ACTUALIZADA, Topologia.CATALOGO_ACTUALIZADO)) {
      broker.declareBinding(new Binding(COLA, Binding.DestinationType.QUEUE, Topologia.INTERCAMBIO, tipo, null));
    }
    broker.purgeQueue(COLA);
  }

  @Test
  @DisplayName("Cada cambio publica el estado completo de la cuenta, en orden, sin cédula ni contraseña y según el contrato")
  void cuentas() {
    int unidad = unidad();
    int carrera = carrera(unidad);
    int id = idDe(estudiante());
    enviar("/api/v1/cuentas/" + id + "/roles", admin, Map.of("rol", "COORDINADOR", "idCarrera", carrera));
    enviar("/api/v1/cuentas/" + id + "/roles", admin, Map.of("rol", "DOCENTE", "idUnidad", unidad));

    List<JsonNode> eventos = recibir(Topologia.CUENTA_ACTUALIZADA, "idUsuario", id, 3);
    assertThat(eventos).extracting(e -> e.get("secuencia").asLong()).isSorted().doesNotHaveDuplicates();
    assertThat(eventos.getLast().get("datos").get("roles")).hasSize(3);
    assertThat(eventos.getLast().toString()).doesNotContain("cedula", "argon2", "clave");
    Contratos.comprobarEvento("eventos/cuenta.actualizada.v1.json", eventos.getLast().toString());
  }

  @Test
  @DisplayName("Los cambios de catálogo se publican según el contrato")
  void catalogos() {
    int carrera = carrera(unidad());
    int id = enviar("/api/v1/asignaturas", admin, Map.of("idCarrera", carrera, "codigo", "EVE-1", "nombre", "Eventos", "nivel", 3)).cuerpo().get("id").asInt();
    var e = recibir(Topologia.CATALOGO_ACTUALIZADO, "idAsignatura", id, 1).getFirst();
    Contratos.comprobarEvento("eventos/catalogo.actualizado.asignatura.v1.json", e.toString());
    assertThat(e.get("datos").get("registro").get("idCarrera").asInt()).isEqualTo(carrera);
  }

  @Test
  @DisplayName("Un cambio rechazado no deja evento, y la republicación envía todos los registros con una secuencia mayor")
  void republicacion() {
    int id = idDe(estudiante());
    long previa = recibir(Topologia.CUENTA_ACTUALIZADA, "idUsuario", id, 1).getFirst().get("secuencia").asLong();
    int eventos = contar();
    assertThat(enviar("/api/v1/cuentas/" + id + "/roles", admin, Map.of("rol", "DECANO")).estado()).isEqualTo(400);
    assertThat(contar()).isEqualTo(eventos);
    int enviados = enviar("/api/v1/mantenimiento/republicacion", admin, null).cuerpo().get("eventos").asInt();
    assertThat(contar()).isEqualTo(eventos + enviados);
    assertThat(recibir(Topologia.CUENTA_ACTUALIZADA, "idUsuario", id, 1).getFirst().get("secuencia").asLong()).isGreaterThan(previa);
  }

  private List<JsonNode> recibir(String tipo, String clave, int id, int cuantos) {
    List<JsonNode> r = new ArrayList<>();
    long limite = System.currentTimeMillis() + 10_000;
    while (r.size() < cuantos && System.currentTimeMillis() < limite) {
      Message m = rabbit.receive(COLA, 500);
      if (m == null) continue;
      JsonNode e = json.readTree(new String(m.getBody(), StandardCharsets.UTF_8));
      JsonNode registro = e.get("datos").has("registro") ? e.get("datos").get("registro") : e.get("datos");
      if (e.get("tipo").asString().equals(tipo) && registro.path(clave).asInt(-1) == id) r.add(e);
    }
    assertThat(r).as("eventos " + tipo).hasSize(cuantos);
    return r;
  }

  private static int contar() {
    return PROPIETARIO.sql("SELECT count(*) FROM soporte.evento").query(Integer.class).single();
  }
}
