package ec.edu.uteq.sgac.concurso.convocatorias;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.archivos.Archivos;
import ec.edu.uteq.sgac.concurso.normativa.Versiones;
import ec.edu.uteq.sgac.concurso.normativa.Versiones.Version;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;

/** Preparación y publicación de las convocatorias de la carrera del coordinador (CU-13; RF-009, RF-010). */
@Service
public class Convocatorias {

  private record Borrador(int idConvocatoria, int idPeriodo, int idVersion, String nombre, String estado, Integer idArchivoBases, int revision) {}

  private final JdbcClient jdbc;
  private final Versiones versiones;
  private final ValidacionConvocatoria validacion;
  private final Archivos archivos;
  private final DataSize tamanoBases;

  Convocatorias(JdbcClient jdbc, Versiones versiones, ValidacionConvocatoria validacion, Archivos archivos, @Value("${sgac.concurso.tamano-bases}") DataSize tamanoBases) {
    this.jdbc = jdbc;
    this.versiones = versiones;
    this.validacion = validacion;
    this.archivos = archivos;
    this.tamanoBases = tamanoBases;
  }

  @Transactional
  public int crear(EdicionConvocatoria d) {
    int carrera = carrera();
    Version version = versiones.exigirVigente();
    validacion.comprobar(d, carrera, version, false, false);
    int id = jdbc.sql("""
        INSERT INTO seleccion.convocatoria (id_periodo, id_carrera, id_version, nombre, tipo, inscripcion_desde, inscripcion_hasta, oposicion_prevista)
        VALUES (:periodo, :carrera, :version, :nombre, :tipo, :desde, :hasta, :oposicion) RETURNING id_convocatoria""")
        .param("periodo", d.idPeriodo()).param("carrera", carrera).param("version", version.id()).param("nombre", nombre(d, carrera, 0, ""))
        .param("tipo", d.tipo().name()).param("desde", d.inscripcionDesde()).param("hasta", d.inscripcionHasta()).param("oposicion", d.oposicionPrevista())
        .query(Integer.class).single();
    guardarContenido(id, d);
    return id;
  }

  @Transactional
  public void guardar(int id, EdicionConvocatoria d) {
    guardar(borrador(id), d, false);
  }

  @Transactional
  public void comprobar(EdicionConvocatoria d, boolean conBases) {
    validacion.comprobar(d, carrera(), versiones.exigirVigente(), true, conBases);
  }

  /** Guarda lo que envió el coordinador y lo publica. Si falta algo, no se guarda ni se publica nada. */
  @Transactional
  public void publicar(int id, EdicionConvocatoria d) {
    guardar(borrador(id), d, true);
    jdbc.sql("UPDATE seleccion.convocatoria SET estado = 'PUBLICADA', publicada_en = now() WHERE id_convocatoria = :id").param("id", id).update();
  }

  @Transactional
  public void cambiarBases(int id, String nombre, byte[] contenido) {
    Borrador b = borrador(id);
    int archivo = archivos.guardar("bases", nombre, contenido, List.of(Archivos.Formato.PDF), tamanoBases, "bases");
    jdbc.sql("UPDATE seleccion.convocatoria SET id_archivo_bases = :archivo, revision = revision + 1 WHERE id_convocatoria = :id")
        .param("archivo", archivo).param("id", id).update();
    if (b.idArchivoBases() != null) archivos.eliminar(b.idArchivoBases());
  }

  @Transactional
  public void descartar(int id) {
    Borrador b = borrador(id);
    jdbc.sql("DELETE FROM seleccion.convocatoria WHERE id_convocatoria = :id").param("id", id).update();
    if (b.idArchivoBases() != null) archivos.eliminar(b.idArchivoBases());
  }

  private void guardar(Borrador b, EdicionConvocatoria d, boolean alPublicar) {
    if (b.revision() != d.revision()) throw ReglaException.conflicto("La convocatoria cambió desde que la abriste. Vuelve a abrirla para ver los cambios.");
    int carrera = carrera();
    // Un borrador antiguo pasa a regirse por el reglamento vigente cada vez que se guarda
    Version version = versiones.exigirVigente();
    validacion.comprobar(d, carrera, version, alPublicar, b.idArchivoBases() != null);
    // La base no deja cambiar el período ni la versión mientras haya ofertas (RN-23)
    boolean otraBase = b.idVersion() != version.id() || b.idPeriodo() != d.idPeriodo();
    Set<Integer> conservadas = otraBase ? Set.of() : new HashSet<>(d.ofertas().stream().map(EdicionConvocatoria.Oferta::idAsignatura).toList());
    for (int asignatura : jdbc.sql("SELECT id_asignatura FROM seleccion.oferta WHERE id_convocatoria = :id").param("id", b.idConvocatoria()).query(Integer.class).list()) {
      if (conservadas.contains(asignatura)) continue;
      jdbc.sql("DELETE FROM seleccion.oferta WHERE id_convocatoria = :id AND id_asignatura = :asignatura")
          .param("id", b.idConvocatoria()).param("asignatura", asignatura).update();
    }
    jdbc.sql("""
        UPDATE seleccion.convocatoria SET id_periodo = :periodo, id_version = :version, nombre = :nombre, tipo = :tipo, inscripcion_desde = :desde,
               inscripcion_hasta = :hasta, oposicion_prevista = :oposicion, revision = revision + 1 WHERE id_convocatoria = :id""")
        .param("periodo", d.idPeriodo()).param("version", version.id()).param("nombre", nombre(d, carrera, b.idConvocatoria(), b.nombre()))
        .param("tipo", d.tipo().name()).param("desde", d.inscripcionDesde()).param("hasta", d.inscripcionHasta()).param("oposicion", d.oposicionPrevista())
        .param("id", b.idConvocatoria()).update();
    guardarContenido(b.idConvocatoria(), d);
  }

  private void guardarContenido(int id, EdicionConvocatoria d) {
    for (var o : d.ofertas()) {
      // La condición final evita registrar en la auditoría un cambio que no lo es
      jdbc.sql("""
          INSERT INTO seleccion.oferta AS o (id_convocatoria, id_asignatura, id_modalidad, horas_semanales, cupos) VALUES (:id, :asignatura, :modalidad, :horas, :cupos)
          ON CONFLICT (id_convocatoria, id_asignatura) DO UPDATE SET id_modalidad = excluded.id_modalidad, horas_semanales = excluded.horas_semanales, cupos = excluded.cupos
           WHERE (o.id_modalidad, o.horas_semanales, o.cupos) IS DISTINCT FROM (excluded.id_modalidad, excluded.horas_semanales, excluded.cupos)""")
          .param("id", id).param("asignatura", o.idAsignatura()).param("modalidad", o.idModalidad()).param("horas", o.horasSemanales()).param("cupos", o.cupos()).update();
    }
    jdbc.sql("DELETE FROM seleccion.actividad_calendario WHERE id_convocatoria = :id").param("id", id).update();
    for (var a : d.calendario()) {
      jdbc.sql("INSERT INTO seleccion.actividad_calendario (id_convocatoria, nombre, fecha) VALUES (:id, :nombre, :fecha)")
          .param("id", id).param("nombre", a.nombre().strip()).param("fecha", a.fecha()).update();
    }
  }

  /** Bloquea la fila: guardar, publicar y descartar la misma convocatoria a la vez se atienden de uno en uno. */
  private Borrador borrador(int id) {
    Borrador b = jdbc.sql("""
        SELECT id_convocatoria, id_periodo, id_version, nombre, estado, id_archivo_bases, revision FROM seleccion.convocatoria
         WHERE id_convocatoria = :id AND id_carrera = :carrera FOR UPDATE""").param("id", id).param("carrera", carrera()).query(Borrador.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La convocatoria no existe o no puedes verla."));
    if (!b.estado().equals("BORRADOR")) throw ReglaException.conflicto("La convocatoria ya se publicó.");
    return b;
  }

  private static int carrera() {
    return Objects.requireNonNull(UsuarioActual.obligatorio().idCarrera(), "El rol de coordinador siempre tiene una carrera");
  }

  /** «Convocatoria ordinaria 2026-2027 (II)». Si ya hay otra igual en la carrera, se numera. */
  private String nombre(EdicionConvocatoria d, int carrera, int id, String actual) {
    String periodo = jdbc.sql("SELECT nombre FROM academico.periodo_academico WHERE id_periodo = :id").param("id", d.idPeriodo()).query(String.class).single();
    String base = "Convocatoria " + d.tipo().name().toLowerCase(Locale.ROOT) + " " + periodo;
    Set<String> usados = new HashSet<>(jdbc.sql("SELECT nombre FROM seleccion.convocatoria WHERE id_carrera = :carrera AND id_convocatoria <> :id")
        .param("carrera", carrera).param("id", id).query(String.class).list());
    if (actual.equals(base) || actual.startsWith(base + " n.º ")) return actual;
    String nombre = base;
    for (int n = 2; usados.contains(nombre); n++) nombre = base + " n.º " + n;
    return nombre;
  }
}
