package ec.edu.uteq.sgac.acceso.cuentas;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Cada operación corre en una transacción, propia o de quien la llama: sin ella la auditoría no sabría quién hizo el cambio. */
@Repository
@Transactional
public class RepositorioCuentas {
  public static final String ACTIVO = "ACTIVO";
  public static final String INACTIVO = "INACTIVO";

  /** Fila de la cuenta, con los datos que solo necesita el ingreso. */
  public record Credencial(int id, String cedula, String nombres, String apellidos, String correo, String claveDerivada, boolean debeCambiarClave,
      String estado) {
    public boolean activa() {
      return ACTIVO.equals(estado);
    }
  }

  record Fila(int id, String cedula, String nombres, String apellidos, String correo, String estado, boolean debeCambiarClave) {}

  private static final String COLUMNAS_CREDENCIAL =
      "id_usuario, cedula, nombres, apellidos, correo, clave_hash, debe_cambiar_clave, estado";
  /** Compara sin distinguir mayúsculas ni tildes. */
  private static final String SIN_TILDES = "translate(lower(%s), 'áéíóúüñ', 'aeiouun')";

  private final JdbcClient jdbc;

  RepositorioCuentas(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  // ── Ingreso ──────────────────────────────────────────────────────────

  /**
   * Cuenta el intento antes de comprobar la contraseña, en una sola sentencia: así, muchos intentos simultáneos no superan el máximo.
   * No devuelve nada si el correo no existe o la cuenta está bloqueada.
   */
  public Optional<Credencial> registrarIntento(String correo, int maximo, Duration bloqueo) {
    return jdbc.sql("""
        UPDATE seguridad.usuario
           SET intentos_fallidos = CASE WHEN bloqueado_hasta IS NULL THEN intentos_fallidos + 1 ELSE 1 END,
               bloqueado_hasta = CASE WHEN bloqueado_hasta IS NULL AND intentos_fallidos + 1 >= :maximo THEN now() + make_interval(secs => :bloqueo) END
         WHERE correo = :correo AND (bloqueado_hasta IS NULL OR bloqueado_hasta <= now())
        RETURNING\s""" + COLUMNAS_CREDENCIAL)
        .param("maximo", maximo).param("bloqueo", (double) bloqueo.toSeconds()).param("correo", correo).query(RepositorioCuentas::credencial).optional();
  }

  public void olvidarIntentos(int id) {
    jdbc.sql("UPDATE seguridad.usuario SET intentos_fallidos = 0, bloqueado_hasta = NULL WHERE id_usuario = :id").param("id", id).update();
  }

  public Optional<Credencial> credencial(int id) {
    return jdbc.sql("SELECT " + COLUMNAS_CREDENCIAL + " FROM seguridad.usuario WHERE id_usuario = :id")
        .param("id", id).query(RepositorioCuentas::credencial).optional();
  }
  /** Cambiar la contraseña también levanta el bloqueo por intentos fallidos. */
  public void guardarClave(int id, String derivada, boolean debeCambiarla) {
    jdbc.sql("""
        UPDATE seguridad.usuario SET clave_hash = :clave, debe_cambiar_clave = :cambiar, intentos_fallidos = 0, bloqueado_hasta = NULL
         WHERE id_usuario = :id""")
        .param("clave", derivada).param("cambiar", debeCambiarla).param("id", id).update();
  }

  // ── Roles ────────────────────────────────────────────────────────────

  public List<RolAsignado> roles(int idUsuario) {
    return roles(List.of(idUsuario)).getOrDefault(idUsuario, List.of());
  }

  Map<Integer, List<RolAsignado>> roles(Collection<Integer> usuarios) {
    if (usuarios.isEmpty()) return Map.of();
    record DeUsuario(int usuario, RolAsignado rol) {}
    return jdbc.sql("""
        SELECT ur.id_usuario, ur.id_usuario_rol, r.codigo, r.nombre, ur.id_unidad, ur.id_carrera, coalesce(c.nombre, u.nombre, ud.nombre) AS ambito
          FROM seguridad.usuario_rol ur JOIN seguridad.rol r USING (id_rol)
          LEFT JOIN academico.carrera c ON c.id_carrera = ur.id_carrera
          LEFT JOIN academico.unidad_academica u ON u.id_unidad = ur.id_unidad
          LEFT JOIN academico.docente d ON r.codigo = 'DOCENTE' AND d.id_docente = ur.id_usuario
          LEFT JOIN academico.unidad_academica ud ON ud.id_unidad = d.id_unidad
         WHERE ur.hasta IS NULL AND ur.id_usuario IN (:ids)
         ORDER BY r.id_rol, ambito""")
        .param("ids", usuarios)
        .query((f, i) -> new DeUsuario(f.getInt(1), new RolAsignado(f.getInt(2), f.getString(3), f.getString(4),
            f.getObject(5, Integer.class), f.getObject(6, Integer.class), f.getString(7))))
        .list().stream()
        .collect(Collectors.groupingBy(DeUsuario::usuario, Collectors.mapping(DeUsuario::rol, Collectors.toList())));
  }

  Optional<String> ambitoDelRol(String codigo) {
    return jdbc.sql("SELECT ambito FROM seguridad.rol WHERE codigo = :c").param("c", codigo).query(String.class).optional();
  }

  void asignarRol(int idUsuario, String codigo, Integer idUnidad, Integer idCarrera, Integer asignadoPor) {
    jdbc.sql("""
        INSERT INTO seguridad.usuario_rol (id_usuario, id_rol, id_unidad, id_carrera, id_asignado_por)
        SELECT :usuario, id_rol, :unidad, :carrera, :por FROM seguridad.rol WHERE codigo = :rol""")
        .param("usuario", idUsuario).param("unidad", idUnidad).param("carrera", idCarrera).param("por", asignadoPor).param("rol", codigo).update();
  }

  void retirarRol(int idAsignacion) {
    jdbc.sql("UPDATE seguridad.usuario_rol SET hasta = soporte.fn_fecha_local() WHERE id_usuario_rol = :id AND hasta IS NULL").param("id", idAsignacion).update();
  }

  public boolean hayAdministrador() {
    return jdbc.sql("""
        SELECT EXISTS (SELECT 1 FROM seguridad.usuario_rol ur JOIN seguridad.rol r USING (id_rol) WHERE r.codigo = 'ADMINISTRADOR' AND ur.hasta IS NULL)""")
        .query(Boolean.class).single();
  }

  // ── Personas ─────────────────────────────────────────────────────────

  /** Bloquea la cuenta: sus cambios, y los eventos que generan, quedan en orden. */
  boolean bloquear(int id) {
    return jdbc.sql("SELECT 1 FROM seguridad.usuario WHERE id_usuario = :id FOR UPDATE").param("id", id).query(Integer.class).optional().isPresent();
  }

  Optional<Fila> fila(int id) {
    return jdbc.sql("SELECT id_usuario, cedula, nombres, apellidos, correo, estado, debe_cambiar_clave FROM seguridad.usuario WHERE id_usuario = :id")
        .param("id", id).query(RepositorioCuentas::fila).optional();
  }

  Pagina<Fila> buscar(String texto, String rol, Boolean activa, int pagina, int tamano) {
    String condiciones = """
         FROM seguridad.usuario u
        WHERE (:texto = '' OR %s LIKE '%%' || %s || '%%' ESCAPE '\\')
          AND (:rol = '' OR EXISTS (SELECT 1 FROM seguridad.usuario_rol ur JOIN seguridad.rol r USING (id_rol)
                                     WHERE ur.id_usuario = u.id_usuario AND ur.hasta IS NULL AND r.codigo = :rol))
          AND (:estado = '' OR (u.estado = 'ACTIVO') = (:estado = 'ACTIVO'))""".formatted(
        SIN_TILDES.formatted("u.nombres || ' ' || u.apellidos || ' ' || coalesce(u.cedula, '') || ' ' || u.correo"), SIN_TILDES.formatted(":texto"));
    Map<String, Object> parametros = Map.of(
        "texto", texto == null ? "" : texto.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"),
        "rol", rol == null ? "" : rol,
        "estado", activa == null ? "" : activa ? ACTIVO : INACTIVO);
    long total = jdbc.sql("SELECT count(*)" + condiciones).params(parametros).query(Long.class).single();
    List<Fila> filas = jdbc.sql("SELECT u.id_usuario, u.cedula, u.nombres, u.apellidos, u.correo, u.estado, u.debe_cambiar_clave" + condiciones
            + " ORDER BY u.apellidos, u.nombres, u.id_usuario LIMIT :tamano OFFSET :desde")
        .params(parametros).param("tamano", tamano).param("desde", (long) pagina * tamano).query(RepositorioCuentas::fila).list();
    return new Pagina<>(filas, pagina, tamano, total);
  }

  int crear(DatosCuenta d, String claveDerivada, boolean debeCambiarClave, String estado) {
    return jdbc.sql("""
        INSERT INTO seguridad.usuario (cedula, nombres, apellidos, correo, clave_hash, debe_cambiar_clave, estado)
        VALUES (:cedula, :nombres, :apellidos, :correo, :clave, :cambiar, :estado) RETURNING id_usuario""")
        .param("cedula", d.cedula()).param("nombres", d.nombres()).param("apellidos", d.apellidos()).param("correo", d.correo())
        .param("clave", claveDerivada).param("cambiar", debeCambiarClave).param("estado", estado).query(Integer.class).single();
  }

  void actualizar(int id, DatosCuenta d) {
    jdbc.sql("UPDATE seguridad.usuario SET cedula = :cedula, nombres = :nombres, apellidos = :apellidos, correo = :correo WHERE id_usuario = :id")
        .param("cedula", d.cedula()).param("nombres", d.nombres()).param("apellidos", d.apellidos()).param("correo", d.correo()).param("id", id).update();
  }

  void cambiarEstado(int id, String estado) {
    jdbc.sql("UPDATE seguridad.usuario SET estado = :estado WHERE id_usuario = :id").param("estado", estado).param("id", id).update();
  }

  boolean existeOtroCorreo(String correo, Integer excepto) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM seguridad.usuario WHERE correo = :valor AND id_usuario <> :excepto)")
        .param("valor", correo).param("excepto", excepto == null ? 0 : excepto).query(Boolean.class).single();
  }

  boolean existeOtraCedula(String cedula, Integer excepto) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM seguridad.usuario WHERE cedula = :valor AND id_usuario <> :excepto)")
        .param("valor", cedula).param("excepto", excepto == null ? 0 : excepto).query(Boolean.class).single();
  }

  void registrarEstudiante(int id) {
    jdbc.sql("INSERT INTO academico.estudiante (id_estudiante) VALUES (:id) ON CONFLICT DO NOTHING").param("id", id).update();
  }

  void registrarDocente(int id, int idUnidad) {
    jdbc.sql("""
        INSERT INTO academico.docente (id_docente, id_unidad) VALUES (:id, :unidad)
        ON CONFLICT (id_docente) DO UPDATE SET id_unidad = excluded.id_unidad, activo = true""").param("id", id).param("unidad", idUnidad).update();
  }

  void desactivarDocente(int id) {
    jdbc.sql("UPDATE academico.docente SET activo = false WHERE id_docente = :id").param("id", id).update();
  }

  boolean unidadActiva(int id) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM academico.unidad_academica WHERE id_unidad = :id AND activo)").param("id", id).query(Boolean.class).single();
  }

  boolean carreraActiva(int id) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM academico.carrera WHERE id_carrera = :id AND activo)").param("id", id).query(Boolean.class).single();
  }

  public List<Integer> todas() {
    return jdbc.sql("SELECT id_usuario FROM seguridad.usuario ORDER BY id_usuario").query(Integer.class).list();
  }

  // ── Historial ────────────────────────────────────────────────────────

  record Cambio(OffsetDateTime fecha, Integer idAutor, String autor, String tabla, String operacion, String nuevo, String rol, String ambito) {}

  List<Cambio> cambios(int id) {
    return jdbc.sql("""
        SELECT a.ocurrido_en, a.id_usuario, au.nombres || ' ' || au.apellidos, a.tabla, a.operacion, a.valor_nuevo::text, r.nombre, coalesce(c.nombre, un.nombre)
          FROM soporte.auditoria a
          LEFT JOIN seguridad.usuario au ON au.id_usuario = a.id_usuario
          LEFT JOIN seguridad.usuario_rol ur ON a.tabla = 'seguridad.usuario_rol' AND ur.id_usuario_rol::text = a.id_registro
          LEFT JOIN seguridad.rol r ON r.id_rol = ur.id_rol
          LEFT JOIN academico.carrera c ON c.id_carrera = ur.id_carrera
          LEFT JOIN academico.unidad_academica un ON un.id_unidad = ur.id_unidad
         WHERE (a.tabla = 'seguridad.usuario' AND a.id_registro = :id::text) OR ur.id_usuario = :id
         ORDER BY a.id_auditoria DESC LIMIT 100""")
        .param("id", id)
        .query((f, i) -> new Cambio(f.getObject(1, OffsetDateTime.class), f.getObject(2, Integer.class), f.getString(3), f.getString(4),
            f.getString(5), f.getString(6), f.getString(7), f.getString(8)))
        .list();
  }

  private static Credencial credencial(ResultSet f, int i) throws SQLException {
    return new Credencial(f.getInt(1), f.getString(2), f.getString(3), f.getString(4), f.getString(5), f.getString(6), f.getBoolean(7), f.getString(8));
  }

  private static Fila fila(ResultSet f, int i) throws SQLException {
    return new Fila(f.getInt(1), f.getString(2), f.getString(3), f.getString(4), f.getString(5), f.getString(6), f.getBoolean(7));
  }
}
