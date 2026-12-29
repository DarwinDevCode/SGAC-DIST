package ec.edu.uteq.sgac.comun.eventos;

import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Aplica cada evento una sola vez por consumidor, aunque RabbitMQ lo entregue repetido (C-4). */
public class BandejaEntrada {
  private static final Logger REGISTRO = LoggerFactory.getLogger(BandejaEntrada.class);
  private final JdbcClient jdbc;
  private final TransactionTemplate transaccion;
  private final JsonMapper json;

  public BandejaEntrada(JdbcClient jdbc, TransactionTemplate transaccion, JsonMapper json) {
    this.jdbc = jdbc;
    this.transaccion = transaccion;
    this.json = json;
  }

  /** El registro del evento y su efecto se confirman juntos: si el efecto falla, el evento puede volver a intentarse. */
  public void recibir(String consumidor, byte[] cuerpo, Consumer<SobreEvento> efecto) {
    SobreEvento sobre = json.readValue(cuerpo, SobreEvento.class);
    if (sobre.idEvento() == null || sobre.tipo() == null || sobre.datos() == null) {
      throw new IllegalArgumentException("El evento no tiene el sobre esperado");
    }
    transaccion.executeWithoutResult(t -> {
      int nuevo = jdbc.sql("INSERT INTO soporte.evento_recibido (consumidor, uid) VALUES (:consumidor, :uid) ON CONFLICT DO NOTHING")
          .param("consumidor", consumidor).param("uid", sobre.idEvento()).update();
      if (nuevo == 1) efecto.accept(sobre);
      REGISTRO.info("Evento {} número {} {}", sobre.tipo(), sobre.secuencia(), nuevo == 1 ? "aplicado" : "repetido: se ignora");
    });
  }
}
