package ec.edu.uteq.sgac.ayudantias.reportes;

import ec.edu.uteq.sgac.ayudantias.designacion.Alcance;
import ec.edu.uteq.sgac.comun.archivos.Archivos;
import ec.edu.uteq.sgac.comun.documentos.Plantilla;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Actividades aprobadas de una ayudantía y su total de horas en un rango de fechas (CU-45; RF-040). No se guarda: siempre muestra lo aprobado al pedirlo. */
@Service
public class ReporteDeHoras {
  private static final Logger REGISTRO = LoggerFactory.getLogger(ReporteDeHoras.class);
  private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

  private record Fila(String estudiante, String asignatura, String carrera, String unidad, String periodo, String docente, LocalDate inicio, LocalDate hoy) {}

  private record Actividad(LocalDate fecha, LocalTime inicio, LocalTime fin, String tipo, String tema, BigDecimal horas, String evidencias) {}

  private final JdbcClient jdbc;

  ReporteDeHoras(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido generar(int id, LocalDate desde, LocalDate hasta) {
    Fila f = jdbc.sql("""
        SELECT u.nombres || ' ' || u.apellidos AS estudiante, s.nombre AS asignatura, k.nombre AS carrera, n.nombre AS unidad, t.nombre AS periodo,
               (SELECT string_agg(concat_ws(' ', d.titulo, d.nombres, d.apellidos), ', ' ORDER BY y.desde) FROM ayudantia.asignacion_docente y JOIN seguridad.usuario d ON d.id_usuario = y.id_docente
                 WHERE y.id_ayudantia = a.id_ayudantia AND y.desde <= :hasta AND (y.hasta IS NULL OR y.hasta >= :desde)) AS docente, a.fecha_inicio AS inicio, soporte.fn_fecha_local() AS hoy
          FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
          JOIN academico.asignatura s USING (id_asignatura) JOIN academico.periodo_academico t USING (id_periodo) JOIN academico.carrera k ON k.id_carrera = c.id_carrera
          JOIN academico.unidad_academica n USING (id_unidad) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
         WHERE a.id_ayudantia = :id AND\s""" + Alcance.condicion()).params(Alcance.valores()).param("id", id).param("desde", desde).param("hasta", hasta).query(Fila.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La ayudantía no existe."));
    new Errores().si(hasta.isBefore(desde), "hasta", "El fin no puede ser anterior al inicio.").si(!hasta.isBefore(desde) && hasta.isBefore(f.inicio()), "hasta",
        "La ayudantía empezó el " + DIA.format(f.inicio()) + ".").lanzar();
    List<Actividad> actividades = jdbc.sql("""
        SELECT x.fecha, x.hora_inicio AS inicio, x.hora_fin AS fin, y.nombre AS tipo, x.tema, x.horas,
               coalesce((SELECT string_agg(nombre_original, ', ' ORDER BY id_archivo) FROM ayudantia.evidencia e JOIN soporte.archivo USING (id_archivo) WHERE e.id_actividad = x.id_actividad), 'Ninguna') AS evidencias
          FROM ayudantia.actividad x JOIN ayudantia.tipo_actividad y USING (id_tipo_actividad) WHERE x.id_ayudantia = :id AND x.estado = 'APROBADA' AND x.fecha BETWEEN :desde AND :hasta
         ORDER BY x.fecha, x.hora_inicio""").param("id", id).param("desde", desde).param("hasta", hasta).query(Actividad.class).list();
    byte[] pdf = Plantilla.pdf(formato(), datos(f, desde, hasta, actividades));
    return Archivos.Contenido.pdf("Horas de " + f.estudiante() + ".pdf", pdf);
  }

  private String formato() {
    return jdbc.sql("SELECT contenido FROM normativa.plantilla_documento WHERE tipo = 'REPORTE_HORAS' AND vigente ORDER BY numero_version DESC LIMIT 1").query(String.class).optional().orElseThrow(() -> {
      REGISTRO.error("No hay una plantilla vigente del reporte de horas: revisa los eventos de Concurso");
      return ReglaException.conflicto("El reporte aún no puede generarse. Inténtalo más tarde.");
    });
  }

  private static Map<String, Object> datos(Fila f, LocalDate desde, LocalDate hasta, List<Actividad> actividades) {
    Map<String, Object> d = new HashMap<>(Map.of("unidad", f.unidad(), "estudiante", f.estudiante(), "asignatura", f.asignatura(), "carrera", f.carrera(), "periodo", f.periodo(),
        "docente", f.docente() == null ? "" : f.docente(), "desde", DIA.format(desde), "hasta", DIA.format(hasta), "generado", DIA.format(f.hoy())));
    d.put("actividades", actividades.stream().map(a -> Map.of("fecha", DIA.format(a.fecha()), "horario", HORA.format(a.inicio()) + " a " + HORA.format(a.fin()), "tipo", a.tipo(), "tema", a.tema(),
        "horas", texto(a.horas()), "evidencias", a.evidencias())).toList());
    d.put("sinActividades", actividades.isEmpty());
    d.put("total", texto(actividades.stream().map(Actividad::horas).reduce(BigDecimal.ZERO, BigDecimal::add)));
    return d;
  }

  private static String texto(BigDecimal horas) {
    return horas.stripTrailingZeros().toPlainString().replace('.', ',');
  }
}
