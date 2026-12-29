package ec.edu.uteq.sgac.comun.eventos;

import ec.edu.uteq.sgac.comun.datos.BaseSinCambios;
import java.time.Duration;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Aplica cada evento una sola vez por consumidor, aunque RabbitMQ lo entregue repetido (C-4). */
public class BandejaEntrada {
  private static final Logger REGISTRO = LoggerFactory.getLogger(BandejaEntrada.class);
  private static final Duration PAUSA = Duration.ofSeconds(2);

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
    boolean avisado = false;
    while (true) {
      try {
        aplicar(consumidor, sobre, efecto);
        return;
      } catch (RuntimeException e) {
        // Sin base, repetirlo unas pocas veces lo enviaría a los descartes: se espera a que vuelva. Si el servicio se detiene, RabbitMQ lo entrega de nuevo
        if (!BaseSinCambios.pasajero(e)) throw e;
        if (!avisado) REGISTRO.warn("La base no admite cambios; el evento {} número {} espera", sobre.tipo(), sobre.secuencia());
        avisado = true;
        pausa();
      }
    }
  }

  private void aplicar(String consumidor, SobreEvento sobre, Consumer<SobreEvento> efecto) {
    transaccion.executeWithoutResult(t -> {
      int nuevo = jdbc.sql("INSERT INTO soporte.evento_recibido (consumidor, uid) VALUES (:consumidor, :uid) ON CONFLICT DO NOTHING")
          .param("consumidor", consumidor).param("uid", sobre.idEvento()).update();
      if (nuevo == 1) efecto.accept(sobre);
      REGISTRO.info("Evento {} número {} {}", sobre.tipo(), sobre.secuencia(), nuevo == 1 ? "aplicado" : "repetido: se ignora");
    });
  }

  private static void pausa() {
    try {
      Thread.sleep(PAUSA);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("El servicio se detiene", e);
    }
  }
}
