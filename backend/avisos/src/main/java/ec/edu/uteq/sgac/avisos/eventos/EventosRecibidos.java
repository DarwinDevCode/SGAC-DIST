package ec.edu.uteq.sgac.avisos.eventos;

import ec.edu.uteq.sgac.avisos.avisos.RegistroDeAvisos;
import ec.edu.uteq.sgac.avisos.cuentas.CopiaDeCuentas;
import ec.edu.uteq.sgac.comun.eventos.BandejaEntrada;
import ec.edu.uteq.sgac.comun.eventos.SobreEvento;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Atiende la cola del servicio y entrega cada evento a quien lo trata. */
@Component
class EventosRecibidos {
  private static final String CONSUMIDOR = "avisos";

  private final BandejaEntrada bandeja;
  private final CopiaDeCuentas cuentas;
  private final RegistroDeAvisos avisos;
  private final JsonMapper json;

  EventosRecibidos(BandejaEntrada bandeja, CopiaDeCuentas cuentas, RegistroDeAvisos avisos, JsonMapper json) {
    this.bandeja = bandeja;
    this.cuentas = cuentas;
    this.avisos = avisos;
    this.json = json;
  }

  @RabbitListener(queues = Topologia.COLA_AVISOS)
  void recibir(Message mensaje) {
    bandeja.recibir(CONSUMIDOR, mensaje.getBody(), this::aplicar);
  }

  private void aplicar(SobreEvento e) {
    switch (e.tipo()) {
      case Topologia.CUENTA_ACTUALIZADA -> cuentas.aplicar(json.treeToValue(e.datos(), CopiaDeCuentas.Cuenta.class), e.secuencia());
      case Topologia.OFERTA_CARRERA_ANTERIOR -> avisos.carreraAnterior(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.CarreraAnterior.class));
      case Topologia.DOCUMENTO_OBSERVADO -> avisos.documentoObservado(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.DocumentoObservado.class));
      case Topologia.POSTULACION_ESTADO_CAMBIADO -> avisos.estadoCambiado(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.EstadoCambiado.class));
      case Topologia.OPOSICION_CITADA -> avisos.citacion(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.Citacion.class));
      case Topologia.CONVOCATORIA_MODIFICADA -> avisos.convocatoriaModificada(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.ConvocatoriaModificada.class));
      case Topologia.RESULTADOS_PUBLICADOS -> avisos.resultados(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.Resultados.class));
      case Topologia.RESULTADOS_CORREGIDOS -> avisos.resultadosCorregidos(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.ResultadosCorregidos.class));
      case Topologia.INFORME_REVISADO -> avisos.informeRevisado(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.InformeRevisado.class));
      case Topologia.INCUMPLIMIENTO_REGISTRADO -> avisos.incumplimiento(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.Incumplimiento.class));
      case Topologia.AYUDANTIA_TERMINADA -> avisos.ayudantiaTerminada(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.AyudantiaTerminada.class));
      case Topologia.ALERTA_OPERACION -> avisos.alerta(e.idEvento(), json.treeToValue(e.datos(), RegistroDeAvisos.Alerta.class));
      default -> throw new IllegalArgumentException("Tipo de evento no esperado: " + e.tipo());
    }
  }
}
