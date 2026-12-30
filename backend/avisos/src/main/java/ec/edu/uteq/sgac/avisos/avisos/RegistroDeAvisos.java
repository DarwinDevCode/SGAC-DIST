package ec.edu.uteq.sgac.avisos.avisos;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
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

  /** Solo lo que muestra el aviso: el resto del evento es para Ayudantías. */
  public record Resultados(String convocatoria, List<Oferta> ofertas) {
    public record Oferta(String asignatura, List<Puesto> postulaciones) {}

    public record Puesto(int id, int idEstudiante, String estado, BigDecimal puntajeTotal, int posicion) {}
  }

  /** @param afectadas las postulaciones cuyo resultado cambió */
  public record ResultadosCorregidos(String convocatoria, List<Resultados.Oferta> ofertas, List<Integer> afectadas) {}

  public record InformeRevisado(int idInforme, int idAyudantia, String asignatura, LocalDate desde, LocalDate hasta, String decision, List<Integer> destinatarios) {}

  /** @param total incumplimientos registrados hasta ahora; umbral, los que se toleran */
  public record Incumplimiento(int idAyudantia, String estudiante, String asignatura, LocalDate fecha, int total, int umbral, List<Integer> coordinadores, List<Integer> decanos) {}

  public record AyudantiaTerminada(int idAyudantia, String estado, String causal, LocalDate fecha, String asignatura, List<Integer> destinatarios) {}

  public record Alerta(String titulo, String mensaje, List<Integer> destinatarios) {}

  private static final String POSTULACION = "/estudiante/postulaciones/";
  private static final DateTimeFormatter MOMENTO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm").withZone(ZoneId.of("America/Guayaquil"));

  private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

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

  /** Cada postulante recibe solo su resultado. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void resultados(UUID evento, Resultados d) {
    for (var oferta : d.ofertas()) {
      for (var p : oferta.postulaciones()) {
        String titulo = switch (p.estado()) {
          case "GANADORA" -> "Ganaste el concurso de " + oferta.asignatura();
          case "NO_GANADORA" -> "Se publicó tu resultado en " + oferta.asignatura();
          case "DESIERTA" -> "El concurso de " + oferta.asignatura() + " quedó desierto";
          default -> throw new IllegalArgumentException("Resultado sin aviso: " + p.estado());
        };
        String detalle = switch (p.estado()) {
          case "GANADORA" -> "";
          case "NO_GANADORA" -> " No obtuviste un cupo.";
          default -> " No alcanzaste el puntaje mínimo.";
        };
        registrar(evento, List.of(p.idEstudiante()), titulo, "%s. Puesto %d con %s puntos.%s".formatted(d.convocatoria(), p.posicion(), puntos(p.puntajeTotal()), detalle), POSTULACION + p.id());
      }
    }
  }

  /** Solo a quienes les cambió el resultado. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void resultadosCorregidos(UUID evento, ResultadosCorregidos d) {
    for (var oferta : d.ofertas()) {
      for (var p : oferta.postulaciones()) {
        if (!d.afectadas().contains(p.id())) continue;
        String situacion = switch (p.estado()) {
          case "GANADORA" -> "Ganaste el concurso.";
          case "NO_GANADORA" -> "No obtuviste un cupo.";
          case "DESIERTA" -> "No alcanzaste el puntaje mínimo.";
          default -> throw new IllegalArgumentException("Resultado sin aviso: " + p.estado());
        };
        registrar(evento, List.of(p.idEstudiante()), "Se corrigió tu resultado en " + oferta.asignatura(),
            "%s. Ahora tienes el puesto %d con %s puntos. %s".formatted(d.convocatoria(), p.posicion(), puntos(p.puntajeTotal()), situacion), POSTULACION + p.id());
      }
    }
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void informeRevisado(UUID evento, InformeRevisado d) {
    boolean aprobado = switch (d.decision()) {
      case "APROBADO" -> true;
      case "OBSERVADO" -> false;
      default -> throw new IllegalArgumentException("Decisión sin aviso: " + d.decision());
    };
    registrar(evento, d.destinatarios(), aprobado ? "Tu informe de labores fue aprobado" : "Tu informe de labores tiene una observación", "%s, del %s al %s.%s"
        .formatted(d.asignatura(), FECHA.format(d.desde()), FECHA.format(d.hasta()), aprobado ? "" : " Corrígelo y envíalo otra vez."),
        "/estudiante/ayudantias/" + d.idAyudantia() + "/informes/" + d.idInforme());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void incumplimiento(UUID evento, Incumplimiento d) {
    String mensaje = "%s, el %s. %s%s".formatted(d.asignatura(), FECHA.format(d.fecha()), d.total() == 1 ? "Es el primero." : "Tiene " + d.total() + " registrados.",
        d.total() > d.umbral() ? " Supera los " + d.umbral() + " que tolera el reglamento: es causal de pérdida." : "");
    String titulo = "Incumplimiento de " + d.estudiante();
    // Quien es coordinador y Decano recibe uno solo
    registrar(evento, d.coordinadores(), titulo, mensaje, "/coordinador/ayudantias/" + d.idAyudantia() + "?ver=cierre");
    registrar(evento, d.decanos(), titulo, mensaje, "/decano/ayudantias/" + d.idAyudantia() + "?ver=cierre");
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void ayudantiaTerminada(UUID evento, AyudantiaTerminada d) {
    boolean perdida = d.estado().equals("TERMINADA_PERDIDA");
    registrar(evento, d.destinatarios(), "Tu ayudantía de " + d.asignatura() + " terminó", "%s, el %s.%s".formatted(d.causal(), FECHA.format(d.fecha()),
        perdida ? " Por ser una pérdida, no puedes postular mientras dure la inhabilitación." : " Conservas las horas validadas."), "/estudiante/ayudantias/" + d.idAyudantia() + "?ver=cierre");
  }

  private static String puntos(BigDecimal n) {
    return n.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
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
          INSERT INTO soporte.aviso (id_evento, id_usuario, titulo, mensaje, enlace) VALUES (:evento, :usuario, left(:titulo, 150), left(:mensaje, 500), :enlace)
          ON CONFLICT (id_evento, id_usuario) DO NOTHING""")
          .param("evento", evento).param("usuario", destinatario).param("titulo", titulo).param("mensaje", mensaje).param("enlace", enlace).update();
    }
  }
}
