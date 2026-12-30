package ec.edu.uteq.sgac.concurso.normativa;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.resoluciones.Resoluciones;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cambia el reglamento sin cambiar el programa (CU-10, CU-11; RN-23 a RN-26). Una versión se edita mientras es borrador; al activarla, cierra a la que regía
 * y ya no se modifica. Las convocatorias publicadas conservan la suya.
 */
@Service
public class Reglamentos {
  private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  @Schema(name = "CopiaDeReglamento")
  public record Copia(String nombre) {}

  /** @param huella la del contenido que se abrió para editarlo */
  @Schema(name = "EdicionDeReglamento")
  public record Edicion(Contenido contenido, String huella) {}

  @Schema(name = "ActivacionDeReglamento")
  public record Activacion(Resoluciones.Resolucion resolucion, LocalDate vigenteDesde) {}

  /** @param vigenteHasta primer día en que ya no rige */
  @Schema(name = "DerogacionDeReglamento")
  public record Derogacion(LocalDate vigenteHasta) {}

  private record Version(int id, String nombre, String estado, LocalDate desde, LocalDate hasta, LocalDate hoy) {
    boolean borrador() {
      return estado.equals("BORRADOR");
    }
  }

  private final JdbcClient jdbc;
  private final TablasDelReglamento tablas;
  private final ValidacionDelReglamento validacion;
  private final ConsultaReglamentos consulta;
  private final Resoluciones resoluciones;

  Reglamentos(JdbcClient jdbc, TablasDelReglamento tablas, ValidacionDelReglamento validacion, ConsultaReglamentos consulta, Resoluciones resoluciones) {
    this.jdbc = jdbc;
    this.tablas = tablas;
    this.validacion = validacion;
    this.consulta = consulta;
    this.resoluciones = resoluciones;
  }

  /** Desde cero. */
  @Transactional
  public int crear(Contenido c) {
    validacion.comprobar(c);
    nombreLibre(bloquearTodas(), c.nombre(), 0);
    return tablas.crear(c, null);
  }

  @Transactional
  public int copiar(int id, Copia copia) {
    List<Version> todas = bloquearTodas();
    Version origen = de(todas, id);
    var e = new Errores();
    ValidacionDelReglamento.nombre(e, copia.nombre());
    e.lanzar();
    Contenido c = tablas.leer(origen.id()).conNombre(copia.nombre());
    nombreLibre(todas, c.nombre(), 0);
    return tablas.crear(c, id);
  }

  @Transactional
  public void guardar(int id, Edicion d) {
    List<Version> todas = bloquearTodas();
    exigirBorrador(de(todas, id));
    Contenido anterior = tablas.leer(id);
    if (!ConsultaReglamentos.huella(anterior).equals(d.huella())) throw ReglaException.conflicto("El borrador cambió mientras lo editabas. Ábrelo de nuevo.");
    validacion.comprobar(d.contenido());
    nombreLibre(todas, d.contenido().nombre(), id);
    tablas.reemplazar(id, anterior, d.contenido());
  }

  @Transactional
  public void eliminar(int id) {
    exigirBorrador(de(bloquearTodas(), id));
    if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM normativa.version_normativa WHERE id_version_origen = :id)").param("id", id).query(Boolean.class).single()) {
      throw ReglaException.conflicto("Otra versión se copió de este borrador y conserva la referencia.");
    }
    tablas.eliminar(id);
  }

  /** La que rige se cierra el mismo día en que empieza la nueva: así siempre hay una sola (RN-25). */
  @Transactional
  public void activar(int id, Activacion d) {
    List<Version> todas = bloquearTodas();
    Version v = de(todas, id);
    exigirBorrador(v);
    var e = new Errores();
    Resoluciones.validar(e, d.resolucion());
    e.si(d.vigenteDesde() == null, "vigenteDesde", "Indica desde cuándo rige.");
    List<Version> cruzadas = d.vigenteDesde() == null ? List.of() : todas.stream().filter(o -> !o.borrador() && (o.hasta() == null || o.hasta().isAfter(d.vigenteDesde()))).toList();
    for (Version o : cruzadas) {
      e.si(!o.desde().isBefore(d.vigenteDesde()), "vigenteDesde", "«%s» rige desde el %s: elige una fecha posterior.".formatted(o.nombre(), DIA.format(o.desde())));
      e.si(d.vigenteDesde().isBefore(v.hoy()), "vigenteDesde", "«%s» ya regía ese día: elige una fecha desde hoy.".formatted(o.nombre()));
    }
    e.lanzar();
    List<String> pendientes = consulta.pendientes(id);
    if (!pendientes.isEmpty()) throw ReglaException.conflicto("La versión no está completa: " + String.join("; ", pendientes) + ".");
    cruzadas.forEach(o -> cerrar(o.id(), d.vigenteDesde()));
    int resolucion = resoluciones.registrar(null, d.resolucion(), null);
    jdbc.sql("UPDATE normativa.version_normativa SET estado = 'VIGENTE', id_resolucion = :resolucion, vigente_desde = :desde WHERE id_version = :id")
        .param("resolucion", resolucion).param("desde", d.vigenteDesde()).param("id", id).update();
  }

  @Transactional
  public void derogar(int id, Derogacion d) {
    Version v = de(bloquearTodas(), id);
    if (!v.estado().equals("VIGENTE")) throw ReglaException.conflicto(v.borrador() ? "Un borrador no se deroga: elimínalo." : "La versión ya está derogada.");
    LocalDate primero = v.desde().isBefore(v.hoy()) ? v.hoy() : v.desde().plusDays(1);
    new Errores().si(d.vigenteHasta() == null || d.vigenteHasta().isBefore(primero), "vigenteHasta", "Indica una fecha desde el " + DIA.format(primero) + ".").lanzar();
    cerrar(id, d.vigenteHasta());
  }

  private void cerrar(int id, LocalDate hasta) {
    jdbc.sql("UPDATE normativa.version_normativa SET estado = 'DEROGADA', vigente_hasta = :hasta WHERE id_version = :id").param("hasta", hasta).param("id", id).update();
  }

  /** Son pocas y dependen unas de otras: las vigencias no se cruzan y los nombres no se repiten. */
  private List<Version> bloquearTodas() {
    return jdbc.sql("""
        SELECT id_version AS id, nombre, estado, vigente_desde AS desde, vigente_hasta AS hasta, soporte.fn_fecha_local() AS hoy
          FROM normativa.version_normativa WHERE tipo_ayudantia = 'CATEDRA' ORDER BY id_version FOR UPDATE""").query(Version.class).list();
  }

  private static Version de(List<Version> todas, int id) {
    return todas.stream().filter(v -> v.id() == id).findFirst().orElseThrow(() -> ReglaException.noEncontrado("El reglamento no existe."));
  }

  private static void exigirBorrador(Version v) {
    if (!v.borrador()) throw ReglaException.conflicto("Una versión activada no se modifica. Crea una copia para cambiarla.");
  }

  private static void nombreLibre(List<Version> todas, String nombre, int propia) {
    new Errores().si(todas.stream().anyMatch(v -> v.id() != propia && v.nombre().equalsIgnoreCase(nombre)), "nombre", "Ya hay una versión con este nombre.").lanzar();
  }
}
