package ec.edu.uteq.sgac.acceso.catalogos;

import ec.edu.uteq.sgac.acceso.catalogos.EventosCatalogo.Catalogo;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Unidades académicas, carreras y asignaturas (CU-08; RF-006 y RF-007). */
@Service
public class Estructura {

  @Schema(name = "Unidad")
  public record Unidad(int id, String nombre, boolean activo) {}

  @Schema(name = "EdicionUnidad")
  public record EdicionUnidad(String nombre) {}

  @Schema(name = "Carrera")
  public record Carrera(int id, int idUnidad, String unidad, String codigo, String nombre, boolean activo) {}

  @Schema(name = "EdicionCarrera")
  public record EdicionCarrera(@Schema(nullable = true) Integer idUnidad, String codigo, String nombre) {}

  @Schema(name = "Asignatura")
  public record Asignatura(int id, int idCarrera, String carrera, String codigo, String nombre, int nivel, boolean activo) {}

  @Schema(name = "EdicionAsignatura")
  public record EdicionAsignatura(@Schema(nullable = true) Integer idCarrera, String codigo, String nombre, @Schema(nullable = true) Integer nivel) {}

  private static final int NIVEL_MAXIMO = 12;

  private final JdbcClient jdbc;
  private final EventosCatalogo eventos;
  private final OfertasEnConcurso ofertas;
  private final TransactionTemplate transaccion;

  Estructura(JdbcClient jdbc, EventosCatalogo eventos, OfertasEnConcurso ofertas, PlatformTransactionManager t) {
    this.jdbc = jdbc;
    this.eventos = eventos;
    this.ofertas = ofertas;
    this.transaccion = new TransactionTemplate(t);
  }

  // ── Unidades ─────────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public List<Unidad> unidades() {
    return jdbc.sql("SELECT id_unidad AS id, nombre, activo FROM academico.unidad_academica ORDER BY nombre").query(Unidad.class).list();
  }

  @Transactional
  public Unidad registrar(EdicionUnidad d) {
    int id = jdbc.sql("INSERT INTO academico.unidad_academica (nombre) VALUES (:nombre) RETURNING id_unidad")
        .param("nombre", validar(d, 0)).query(Integer.class).single();
    eventos.publicar(Catalogo.UNIDAD, id);
    return unidad(id);
  }

  @Transactional
  public Unidad actualizar(int id, EdicionUnidad d) {
    unidad(id);
    jdbc.sql("UPDATE academico.unidad_academica SET nombre = :nombre WHERE id_unidad = :id").param("nombre", validar(d, id)).param("id", id).update();
    eventos.publicar(Catalogo.UNIDAD, id);
    return unidad(id);
  }

  private String validar(EdicionUnidad d, int excepto) {
    String nombre = Textos.limpio(d.nombre());
    boolean repetido = jdbc.sql("SELECT EXISTS (SELECT 1 FROM academico.unidad_academica WHERE lower(nombre) = lower(:n) AND id_unidad <> :id)")
        .param("n", nombre).param("id", excepto).query(Boolean.class).single();
    new Errores().texto(nombre, 150, "nombre", "Escribe el nombre.").si(repetido, "nombre", "Ya existe una unidad con ese nombre.").lanzar();
    return nombre;
  }

  private Unidad unidad(int id) {
    return unidades().stream().filter(u -> u.id() == id).findFirst().orElseThrow(() -> ReglaException.noEncontrado("La unidad no existe."));
  }

  // ── Carreras ─────────────────────────────────────────────────────────

  private static final String CARRERAS = """
      SELECT c.id_carrera AS id, c.id_unidad, u.nombre AS unidad, c.codigo, c.nombre, c.activo
        FROM academico.carrera c JOIN academico.unidad_academica u USING (id_unidad)""";

  @Transactional(readOnly = true)
  public List<Carrera> carreras() {
    return jdbc.sql(CARRERAS + " ORDER BY c.nombre, c.id_carrera").query(Carrera.class).list();
  }

  @Transactional
  public Carrera registrar(EdicionCarrera d) {
    validar(d, 0, null);
    int id = jdbc.sql("INSERT INTO academico.carrera (id_unidad, codigo, nombre) VALUES (:unidad, :codigo, :nombre) RETURNING id_carrera")
        .param("unidad", d.idUnidad()).param("codigo", Textos.codigo(d.codigo())).param("nombre", Textos.limpio(d.nombre())).query(Integer.class).single();
    eventos.publicar(Catalogo.CARRERA, id);
    return carrera(id);
  }

  @Transactional
  public Carrera actualizar(int id, EdicionCarrera d) {
    validar(d, id, carrera(id).idUnidad());
    jdbc.sql("UPDATE academico.carrera SET id_unidad = :unidad, codigo = :codigo, nombre = :nombre WHERE id_carrera = :id")
        .param("unidad", d.idUnidad()).param("codigo", Textos.codigo(d.codigo())).param("nombre", Textos.limpio(d.nombre())).param("id", id).update();
    eventos.publicar(Catalogo.CARRERA, id);
    return carrera(id);
  }

  /** @param unidadActual se admite aunque esté desactivada, para poder corregir otros datos */
  private void validar(EdicionCarrera d, int excepto, Integer unidadActual) {
    String codigo = Textos.codigo(d.codigo());
    String nombre = Textos.limpio(d.nombre());
    var e = new Errores().texto(codigo, 20, "codigo", "Escribe el código.").texto(nombre, 150, "nombre", "Escribe el nombre.");
    boolean unidadValida = d.idUnidad() != null && (d.idUnidad().equals(unidadActual) || unidades().stream().anyMatch(u -> u.id() == d.idUnidad() && u.activo()));
    e.si(!unidadValida, "idUnidad", "Elige una unidad activa.");
    e.si(carreras().stream().anyMatch(c -> c.id() != excepto && c.codigo().equals(codigo)), "codigo", "El código " + codigo + " ya existe.");
    e.si(d.idUnidad() != null && carreras().stream().anyMatch(c -> c.id() != excepto && c.idUnidad() == d.idUnidad() && c.nombre().equalsIgnoreCase(nombre)),
        "nombre", "La unidad ya tiene una carrera con ese nombre.");
    e.lanzar();
  }

  private Carrera carrera(int id) {
    return jdbc.sql(CARRERAS + " WHERE c.id_carrera = :id").param("id", id).query(Carrera.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La carrera no existe."));
  }

  // ── Asignaturas ──────────────────────────────────────────────────────

  private static final String ASIGNATURAS = """
      SELECT a.id_asignatura AS id, a.id_carrera, c.nombre AS carrera, a.codigo, a.nombre, a.nivel, a.activo
        FROM academico.asignatura a JOIN academico.carrera c USING (id_carrera)""";

  @Transactional(readOnly = true)
  public List<Asignatura> asignaturas() {
    return jdbc.sql(ASIGNATURAS + " ORDER BY c.nombre, a.nivel, a.nombre, a.id_asignatura").query(Asignatura.class).list();
  }

  @Transactional
  public Asignatura registrar(EdicionAsignatura d) {
    validar(d, 0, null);
    int id = jdbc.sql("INSERT INTO academico.asignatura (id_carrera, codigo, nombre, nivel) VALUES (:carrera, :codigo, :nombre, :nivel) RETURNING id_asignatura")
        .param("carrera", d.idCarrera()).param("codigo", Textos.codigo(d.codigo())).param("nombre", Textos.limpio(d.nombre())).param("nivel", d.nivel())
        .query(Integer.class).single();
    eventos.publicar(Catalogo.ASIGNATURA, id);
    return asignatura(id);
  }

  /**
   * Una asignatura ya ofertada no cambia de carrera (RF-007). Las ofertas son de Concurso, así que se le pregunta antes de
   * abrir la transacción y solo si la carrera cambia (B1, sección 5).
   */
  public Asignatura actualizar(int id, EdicionAsignatura d) {
    int carreraAnterior = transaccion.execute(t -> {
      int actual = asignatura(id).idCarrera();
      validar(d, id, actual);
      return actual;
    });
    if (d.idCarrera() != carreraAnterior) ofertas.exigirSinOfertas(id);
    return transaccion.execute(t -> {
      int cambiadas = jdbc.sql("""
          UPDATE academico.asignatura SET id_carrera = :carrera, codigo = :codigo, nombre = :nombre, nivel = :nivel
           WHERE id_asignatura = :id AND id_carrera = :anterior""")
          .param("carrera", d.idCarrera()).param("codigo", Textos.codigo(d.codigo())).param("nombre", Textos.limpio(d.nombre())).param("nivel", d.nivel())
          .param("id", id).param("anterior", carreraAnterior).update();
      if (cambiadas == 0) throw ReglaException.conflicto("Otra persona cambió la carrera de esta asignatura. Vuelve a abrirla.");
      eventos.publicar(Catalogo.ASIGNATURA, id);
      return asignatura(id);
    });
  }

  private void validar(EdicionAsignatura d, int excepto, Integer carreraActual) {
    String codigo = Textos.codigo(d.codigo());
    var e = new Errores().texto(codigo, 20, "codigo", "Escribe el código.").texto(Textos.limpio(d.nombre()), 150, "nombre", "Escribe el nombre.")
        .si(d.nivel() == null || d.nivel() < 1 || d.nivel() > NIVEL_MAXIMO, "nivel", "Indica un nivel entre 1 y " + NIVEL_MAXIMO + ".");
    Carrera carrera = d.idCarrera() == null ? null : carreras().stream().filter(c -> c.id() == d.idCarrera()).findFirst().orElse(null);
    e.si(carrera == null || (!carrera.activo() && !d.idCarrera().equals(carreraActual)), "idCarrera", "Elige una carrera activa.");
    if (carrera != null) {
      boolean repetido = jdbc.sql("SELECT EXISTS (SELECT 1 FROM academico.asignatura WHERE id_carrera = :carrera AND codigo = :codigo AND id_asignatura <> :id)")
          .param("carrera", carrera.id()).param("codigo", codigo).param("id", excepto).query(Boolean.class).single();
      e.si(repetido, "codigo", "El código " + codigo + " ya existe en " + carrera.nombre() + ".");
    }
    e.lanzar();
  }

  private Asignatura asignatura(int id) {
    return jdbc.sql(ASIGNATURAS + " WHERE a.id_asignatura = :id").param("id", id).query(Asignatura.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La asignatura no existe."));
  }

  // ── Estado ───────────────────────────────────────────────────────────

  /** Nada se borra: lo desactivado deja de ofrecerse en registros nuevos y se conserva en los históricos. */
  @Transactional
  public void cambiarEstado(Catalogo catalogo, int id, boolean activo) {
    int n = jdbc.sql("UPDATE " + catalogo.tabla + " SET activo = :activo WHERE " + catalogo.clave + " = :id").param("activo", activo).param("id", id).update();
    if (n == 0) throw ReglaException.noEncontrado("El registro no existe.");
    eventos.publicar(catalogo, id);
  }
}
