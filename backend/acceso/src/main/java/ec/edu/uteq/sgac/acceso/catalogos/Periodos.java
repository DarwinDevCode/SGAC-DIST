package ec.edu.uteq.sgac.acceso.catalogos;

import ec.edu.uteq.sgac.acceso.catalogos.EventosCatalogo.Catalogo;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Períodos académicos (CU-07; RF-005). */
@Service
public class Periodos {

  @Schema(name = "Periodo")
  public record Periodo(int id, String nombre, LocalDate fechaInicio, LocalDate fechaFin, boolean vigente) {}

  @Schema(name = "EdicionPeriodo")
  public record EdicionPeriodo(String nombre, @Schema(nullable = true) LocalDate fechaInicio, @Schema(nullable = true) LocalDate fechaFin) {}

  private static final String CONSULTA = "SELECT id_periodo AS id, nombre, fecha_inicio, fecha_fin, vigente FROM academico.periodo_academico";
  private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final String NO_EXISTE = "El período no existe.";

  private final JdbcClient jdbc;
  private final EventosCatalogo eventos;

  Periodos(JdbcClient jdbc, EventosCatalogo eventos) {
    this.jdbc = jdbc;
    this.eventos = eventos;
  }

  @Transactional(readOnly = true)
  public List<Periodo> listar() {
    return jdbc.sql(CONSULTA + " ORDER BY fecha_inicio DESC, id_periodo DESC").query(Periodo.class).list();
  }

  @Transactional
  public Periodo registrar(EdicionPeriodo d) {
    String nombre = validar(d, 0);
    int id = jdbc.sql("INSERT INTO academico.periodo_academico (nombre, fecha_inicio, fecha_fin) VALUES (:nombre, :inicio, :fin) RETURNING id_periodo")
        .param("nombre", nombre).param("inicio", d.fechaInicio()).param("fin", d.fechaFin()).query(Integer.class).single();
    eventos.publicar(Catalogo.PERIODO, id);
    return obtener(id);
  }

  @Transactional
  public Periodo actualizar(int id, EdicionPeriodo d) {
    obtener(id);
    String nombre = validar(d, id);
    jdbc.sql("UPDATE academico.periodo_academico SET nombre = :nombre, fecha_inicio = :inicio, fecha_fin = :fin WHERE id_periodo = :id")
        .param("nombre", nombre).param("inicio", d.fechaInicio()).param("fin", d.fechaFin()).param("id", id).update();
    eventos.publicar(Catalogo.PERIODO, id);
    return obtener(id);
  }

  /** El anterior deja de estar vigente en la misma transacción. La base impide que queden dos. */
  @Transactional
  public Periodo marcarVigente(int id) {
    obtener(id);
    List<Integer> cambiados = jdbc.sql("""
        UPDATE academico.periodo_academico SET vigente = (id_periodo = :id)
         WHERE vigente IS DISTINCT FROM (id_periodo = :id) RETURNING id_periodo""").param("id", id).query(Integer.class).list();
    cambiados.forEach(p -> eventos.publicar(Catalogo.PERIODO, p));
    return obtener(id);
  }

  private Periodo obtener(int id) {
    return jdbc.sql(CONSULTA + " WHERE id_periodo = :id").param("id", id).query(Periodo.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado(NO_EXISTE));
  }

  private String validar(EdicionPeriodo d, int excepto) {
    String nombre = Textos.limpio(d.nombre());
    var e = new Errores()
        .texto(nombre, 100, "nombre", "Escribe el nombre del período, por ejemplo «2027-2028 (I)».")
        .si(d.fechaInicio() == null, "fechaInicio", "Indica la fecha de inicio.")
        .si(d.fechaFin() == null, "fechaFin", "Indica la fecha de fin.")
        .si(d.fechaInicio() != null && d.fechaFin() != null && !d.fechaFin().isAfter(d.fechaInicio()), "fechaFin",
            "La fecha de fin debe ser posterior a la de inicio.");
    boolean repetido = jdbc.sql("SELECT EXISTS (SELECT 1 FROM academico.periodo_academico WHERE lower(nombre) = lower(:nombre) AND id_periodo <> :id)")
        .param("nombre", nombre).param("id", excepto).query(Boolean.class).single();
    e.si(repetido, "nombre", "Ya existe un período con ese nombre.");
    if (!e.tiene("fechaInicio") && !e.tiene("fechaFin")) cruce(d, excepto).ifPresent(c -> e.si(true, "fechaInicio", c));
    e.lanzar();
    return nombre;
  }

  /** Dos períodos no comparten ningún día. La base repite esta comprobación por si dos personas registran a la vez. */
  private Optional<String> cruce(EdicionPeriodo d, int excepto) {
    return jdbc.sql(CONSULTA + "\n" + """
         WHERE id_periodo <> :id AND daterange(fecha_inicio, fecha_fin, '[]') && daterange(:inicio::date, :fin::date, '[]')
         ORDER BY fecha_inicio LIMIT 1""")
        .param("id", excepto).param("inicio", d.fechaInicio()).param("fin", d.fechaFin()).query(Periodo.class).optional()
        .map(p -> "Las fechas se cruzan con el período %s, del %s al %s.".formatted(p.nombre(), DIA.format(p.fechaInicio()), DIA.format(p.fechaFin())));
  }
}
