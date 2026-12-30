package ec.edu.uteq.sgac.ayudantias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.Infraestructura;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Ayudantías recibe los resultados publicados con sus condiciones (CU-29, ADR-005). */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.retry.initial-interval=50ms")
@Import(Infraestructura.class)
class ResultadosTest {
  @Autowired RabbitTemplate rabbit;
  @Autowired JdbcClient jdbc;
  @Autowired JsonMapper json;

  @Test
  @DisplayName("Guarda los resultados una sola vez, aplica las correcciones y un cambio atrasado no reemplaza al reciente")
  void copia() {
    ObjectNode e = resultados(100, 95);
    publicar(Topologia.RESULTADOS_PUBLICADOS, e);
    esperar(100, 95);
    assertThat(jdbc.sql("SELECT string_agg(postulacion.estado || ' ' || puntaje_total || ' ' || posicion, ', ' ORDER BY id_postulacion) FROM seleccion.postulacion JOIN seleccion.resultado USING (id_postulacion) JOIN seleccion.oferta USING (id_oferta) WHERE id_convocatoria = 100")
        .query(String.class).single()).isEqualTo("GANADORA 33.60 1, NO_GANADORA 28.50 2, DESIERTA 19.25 1");
    assertThat(jdbc.sql("SELECT puntaje_minimo::text || ' ' || max_ayudantias || ' ' || horas_max FROM normativa.version_normativa JOIN normativa.modalidad USING (id_version) JOIN seleccion.convocatoria USING (id_version) WHERE id_convocatoria = 100").query(String.class).single()).isEqualTo("25.00 1 10.5");

    publicar(Topologia.RESULTADOS_PUBLICADOS, resultados(100, 90));
    publicar(Topologia.RESULTADOS_PUBLICADOS, e);
    ObjectNode corregido = resultados(Topologia.RESULTADOS_CORREGIDOS, 100, 99);
    ((ObjectNode) corregido.at("/datos/ofertas/0/postulaciones/0")).put("puntajeTotal", 34);
    publicar(Topologia.RESULTADOS_CORREGIDOS, corregido);
    esperar(100, 99);
    assertThat(jdbc.sql("SELECT puntaje_total::text FROM seleccion.resultado WHERE id_postulacion = 10090").query(String.class).single()).isEqualTo("34.00");
    ObjectNode sinLaPrimera = resultados(Topologia.RESULTADOS_CORREGIDOS, 100, 101);
    ((ArrayNode) sinLaPrimera.at("/datos/ofertas/0/postulaciones")).remove(0);
    publicar(Topologia.RESULTADOS_CORREGIDOS, sinLaPrimera);
    esperar(100, 101);
    assertThat(jdbc.sql("SELECT estado || ' ' || (SELECT count(*) FROM seleccion.resultado r WHERE r.id_postulacion = p.id_postulacion) FROM seleccion.postulacion p WHERE id_postulacion = 10090").query(String.class).single())
        .as("quien sale del concurso ya no cuenta").isEqualTo("NO_ADMITIDA 0");
    assertThat(rabbit.receive(Topologia.COLA_AYUDANTIAS + Topologia.DESCARTES)).as("ningún evento se descarta").isNull();
  }

  @Test
  @DisplayName("Con la copia, la base solo admite designar a un ganador y dentro de los cupos y las horas")
  void designacion() {
    publicar(Topologia.CUENTA_ACTUALIZADA, cuenta(61));
    publicar(Topologia.RESULTADOS_PUBLICADOS, resultados(200, 120));
    esperar(200, 120);
    assertThatThrownBy(() -> designar(20091, 8)).hasMessageContaining("RF-027: solo se designa a una postulación ganadora");
    assertThatThrownBy(() -> designar(20090, 40)).hasMessageContaining("RN-14");
    designar(20090, 8);
    assertThat(jdbc.sql("SELECT count(*) FROM ayudantia.ayudantia WHERE id_postulacion = 20090").query(Integer.class).single()).isEqualTo(1);
  }

  private void designar(int postulacion, int horas) {
    jdbc.sql("""
        WITH a AS (INSERT INTO ayudantia.ayudantia (id_postulacion, id_modalidad, horas_semanales, fecha_inicio, id_designada_por) VALUES (:p, 1, :horas, '2027-02-10', 61) RETURNING id_ayudantia)
        INSERT INTO ayudantia.asignacion_docente (id_ayudantia, id_docente, desde) SELECT id_ayudantia, 61, '2027-02-10' FROM a""")
        .param("p", postulacion).param("horas", horas).update();
  }

  private void esperar(int convocatoria, int secuencia) {
    await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("SELECT secuencia_origen FROM seleccion.convocatoria WHERE id_convocatoria = :id").param("id", convocatoria)
        .query(Integer.class).optional().orElse(0) == secuencia);
  }

  /** El ejemplo del contrato con otra convocatoria. */
  private ObjectNode resultados(int convocatoria, long secuencia) {
    return resultados(Topologia.RESULTADOS_PUBLICADOS, convocatoria, secuencia);
  }

  private ObjectNode resultados(String tipo, int convocatoria, long secuencia) {
    ObjectNode e = evento(tipo, secuencia);
    ObjectNode d = (ObjectNode) e.get("datos");
    d.put("idConvocatoria", convocatoria);
    d.get("ofertas").forEach(o -> {
      ((ObjectNode) o).put("id", convocatoria * 100 + o.get("id").asInt());
      o.get("postulaciones").forEach(p -> ((ObjectNode) p).put("id", convocatoria * 100 + p.get("id").asInt()));
    });
    return e;
  }

  private ObjectNode cuenta(int id) {
    ObjectNode e = evento(Topologia.CUENTA_ACTUALIZADA, 1);
    ((ObjectNode) e.get("datos")).put("idUsuario", id);
    return e;
  }

  private ObjectNode evento(String tipo, long secuencia) {
    ObjectNode e = (ObjectNode) json.readTree(Contratos.leer("eventos/" + tipo + ".v1.json"));
    return e.put("idEvento", UUID.randomUUID().toString()).put("secuencia", secuencia);
  }

  private void publicar(String tipo, ObjectNode e) {
    rabbit.send(Topologia.INTERCAMBIO, tipo, MessageBuilder.withBody(json.writeValueAsBytes(e)).build());
  }
}
