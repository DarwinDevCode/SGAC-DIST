package ec.edu.uteq.sgac.concurso.revision;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.EstadoDocumento;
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

/** Revisión de una postulación enviada (CU-20, CU-21; RF-014, RF-015). */
@Service
public class Revision {
  private static final int TEXTO_MAXIMO = 500;

  /** @param observacion obligatoria si el documento se observa */
  @Schema(name = "DocumentoRevisado")
  public record DocumentoRevisado(int id, EstadoDocumento estado, @Schema(nullable = true) String observacion) {}

  @Schema(name = "DecisionDeAval")
  public record DecisionDeAval(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Boolean favorable, @Schema(nullable = true) String observacion) {}

  private record Postulacion(int id, Estado estado, int idEstudiante, String asignatura, String convocatoria) {}

  private record Guardado(int id, String tipo, EstadoDocumento estado, String observacion) {}

  private record DocumentoObservado(int idPostulacion, String asignatura, String convocatoria, List<String> documentos, List<Integer> destinatarios) {}

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;

  Revision(JdbcClient jdbc, BandejaSalida bandeja) {
    this.jdbc = jdbc;
    this.bandeja = bandeja;
  }

  /** Guarda la revisión de uno o varios documentos. El estudiante recibe un solo aviso con todos los observados. */
  @Transactional
  public void documentos(int id, List<DocumentoRevisado> revisados) {
    Postulacion p = bloquear(id);
    Map<Integer, Guardado> vigentes = jdbc.sql("""
        SELECT d.id_documento AS id, t.nombre AS tipo, d.estado, d.observacion FROM seleccion.documento_postulacion d JOIN normativa.tipo_documento t USING (id_tipo_documento)
         WHERE d.id_postulacion = :id AND d.vigente""").param("id", id).query(Guardado.class).stream().collect(Collectors.toMap(Guardado::id, Function.identity()));
    if (!vigentes.keySet().containsAll(revisados.stream().map(DocumentoRevisado::id).toList())) {
      throw ReglaException.conflicto("El estudiante reemplazó un documento. Vuelve a abrir la postulación para revisarlo.");
    }
    var errores = new Errores();
    for (var r : revisados) {
      String campo = "documentos[" + r.id() + "]";
      errores.si(r.estado() == null || r.estado() == EstadoDocumento.PENDIENTE, campo, "Elige si lo apruebas o lo observas.");
      if (r.estado() == EstadoDocumento.OBSERVADO) errores.texto(r.observacion(), TEXTO_MAXIMO, campo, "Escribe qué debe corregir.");
    }
    errores.lanzar();
    List<String> observados = new ArrayList<>();
    for (var r : revisados) {
      Guardado anterior = vigentes.get(r.id());
      String observacion = r.estado() == EstadoDocumento.OBSERVADO ? r.observacion().strip() : null;
      if (anterior.estado() == r.estado() && Objects.equals(anterior.observacion(), observacion)) continue;
      jdbc.sql("UPDATE seleccion.documento_postulacion SET estado = :estado, observacion = :observacion, id_revisor = :revisor, revisado_en = now() WHERE id_documento = :id")
          .param("estado", r.estado().name()).param("observacion", observacion).param("revisor", UsuarioActual.obligatorio().id()).param("id", r.id()).update();
      if (observacion != null) observados.add(anterior.tipo());
    }
    if (!observados.isEmpty()) {
      bandeja.registrar(Topologia.DOCUMENTO_OBSERVADO, "seleccion.postulacion", id,
          new DocumentoObservado(id, p.asignatura(), p.convocatoria(), observados, List.of(p.idEstudiante())));
    }
  }

  /** El docente puede cambiarlo mientras la postulación siga en revisión. La auditoría conserva cada decisión (RNF-003). */
  @Transactional
  public void aval(int id, DecisionDeAval d) {
    bloquear(id);
    String observacion = textoOpcional(d.observacion());
    new Errores().si(d.favorable() == null, "favorable", "Elige una decisión.")
        .si(observacion != null && observacion.length() > TEXTO_MAXIMO, "observacion", "Usa hasta 500 caracteres.").lanzar();
    jdbc.sql("""
        INSERT INTO seleccion.aval_docente AS a (id_postulacion, id_docente, favorable, observacion) VALUES (:id, :docente, :favorable, :observacion)
        ON CONFLICT (id_postulacion) DO UPDATE SET id_docente = excluded.id_docente, favorable = excluded.favorable, observacion = excluded.observacion, registrado_en = now()
         WHERE (a.id_docente, a.favorable, a.observacion) IS DISTINCT FROM (excluded.id_docente, excluded.favorable, excluded.observacion)""")
        .param("id", id).param("docente", UsuarioActual.obligatorio().id()).param("favorable", d.favorable()).param("observacion", observacion).update();
  }

  private static String textoOpcional(String t) {
    return t == null || t.isBlank() ? null : t.strip();
  }

  /** El bloqueo impide que el estudiante desista o reemplace un documento mientras se guarda la revisión. */
  private Postulacion bloquear(int id) {
    Postulacion p = jdbc.sql("""
        SELECT p.id_postulacion AS id, p.estado, p.id_estudiante, a.nombre AS asignatura, c.nombre AS convocatoria
          FROM seleccion.postulacion p JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
          JOIN academico.asignatura a USING (id_asignatura)
         WHERE p.id_postulacion = :id AND\s""" + ConsultaRevision.alcance() + " FOR UPDATE OF p")
        .param("id", id).param("ambito", ConsultaRevision.ambito()).query(Postulacion.class).optional().orElseThrow(ConsultaRevision::noExiste);
    if (p.estado() != Estado.ENVIADA) throw ReglaException.conflicto("La postulación ya no está en revisión.");
    return p;
  }
}
