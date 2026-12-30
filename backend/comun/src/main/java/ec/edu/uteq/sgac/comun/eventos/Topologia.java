package ec.edu.uteq.sgac.comun.eventos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;

/**
 * Colas de eventos del sistema. Las declara cualquier servicio al arrancar, no solo quien consume:
 * así un evento publicado antes del primer arranque de un consumidor lo espera en su cola.
 */
public final class Topologia {
  public static final String INTERCAMBIO = "sgac.eventos";
  public static final String DESCARTES = ".descartes";
  public static final String COLA_AVISOS = "sgac.avisos";
  public static final String COLA_CONCURSO = "sgac.concurso";
  public static final String COLA_AYUDANTIAS = "sgac.ayudantias";
  /** Trabajo de Concurso en segundo plano, que se reparten sus instancias (RNF-022). */
  public static final String COLA_DOCUMENTOS = "sgac.concurso.documentos";

  public static final String CUENTA_ACTUALIZADA = "cuenta.actualizada";
  public static final String CATALOGO_ACTUALIZADO = "catalogo.actualizado";
  /** Una asignatura cambió de carrera cuando ya tenía ofertas (B1, diseño de datos, sección 5). */
  public static final String OFERTA_CARRERA_ANTERIOR = "oferta.carrera-anterior";
  /** El coordinador observó uno o varios documentos de una postulación (RF-018). */
  public static final String DOCUMENTO_OBSERVADO = "documento.observado";
  public static final String ALERTA_OPERACION = "alerta.operacion";
  public static final String CONVOCATORIA_MODIFICADA = "convocatoria.modificada";
  public static final String POSTULACION_ESTADO_CAMBIADO = "postulacion.estado-cambiado";
  /** La comisión citó a un postulante o cambió su citación (RF-022). */
  public static final String OPOSICION_CITADA = "oposicion.citada";

  /** Orden de mérito y condiciones con que se designa a los ganadores (RF-026). */
  public static final String RESULTADOS_PUBLICADOS = "resultados.publicados";

  /** La comisión corrigió una calificación después de publicar (RF-061). */
  public static final String RESULTADOS_CORREGIDOS = "resultados.corregidos";

  /** El docente aprobó u observó un informe de labores (RF-033). */
  public static final String INFORME_REVISADO = "informe.revisado";

  /** Cambió una plantilla de documento, que se administra en Concurso (RNF-027). */
  public static final String PLANTILLA_ACTUALIZADA = "plantilla.actualizada";

  /** El docente registró un incumplimiento de su ayudante (RF-034). */
  public static final String INCUMPLIMIENTO_REGISTRADO = "incumplimiento.registrado";

  /** Una ayudantía terminó antes de tiempo. Si fue por pérdida, el estudiante no puede volver a postular (RN-05). */
  public static final String AYUDANTIA_TERMINADA = "ayudantia.terminada";

  public static final String ACTA_PEDIDA = "acta.pedida";

  /** Cola de cada consumidor y tipos de evento que recibe. */
  private static final Map<String, List<String>> SUSCRIPCIONES = Map.of(
      COLA_AVISOS, List.of(CUENTA_ACTUALIZADA, OFERTA_CARRERA_ANTERIOR, DOCUMENTO_OBSERVADO, POSTULACION_ESTADO_CAMBIADO, OPOSICION_CITADA, CONVOCATORIA_MODIFICADA,
          RESULTADOS_PUBLICADOS, RESULTADOS_CORREGIDOS, INFORME_REVISADO, INCUMPLIMIENTO_REGISTRADO, AYUDANTIA_TERMINADA, ALERTA_OPERACION),
      COLA_CONCURSO, List.of(CUENTA_ACTUALIZADA, CATALOGO_ACTUALIZADO, AYUDANTIA_TERMINADA),
      COLA_AYUDANTIAS, List.of(CUENTA_ACTUALIZADA, CATALOGO_ACTUALIZADO, RESULTADOS_PUBLICADOS, RESULTADOS_CORREGIDOS, PLANTILLA_ACTUALIZADA),
      COLA_DOCUMENTOS, List.of(ACTA_PEDIDA));

  private Topologia() {}

  static Declarables declarar() {
    TopicExchange intercambio = new TopicExchange(INTERCAMBIO, true, false);
    List<Declarable> todo = new ArrayList<>(List.of(intercambio));
    SUSCRIPCIONES.forEach((nombre, tipos) -> {
      // Un mensaje que falla en todos sus intentos pasa a la cola de descartes y no detiene a los siguientes
      var cola = QueueBuilder.durable(nombre).deadLetterExchange("").deadLetterRoutingKey(nombre + DESCARTES).build();
      todo.add(cola);
      todo.add(QueueBuilder.durable(nombre + DESCARTES).build());
      tipos.forEach(t -> todo.add(BindingBuilder.bind(cola).to(intercambio).with(t)));
    });
    return new Declarables(todo);
  }
}
