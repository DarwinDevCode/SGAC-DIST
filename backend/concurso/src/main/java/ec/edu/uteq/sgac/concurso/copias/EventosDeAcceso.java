package ec.edu.uteq.sgac.concurso.copias;

import ec.edu.uteq.sgac.comun.copias.CopiasDeAcceso;
import ec.edu.uteq.sgac.comun.eventos.BandejaEntrada;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;

/** Mantiene las copias de cuentas y catálogos con los eventos de Acceso (ADR-005). */
@Component
@Import(CopiasDeAcceso.Configuracion.class)
class EventosDeAcceso {
  private static final String CONSUMIDOR = "concurso.copias";

  private final BandejaEntrada bandeja;
  private final CopiasDeAcceso copias;

  EventosDeAcceso(BandejaEntrada bandeja, CopiasDeAcceso copias) {
    this.bandeja = bandeja;
    this.copias = copias;
  }

  @RabbitListener(queues = Topologia.COLA_CONCURSO)
  void recibir(Message mensaje) {
    bandeja.recibir(CONSUMIDOR, mensaje.getBody(), e -> {
      if (!copias.aplicar(e)) throw new IllegalArgumentException("Tipo de evento no esperado: " + e.tipo());
    });
  }
}
