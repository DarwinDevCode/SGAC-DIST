package ec.edu.uteq.sgac.concurso.revision;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.postulaciones.CambioDeEstado;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.EstadoDocumento;
import ec.edu.uteq.sgac.concurso.revision.ConsultaRevision.Resultado;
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

/** Revisión de una postulación enviada (CU-20 a CU-22; RF-014 a RF-016). */
@Service
public class Revision {
  private static final int TEXTO_MAXIMO = 500;

  /** @param observacion obligatoria si el documento se observa */
  @Schema(name = "DocumentoRevisado")
  public record DocumentoRevisado(int id, EstadoDocumento estado, @Schema(nullable = true) String observacion) {}

  @Schema(name = "DecisionDeAval")
  public record DecisionDeAval(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Boolean favorable, @Schema(nullable = true) String observacion) {}

  /** @param resultado nulo para dejarlo sin verificar */
  @Schema(name = "RequisitoVerificado")
  public record RequisitoVerificado(int id, @Schema(nullable = true) Resultado resultado, @Schema(nullable = true) String observacion, @Schema(nullable = true) Integer idDocumento) {}

  /** @param motivo obligatorio si no se admite */
  @Schema(name = "DecisionDeAdmision")
  public record DecisionDeAdmision(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Boolean admitida, @Schema(nullable = true) String motivo) {}

  private record Aplicable(int id, boolean esAval) {}

  private record Postulacion(int id, Estado estado, int idEstudiante, String asignatura, String convocatoria) {}

  private record Guardado(int id, String tipo, EstadoDocumento estado, String observacion) {}

  private record DocumentoObservado(int idPostulacion, String asignatura, String convocatoria, List<String> documentos, List<Integer> destinatarios) {}

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;
  private final CambioDeEstado cambio;
  private final ConsultaRevision consulta;

  Revision(JdbcClient jdbc, BandejaSalida bandeja, CambioDeEstado cambio, ConsultaRevision consulta) {
    this.jdbc = jdbc;
    this.bandeja = bandeja;
    this.cambio = cambio;
    this.consulta = consulta;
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

  /** Guarda lo verificado hasta ahora; puede completarse en varias veces. Solo registra lo que cambia, con quién y cuándo (RNF-007). */
  @Transactional
  public void requisitos(int id, List<RequisitoVerificado> verificados) {
    bloquear(id);
    var errores = new Errores();
    validar(errores, id, verificados);
    errores.lanzar();
    guardar(id, verificados);
  }

  void validar(Errores errores, int id, List<RequisitoVerificado> verificados) {
    Map<Integer, Aplicable> aplicables = jdbc.sql("""
        SELECT r.id_requisito AS id, r.responsable = 'DOCENTE' AS es_aval FROM seleccion.postulacion p JOIN normativa.requisito r ON r.id_version = seleccion.fn_version_postulacion(p.id_postulacion)
         WHERE p.id_postulacion = :id AND (r.condicion = 'SIEMPRE' OR p.practica_laboral)""").param("id", id).query(Aplicable.class).stream().collect(Collectors.toMap(Aplicable::id, Function.identity()));
    boolean avalFavorable = jdbc.sql("SELECT EXISTS (SELECT 1 FROM seleccion.aval_docente WHERE id_postulacion = :id AND favorable)").param("id", id).query(Boolean.class).single();
    List<Integer> documentos = jdbc.sql("SELECT id_documento FROM seleccion.documento_postulacion WHERE id_postulacion = :id").param("id", id).query(Integer.class).list();
    for (var v : verificados) {
      String campo = "requisitos[" + v.id() + "]";
      Aplicable r = aplicables.get(v.id());
      String observacion = textoOpcional(v.observacion());
      errores.si(r == null, campo, "Este requisito no se exige en la postulación.")
          .si(r != null && r.esAval() && v.resultado() == Resultado.CUMPLE && !avalFavorable, campo, "Necesita el aval favorable del docente.")
          .si(v.idDocumento() != null && !documentos.contains(v.idDocumento()), campo, "Elige un documento de esta postulación.")
          .si(observacion != null && observacion.length() > TEXTO_MAXIMO, campo, "Usa hasta 500 caracteres en la observación.");
    }
  }

  void guardar(int id, List<RequisitoVerificado> verificados) {
    for (var v : verificados) {
      if (v.resultado() == null) {
        jdbc.sql("DELETE FROM seleccion.verificacion_requisito WHERE id_postulacion = :id AND id_requisito = :requisito").param("id", id).param("requisito", v.id()).update();
        continue;
      }
      jdbc.sql("""
          INSERT INTO seleccion.verificacion_requisito AS v (id_postulacion, id_requisito, resultado, observacion, id_documento, id_verificador)
          VALUES (:id, :requisito, :resultado, :observacion, :documento, :verificador)
          ON CONFLICT (id_postulacion, id_requisito) DO UPDATE SET resultado = excluded.resultado, observacion = excluded.observacion, id_documento = excluded.id_documento,
                 id_verificador = excluded.id_verificador, verificado_en = now()
           WHERE (v.resultado, v.observacion, v.id_documento) IS DISTINCT FROM (excluded.resultado, excluded.observacion, excluded.id_documento)""")
          .param("id", id).param("requisito", v.id()).param("resultado", v.resultado().name()).param("observacion", textoOpcional(v.observacion()))
          .param("documento", v.idDocumento()).param("verificador", UsuarioActual.obligatorio().id()).update();
    }
  }

  /** Para admitir se exige todo lo verificado. Para no admitir basta el motivo, que el estudiante podrá leer (CU-22, A1). */
  @Transactional
  public void decidir(int id, DecisionDeAdmision d) {
    bloquear(id);
    var errores = new Errores().si(d.admitida() == null, "admitida", "Elige el resultado.");
    if (Boolean.FALSE.equals(d.admitida())) errores.texto(d.motivo(), TEXTO_MAXIMO, "motivo", "Escribe el motivo.");
    errores.lanzar();
    if (!d.admitida()) {
      cambio.registrar(id, Estado.NO_ADMITIDA, d.motivo().strip());
      return;
    }
    List<String> falta = consulta.faltaParaAdmitir(id);
    if (!falta.isEmpty()) throw ReglaException.conflicto("Todavía no puedes admitirla. " + String.join(". ", falta) + ".");
    cambio.registrar(id, Estado.ADMITIDA, null);
  }

  static String textoOpcional(String t) {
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
