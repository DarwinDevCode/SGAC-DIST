package ec.edu.uteq.sgac.concurso.historial;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Las postulaciones de un estudiante y sus resultados (CU-47; RF-042). Lo que ocurrió en sus ayudantías lo aporta el servicio de Ayudantías. El coordinador ve
 * lo de su carrera y el Decano lo de su facultad (RNF-019).
 */
@Service
public class Historial {

  @Schema(name = "EstudianteConHistorial")
  public record Estudiante(int id, String nombre, String correo, int postulaciones) {}

  @Schema(name = "TipoDeHechoDeConcurso", enumAsRef = true)
  public enum Tipo { POSTULACION, RESULTADO }

  /** @param detalle el motivo del estado o el puesto que obtuvo */
  @Schema(name = "HechoDeConcurso")
  public record Hecho(LocalDate fecha, Tipo tipo, int idPostulacion, String asignatura, String periodo, Estado estado, @Schema(nullable = true) String detalle) {}

  @Schema(name = "HistorialDeConcursos")
  public record DeEstudiante(String nombre, String correo, List<Hecho> hechos) {}

  private record Persona(String nombre, String correo) {}

  private static final String ORIGEN = """
      \sFROM seleccion.postulacion p JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
        JOIN academico.carrera k ON k.id_carrera = c.id_carrera WHERE\s""";
  /** Se busca igual con tildes y sin ellas. */
  private static final String SIN_TILDES = "translate(lower(%s), 'áéíóúü', 'aeiouu')";

  private final JdbcClient jdbc;

  Historial(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  public Pagina<Estudiante> buscar(String texto, int pagina, int tamano) {
    String filtro = ORIGEN + alcance() + " AND (:texto = '' OR strpos(" + SIN_TILDES.formatted("concat_ws(' ', u.nombres, u.apellidos, u.nombres, u.correo)") + ", " + SIN_TILDES.formatted(":texto") + ") > 0)";
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    String buscado = texto.strip();
    long total = jdbc.sql("SELECT count(DISTINCT p.id_estudiante)" + filtro).param("ambito", ambito()).param("texto", buscado).query(Long.class).single();
    var contenido = jdbc.sql("SELECT u.id_usuario AS id, u.apellidos || ' ' || u.nombres AS nombre, u.correo, count(*) AS postulaciones" + filtro
        + " GROUP BY u.id_usuario ORDER BY nombre, id LIMIT :filas OFFSET :desde").param("ambito", ambito()).param("texto", buscado).param("filas", filas).param("desde", (long) numero * filas)
        .query(Estudiante.class).list();
    return new Pagina<>(contenido, numero, filas, total);
  }

  /** Del más reciente al más antiguo. */
  @Transactional(readOnly = true)
  public DeEstudiante de(int idEstudiante) {
    Persona persona = jdbc.sql("SELECT u.nombres || ' ' || u.apellidos AS nombre, u.correo" + ORIGEN + alcance() + " AND p.id_estudiante = :estudiante LIMIT 1").param("ambito", ambito())
        .param("estudiante", idEstudiante).query(Persona.class).optional().orElseThrow(() -> ReglaException.noEncontrado("El estudiante no tiene postulaciones que puedas ver."));
    var hechos = jdbc.sql("""
        WITH suyas AS (SELECT p.id_postulacion, p.enviada_en, p.estado, p.motivo_estado, o.consolidada_en, c.estado AS convocatoria, a.nombre AS asignatura, t.nombre AS periodo
        """ + ORIGEN.replace(" WHERE", " JOIN academico.asignatura a USING (id_asignatura) JOIN academico.periodo_academico t USING (id_periodo) WHERE") + alcance() + """
           AND p.id_estudiante = :estudiante), hechos AS (
          SELECT (enviada_en AT TIME ZONE 'America/Guayaquil')::date AS fecha, 'POSTULACION' AS tipo, 1 AS paso, id_postulacion, motivo_estado AS detalle FROM suyas
          UNION ALL SELECT (consolidada_en AT TIME ZONE 'America/Guayaquil')::date, 'RESULTADO', 2, id_postulacion,
                           'Puesto ' || r.posicion || ', ' || replace(r.puntaje_total::text, '.', ',') || ' puntos' FROM suyas JOIN seleccion.resultado r USING (id_postulacion) WHERE convocatoria = 'RESULTADOS_PUBLICADOS')
        SELECT fecha, tipo, id_postulacion, asignatura, periodo, estado, detalle FROM hechos JOIN suyas USING (id_postulacion) ORDER BY fecha DESC, paso DESC, id_postulacion DESC""")
        .param("ambito", ambito()).param("estudiante", idEstudiante).query(Hecho.class).list();
    return new DeEstudiante(persona.nombre(), persona.correo(), hechos);
  }

  private static String alcance() {
    return UsuarioActual.obligatorio().rol().equals(Roles.DECANO) ? "k.id_unidad = :ambito" : "c.id_carrera = :ambito";
  }

  private static Integer ambito() {
    UsuarioActual u = UsuarioActual.obligatorio();
    return u.rol().equals(Roles.DECANO) ? u.idUnidad() : u.idCarrera();
  }
}
