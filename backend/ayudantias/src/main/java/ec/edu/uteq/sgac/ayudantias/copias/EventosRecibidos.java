package ec.edu.uteq.sgac.ayudantias.copias;

import ec.edu.uteq.sgac.comun.copias.CopiasDeAcceso;
import ec.edu.uteq.sgac.comun.eventos.BandejaEntrada;
import ec.edu.uteq.sgac.comun.eventos.SobreEvento;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Mantiene las copias de Acceso y de Concurso con sus eventos (ADR-005). */
@Component
@Import(CopiasDeAcceso.Configuracion.class)
class EventosRecibidos {
  private static final String CONSUMIDOR = "ayudantias.copias";

  private final BandejaEntrada bandeja;
  private final CopiasDeAcceso copias;
  private final CopiaDeResultados resultados;
  private final CopiaDePlantillas plantillas;
  private final JsonMapper json;

  EventosRecibidos(BandejaEntrada bandeja, CopiasDeAcceso copias, CopiaDeResultados resultados, CopiaDePlantillas plantillas, JsonMapper json) {
    this.bandeja = bandeja;
    this.copias = copias;
    this.resultados = resultados;
    this.plantillas = plantillas;
    this.json = json;
  }

  @RabbitListener(queues = Topologia.COLA_AYUDANTIAS)
  void recibir(Message mensaje) {
    bandeja.recibir(CONSUMIDOR, mensaje.getBody(), this::aplicar);
  }

  private void aplicar(SobreEvento e) {
    if (copias.aplicar(e)) return;
    switch (e.tipo()) {
      // Una corrección trae el concurso completo, igual que la publicación
      case Topologia.RESULTADOS_PUBLICADOS, Topologia.RESULTADOS_CORREGIDOS -> resultados.aplicar(json.treeToValue(e.datos(), CopiaDeResultados.Resultados.class), e.secuencia());
      case Topologia.PLANTILLA_ACTUALIZADA -> plantillas.aplicar(json.treeToValue(e.datos(), CopiaDePlantillas.Actualizada.class), e.secuencia());
      default -> throw new IllegalArgumentException("Tipo de evento no esperado: " + e.tipo());
    }
  }
}
