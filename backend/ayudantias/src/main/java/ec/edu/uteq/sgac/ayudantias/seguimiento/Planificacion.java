package ec.edu.uteq.sgac.ayudantias.seguimiento;

import com.fasterxml.jackson.annotation.JsonFormat;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Planificación semanal del ayudante (CU-34; RF-028, RN-14). La semana se guarda completa. */
@Service
public class Planificacion {
  private static final int ACTIVIDAD_MAXIMO = 300;
  private static final int LUGAR_MAXIMO = 150;
  /** Una por cada media hora de una semana de trabajo es más de lo que alguien planifica. */
  private static final int SESIONES_MAXIMO = 80;

  /** @param registrada ya tiene una actividad registrada y no cambia */
  @Schema(name = "SesionPlanificada")
  public record Sesion(int id, LocalDate fecha, @Schema(type = "string", example = "08:00") @JsonFormat(pattern = "HH:mm") LocalTime horaInicio,
      @Schema(type = "string", example = "10:00") @JsonFormat(pattern = "HH:mm") LocalTime horaFin, String actividadPrevista, @Schema(nullable = true) String lugar, boolean registrada) {}

  /**
   * @param desde primer día que se puede planificar en esta semana
   * @param primera lunes de la primera semana de la ayudantía
   * @param ultima lunes de la última
   */
  @Schema(name = "SemanaPlanificada")
  public record Semana(LocalDate semana, LocalDate desde, LocalDate hasta, LocalDate primera, LocalDate ultima, BigDecimal horasSemanales, boolean editable, List<Sesion> sesiones) {}

  @Schema(name = "NuevaSesion")
  public record NuevaSesion(@Schema(nullable = true) LocalDate fecha, @Schema(type = "string", nullable = true) LocalTime horaInicio, @Schema(type = "string", nullable = true) LocalTime horaFin,
      String actividadPrevista, @Schema(nullable = true) String lugar) {}

  private final JdbcClient jdbc;
  private final AyudantiaPropia ayudantias;

  Planificacion(JdbcClient jdbc, AyudantiaPropia ayudantias) {
    this.jdbc = jdbc;
    this.ayudantias = ayudantias;
  }

  /** @param dia cualquiera de la semana; si es nulo o queda fuera, la semana más cercana de la ayudantía */
  @Transactional(readOnly = true)
  public Semana obtener(int idAyudantia, LocalDate dia) {
    return semana(ayudantias.obtener(idAyudantia), dia);
  }

  /** Reemplaza las sesiones de la semana, salvo las que ya tienen una actividad registrada. */
  @Transactional
  public Semana guardar(int idAyudantia, LocalDate dia, List<NuevaSesion> nuevas) {
    var a = ayudantias.bloquear(idAyudantia);
    a.exigirActiva();
    Semana s = semana(a, dia);
    if (!s.semana().equals(lunes(dia))) throw ReglaException.conflicto("Esa semana está fuera de tu ayudantía.");
    if (nuevas.size() > SESIONES_MAXIMO) throw ReglaException.conflicto("Son demasiadas actividades para una semana.");
    List<Horario> ocupado = new ArrayList<>(s.sesiones().stream().filter(Sesion::registrada).map(x -> new Horario(x.fecha(), x.horaInicio(), x.horaFin())).toList());
    var errores = new Errores();
    for (int i = 0; i < nuevas.size(); i++) {
      NuevaSesion n = nuevas.get(i);
      String campo = "sesiones[" + i + "].";
      errores.si(n.fecha() == null || n.fecha().isBefore(s.desde()) || n.fecha().isAfter(s.hasta()), campo + "fecha", "Elige un día entre el " + Horario.fecha(s.desde()) + " y el " + Horario.fecha(s.hasta()) + ".")
          .si(n.horaInicio() == null, campo + "horaInicio", "Indica la hora.").si(n.horaFin() == null, campo + "horaFin", "Indica la hora.")
          .si(n.horaInicio() != null && n.horaFin() != null && !n.horaFin().isAfter(n.horaInicio()), campo + "horaFin", "Debe ser después de la hora de inicio.")
          .texto(n.actividadPrevista(), ACTIVIDAD_MAXIMO, campo + "actividadPrevista", "Escribe la actividad.")
          .si(n.lugar() != null && n.lugar().strip().length() > LUGAR_MAXIMO, campo + "lugar", "Usa como máximo " + LUGAR_MAXIMO + " caracteres.");
      if (errores.tiene(campo + "fecha") || errores.tiene(campo + "horaInicio") || errores.tiene(campo + "horaFin")) continue;
      Horario h = new Horario(n.fecha(), n.horaInicio(), n.horaFin());
      ocupado.stream().filter(h::cruza).findFirst().ifPresent(o -> errores.si(true, campo + "horaInicio", "Se cruza con la actividad " + o.enTexto() + " del mismo día."));
      ocupado.add(h);
    }
    errores.lanzar();
    long minutos = ocupado.stream().mapToLong(Horario::minutos).sum();
    if (BigDecimal.valueOf(minutos).compareTo(a.horasSemanales().multiply(BigDecimal.valueOf(60))) > 0) {
      throw ReglaException.conflicto("La semana suma " + Horario.horas(minutos) + " horas y tienes asignadas " + Horario.numero(a.horasSemanales()) + ".");
    }

    jdbc.sql("DELETE FROM ayudantia.sesion s WHERE id_ayudantia = :id AND fecha BETWEEN :lunes AND :domingo AND NOT EXISTS (SELECT 1 FROM ayudantia.actividad x WHERE x.id_sesion = s.id_sesion)")
        .param("id", a.id()).param("lunes", s.semana()).param("domingo", s.semana().plusDays(6)).update();
    for (NuevaSesion n : nuevas) {
      jdbc.sql("INSERT INTO ayudantia.sesion (id_ayudantia, fecha, hora_inicio, hora_fin, actividad_prevista, lugar) VALUES (:id, :fecha, :inicio, :fin, :actividad, :lugar)")
          .param("id", a.id()).param("fecha", n.fecha()).param("inicio", n.horaInicio()).param("fin", n.horaFin()).param("actividad", n.actividadPrevista().strip())
          .param("lugar", n.lugar() == null || n.lugar().isBlank() ? null : n.lugar().strip()).update();
    }
    return semana(a, dia);
  }

  private Semana semana(AyudantiaPropia.Datos a, LocalDate dia) {
    LocalDate primera = lunes(a.inicio());
    LocalDate ultima = lunes(a.fin().isBefore(a.inicio()) ? a.inicio() : a.fin());
    LocalDate semana = lunes(dia == null ? a.hoy() : dia);
    if (semana.isBefore(primera)) semana = primera;
    if (semana.isAfter(ultima)) semana = ultima;
    LocalDate domingo = semana.plusDays(6);
    var sesiones = jdbc.sql("""
        SELECT id_sesion AS id, fecha, hora_inicio, hora_fin, actividad_prevista, lugar, EXISTS (SELECT 1 FROM ayudantia.actividad x WHERE x.id_sesion = s.id_sesion) AS registrada
          FROM ayudantia.sesion s WHERE id_ayudantia = :id AND fecha BETWEEN :lunes AND :domingo ORDER BY fecha, hora_inicio""")
        .param("id", a.id()).param("lunes", semana).param("domingo", domingo).query(Sesion.class).list();
    return new Semana(semana, semana.isBefore(a.inicio()) ? a.inicio() : semana, domingo.isAfter(a.fin()) ? a.fin() : domingo, primera, ultima, a.horasSemanales(), a.activa(), sesiones);
  }

  static LocalDate lunes(LocalDate dia) {
    return dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  }
}
