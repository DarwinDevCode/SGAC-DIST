package ec.edu.uteq.sgac.concurso.actas;

import ec.edu.uteq.sgac.comun.eventos.BandejaEntrada;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.amqp.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Cola de documentos. La comparten las instancias del servicio: cada una toma un pedido cuando termina el anterior (RNF-022). */
@Component
class PedidosDeActas {
  private static final String CONSUMIDOR = "concurso.documentos";

  private final BandejaEntrada bandeja;
  private final Actas actas;
  private final JsonMapper json;

  PedidosDeActas(BandejaEntrada bandeja, Actas actas, JsonMapper json) {
    this.bandeja = bandeja;
    this.actas = actas;
    this.json = json;
  }

  @RabbitListener(queues = Topologia.COLA_DOCUMENTOS, containerFactory = "unoPorVez")
  void recibir(Message mensaje) {
    bandeja.recibir(CONSUMIDOR, mensaje.getBody(), e -> actas.generar(json.treeToValue(e.datos(), Actas.Pedido.class)));
  }

  @Configuration(proxyBeanMethods = false)
  static class Reparto {
    /** Con la reserva habitual de mensajes, una sola instancia se quedaría con todo el lote. */
    @Bean
    SimpleRabbitListenerContainerFactory unoPorVez(SimpleRabbitListenerContainerFactoryConfigurer ajustes, ConnectionFactory conexiones) {
      var f = new SimpleRabbitListenerContainerFactory();
      ajustes.configure(f, conexiones);
      f.setPrefetchCount(1);
      return f;
    }
  }
}
