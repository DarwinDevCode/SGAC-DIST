package ec.edu.uteq.sgac.concurso.copias;

import ec.edu.uteq.sgac.comun.copias.CopiasDeAcceso;
import ec.edu.uteq.sgac.comun.eventos.BandejaEntrada;
import ec.edu.uteq.sgac.comun.eventos.SobreEvento;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Mantiene las copias de Acceso y de Ayudantías con sus eventos (ADR-005). */
@Component
@Import(CopiasDeAcceso.Configuracion.class)
class EventosRecibidos {
  private static final String CONSUMIDOR = "concurso.copias";

  private final BandejaEntrada bandeja;
  private final CopiasDeAcceso copias;
  private final CopiaDeTerminaciones terminaciones;
  private final JsonMapper json;

  EventosRecibidos(BandejaEntrada bandeja, CopiasDeAcceso copias, CopiaDeTerminaciones terminaciones, JsonMapper json) {
    this.bandeja = bandeja;
    this.copias = copias;
    this.terminaciones = terminaciones;
    this.json = json;
  }

  @RabbitListener(queues = Topologia.COLA_CONCURSO)
  void recibir(Message mensaje) {
    bandeja.recibir(CONSUMIDOR, mensaje.getBody(), this::aplicar);
  }

  private void aplicar(SobreEvento e) {
    if (copias.aplicar(e)) return;
    if (!e.tipo().equals(Topologia.AYUDANTIA_TERMINADA)) throw new IllegalArgumentException("Tipo de evento no esperado: " + e.tipo());
    terminaciones.aplicar(json.treeToValue(e.datos(), CopiaDeTerminaciones.Terminada.class), e.secuencia());
  }
}
