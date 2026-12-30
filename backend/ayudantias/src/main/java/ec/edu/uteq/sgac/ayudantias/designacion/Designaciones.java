package ec.edu.uteq.sgac.ayudantias.designacion;

import ec.edu.uteq.sgac.ayudantias.designacion.ConsultaAyudantias.Modalidad;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Designación del ganador de un cupo y cambio de su docente responsable (CU-31 a CU-33; RF-027, RF-036, RF-062). Trabaja con las copias: no necesita a Concurso. */
@Service
public class Designaciones {
  private static final int MOTIVO_MAXIMO = 300;
  private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  /** @param idReemplazaA ayudantía cuyo cupo ocupa; nulo si es un ganador */
  @Schema(name = "Designacion")
  public record Designacion(int idPostulacion, Integer idModalidad, BigDecimal horasSemanales, Integer idDocente, LocalDate fechaInicio, @Schema(nullable = true) Integer idReemplazaA) {}

  /** @param desde primer día del nuevo responsable */
  @Schema(name = "CambioDeDocente")
  public record CambioDeDocente(Integer idDocente, LocalDate desde, String motivo) {}

  private final JdbcClient jdbc;
  private final ConsultaAyudantias consulta;

  Designaciones(JdbcClient jdbc, ConsultaAyudantias consulta) {
    this.jdbc = jdbc;
    this.consulta = consulta;
  }

  @Transactional
  public int designar(Designacion d) {
    // Ordena dos designaciones de la misma asignatura y las correcciones de resultados que llegan de Concurso
    jdbc.sql("SELECT 1 FROM seleccion.oferta WHERE id_oferta = (SELECT id_oferta FROM seleccion.postulacion WHERE id_postulacion = :id) FOR NO KEY UPDATE")
        .param("id", d.idPostulacion()).query(Integer.class).optional();
    // Y las de una misma persona en dos asignaturas
    jdbc.sql("SELECT 1 FROM academico.estudiante WHERE id_estudiante = (SELECT id_estudiante FROM seleccion.postulacion WHERE id_postulacion = :id) FOR UPDATE")
        .param("id", d.idPostulacion()).query(Integer.class).optional();
    var p = d.idReemplazaA() == null ? consulta.propuesta(d.idPostulacion()) : consulta.propuestaDeReemplazo(d.idReemplazaA(), d.idPostulacion());
    Optional<Modalidad> modalidad = p.modalidades().stream().filter(m -> d.idModalidad() != null && m.id() == d.idModalidad()).findFirst();
    BigDecimal horas = d.horasSemanales();
    var errores = new Errores().si(modalidad.isEmpty(), "idModalidad", "Elige una modalidad.")
        .si(horas == null, "horasSemanales", "Escribe las horas semanales.")
        .si(horas != null && horas.stripTrailingZeros().scale() > 1, "horasSemanales", "Usa como máximo un decimal.")
        .si(d.idDocente() == null || p.docentes().stream().noneMatch(x -> x.id() == d.idDocente()), "idDocente", "Elige a un docente activo de la facultad.")
        .si(d.fechaInicio() == null, "fechaInicio", "Indica la fecha de inicio.")
        .si(d.fechaInicio() != null && (d.fechaInicio().isBefore(p.periodoDesde()) || d.fechaInicio().isAfter(p.periodoHasta())), "fechaInicio",
            "Debe estar entre el " + FECHA.format(p.periodoDesde()) + " y el " + FECHA.format(p.periodoHasta()) + ".");
    modalidad.ifPresent(m -> errores.si(horas != null && (horas.compareTo(m.horasMin()) < 0 || horas.compareTo(m.horasMax()) > 0), "horasSemanales",
        "Para " + m.nombre().toLowerCase() + " deben ser entre " + numero(m.horasMin()) + " y " + numero(m.horasMax()) + "."));
    errores.lanzar();
    if (p.impedimento() != null) throw ReglaException.conflicto(p.impedimento());

    int id = jdbc.sql("""
        INSERT INTO ayudantia.ayudantia (id_postulacion, id_modalidad, horas_semanales, fecha_inicio, id_reemplaza_a, id_designada_por)
        VALUES (:postulacion, :modalidad, :horas, :inicio, :reemplaza, :quien) RETURNING id_ayudantia""")
        .param("postulacion", d.idPostulacion()).param("modalidad", d.idModalidad()).param("horas", horas).param("inicio", d.fechaInicio()).param("reemplaza", d.idReemplazaA()).param("quien", UsuarioActual.obligatorio().id())
        .query(Integer.class).single();
    asignar(id, d.idDocente(), d.fechaInicio());
    return id;
  }

  /** Las revisiones ya hechas conservan a su autor; lo pendiente lo atiende el nuevo responsable desde la fecha indicada. */
  @Transactional
  public void cambiarDocente(int id, CambioDeDocente d) {
    // Ordena dos cambios a la vez. Después se lee quién es el responsable
    jdbc.sql("SELECT 1 FROM ayudantia.ayudantia WHERE id_ayudantia = :id FOR NO KEY UPDATE").param("id", id).query(Integer.class).optional();
    var cambio = consulta.obtener(id).cambio();
    if (cambio == null) throw ReglaException.conflicto("Ya no se puede cambiar al docente: la ayudantía terminó o terminó su período.");
    new Errores().si(d.idDocente() == null || cambio.docentes().stream().noneMatch(x -> x.id() == d.idDocente()), "idDocente", "Elige a otro docente activo de la facultad.")
        .si(d.desde() == null, "desde", "Indica desde cuándo.")
        .si(d.desde() != null && (d.desde().isBefore(cambio.desde()) || d.desde().isAfter(cambio.hasta())), "desde", "Debe estar entre el " + FECHA.format(cambio.desde()) + " y el " + FECHA.format(cambio.hasta()) + ".")
        .texto(d.motivo(), MOTIVO_MAXIMO, "motivo", "Escribe el motivo del cambio.").lanzar();
    jdbc.sql("UPDATE ayudantia.asignacion_docente SET hasta = :desde, motivo_cambio = :motivo WHERE id_ayudantia = :id AND hasta IS NULL")
        .param("desde", d.desde()).param("motivo", d.motivo().strip()).param("id", id).update();
    asignar(id, d.idDocente(), d.desde());
  }

  private void asignar(int idAyudantia, int idDocente, LocalDate desde) {
    jdbc.sql("INSERT INTO ayudantia.asignacion_docente (id_ayudantia, id_docente, desde) VALUES (:id, :docente, :desde)")
        .param("id", idAyudantia).param("docente", idDocente).param("desde", desde).update();
  }

  private static String numero(BigDecimal n) {
    return n.stripTrailingZeros().toPlainString().replace('.', ',');
  }
}
