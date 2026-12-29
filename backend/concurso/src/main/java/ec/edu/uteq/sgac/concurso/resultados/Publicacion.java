package ec.edu.uteq.sgac.concurso.resultados;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.resoluciones.Resoluciones;
import ec.edu.uteq.sgac.concurso.resoluciones.Resoluciones.Resolucion;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Publicación de los resultados con la resolución que los aprueba (CU-29; RF-026). Los avisos y la copia de Ayudantías salen después, con el evento. */
@Service
public class Publicacion {

  @Schema(name = "PublicacionDeResultados")
  public record Pedido(Resolucion resolucion) {}

  /** Todo lo que necesitan los demás servicios: no vuelven a preguntar por el concurso. */
  record Resultados(int idConvocatoria, String convocatoria, int idCarrera, int idPeriodo, Version version, List<Oferta> ofertas) {}

  /** @param afectadas las postulaciones cuyo resultado cambió */
  record Corregidos(int idConvocatoria, String convocatoria, int idCarrera, int idPeriodo, Version version, List<Oferta> ofertas, List<Integer> afectadas) {}

  record Version(int id, String nombre, BigDecimal puntajeMinimo, int maxAyudantias, String periodicidadInforme, int umbralIncumplimientos, List<Modalidad> modalidades, List<Causal> causales) {}

  record Modalidad(int id, String nombre, BigDecimal horasMin, BigDecimal horasMax, boolean practicaLaboral) {}

  record Causal(int id, String tipo, String descripcion) {}

  record Oferta(int id, int idAsignatura, String asignatura, int idModalidad, BigDecimal horasSemanales, int cupos, String estado, List<Puesto> postulaciones) {}

  record Puesto(int id, int idEstudiante, boolean practicaLaboral, String estado, BigDecimal puntajeTotal, int posicion) {}

  private record Fila(String nombre, int idCarrera, int idPeriodo, int idVersion, int idUnidad, String estado) {}

  private final JdbcClient jdbc;
  private final Resoluciones resoluciones;
  private final BandejaSalida bandeja;

  Publicacion(JdbcClient jdbc, Resoluciones resoluciones, BandejaSalida bandeja) {
    this.jdbc = jdbc;
    this.resoluciones = resoluciones;
    this.bandeja = bandeja;
  }

  @Transactional
  public void publicar(int id, Pedido pedido) {
    Fila c = jdbc.sql("""
        SELECT c.nombre, c.id_carrera, c.id_periodo, c.id_version, k.id_unidad, c.estado FROM seleccion.convocatoria c JOIN academico.carrera k USING (id_carrera)
         WHERE c.id_convocatoria = :id AND c.id_carrera = :carrera FOR UPDATE OF c""").param("id", id).param("carrera", UsuarioActual.obligatorio().idCarrera())
        .query(Fila.class).optional().orElseThrow(() -> ReglaException.noEncontrado("La convocatoria no existe o no puedes verla."));
    comprobar(id, c);
    var errores = new Errores();
    Resoluciones.validar(errores, pedido.resolucion());
    errores.lanzar();
    int resolucion = resoluciones.registrar(c.idUnidad(), pedido.resolucion(), null);
    jdbc.sql("UPDATE seleccion.convocatoria SET estado = 'RESULTADOS_PUBLICADOS', id_resolucion_resultados = :resolucion, revision = revision + 1 WHERE id_convocatoria = :id")
        .param("resolucion", resolucion).param("id", id).update();
    bandeja.registrar(Topologia.RESULTADOS_PUBLICADOS, "seleccion.convocatoria", id, new Resultados(id, c.nombre(), c.idCarrera(), c.idPeriodo(), version(c.idVersion()), ofertas(id)));
  }

  /** Después de una corrección, si los resultados ya son públicos. Lleva el concurso completo y a quiénes les cambió el resultado (RF-061). */
  @Transactional(propagation = Propagation.MANDATORY)
  public void corregir(int id, Set<Integer> afectadas) {
    jdbc.sql("""
        SELECT c.nombre, c.id_carrera, c.id_periodo, c.id_version, k.id_unidad, c.estado FROM seleccion.convocatoria c JOIN academico.carrera k USING (id_carrera)
         WHERE c.id_convocatoria = :id AND c.estado = 'RESULTADOS_PUBLICADOS'""").param("id", id).query(Fila.class).optional()
        .ifPresent(c -> bandeja.registrar(Topologia.RESULTADOS_CORREGIDOS, "seleccion.convocatoria", id,
            new Corregidos(id, c.nombre(), c.idCarrera(), c.idPeriodo(), version(c.idVersion()), ofertas(id), afectadas.stream().sorted().toList())));
  }

  /**
   * Envía de nuevo los eventos ya publicados. Conservan su identificador: quien ya los aplicó los ignora y quien perdió datos los recupera.
   * Devuelve cuántos son.
   */
  @Transactional
  public int republicar() {
    return jdbc.sql("UPDATE soporte.evento SET procesado_en = NULL WHERE tipo IN (:tipos) AND procesado_en IS NOT NULL")
        .param("tipos", List.of(Topologia.RESULTADOS_PUBLICADOS, Topologia.RESULTADOS_CORREGIDOS)).update();
  }

  private void comprobar(int id, Fila c) {
    if (c.estado().equals("BORRADOR")) throw ReglaException.conflicto("La convocatoria aún es un borrador.");
    if (c.estado().equals("RESULTADOS_PUBLICADOS")) throw ReglaException.conflicto("Los resultados ya se publicaron.");
    record Asignatura(String nombre, String estado) {}
    var asignaturas = jdbc.sql("SELECT a.nombre, o.estado FROM seleccion.oferta o JOIN academico.asignatura a USING (id_asignatura) WHERE o.id_convocatoria = :id AND o.estado <> 'RETIRADA' ORDER BY a.nombre")
        .param("id", id).query(Asignatura.class).list();
    if (asignaturas.isEmpty()) throw ReglaException.conflicto("La convocatoria está anulada.");
    var abiertas = asignaturas.stream().filter(a -> a.estado().equals("ACTIVA")).map(Asignatura::nombre).toList();
    if (!abiertas.isEmpty()) throw ReglaException.conflicto("La comisión todavía no cierra la calificación de: " + String.join(", ", abiertas) + ".");
  }

  private Version version(int id) {
    var modalidades = jdbc.sql("SELECT id_modalidad AS id, nombre, horas_min, horas_max, practica_laboral FROM normativa.modalidad WHERE id_version = :id ORDER BY id_modalidad").param("id", id).query(Modalidad.class).list();
    var causales = jdbc.sql("SELECT id_causal AS id, tipo, descripcion FROM normativa.causal_terminacion WHERE id_version = :id ORDER BY id_causal").param("id", id).query(Causal.class).list();
    return jdbc.sql("SELECT nombre, puntaje_minimo, max_ayudantias, periodicidad_informe, umbral_incumplimientos FROM normativa.version_normativa WHERE id_version = :id").param("id", id)
        .query((f, i) -> new Version(id, f.getString(1), f.getBigDecimal(2), f.getInt(3), f.getString(4), f.getInt(5), modalidades, causales)).single();
  }

  /** Solo llevan puesto quienes completaron el concurso: a los demás ya se les avisó su situación. */
  private List<Oferta> ofertas(int idConvocatoria) {
    Map<Integer, List<Puesto>> puestos = new HashMap<>();
    jdbc.sql("""
        SELECT p.id_oferta, p.id_postulacion, p.id_estudiante, p.practica_laboral, p.estado, r.puntaje_total, r.posicion
          FROM seleccion.resultado r JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) WHERE o.id_convocatoria = :id ORDER BY r.posicion""")
        .param("id", idConvocatoria).query(f -> {
          puestos.computeIfAbsent(f.getInt(1), x -> new ArrayList<>()).add(new Puesto(f.getInt(2), f.getInt(3), f.getBoolean(4), f.getString(5), f.getBigDecimal(6), f.getInt(7)));
        });
    return jdbc.sql("""
        SELECT o.id_oferta, o.id_asignatura, a.nombre, o.id_modalidad, o.horas_semanales, o.cupos, o.estado FROM seleccion.oferta o JOIN academico.asignatura a USING (id_asignatura)
         WHERE o.id_convocatoria = :id AND o.estado <> 'RETIRADA' ORDER BY o.id_oferta""").param("id", idConvocatoria)
        .query((f, i) -> new Oferta(f.getInt(1), f.getInt(2), f.getString(3), f.getInt(4), f.getBigDecimal(5), f.getInt(6), f.getString(7), puestos.getOrDefault(f.getInt(1), List.of()))).list();
  }
}
