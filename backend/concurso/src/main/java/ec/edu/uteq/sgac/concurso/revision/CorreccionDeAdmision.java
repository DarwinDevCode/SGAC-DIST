package ec.edu.uteq.sgac.concurso.revision;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.concurso.postulaciones.CambioDeEstado;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.resoluciones.Resoluciones;
import ec.edu.uteq.sgac.concurso.resoluciones.Resoluciones.Resolucion;
import ec.edu.uteq.sgac.concurso.revision.ConsultaRevision.Requisito;
import ec.edu.uteq.sgac.concurso.revision.ConsultaRevision.Resultado;
import ec.edu.uteq.sgac.concurso.revision.Revision.RequisitoVerificado;
import ec.edu.uteq.sgac.concurso.seleccion.Correcciones;
import ec.edu.uteq.sgac.concurso.seleccion.Correcciones.CambioDeResultado;
import ec.edu.uteq.sgac.concurso.seleccion.Correcciones.Convocatoria;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

/** Corrección de una verificación o de una admisión ya decidida, a cargo del coordinador (CU-30; RF-061, RN-27). */
@Service
public class CorreccionDeAdmision {
  private static final int MOTIVO_MAXIMO = 500;
  private static final String VERIFICACION = "VERIFICACION";

  /**
   * @param requisitos solo los que cambian
   * @param admitida cómo queda la postulación; nulo si solo cambia la verificación
   * @param motivo si la postulación deja de estar admitida, el estudiante lo podrá leer
   * @param resolucion obligatoria si los resultados ya se publicaron
   */
  @Schema(name = "CorreccionDeAdmision")
  public record Pedido(List<RequisitoVerificado> requisitos, @Schema(nullable = true) Boolean admitida, @Schema(nullable = true) String motivo, @Schema(nullable = true) Resolucion resolucion) {
    public Pedido {
      requisitos = requisitos == null ? List.of() : requisitos;
    }
  }

  private record Postulacion(int id, Estado estado, int idOferta, int idConvocatoria, boolean cerrada) {}

  private final JdbcClient jdbc;
  private final Revision revision;
  private final ConsultaRevision consulta;
  private final Correcciones correcciones;
  private final CambioDeEstado cambio;

  CorreccionDeAdmision(JdbcClient jdbc, Revision revision, ConsultaRevision consulta, Correcciones correcciones, CambioDeEstado cambio) {
    this.jdbc = jdbc;
    this.revision = revision;
    this.consulta = consulta;
    this.correcciones = correcciones;
    this.cambio = cambio;
  }

  /** Hace la corrección con las mismas reglas y la deshace. */
  @Transactional
  public List<CambioDeResultado> previa(int id, Pedido pedido) {
    TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
    Postulacion p = bloquear(id);
    Convocatoria c = correcciones.convocatoria(p.idConvocatoria());
    var errores = new Errores();
    revision.validar(errores, id, pedido.requisitos());
    errores.lanzar();
    return aplicar(p, c, pedido, "Vista previa", c.idResolucion());
  }

  @Transactional
  public void corregir(int id, Pedido pedido) {
    Postulacion p = bloquear(id);
    Convocatoria c = correcciones.convocatoria(p.idConvocatoria());
    var errores = new Errores();
    errores.texto(pedido.motivo(), MOTIVO_MAXIMO, "motivo", "Escribe el motivo de la corrección.");
    if (c.publicada()) Resoluciones.validar(errores, pedido.resolucion());
    revision.validar(errores, id, pedido.requisitos());
    errores.lanzar();
    aplicar(p, c, pedido, pedido.motivo().strip(), correcciones.autorizar(c, pedido.resolucion()));
  }

  private List<CambioDeResultado> aplicar(Postulacion p, Convocatoria c, Pedido pedido, String motivo, Integer resolucion) {
    var posible = ConsultaRevision.correccion(p.estado(), p.cerrada(), c.publicada());
    boolean estaba = p.estado() != Estado.NO_ADMITIDA;
    boolean cambiaAdmision = pedido.admitida() != null && pedido.admitida() != estaba;
    if (cambiaAdmision && !posible.admision()) {
      throw ReglaException.conflicto(estaba ? "No se presentó a la oposición: ya está fuera del concurso." : "La comisión ya cerró la calificación de esta asignatura: no se puede admitir a otra persona.");
    }
    List<RequisitoVerificado> nuevos = registrarVerificacion(p.id(), pedido.requisitos(), motivo, resolucion);
    if (nuevos.isEmpty() && !cambiaAdmision) throw ReglaException.conflicto("No hay cambios que corregir.");
    if (cambiaAdmision) correcciones.registrar(p.id(), VERIFICACION, "Admisión", admision(estaba), admision(!estaba), motivo, resolucion);
    revision.guardar(p.id(), nuevos);
    boolean queda = cambiaAdmision ? pedido.admitida() : estaba;
    if (queda && posible.admision()) {
      List<String> falta = ConsultaRevision.mayusculas(consulta.incumplidos(p.id()));
      if (!falta.isEmpty()) throw ReglaException.conflicto("No puede quedar admitida. " + String.join(". ", falta) + ".");
    }
    if (!cambiaAdmision) return List.of();
    List<CambioDeResultado> cambios = posible.enOrdenDeMerito() ? correcciones.excluir(p.id(), p.idOferta(), c, motivo, resolucion) : List.of();
    cambio.registrar(p.id(), queda ? Estado.ADMITIDA : Estado.NO_ADMITIDA, queda ? null : motivo);
    return cambios;
  }

  /** Deja constancia de lo que cambia de verdad y lo devuelve; todavía no lo guarda. */
  private List<RequisitoVerificado> registrarVerificacion(int id, List<RequisitoVerificado> pedidos, String motivo, Integer resolucion) {
    Map<Integer, Requisito> actuales = consulta.requisitos(id).stream().collect(Collectors.toMap(Requisito::id, Function.identity()));
    List<RequisitoVerificado> nuevos = new ArrayList<>();
    for (var v : pedidos) {
      Requisito r = actuales.get(v.id());
      String observacion = Revision.textoOpcional(v.observacion());
      if (r.resultado() == v.resultado() && Objects.equals(r.observacion(), observacion) && Objects.equals(r.idDocumento(), v.idDocumento())) continue;
      if (v.resultado() == null) throw ReglaException.campos(Map.of("requisitos[" + v.id() + "]", "Elige si cumple el requisito."));
      correcciones.registrar(id, VERIFICACION, "Requisito " + r.literal() + ") " + r.descripcion(), texto(r.resultado(), r.observacion()), texto(v.resultado(), observacion), motivo, resolucion);
      nuevos.add(v);
    }
    return nuevos;
  }

  private static String texto(Resultado resultado, String observacion) {
    String t = resultado == null ? "Sin verificar" : resultado == Resultado.CUMPLE ? "Cumple" : "No cumple";
    return observacion == null ? t : t + " (" + observacion + ")";
  }

  private static String admision(boolean admitida) {
    return admitida ? "Admitida" : "No admitida";
  }

  /** Bloquea en el mismo orden que el cierre de la asignatura: primero ella y después sus postulaciones. */
  private Postulacion bloquear(int id) {
    int oferta = jdbc.sql("""
        SELECT p.id_oferta FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
         WHERE p.id_postulacion = :id AND\s""" + ConsultaRevision.alcance()).param("id", id).param("ambito", ConsultaRevision.ambito()).query(Integer.class).optional()
        .orElseThrow(ConsultaRevision::noExiste);
    jdbc.sql("SELECT 1 FROM seleccion.oferta WHERE id_oferta = :id FOR UPDATE").param("id", oferta).query(Integer.class).single();
    jdbc.sql("SELECT id_postulacion FROM seleccion.postulacion WHERE id_oferta = :id ORDER BY id_postulacion FOR UPDATE").param("id", oferta).query(Integer.class).list();
    Postulacion p = jdbc.sql("SELECT p.id_postulacion AS id, p.estado, o.id_oferta, o.id_convocatoria, o.estado <> 'ACTIVA' AS cerrada FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) WHERE p.id_postulacion = :id")
        .param("id", id).query(Postulacion.class).single();
    if (p.estado() == Estado.ENVIADA) throw ReglaException.conflicto("La postulación sigue en revisión: cambia la verificación directamente.");
    if (ConsultaRevision.correccion(p.estado(), p.cerrada(), false) == null) throw ReglaException.conflicto("La postulación ya no participa en el concurso.");
    return p;
  }
}
