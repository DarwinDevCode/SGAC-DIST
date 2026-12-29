package ec.edu.uteq.sgac.acceso.cuentas;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.Roles;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cuentas y roles con su ámbito (CU-04, CU-05 y CU-06; RF-002, RF-003, RF-004 y RF-053). */
@Service
public class Cuentas {

  @Schema(name = "Cuenta")
  public record Cuenta(int id, String cedula, String nombres, String apellidos, String correo, boolean activa, boolean debeCambiarClave,
      List<RolAsignado> roles) {}

  /** @param claveTemporal se muestra una sola vez; en la base solo queda su derivación */
  @Schema(name = "CuentaCreada")
  public record CuentaCreada(Cuenta cuenta, String claveTemporal) {}

  /**
   * @param idUnidad obligatoria para DECANO y DOCENTE
   * @param idCarrera obligatoria para COORDINADOR
   */
  @Schema(name = "NuevoRol")
  public record NuevoRol(String rol, @Schema(nullable = true) Integer idUnidad, @Schema(nullable = true) Integer idCarrera) {}

  /**
   * El correo no se verifica (S10; riesgo aceptado en CAMBIOS.md). Cuando haya un servidor de correo, la cuenta empezará PENDIENTE:
   * el modelo ya admite ese estado con contraseña definida y con él no se puede ingresar.
   */
  private static final String ESTADO_AL_REGISTRARSE = RepositorioCuentas.ACTIVO;
  private static final String NO_EXISTE = "La cuenta no existe.";

  private final RepositorioCuentas repositorio;
  private final Claves claves;
  private final EventosCuenta eventos;
  private final String dominio;

  Cuentas(RepositorioCuentas repositorio, Claves claves, EventosCuenta eventos, PropiedadesAcceso p) {
    this.repositorio = repositorio;
    this.claves = claves;
    this.eventos = eventos;
    this.dominio = "@" + p.dominioCorreo();
  }

  // ── Registro propio del estudiante ───────────────────────────────────

  @Transactional
  public void registrarEstudiante(DatosCuenta d, String clave, String confirmacion) {
    Errores e = validar(d, null);
    claves.validar(e, clave, confirmacion, d.cedula(), d.correo());
    e.lanzar();
    int id = repositorio.crear(d, claves.derivar(clave), false, ESTADO_AL_REGISTRARSE);
    repositorio.registrarEstudiante(id);
    repositorio.asignarRol(id, Roles.ESTUDIANTE, null, null, null);
    eventos.publicar(id);
  }

  // ── Administración ───────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public Pagina<Cuenta> buscar(String texto, String rol, Boolean activa, int pagina, int tamano) {
    var filas = repositorio.buscar(texto, rol, activa, Math.max(0, pagina), Pagina.tamanoValido(tamano));
    var roles = repositorio.roles(filas.contenido().stream().map(RepositorioCuentas.Fila::id).toList());
    return new Pagina<>(filas.contenido().stream().map(f -> cuenta(f, roles.getOrDefault(f.id(), List.of()))).toList(),
        filas.pagina(), filas.tamano(), filas.total());
  }

  @Transactional(readOnly = true)
  public Cuenta obtener(int id) {
    return repositorio.fila(id).map(f -> cuenta(f, repositorio.roles(id))).orElseThrow(() -> ReglaException.noEncontrado(NO_EXISTE));
  }

  @Transactional
  public CuentaCreada crear(DatosCuenta d) {
    String temporal = claves.temporal();
    return new CuentaCreada(obtener(crear(d, temporal, true)), temporal);
  }

  @Transactional
  public int crear(DatosCuenta d, String clave, boolean debeCambiarla) {
    validar(d, null).lanzar();
    int id = repositorio.crear(d, claves.derivar(clave), debeCambiarla, RepositorioCuentas.ACTIVO);
    eventos.publicar(id);
    return id;
  }

  @Transactional
  public Cuenta actualizar(int id, DatosCuenta d) {
    bloquear(id);
    validar(d, id).lanzar();
    repositorio.actualizar(id, d);
    eventos.publicar(id);
    return obtener(id);
  }

  @Transactional
  public Cuenta cambiarEstado(int id, boolean activa) {
    bloquear(id);
    if (!activa && esPropia(id)) throw ReglaException.conflicto("No puedes desactivar tu propia cuenta.");
    repositorio.cambiarEstado(id, activa ? RepositorioCuentas.ACTIVO : RepositorioCuentas.INACTIVO);
    eventos.publicar(id);
    return obtener(id);
  }

  /** Devuelve la contraseña temporal, que obliga a definir otra en el siguiente ingreso. */
  @Transactional
  public String restablecerClave(int id) {
    bloquear(id);
    String temporal = claves.temporal();
    repositorio.guardarClave(id, claves.derivar(temporal), true);
    return temporal;
  }

  @Transactional
  public Cuenta agregarRol(int id, NuevoRol n) {
    bloquear(id);
    String ambito = n.rol() == null ? "" : repositorio.ambitoDelRol(n.rol()).orElse("");
    boolean docente = Roles.DOCENTE.equals(n.rol());
    boolean conUnidad = ambito.equals("UNIDAD") || docente;
    boolean conCarrera = ambito.equals("CARRERA");
    new Errores()
        .si(ambito.isEmpty(), "rol", "Elige el rol.")
        .si(conUnidad && (n.idUnidad() == null || !repositorio.unidadActiva(n.idUnidad())), "idUnidad", "Elige una unidad académica activa.")
        .si(conCarrera && (n.idCarrera() == null || !repositorio.carreraActiva(n.idCarrera())), "idCarrera", "Elige una carrera activa.")
        .lanzar();
    Integer unidad = conUnidad && !docente ? n.idUnidad() : null;
    Integer carrera = conCarrera ? n.idCarrera() : null;
    boolean repetido = repositorio.roles(id).stream()
        .anyMatch(r -> r.rol().equals(n.rol()) && Objects.equals(r.idUnidad(), unidad) && Objects.equals(r.idCarrera(), carrera));
    if (repetido) throw ReglaException.conflicto("La cuenta ya tiene ese rol con ese ámbito.");
    // La unidad del docente es un dato de la persona, no un límite de lo que puede ver
    if (docente) repositorio.registrarDocente(id, n.idUnidad());
    if (Roles.ESTUDIANTE.equals(n.rol())) repositorio.registrarEstudiante(id);
    repositorio.asignarRol(id, n.rol(), unidad, carrera, UsuarioActual.siHay().map(UsuarioActual::id).orElse(null));
    eventos.publicar(id);
    return obtener(id);
  }

  @Transactional
  public Cuenta retirarRol(int id, int idAsignacion) {
    bloquear(id);
    RolAsignado rol = repositorio.roles(id).stream().filter(r -> r.idAsignacion() == idAsignacion).findFirst()
        .orElseThrow(() -> ReglaException.noEncontrado("La cuenta ya no tiene ese rol."));
    if (Roles.ADMINISTRADOR.equals(rol.rol()) && esPropia(id)) throw ReglaException.conflicto("No puedes retirarte el rol de administrador.");
    repositorio.retirarRol(idAsignacion);
    if (Roles.DOCENTE.equals(rol.rol())) repositorio.desactivarDocente(id);
    eventos.publicar(id);
    return obtener(id);
  }

  private void bloquear(int id) {
    if (!repositorio.bloquear(id)) throw ReglaException.noEncontrado(NO_EXISTE);
  }

  private static boolean esPropia(int id) {
    return UsuarioActual.siHay().filter(u -> u.id() == id).isPresent();
  }

  private Errores validar(DatosCuenta d, Integer excepto) {
    var e = new Errores()
        .texto(d.nombres(), 100, "nombres", "Escribe los nombres.")
        .texto(d.apellidos(), 100, "apellidos", "Escribe los apellidos.")
        .si(!d.cedula().matches("[0-9A-Z]{5,20}"), "cedula", "Escribe el número de cédula, sin espacios ni guiones.")
        .texto(d.correo(), 150, "correo", "Escribe el correo institucional.")
        .si(!d.correo().matches("[^\\s@]+@[^\\s@]+"), "correo", "Escribe un correo válido.")
        .si(!d.correo().endsWith(dominio), "correo", "Usa el correo institucional (termina en " + dominio + ").");
    if (!e.tiene("cedula")) e.si(repositorio.existeOtraCedula(d.cedula(), excepto), "cedula", "Esta cédula ya tiene una cuenta. Si no recuerdas tu contraseña, pide al administrador que la restablezca.");
    if (!e.tiene("correo")) e.si(repositorio.existeOtroCorreo(d.correo(), excepto), "correo", "Este correo ya tiene una cuenta.");
    return e;
  }

  private static Cuenta cuenta(RepositorioCuentas.Fila f, List<RolAsignado> roles) {
    return new Cuenta(f.id(), f.cedula() == null ? "" : f.cedula(), f.nombres(), f.apellidos(), f.correo(),
        RepositorioCuentas.ACTIVO.equals(f.estado()), f.debeCambiarClave(), roles);
  }
}
