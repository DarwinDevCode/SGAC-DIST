package ec.edu.uteq.sgac.concurso.copias;

import ec.edu.uteq.sgac.comun.eventos.BandejaEntrada;
import ec.edu.uteq.sgac.comun.eventos.SobreEvento;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Mantiene las copias de cuentas y catálogos con los eventos de Acceso (ADR-005). */
@Component
class EventosDeAcceso {
  private static final String CONSUMIDOR = "concurso.copias";

  private final BandejaEntrada bandeja;
  private final CopiaDeCuentas cuentas;
  private final CopiaDeCatalogos catalogos;
  private final JsonMapper json;

  EventosDeAcceso(BandejaEntrada bandeja, CopiaDeCuentas cuentas, CopiaDeCatalogos catalogos, JsonMapper json) {
    this.bandeja = bandeja;
    this.cuentas = cuentas;
    this.catalogos = catalogos;
    this.json = json;
  }

  @RabbitListener(queues = Topologia.COLA_CONCURSO)
  void recibir(Message mensaje) {
    bandeja.recibir(CONSUMIDOR, mensaje.getBody(), this::aplicar);
  }

  private void aplicar(SobreEvento e) {
    switch (e.tipo()) {
      case Topologia.CUENTA_ACTUALIZADA -> cuentas.aplicar(json.treeToValue(e.datos(), CopiaDeCuentas.Cuenta.class), e.secuencia());
      case Topologia.CATALOGO_ACTUALIZADO -> catalogos.aplicar(json.treeToValue(e.datos(), CopiaDeCatalogos.Cambio.class), e.secuencia());
      default -> throw new IllegalArgumentException("Tipo de evento no esperado: " + e.tipo());
    }
  }
}
