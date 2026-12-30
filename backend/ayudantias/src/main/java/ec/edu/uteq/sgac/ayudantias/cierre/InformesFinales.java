package ec.edu.uteq.sgac.ayudantias.cierre;

import ec.edu.uteq.sgac.ayudantias.designacion.ConsultaAyudantias.Estado;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Informe final del docente sobre el rendimiento del ayudante (CU-42; RF-037). Cierra la ayudantía que cumplió su período. */
@Service
public class InformesFinales {
  private static final int COMENTARIO_MAXIMO = 2000;

  @Schema(name = "NuevoInformeFinal")
  public record Nuevo(@Schema(nullable = true) Boolean favorable, @Schema(nullable = true) String comentario) {}

  private final JdbcClient jdbc;
  private final Expediente expediente;

  InformesFinales(JdbcClient jdbc, Expediente expediente) {
    this.jdbc = jdbc;
    this.expediente = expediente;
  }

  /** Puede corregirse hasta que el Decano autoriza el certificado (RN-20). */
  @Transactional
  public void registrar(int id, Nuevo n) {
    var a = expediente.bloquear(id);
    if (a.autorizada()) throw ReglaException.conflicto("El certificado ya fue autorizado: el informe final no cambia.");
    if (a.estado() == Estado.TERMINADA_PERDIDA) throw ReglaException.conflicto("La ayudantía terminó por pérdida: no lleva informe final.");
    if (a.estado() == Estado.ACTIVA && !a.hoy().isAfter(a.periodoHasta())) throw ReglaException.conflicto("Podrás registrarlo cuando termine el período, después del " + Fechas.DIA.format(a.periodoHasta()) + ".");
    boolean vacio = n.comentario() == null || n.comentario().isBlank();
    new Errores().si(n.favorable() == null, "favorable", "Indica si el rendimiento fue favorable.")
        .si(Boolean.FALSE.equals(n.favorable()) && vacio, "comentario", "Explica por qué no fue favorable.")
        .si(!vacio && n.comentario().strip().length() > COMENTARIO_MAXIMO, "comentario", "Usa como máximo " + COMENTARIO_MAXIMO + " caracteres.").lanzar();
    jdbc.sql("""
        INSERT INTO ayudantia.informe_final (id_ayudantia, id_docente, favorable, comentario) VALUES (:id, :docente, :favorable, :comentario)
        ON CONFLICT (id_ayudantia) DO UPDATE SET id_docente = excluded.id_docente, favorable = excluded.favorable, comentario = excluded.comentario, registrado_en = now()""")
        .param("id", id).param("docente", UsuarioActual.obligatorio().id()).param("favorable", n.favorable()).param("comentario", vacio ? null : n.comentario().strip()).update();
    if (a.estado() == Estado.ACTIVA) jdbc.sql("UPDATE ayudantia.ayudantia SET estado = 'FINALIZADA' WHERE id_ayudantia = :id").param("id", id).update();
  }
}
