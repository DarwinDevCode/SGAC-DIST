package ec.edu.uteq.sgac.concurso.comision;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.resoluciones.Resoluciones;
import ec.edu.uteq.sgac.concurso.resoluciones.Resoluciones.Resolucion;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Comisión de selección de una convocatoria, según la composición de su versión normativa (CU-23; RF-020, RF-060, RN-11). */
@Service
public class Comisiones {
  private static final int MOTIVO_MAXIMO = 300;
  private static final int DOCUMENTO_MAXIMO = 100;

  /**
   * @param faltantes por qué aún no puede calificar; vacía si está completa
   * @param corregible se puede volver a registrar entera; después de la primera calificación o reemplazo, solo se reemplaza
   * @param reemplazable admite reemplazos: hasta que se publiquen los resultados
   * @param candidatos quienes la pueden integrar: autoridades y docentes de la facultad
   */
  @Schema(name = "Comision")
  public record Comision(int idConvocatoria, String convocatoria, List<Cargo> cargos, @Schema(nullable = true) Resolucion resolucion, List<Integrante> integrantes,
      List<String> faltantes, boolean corregible, boolean reemplazable, List<Persona> candidatos) {}

  @Schema(name = "CargoDeComision")
  public record Cargo(int id, String nombre, String descripcion, int cantidad) {}

  @Schema(name = "PersonaDeComision")
  public record Persona(int id, String nombre) {}

  /** @param hasta con el motivo y el documento, si ya fue reemplazado */
  @Schema(name = "IntegranteDeComision")
  public record Integrante(int id, int idCargo, int idUsuario, String nombre, OffsetDateTime desde, @Schema(nullable = true) OffsetDateTime hasta,
      @Schema(nullable = true) String motivoReemplazo, @Schema(nullable = true) String documentoReemplazo) {}

  @Schema(name = "RegistroDeComision")
  public record Registro(Resolucion resolucion, List<Designado> integrantes) {
    public Registro {
      integrantes = integrantes == null ? List.of() : integrantes;
    }
  }

  @Schema(name = "DesignadoDeComision")
  public record Designado(int idCargo, int idUsuario) {}

  @Schema(name = "ReemplazoDeIntegrante")
  public record Reemplazo(int idIntegrante, Integer idUsuario, String motivo, String documento) {}

  private record Convocatoria(int id, String nombre, String estado, int idVersion, int idUnidad, boolean anulada) {}

  private static final String CONVOCATORIA = """
      SELECT c.id_convocatoria AS id, c.nombre, c.estado, c.id_version, k.id_unidad,
             NOT EXISTS (SELECT 1 FROM seleccion.oferta o WHERE o.id_convocatoria = c.id_convocatoria AND o.estado <> 'RETIRADA') AS anulada
        FROM seleccion.convocatoria c JOIN academico.carrera k USING (id_carrera) WHERE c.id_convocatoria = :id AND c.id_carrera = :carrera""";

  private final JdbcClient jdbc;
  private final Resoluciones resoluciones;

  Comisiones(JdbcClient jdbc, Resoluciones resoluciones) {
    this.jdbc = jdbc;
    this.resoluciones = resoluciones;
  }

  @Transactional(readOnly = true)
  public Comision obtener(int idConvocatoria) {
    Convocatoria c = buscar(idConvocatoria, "");
    Resolucion resolucion = jdbc.sql("SELECT r.organo, r.numero, r.fecha FROM seleccion.comision JOIN soporte.resolucion r USING (id_resolucion) WHERE id_convocatoria = :id")
        .param("id", c.id()).query(Resolucion.class).optional().orElse(null);
    List<Integrante> integrantes = jdbc.sql("""
        SELECT i.id_integrante AS id, i.id_cargo, i.id_usuario, concat_ws(' ', u.titulo, u.nombres, u.apellidos) AS nombre, i.desde, i.hasta, i.motivo_reemplazo, i.documento_reemplazo
          FROM seleccion.integrante_comision i JOIN seguridad.usuario u USING (id_usuario) WHERE i.id_convocatoria = :id ORDER BY i.id_cargo, i.desde, i.id_integrante""")
        .param("id", c.id()).query(Integrante.class).list();
    List<String> faltantes = jdbc.sql("SELECT regexp_replace(e, '^[A-Z]+-[0-9]+: ', '') FROM seleccion.fn_errores_comision(:id) e").param("id", c.id()).query(String.class).list();
    boolean abierta = c.estado().equals("PUBLICADA") && !c.anulada();
    boolean corregible = abierta && !iniciada(c.id());
    return new Comision(c.id(), c.nombre(), cargos(c), resolucion, integrantes, faltantes.stream().map(t -> Character.toUpperCase(t.charAt(0)) + t.substring(1)).toList(),
        corregible, abierta && resolucion != null, abierta ? candidatos(c) : List.of());
  }

  /** Registra la comisión o corrige la registrada. Puede quedar incompleta: solo impide calificar. */
  @Transactional
  public void registrar(int idConvocatoria, Registro d) {
    Convocatoria c = bloquear(idConvocatoria);
    if (iniciada(c.id())) throw ReglaException.conflicto("La comisión ya empezó a calificar o tuvo un reemplazo. Para cambiar a una persona, reemplázala.");
    var errores = new Errores();
    Resoluciones.validar(errores, d.resolucion());
    Map<Integer, Cargo> cargos = cargos(c).stream().collect(Collectors.toMap(Cargo::id, Function.identity()));
    Set<Integer> candidatos = candidatos(c).stream().map(Persona::id).collect(Collectors.toSet());
    Map<Integer, Long> porCargo = d.integrantes().stream().collect(Collectors.groupingBy(Designado::idCargo, Collectors.counting()));
    Set<Integer> vistos = new HashSet<>();
    for (int i = 0; i < d.integrantes().size(); i++) {
      Designado x = d.integrantes().get(i);
      Cargo cargo = cargos.get(x.idCargo());
      errores.si(cargo == null, "integrantes[" + i + "]", "Este cargo no es de la composición que pide el reglamento.")
          .si(cargo != null && porCargo.get(x.idCargo()) > cargo.cantidad(), "integrantes[" + i + "]", "Hay más personas que las que admite el cargo.")
          .si(!candidatos.contains(x.idUsuario()), "integrantes[" + i + "]", "Elige a una autoridad o un docente de la facultad.")
          .si(!vistos.add(x.idUsuario()), "integrantes[" + i + "]", "Esta persona ya está en otro cargo.");
    }
    errores.si(d.integrantes().isEmpty(), "integrantes", "Elige al menos a un integrante.").lanzar();

    int resolucion = resoluciones.registrar(c.idUnidad(), d.resolucion(), resolucionPropia(c.id()));
    jdbc.sql("INSERT INTO seleccion.comision (id_convocatoria, id_resolucion) VALUES (:id, :resolucion) ON CONFLICT (id_convocatoria) DO UPDATE SET id_resolucion = excluded.id_resolucion")
        .param("id", c.id()).param("resolucion", resolucion).update();
    Set<Designado> antes = new HashSet<>(jdbc.sql("SELECT id_cargo, id_usuario FROM seleccion.integrante_comision WHERE id_convocatoria = :id").param("id", c.id()).query(Designado.class).list());
    antes.stream().filter(x -> !d.integrantes().contains(x)).forEach(x -> jdbc.sql("DELETE FROM seleccion.integrante_comision WHERE id_convocatoria = :id AND id_cargo = :cargo AND id_usuario = :usuario")
        .param("id", c.id()).param("cargo", x.idCargo()).param("usuario", x.idUsuario()).update());
    d.integrantes().stream().filter(x -> !antes.contains(x)).forEach(x -> agregar(c.id(), x.idCargo(), x.idUsuario(), null));
  }

  /** Quien sale conserva lo que calificó y deja de tener acceso; quien entra ocupa el mismo cargo (RF-060). */
  @Transactional
  public void reemplazar(int idConvocatoria, Reemplazo d) {
    Convocatoria c = bloquear(idConvocatoria);
    int cargo = jdbc.sql("SELECT id_cargo FROM seleccion.integrante_comision WHERE id_integrante = :integrante AND id_convocatoria = :id AND hasta IS NULL")
        .param("integrante", d.idIntegrante()).param("id", c.id()).query(Integer.class).optional().orElseThrow(() -> ReglaException.conflicto("Esta persona ya no integra la comisión."));
    boolean yaIntegra = d.idUsuario() != null && jdbc.sql("SELECT EXISTS (SELECT 1 FROM seleccion.integrante_comision WHERE id_convocatoria = :id AND id_usuario = :usuario AND hasta IS NULL)")
        .param("id", c.id()).param("usuario", d.idUsuario()).query(Boolean.class).single();
    new Errores().si(d.idUsuario() == null || candidatos(c).stream().noneMatch(p -> p.id() == d.idUsuario()), "idUsuario", "Elige a una autoridad o un docente de la facultad.")
        .si(yaIntegra, "idUsuario", "Esta persona ya integra la comisión.")
        .texto(d.motivo(), MOTIVO_MAXIMO, "motivo", "Escribe el motivo.")
        .texto(d.documento(), DOCUMENTO_MAXIMO, "documento", "Escribe la referencia del documento que lo dispone.").lanzar();
    jdbc.sql("UPDATE seleccion.integrante_comision SET hasta = now(), motivo_reemplazo = :motivo, documento_reemplazo = :documento WHERE id_integrante = :id")
        .param("motivo", d.motivo().strip()).param("documento", d.documento().strip()).param("id", d.idIntegrante()).update();
    agregar(c.id(), cargo, d.idUsuario(), d.idIntegrante());
  }

  private void agregar(int idConvocatoria, int idCargo, int idUsuario, Integer idReemplazaA) {
    jdbc.sql("INSERT INTO seleccion.integrante_comision (id_convocatoria, id_usuario, id_cargo, id_reemplaza_a) VALUES (:id, :usuario, :cargo, :anterior)")
        .param("id", idConvocatoria).param("usuario", idUsuario).param("cargo", idCargo).param("anterior", idReemplazaA).update();
  }

  private List<Cargo> cargos(Convocatoria c) {
    return jdbc.sql("SELECT id_cargo AS id, nombre, descripcion, cantidad FROM normativa.cargo_comision WHERE id_version = :version ORDER BY id_cargo")
        .param("version", c.idVersion()).query(Cargo.class).list();
  }

  /** La misma persona puede tener varios roles: basta uno vigente en la facultad de la convocatoria. */
  private List<Persona> candidatos(Convocatoria c) {
    return jdbc.sql("""
        SELECT u.id_usuario AS id, concat_ws(' ', u.apellidos, u.nombres) AS nombre FROM seguridad.usuario u
         WHERE u.estado = 'ACTIVO' AND EXISTS (
               SELECT 1 FROM seguridad.usuario_rol a JOIN seguridad.rol r USING (id_rol) LEFT JOIN academico.carrera k ON k.id_carrera = a.id_carrera
                 LEFT JOIN academico.docente d ON d.id_docente = a.id_usuario AND d.activo
                WHERE a.id_usuario = u.id_usuario AND (a.hasta IS NULL OR a.hasta > soporte.fn_fecha_local())
                  AND CASE r.codigo WHEN 'DECANO' THEN a.id_unidad WHEN 'COORDINADOR' THEN k.id_unidad WHEN 'DOCENTE' THEN d.id_unidad END = :unidad)
         ORDER BY u.apellidos, u.nombres""").param("unidad", c.idUnidad()).query(Persona.class).list();
  }

  /** Ya hay calificaciones o reemplazos: cambiar la comisión entera perdería su historial. */
  private boolean iniciada(int id) {
    return jdbc.sql("""
        SELECT EXISTS (SELECT 1 FROM seleccion.integrante_comision i WHERE i.id_convocatoria = :id
                        AND (i.hasta IS NOT NULL OR EXISTS (SELECT 1 FROM seleccion.calificacion x WHERE x.id_integrante = i.id_integrante)))""")
        .param("id", id).query(Boolean.class).single();
  }

  private Integer resolucionPropia(int id) {
    return jdbc.sql("""
        SELECT c.id_resolucion FROM seleccion.comision c WHERE c.id_convocatoria = :id
           AND NOT EXISTS (SELECT 1 FROM seleccion.comision x WHERE x.id_resolucion = c.id_resolucion AND x.id_convocatoria <> c.id_convocatoria)
           AND NOT EXISTS (SELECT 1 FROM seleccion.convocatoria x WHERE x.id_resolucion_resultados = c.id_resolucion)
           AND NOT EXISTS (SELECT 1 FROM normativa.version_normativa x WHERE x.id_resolucion = c.id_resolucion)""").param("id", id).query(Integer.class).optional().orElse(null);
  }

  private Convocatoria buscar(int id, String bloqueo) {
    return jdbc.sql(CONVOCATORIA + bloqueo).param("id", id).param("carrera", UsuarioActual.obligatorio().idCarrera()).query(Convocatoria.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La convocatoria no existe o no puedes verla."));
  }

  private Convocatoria bloquear(int id) {
    Convocatoria c = buscar(id, " FOR UPDATE OF c");
    if (c.estado().equals("BORRADOR")) throw ReglaException.conflicto("Publica la convocatoria antes de registrar su comisión.");
    if (c.anulada()) throw ReglaException.conflicto("La convocatoria está anulada.");
    if (!c.estado().equals("PUBLICADA")) throw ReglaException.conflicto("Los resultados ya se publicaron: la comisión no cambia.");
    return c;
  }
}
