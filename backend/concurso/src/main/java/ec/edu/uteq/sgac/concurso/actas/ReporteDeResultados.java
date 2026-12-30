package ec.edu.uteq.sgac.concurso.actas;

import ec.edu.uteq.sgac.comun.archivos.Archivos;
import ec.edu.uteq.sgac.comun.documentos.Plantilla;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cuadro de resultados de todas las asignaturas de una convocatoria (CU-46; RF-041). Usa los mismos datos que el acta, y no se guarda. */
@Service
public class ReporteDeResultados {
  private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private record Fila(String unidad, String carrera, String convocatoria, String periodo, int idVersion, String organo, String numero, LocalDate fecha, LocalDate hoy) {}

  private record Concurso(int id, String asignatura, int cupos) {}

  private final JdbcClient jdbc;
  private final Actas actas;

  ReporteDeResultados(JdbcClient jdbc, Actas actas) {
    this.jdbc = jdbc;
    this.actas = actas;
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido generar(int id) {
    UsuarioActual u = UsuarioActual.obligatorio();
    boolean decano = u.rol().equals(Roles.DECANO);
    Fila f = jdbc.sql("""
        SELECT n.nombre AS unidad, k.nombre AS carrera, c.nombre AS convocatoria, t.nombre AS periodo, c.id_version, r.organo, r.numero, r.fecha, soporte.fn_fecha_local() AS hoy
          FROM seleccion.convocatoria c JOIN academico.carrera k USING (id_carrera) JOIN academico.unidad_academica n USING (id_unidad) JOIN academico.periodo_academico t USING (id_periodo)
          LEFT JOIN soporte.resolucion r ON r.id_resolucion = c.id_resolucion_resultados WHERE c.id_convocatoria = :id AND\s""" + (decano ? "k.id_unidad" : "c.id_carrera") + " = :ambito")
        .param("id", id).param("ambito", decano ? u.idUnidad() : u.idCarrera()).query(Fila.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La convocatoria no existe o no puedes verla."));
    List<Concurso> concursos = jdbc.sql("""
        SELECT o.id_oferta AS id, a.nombre AS asignatura, o.cupos FROM seleccion.oferta o JOIN academico.asignatura a USING (id_asignatura)
         WHERE o.id_convocatoria = :id AND o.estado IN ('CONSOLIDADA', 'DESIERTA') ORDER BY a.nombre""").param("id", id).query(Concurso.class).list();
    if (concursos.isEmpty()) throw ReglaException.conflicto("Todavía no hay asignaturas con la calificación cerrada.");
    Map<String, Object> d = new HashMap<>(Map.of("unidad", f.unidad(), "carrera", f.carrera(), "convocatoria", f.convocatoria(), "periodo", f.periodo(), "generado", DIA.format(f.hoy()),
        "resolucion", f.numero() == null ? "" : f.organo() + ", resolución " + f.numero() + " del " + DIA.format(f.fecha())));
    d.put("componentes", actas.componentes(f.idVersion()));
    d.put("asignaturas", concursos.stream().map(this::cuadro).toList());
    String plantilla = jdbc.sql("SELECT contenido FROM normativa.plantilla_documento WHERE tipo = 'REPORTE_RESULTADOS' AND vigente").query(String.class).single();
    return Archivos.Contenido.pdf("Resultados " + f.convocatoria() + ".pdf", Plantilla.pdf(plantilla, d));
  }

  private Map<String, Object> cuadro(Concurso o) {
    var puestos = actas.puestos(o.id());
    return Map.of("asignatura", o.asignatura(), "cupos", o.cupos(), "puestos", puestos, "ausentes", actas.ausentes(o.id()),
        "desierto", puestos.stream().noneMatch(p -> p.get("resultado").equals("Ganador")));
  }
}
