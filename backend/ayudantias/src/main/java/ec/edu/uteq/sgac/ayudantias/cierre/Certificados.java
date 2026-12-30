package ec.edu.uteq.sgac.ayudantias.cierre;

import ec.edu.uteq.sgac.comun.archivos.Archivos;
import ec.edu.uteq.sgac.comun.documentos.Plantilla;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Certificado de cumplimiento (CU-44; RF-039). Se genera con la plantilla vigente cuando el ayudante lo pide por primera vez; desde entonces es siempre el mismo. */
@Service
public class Certificados {
  private static final Logger REGISTRO = LoggerFactory.getLogger(Certificados.class);
  private static final SecureRandom AZAR = new SecureRandom();
  /** Sin caracteres que se confundan al leerlos impresos. */
  private static final String SIGNOS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
  private static final int LARGO = 10;

  private record Estado(Boolean favorable, boolean autorizado, boolean emitido) {}

  private record Formato(int id, String contenido) {}

  private record Fila(String estudiante, String asignatura, String carrera, String unidad, String periodo, String docente, LocalDate desde, LocalDate hasta, BigDecimal horas, String autoridad,
      OffsetDateTime autorizadoEn, String organo, String numero, LocalDate fechaResolucion) {}

  private final JdbcClient jdbc;
  private final Expediente expediente;
  private final Archivos archivos;

  Certificados(JdbcClient jdbc, Expediente expediente, Archivos archivos) {
    this.jdbc = jdbc;
    this.expediente = expediente;
    this.archivos = archivos;
  }

  /** Si ya se emitió, no cambia nada. */
  @Transactional
  public void emitir(int id) {
    // El bloqueo fija las horas: ninguna actividad se aprueba ni se observa mientras se emite
    var a = expediente.bloquear(id);
    Estado e = jdbc.sql("""
        SELECT i.favorable, f.id_ayudantia IS NOT NULL AS autorizado, f.emitido_en IS NOT NULL AS emitido FROM ayudantia.ayudantia a
          LEFT JOIN ayudantia.informe_final i USING (id_ayudantia) LEFT JOIN ayudantia.certificado f USING (id_ayudantia) WHERE id_ayudantia = :id""").param("id", id).query(Estado.class).single();
    String faltante = ConsultaCierre.faltante(a.estado(), e.favorable(), e.autorizado());
    if (faltante != null) throw ReglaException.conflicto(faltante);
    if (e.emitido()) return;
    Formato formato = jdbc.sql("SELECT id_plantilla AS id, contenido FROM normativa.plantilla_documento WHERE tipo = 'CERTIFICADO' AND vigente ORDER BY numero_version DESC LIMIT 1")
        .query(Formato.class).optional().orElseThrow(() -> {
          REGISTRO.error("No hay una plantilla vigente del certificado: revisa los eventos de Concurso");
          return ReglaException.conflicto("El certificado aún no puede generarse. Inténtalo más tarde.");
        });
    Fila f = fila(id);
    String codigo = codigo();
    byte[] pdf = Plantilla.pdf(formato.contenido(), datos(f, codigo, a.hoy()));
    int archivo = archivos.guardarGenerado("certificados", "Certificado " + f.asignatura() + ".pdf", pdf, UsuarioActual.obligatorio().id());
    jdbc.sql("UPDATE ayudantia.certificado SET codigo = :codigo, emitido_en = now(), horas_certificadas = :horas, id_plantilla = :plantilla, id_archivo = :archivo WHERE id_ayudantia = :id")
        .param("codigo", codigo).param("horas", f.horas()).param("plantilla", formato.id()).param("archivo", archivo).param("id", id).update();
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido leer(int id) {
    expediente.obtener(id);
    return archivos.leer(jdbc.sql("SELECT id_archivo FROM ayudantia.certificado WHERE id_ayudantia = :id AND id_archivo IS NOT NULL").param("id", id).query(Integer.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("El certificado todavía no se ha emitido.")));
  }

  private Fila fila(int id) {
    return jdbc.sql("""
        SELECT u.nombres || ' ' || u.apellidos AS estudiante, s.nombre AS asignatura, k.nombre AS carrera, n.nombre AS unidad, t.nombre AS periodo,
               (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM seguridad.usuario d WHERE d.id_usuario = i.id_docente) AS docente, a.fecha_inicio AS desde,
               least(t.fecha_fin, z.fecha) AS hasta, (SELECT coalesce(sum(x.horas), 0) FROM ayudantia.actividad x WHERE x.id_ayudantia = a.id_ayudantia AND x.estado = 'APROBADA') AS horas,
               (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM seguridad.usuario d WHERE d.id_usuario = f.id_autorizado_por) AS autoridad, f.autorizado_en,
               r.organo, r.numero, r.fecha AS fecha_resolucion
          FROM ayudantia.ayudantia a JOIN ayudantia.informe_final i USING (id_ayudantia) JOIN ayudantia.certificado f USING (id_ayudantia) JOIN seleccion.postulacion p USING (id_postulacion)
          JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura s USING (id_asignatura)
          JOIN academico.periodo_academico t USING (id_periodo) JOIN academico.carrera k ON k.id_carrera = c.id_carrera JOIN academico.unidad_academica n USING (id_unidad)
          JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante LEFT JOIN ayudantia.terminacion z ON z.id_ayudantia = a.id_ayudantia
          LEFT JOIN soporte.resolucion r ON r.id_resolucion = f.id_resolucion
         WHERE a.id_ayudantia = :id""").param("id", id).query(Fila.class).single();
  }

  private static Map<String, Object> datos(Fila f, String codigo, LocalDate hoy) {
    Map<String, Object> d = new HashMap<>(Map.of("unidad", f.unidad(), "estudiante", f.estudiante(), "asignatura", f.asignatura(), "carrera", f.carrera(), "periodo", f.periodo(), "docente", f.docente()));
    d.put("desde", Fechas.enLetras(f.desde()));
    d.put("hasta", Fechas.enLetras(f.hasta()));
    d.put("horas", f.horas().stripTrailingZeros().toPlainString().replace('.', ','));
    d.put("autoridad", f.autoridad());
    d.put("fechaAutorizacion", Fechas.enLetras(Fechas.local(f.autorizadoEn())));
    d.put("resolucion", f.numero() == null ? "" : f.organo() + ", resolución " + f.numero() + " del " + Fechas.enLetras(f.fechaResolucion()));
    d.put("fechaEmision", Fechas.enLetras(hoy));
    d.put("codigo", codigo);
    return d;
  }

  private static String codigo() {
    return AZAR.ints(LARGO, 0, SIGNOS.length()).mapToObj(SIGNOS::charAt).collect(StringBuilder::new, StringBuilder::append, StringBuilder::append).toString();
  }
}
