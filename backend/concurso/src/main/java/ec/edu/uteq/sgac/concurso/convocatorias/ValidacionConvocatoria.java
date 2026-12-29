package ec.edu.uteq.sgac.concurso.convocatorias;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.concurso.normativa.DiasLaborables;
import ec.edu.uteq.sgac.concurso.normativa.Versiones.Modalidad;
import ec.edu.uteq.sgac.concurso.normativa.Versiones.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Comprueba una convocatoria. En un borrador solo exige lo que hace falta para guardarlo; al publicar exige que esté completa e
 * informa a la vez todo lo que falta (RF-008 a RF-010). Los requisitos y documentos no pueden faltar: los trae la versión
 * normativa, que no se activa sin ellos (RN-26).
 */
@Component
public class ValidacionConvocatoria {
  private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
  private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final JdbcClient jdbc;
  private final DiasLaborables dias;

  ValidacionConvocatoria(JdbcClient jdbc, DiasLaborables dias) {
    this.jdbc = jdbc;
    this.dias = dias;
  }

  /** Debe llamarse dentro de la transacción que guarda: bloquea las asignaturas para que su carrera no cambie mientras tanto. */
  void comprobar(EdicionConvocatoria d, int idCarrera, Version version, boolean alPublicar, boolean tieneBases) {
    var e = new Errores()
        .si(d.tipo() == null, "tipo", "Elige el tipo.")
        .si(!periodoDisponible(d.idPeriodo()), "idPeriodo", "Elige un período que no haya terminado.")
        .si(alPublicar && d.ofertas().isEmpty(), "ofertas", "Agrega al menos una asignatura.");
    ofertas(e, d, idCarrera, version, alPublicar);
    fechas(e, d, alPublicar);
    if (alPublicar) plazo(e, d.inscripcionDesde(), d.inscripcionHasta(), version.diasInscripcion());
    calendario(e, d.calendario());
    e.si(alPublicar && !tieneBases, "bases", "Adjunta las bases del concurso.");
    e.lanzar();
  }

  private void ofertas(Errores e, EdicionConvocatoria d, int idCarrera, Version version, boolean alPublicar) {
    List<Integer> pedidas = d.ofertas().stream().map(EdicionConvocatoria.Oferta::idAsignatura).filter(Objects::nonNull).distinct().toList();
    Set<Integer> admitidas = pedidas.isEmpty() ? Set.of() : new HashSet<>(jdbc.sql("""
        SELECT id_asignatura FROM academico.asignatura WHERE id_asignatura IN (:ids) AND id_carrera = :carrera AND activo
         ORDER BY id_asignatura FOR SHARE""").param("ids", pedidas).param("carrera", idCarrera).query(Integer.class).list());
    Set<Integer> conDocente = pedidas.isEmpty() || d.idPeriodo() == null ? Set.of() : new HashSet<>(jdbc.sql("""
        SELECT r.id_asignatura FROM academico.responsable_asignatura r JOIN academico.docente d USING (id_docente)
         WHERE r.id_asignatura IN (:ids) AND r.id_periodo = :periodo AND d.activo""").param("ids", pedidas).param("periodo", d.idPeriodo()).query(Integer.class).list());
    Set<Integer> vistas = new HashSet<>();
    for (int i = 0; i < d.ofertas().size(); i++) {
      var o = d.ofertas().get(i);
      String fila = "ofertas[" + i + "].";
      e.si(o.idAsignatura() == null, fila + "idAsignatura", "Elige la asignatura.")
          .si(o.cupos() == null || o.cupos() < 1 || o.cupos() > Short.MAX_VALUE, fila + "cupos", "Indica al menos un cupo.");
      if (o.idAsignatura() != null) {
        e.si(!admitidas.contains(o.idAsignatura()), fila + "idAsignatura", "La asignatura ya no está activa en tu carrera. Quítala o elige otra.")
            .si(!vistas.add(o.idAsignatura()), fila + "idAsignatura", "La asignatura está repetida.")
            .si(alPublicar && d.idPeriodo() != null && !conDocente.contains(o.idAsignatura()), fila + "idAsignatura",
                "No tiene docente responsable en el período. Solicita al administrador que lo asigne.");
      }
      Modalidad m = version.modalidades().stream().filter(x -> Objects.equals(x.id(), o.idModalidad())).findFirst().orElse(null);
      e.si(m == null, fila + "idModalidad", "Elige la modalidad.");
      if (m != null) e.si(!horasValidas(o.horasSemanales(), m), fila + "horasSemanales", "Indica entre %s y %s horas.".formatted(texto(m.horasMin()), texto(m.horasMax())));
    }
  }

  /** Se registra como máximo un decimal, que es lo que admite el modelo. */
  private static boolean horasValidas(BigDecimal horas, Modalidad m) {
    return horas != null && horas.signum() > 0 && horas.compareTo(m.horasMin()) >= 0 && horas.compareTo(m.horasMax()) <= 0 && horas.stripTrailingZeros().scale() <= 1;
  }

  private static String texto(BigDecimal n) {
    return n.stripTrailingZeros().toPlainString().replace('.', ',');
  }

  private static void fechas(Errores e, EdicionConvocatoria d, boolean alPublicar) {
    LocalDate desde = d.inscripcionDesde();
    LocalDate hasta = d.inscripcionHasta();
    LocalDate oposicion = d.oposicionPrevista();
    e.si(alPublicar && desde == null, "inscripcionDesde", "Indica el inicio de la inscripción.")
        .si(alPublicar && hasta == null, "inscripcionHasta", "Indica el fin de la inscripción.")
        .si(alPublicar && oposicion == null, "oposicionPrevista", "Indica la fecha prevista de la oposición.")
        .si(desde != null && hasta != null && hasta.isBefore(desde), "inscripcionHasta", "El fin no puede ser anterior al inicio.")
        .si(oposicion != null && hasta != null && !oposicion.isAfter(hasta), "oposicionPrevista", "La oposición debe ser posterior al fin de la inscripción.");
  }

  /** La inscripción empieza al publicar o después y dura los días laborables que fija el reglamento (RN-01). */
  private void plazo(Errores e, LocalDate desde, LocalDate hasta, int duracion) {
    if (desde == null) return;
    e.si(desde.isBefore(LocalDate.now(ZONA)), "inscripcionDesde", "La inscripción no puede empezar antes de publicar la convocatoria.");
    if (hasta == null || hasta.isBefore(desde) || dias.entre(desde, hasta) == duracion) return;
    e.si(true, "inscripcionHasta", "La inscripción debe durar %d días laborables: con este inicio termina el %s.".formatted(duracion, FECHA.format(dias.cierre(desde, duracion).hasta())));
  }

  public static void calendario(Errores e, List<EdicionConvocatoria.Actividad> calendario) {
    Set<String> vistas = new HashSet<>();
    for (int i = 0; i < calendario.size(); i++) {
      var a = calendario.get(i);
      String fila = "calendario[" + i + "].";
      e.texto(a.nombre(), 120, fila + "nombre", "Escribe la actividad.")
          .si(a.fecha() == null, fila + "fecha", "Indica la fecha.")
          .si(a.nombre() != null && !vistas.add(a.fecha() + " " + a.nombre().strip()), fila + "nombre", "La actividad está repetida.");
    }
  }

  private boolean periodoDisponible(Integer id) {
    return id != null && jdbc.sql("SELECT EXISTS (SELECT 1 FROM academico.periodo_academico WHERE id_periodo = :id AND fecha_fin >= soporte.fn_fecha_local())")
        .param("id", id).query(Boolean.class).single();
  }
}
