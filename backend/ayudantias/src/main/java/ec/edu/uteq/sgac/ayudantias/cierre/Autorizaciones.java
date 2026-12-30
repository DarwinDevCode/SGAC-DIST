package ec.edu.uteq.sgac.ayudantias.cierre;

import ec.edu.uteq.sgac.ayudantias.designacion.Alcance;
import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.resoluciones.Resoluciones;
import ec.edu.uteq.sgac.comun.resoluciones.Resoluciones.Resolucion;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.TreeSet;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** El Decano autoriza los certificados de las ayudantías con informe final favorable (CU-43; RF-038, RN-20). */
@Service
public class Autorizaciones {
  private static final int POR_AUTORIZACION = 100;

  @Schema(name = "SituacionDeCertificado", enumAsRef = true)
  public enum Situacion { POR_AUTORIZAR, AUTORIZADO, EMITIDO }

  /** @param comentario el del informe final */
  @Schema(name = "CertificadoDeAyudantia")
  public record Resumen(int idAyudantia, String estudiante, String asignatura, String carrera, String periodo, BigDecimal horas, int actividadesSinAprobar, String docente,
      @Schema(nullable = true) String comentario, @Schema(nullable = true) OffsetDateTime autorizadoEn, @Schema(nullable = true) OffsetDateTime emitidoEn) {}

  /** @param resolucion la que las aprueba, si existe; vale para todas las elegidas */
  @Schema(name = "AutorizacionDeCertificados")
  public record Autorizacion(List<Integer> ayudantias, @Schema(nullable = true) Resolucion resolucion) {}

  private static final String CON_INFORME_FAVORABLE = """
      \sFROM ayudantia.informe_final i JOIN ayudantia.ayudantia a USING (id_ayudantia) JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta)
        JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.asignatura s USING (id_asignatura) JOIN academico.periodo_academico t USING (id_periodo)
        JOIN academico.carrera k ON k.id_carrera = c.id_carrera JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante LEFT JOIN ayudantia.certificado f ON f.id_ayudantia = a.id_ayudantia
       WHERE i.favorable AND\s""";

  private final JdbcClient jdbc;
  private final Resoluciones resoluciones;

  Autorizaciones(JdbcClient jdbc, Resoluciones resoluciones) {
    this.jdbc = jdbc;
    this.resoluciones = resoluciones;
  }

  @Transactional(readOnly = true)
  public Pagina<Resumen> listar(Situacion situacion, int pagina, int tamano) {
    String filtro = CON_INFORME_FAVORABLE + Alcance.condicion() + switch (situacion) {
      case POR_AUTORIZAR -> " AND f.id_ayudantia IS NULL";
      case AUTORIZADO -> " AND f.id_ayudantia IS NOT NULL AND f.emitido_en IS NULL";
      case EMITIDO -> " AND f.emitido_en IS NOT NULL";
    };
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    var valores = Alcance.valores();
    long total = jdbc.sql("SELECT count(*)" + filtro).params(valores).query(Long.class).single();
    var contenido = jdbc.sql("""
        SELECT a.id_ayudantia, u.apellidos || ' ' || u.nombres AS estudiante, s.nombre AS asignatura, k.nombre AS carrera, t.nombre AS periodo,
               coalesce(f.horas_certificadas, (SELECT sum(x.horas) FROM ayudantia.actividad x WHERE x.id_ayudantia = a.id_ayudantia AND x.estado = 'APROBADA'), 0) AS horas,
               (SELECT count(*) FROM ayudantia.actividad x WHERE x.id_ayudantia = a.id_ayudantia AND x.estado <> 'APROBADA') AS actividades_sin_aprobar,
               (SELECT concat_ws(' ', d.titulo, d.nombres, d.apellidos) FROM seguridad.usuario d WHERE d.id_usuario = i.id_docente) AS docente, i.comentario, f.autorizado_en, f.emitido_en
        """ + filtro + " ORDER BY " + (situacion == Situacion.POR_AUTORIZAR ? "i.registrado_en" : "f.autorizado_en DESC") + ", a.id_ayudantia LIMIT :filas OFFSET :desde")
        .params(valores).param("filas", filas).param("desde", (long) numero * filas).query(Resumen.class).list();
    return new Pagina<>(contenido, numero, filas, total);
  }

  /** Todas o ninguna. Cada una se registra, y se audita, por separado (OM-9). */
  @Transactional
  public void autorizar(Autorizacion n) {
    if (n.ayudantias() == null || n.ayudantias().isEmpty()) throw ReglaException.conflicto("Elige al menos una ayudantía.");
    var ids = new TreeSet<>(n.ayudantias());
    if (ids.size() > POR_AUTORIZACION) throw ReglaException.conflicto("Autoriza como máximo " + POR_AUTORIZACION + " certificados a la vez.");
    boolean conResolucion = Terminaciones.indicada(n.resolucion());
    if (conResolucion) {
      var errores = new Errores();
      Resoluciones.validar(errores, n.resolucion());
      errores.lanzar();
    }
    // Siempre en el mismo orden: dos autorizaciones a la vez no se bloquean entre sí
    jdbc.sql("SELECT 1 FROM ayudantia.ayudantia WHERE id_ayudantia IN (:ids) ORDER BY id_ayudantia FOR NO KEY UPDATE").param("ids", ids).query(Integer.class).list();
    int pendientes = jdbc.sql("SELECT count(*)" + CON_INFORME_FAVORABLE + Alcance.condicion() + " AND f.id_ayudantia IS NULL AND a.id_ayudantia IN (:ids)").params(Alcance.valores()).param("ids", ids)
        .query(Integer.class).single();
    if (pendientes != ids.size()) {
      throw ReglaException.conflicto(ids.size() == 1 ? "Esta ayudantía no espera autorización: no tiene un informe final favorable o ya se autorizó." : "Alguna de las elegidas ya no espera autorización. Vuelve a abrir la lista.");
    }
    Integer resolucion = conResolucion ? resoluciones.registrar(UsuarioActual.obligatorio().idUnidad(), n.resolucion(), null) : null;
    for (int id : ids) {
      jdbc.sql("INSERT INTO ayudantia.certificado (id_ayudantia, id_autorizado_por, id_resolucion) VALUES (:id, :quien, :resolucion)")
          .param("id", id).param("quien", UsuarioActual.obligatorio().id()).param("resolucion", resolucion).update();
    }
  }
}
