package ec.edu.uteq.sgac.avisos.avisos;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Convierte los eventos en avisos para cada destinatario. */
@Repository
public class RegistroDeAvisos {

  public record CarreraAnterior(String asignatura, String convocatoria, String carreraAnterior, List<Integer> destinatarios) {}

  public record DocumentoObservado(int idPostulacion, String asignatura, String convocatoria, List<String> documentos, List<Integer> destinatarios) {}

  public record EstadoCambiado(int idPostulacion, String asignatura, String convocatoria, String estado, List<Integer> destinatarios) {}

  public record Citacion(int idPostulacion, String asignatura, String convocatoria, OffsetDateTime fechaHora, String lugar, String tema, List<Integer> destinatarios) {}

  /** @param detalle los valores nuevos o, en un retiro, las asignaturas */
  public record ConvocatoriaModificada(int idConvocatoria, String convocatoria, String tipo, String detalle, List<Integer> destinatarios) {}

  public record Alerta(String titulo, String mensaje, List<Integer> destinatarios) {}

  private static final String POSTULACION = "/estudiante/postulaciones/";
  private static final DateTimeFormatter MOMENTO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm").withZone(ZoneId.of("America/Guayaquil"));

  private final JdbcClient jdbc;

  RegistroDeAvisos(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void carreraAnterior(UUID evento, CarreraAnterior d) {
    registrar(evento, d.destinatarios(), "Una asignatura ofertada cambió de carrera", """
        La asignatura %s cambió de carrera, pero su oferta en la convocatoria %s quedó con la carrera anterior (%s). \
        Revisa la oferta con el coordinador.""".formatted(d.asignatura(), d.convocatoria(), d.carreraAnterior()), null);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void documentoObservado(UUID evento, DocumentoObservado d) {
    boolean uno = d.documentos().size() == 1;
    registrar(evento, d.destinatarios(), uno ? "Un documento de tu postulación tiene una observación" : "Varios documentos de tu postulación tienen observaciones", """
        Revisa %s en tu postulación a %s (%s). Puedes reemplazar lo observado mientras la inscripción siga abierta."""
        .formatted(String.join(", ", d.documentos()), d.asignatura(), d.convocatoria()), POSTULACION + d.idPostulacion());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void estadoCambiado(UUID evento, EstadoCambiado d) {
    String titulo = switch (d.estado()) {
      case "ADMITIDA" -> "Tu postulación fue admitida";
      case "NO_ADMITIDA" -> "Tu postulación no fue admitida";
      case "DESISTIDA" -> "Desististe de tu postulación";
      case "NO_SE_PRESENTO" -> "Se registró que no te presentaste a la oposición";
      default -> throw new IllegalArgumentException("Estado sin aviso: " + d.estado());
    };
    String detalle = d.estado().equals("NO_ADMITIDA") ? " Abre la postulación para ver el motivo." : "";
    registrar(evento, d.destinatarios(), titulo, "%s, %s.%s".formatted(d.asignatura(), d.convocatoria(), detalle), POSTULACION + d.idPostulacion());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void citacion(UUID evento, Citacion d) {
    registrar(evento, d.destinatarios(), "Tienes fecha para la oposición", "%s: %s, %s. Tema: %s".formatted(d.asignatura(), MOMENTO.format(d.fechaHora()), d.lugar(), d.tema()),
        POSTULACION + d.idPostulacion());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void convocatoriaModificada(UUID evento, ConvocatoriaModificada d) {
    String enlace = "/estudiante/convocatorias/" + d.idConvocatoria();
    switch (d.tipo()) {
      case "PRORROGA" -> registrar(evento, d.destinatarios(), "Se prorrogó la inscripción", "%s. %s.".formatted(d.convocatoria(), d.detalle()), enlace);
      case "CORRECCION" -> registrar(evento, d.destinatarios(), "Cambió una convocatoria", "%s. %s.".formatted(d.convocatoria(), d.detalle()), enlace);
      case "RETIRO" -> registrar(evento, d.destinatarios(), "Se retiró una asignatura", "%s, %s. Tu postulación quedó anulada.".formatted(d.detalle(), d.convocatoria()), enlace);
      case "ANULACION" -> registrar(evento, d.destinatarios(), "Se anuló una convocatoria", "%s. Tu postulación quedó anulada.".formatted(d.convocatoria()), enlace);
      default -> throw new IllegalArgumentException("Modificación sin aviso: " + d.tipo());
    }
  }

  /** No lleva enlace: se atiende en el servidor. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void alerta(UUID evento, Alerta d) {
    registrar(evento, d.destinatarios(), d.titulo(), d.mensaje(), null);
  }

  /** Un mismo evento deja como máximo un aviso a cada persona. */
  private void registrar(UUID evento, List<Integer> destinatarios, String titulo, String mensaje, String enlace) {
    for (int destinatario : destinatarios) {
      jdbc.sql("""
          INSERT INTO soporte.aviso (id_evento, id_usuario, titulo, mensaje, enlace) VALUES (:evento, :usuario, :titulo, left(:mensaje, 500), :enlace)
          ON CONFLICT (id_evento, id_usuario) DO NOTHING""")
          .param("evento", evento).param("usuario", destinatario).param("titulo", titulo).param("mensaje", mensaje).param("enlace", enlace).update();
    }
  }
}
