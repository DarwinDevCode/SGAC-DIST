package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.node.ObjectNode;

/** Copias de Acceso (ADR-005): contrato y orden. */
class CopiasTest extends PruebaDeConcurso {
  @Autowired RabbitTemplate rabbit;

  @Test
  @DisplayName("Acepta la cuenta del contrato con sus roles, y un cambio atrasado no reemplaza a uno reciente")
  void cuentas() {
    int id = numero();
    publicarCuenta(id, 50, "Reciente");
    publicarCuenta(id, 40, "Atrasada");
    testigo();
    assertThat(texto("SELECT nombres || ' ' || secuencia_origen FROM seguridad.usuario WHERE id_usuario = " + id)).isEqualTo("Reciente 50");
    assertThat(texto("SELECT string_agg(codigo, ',' ORDER BY codigo) FROM seguridad.usuario_rol JOIN seguridad.rol USING (id_rol) WHERE id_usuario = " + id))
        .isEqualTo("COORDINADOR,ESTUDIANTE");
    assertThat(texto("SELECT activo::text FROM academico.docente WHERE id_docente = " + id)).isEqualTo("true");
    assertThat(texto("SELECT count(*)::text FROM academico.estudiante WHERE id_estudiante = " + id)).isEqualTo("1");
  }

  @Test
  @DisplayName("Los catálogos llegan en cualquier orden: primero la asignatura, después su carrera y su unidad")
  void catalogosDesordenados() {
    int unidad = numero();
    int carrera = numero();
    int asignatura = numero();
    int periodo = numero();
    int responsable = numero();
    publicar("RESPONSABLE", 95, Map.of("idResponsable", responsable, "idAsignatura", asignatura, "idPeriodo", periodo, "idDocente", 1));
    publicar("ASIGNATURA", 94, asignatura(asignatura, carrera, "Nombre nuevo"));
    publicar("ASIGNATURA", 90, asignatura(asignatura, carrera, "Nombre anterior"));
    publicar("PERIODO", 93, Map.of("idPeriodo", periodo, "nombre", "P" + periodo, "fechaInicio", "2027-05-01", "fechaFin", "2027-09-30", "vigente", false));
    publicar("CARRERA", 92, Map.of("idCarrera", carrera, "idUnidad", unidad, "codigo", "K", "nombre", "Carrera", "activo", true));
    publicar("UNIDAD", 91, Map.of("idUnidad", unidad, "nombre", "Unidad", "activo", true));
    testigo();
    assertThat(texto("""
        SELECT a.nombre || '/' || c.nombre || '/' || u.nombre || '/' || p.nombre FROM academico.responsable_asignatura r JOIN academico.asignatura a USING (id_asignatura)
          JOIN academico.carrera c USING (id_carrera) JOIN academico.unidad_academica u USING (id_unidad) JOIN academico.periodo_academico p USING (id_periodo)
         WHERE r.id_responsable = """ + " " + responsable)).isEqualTo("Nombre nuevo/Carrera/Unidad/P" + periodo);
    assertThat(rabbit.receive(Topologia.COLA_CONCURSO + Topologia.DESCARTES)).as("ningún evento se descarta").isNull();
  }

  private static Map<String, Object> asignatura(int id, int carrera, String nombre) {
    return Map.of("idAsignatura", id, "idCarrera", carrera, "codigo", "A", "nombre", nombre, "nivel", 3, "activo", true);
  }

  private ObjectNode cuenta(int id, String nombres) {
    ObjectNode d = (ObjectNode) json.readTree(Contratos.leer("eventos/cuenta.actualizada.v1.json")).get("datos");
    d.put("idUsuario", id).put("nombres", nombres);
    d.get("roles").forEach(r -> ((ObjectNode) r).put("idUsuarioRol", numero()));
    return d;
  }

  private void publicarCuenta(int id, long secuencia, String nombres) {
    enviarEvento(Topologia.CUENTA_ACTUALIZADA, secuencia, cuenta(id, nombres));
  }

  private void publicar(String catalogo, long secuencia, Map<String, Object> registro) {
    enviarEvento(Topologia.CATALOGO_ACTUALIZADO, secuencia, json.valueToTree(Map.of("catalogo", catalogo, "registro", registro)));
  }

  /** La cola se atiende en orden: cuando llega este evento, los anteriores ya se trataron. */
  private void testigo() {
    int id = numero();
    publicarCuenta(id, 1, "Testigo");
    await().atMost(Duration.ofSeconds(10)).until(() -> PROPIETARIO.sql("SELECT EXISTS (SELECT 1 FROM seguridad.usuario WHERE id_usuario = :id)").param("id", id).query(Boolean.class).single());
  }

  private void enviarEvento(String tipo, long secuencia, tools.jackson.databind.JsonNode datos) {
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/cuenta.actualizada.v1.json"));
    e.put("idEvento", UUID.randomUUID().toString()).put("tipo", tipo).put("secuencia", secuencia).set("datos", datos);
    rabbit.send(Topologia.INTERCAMBIO, tipo, MessageBuilder.withBody(e.toString().getBytes(StandardCharsets.UTF_8)).build());
  }

  private static String texto(String consulta) {
    return PROPIETARIO.sql(consulta).query(String.class).single();
  }
}
