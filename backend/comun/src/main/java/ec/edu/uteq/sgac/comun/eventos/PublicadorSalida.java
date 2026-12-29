package ec.edu.uteq.sgac.comun.eventos;

import ec.edu.uteq.sgac.comun.datos.BaseSinCambios;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Envía a RabbitMQ los eventos pendientes, por lotes y con confirmación del intermediario. Un evento se marca como publicado
 * solo después de esa confirmación; si el proceso cae entre ambas cosas, se envía otra vez y el consumidor lo reconoce.
 */
public class PublicadorSalida {
  private static final Logger REGISTRO = LoggerFactory.getLogger(PublicadorSalida.class);
  private static final int LOTE = 100;
  private static final long ESPERA_CONFIRMACION_MS = 5_000;
  private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

  private record Pendiente(long secuencia, UUID uid, String tipo, String contenido, OffsetDateTime creado) {}

  private final JdbcClient jdbc;
  private final RabbitTemplate rabbit;
  private final TransactionTemplate transaccion;
  private final JsonMapper json;
  private final TrazaActual traza;
  private final String productor;
  private boolean conFalla;
  private boolean sinBase;

  public PublicadorSalida(JdbcClient jdbc, RabbitTemplate rabbit, TransactionTemplate transaccion, JsonMapper json, TrazaActual traza, String productor) {
    this.jdbc = jdbc;
    this.rabbit = rabbit;
    this.transaccion = transaccion;
    this.json = json;
    this.traza = traza;
    this.productor = productor;
  }

  @Scheduled(fixedDelayString = "${sgac.eventos.intervalo:500ms}")
  public void publicarPendientes() {
    try {
      int enviados;
      do {
        Integer n = transaccion.execute(e -> publicarLote());
        enviados = n == null ? 0 : n;
      } while (enviados == LOTE);
      sinBase = false;
    } catch (RuntimeException e) {
      if (!BaseSinCambios.pasajero(e)) throw e;
      if (!sinBase) REGISTRO.warn("La base no admite cambios; los eventos se publicarán cuando vuelva");
      sinBase = true;
    }
  }

  private int publicarLote() {
    // SKIP LOCKED: con varias instancias del servicio, cada una toma eventos distintos
    List<Pendiente> lote = jdbc.sql("""
        SELECT id_evento, uid, tipo, datos::text, creado_en FROM soporte.evento
         WHERE procesado_en IS NULL ORDER BY id_evento LIMIT :lote FOR UPDATE SKIP LOCKED""")
        .param("lote", LOTE)
        .query((r, i) -> new Pendiente(r.getLong(1), r.getObject(2, UUID.class), r.getString(3), r.getString(4), r.getObject(5, OffsetDateTime.class)))
        .list();
    if (lote.isEmpty()) return 0;
    List<Long> numeros = lote.stream().map(Pendiente::secuencia).toList();
    try {
      rabbit.invoke(canal -> {
        for (Pendiente p : lote) enviar(canal, p);
        canal.waitForConfirmsOrDie(ESPERA_CONFIRMACION_MS);
        return null;
      });
      jdbc.sql("UPDATE soporte.evento SET procesado_en = now(), ultimo_error = NULL WHERE id_evento IN (:ids)").param("ids", numeros).update();
      if (conFalla) REGISTRO.info("RabbitMQ volvió a responder; se reanuda la publicación de eventos");
      conFalla = false;
      return lote.size();
    } catch (RuntimeException e) {
      if (!conFalla) REGISTRO.warn("No se pudieron publicar {} eventos; quedan guardados y se reintentará: {}", lote.size(), e.getMessage());
      conFalla = true;
      String causa = String.valueOf(e.getMessage());
      jdbc.sql("UPDATE soporte.evento SET intentos = least(intentos + 1, 32767), ultimo_error = :error WHERE id_evento IN (:ids)")
          .param("error", causa.substring(0, Math.min(500, causa.length()))).param("ids", numeros).update();
      return 0;
    }
  }

  private void enviar(org.springframework.amqp.rabbit.core.RabbitOperations canal, Pendiente p) {
    JsonNode contenido = json.readTree(p.contenido());
    SobreEvento sobre = new SobreEvento(p.uid(), p.tipo(), 1, p.creado().atZoneSameInstant(ZONA).toOffsetDateTime(), productor, p.secuencia(),
        contenido.get(BandejaSalida.DATOS));
    JsonNode t = contenido.get(BandejaSalida.TRAZA);
    traza.continuar(t == null ? null : t.asString(), "publicar " + p.tipo(), () -> {
      canal.send(Topologia.INTERCAMBIO, p.tipo(), MessageBuilder
          .withBody(json.writeValueAsString(sobre).getBytes(StandardCharsets.UTF_8))
          .setContentType(MessageProperties.CONTENT_TYPE_JSON)
          .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
          .setMessageId(p.uid().toString())
          .setType(p.tipo())
          .build());
      REGISTRO.info("Evento {} número {} enviado", p.tipo(), p.secuencia());
    });
  }
}
