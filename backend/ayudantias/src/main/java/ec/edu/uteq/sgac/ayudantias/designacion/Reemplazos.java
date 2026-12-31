package ec.edu.uteq.sgac.ayudantias.designacion;

import ec.edu.uteq.sgac.ayudantias.designacion.ConsultaAyudantias.Estado;
import ec.edu.uteq.sgac.comun.archivos.Archivos;
import ec.edu.uteq.sgac.comun.archivos.Archivos.Formato;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

/**
 * Orden en que se ofrece el cupo que dejó un ayudante (CU-32; RF-036, RN-17). Solo se designa al primero disponible; si no acepta o no puede, se registra el motivo y le toca al siguiente.
 * Quién es el siguiente lo decide la base, en ayudantia.fn_siguiente_reemplazo.
 */
@Service
public class Reemplazos {
  private static final List<Formato> FORMATOS = List.of(Formato.PDF, Formato.JPG, Formato.PNG);
  private static final int MOTIVO_MAXIMO = 500;

  @Schema(name = "SituacionDeCandidato", enumAsRef = true)
  public enum Situacion { SIGUIENTE, EN_ESPERA, NO_DISPONIBLE, DESCARTADO, DESIGNADO }

  /** @param respaldo nombre del documento adjunto */
  @Schema(name = "Descarte")
  public record Descarte(String motivo, @Schema(nullable = true) String respaldo, String registradoPor, OffsetDateTime registradoEn) {}

  /** @param impedimento por qué no está disponible */
  @Schema(name = "CandidatoDeReemplazo")
  public record Candidato(int idPostulacion, String estudiante, int posicion, BigDecimal puntaje, Situacion situacion, @Schema(nullable = true) String impedimento,
      @Schema(nullable = true) Descarte descarte) {}

  /**
   * @param estudiante quien dejó el cupo
   * @param impedimento por qué ya no se puede designar a nadie; nulo si se puede
   */
  @Schema(name = "Reemplazos")
  public record Orden(String estudiante, String asignatura, String convocatoria, @Schema(nullable = true) String impedimento, List<Candidato> candidatos) {}

  @Schema(name = "NuevoDescarte")
  public record Nuevo(@Schema(nullable = true) String motivo) {}

  private record Cupo(int idOferta, int cupos, int idPeriodo, int maximo, boolean terminado, boolean ocupado, Integer siguiente) {}

  private record Fila(int idPostulacion, int idEstudiante, String estudiante, int posicion, BigDecimal puntaje, Integer idReemplazaA, String estadoAyudantia, String motivo, String respaldo,
      String registradoPor, OffsetDateTime registradoEn) {}

  private final JdbcClient jdbc;
  private final ConsultaAyudantias consulta;
  private final Archivos archivos;
  private final DataSize maximo;

  Reemplazos(JdbcClient jdbc, ConsultaAyudantias consulta, Archivos archivos, @Value("${sgac.ayudantias.evidencias.maximo}") DataSize maximo) {
    this.jdbc = jdbc;
    this.consulta = consulta;
    this.archivos = archivos;
    this.maximo = maximo;
  }

  /** Los demás del mismo concurso que alcanzaron el mínimo. Se conserva después de ocupar el cupo, para que se vea por qué fue de quien es. */
  @Transactional(readOnly = true)
  public Orden obtener(int id) {
    var d = consulta.obtener(id);
    if (d.estado() != Estado.FINALIZADA_ANTICIPADA && d.estado() != Estado.TERMINADA_PERDIDA) throw ReglaException.conflicto("Solo se reemplaza a quien terminó antes de tiempo.");
    Cupo cupo = cupo(id);
    var filas = jdbc.sql("""
        SELECT p.id_postulacion, p.id_estudiante, u.nombres || ' ' || u.apellidos AS estudiante, r.posicion, r.puntaje_total AS puntaje, x.id_reemplaza_a, x.estado AS estado_ayudantia, d.motivo,
               (SELECT nombre_original FROM soporte.archivo f WHERE f.id_archivo = d.id_archivo) AS respaldo,
               (SELECT concat_ws(' ', q.titulo, q.nombres, q.apellidos) FROM seguridad.usuario q WHERE q.id_usuario = d.id_registrado_por) AS registrado_por, d.registrado_en
          FROM seleccion.postulacion p JOIN seleccion.resultado r USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
          JOIN normativa.version_normativa n USING (id_version) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
          LEFT JOIN ayudantia.ayudantia x ON x.id_postulacion = p.id_postulacion LEFT JOIN ayudantia.candidato_descartado d ON d.id_postulacion = p.id_postulacion AND d.id_ayudantia = :id
         WHERE p.id_oferta = :oferta AND x.id_ayudantia IS DISTINCT FROM :id AND (p.estado = 'NO_GANADORA' AND r.puntaje_total >= n.puntaje_minimo OR x.id_reemplaza_a = :id OR d.motivo IS NOT NULL)
         ORDER BY r.posicion, p.id_postulacion""").param("id", id).param("oferta", cupo.idOferta()).query(Fila.class).list();
    return new Orden(d.estudiante(), d.asignatura(), d.convocatoria(), impedimento(cupo), filas.stream().map(f -> candidato(f, id, cupo)).toList());
  }

  /** El candidato al que le toca no acepta o no puede. Le toca al siguiente. */
  @Transactional
  public void descartar(int id, int idPostulacion, Nuevo n, MultipartFile respaldo) {
    exigirTurnoAbierto(id);
    if (!Integer.valueOf(idPostulacion).equals(cupo(id).siguiente())) throw ReglaException.conflicto("A ese estudiante no le toca este cupo. Vuelve a abrir la lista.");
    new Errores().texto(n.motivo(), MOTIVO_MAXIMO, "motivo", "Escribe el motivo.").lanzar();
    jdbc.sql("INSERT INTO ayudantia.candidato_descartado (id_ayudantia, id_postulacion, motivo, id_archivo, id_registrado_por) VALUES (:id, :postulacion, :motivo, :archivo, :quien)")
        .param("id", id).param("postulacion", idPostulacion).param("motivo", n.motivo().strip()).param("archivo", respaldo == null ? null : guardar(respaldo))
        .param("quien", UsuarioActual.obligatorio().id()).update();
  }

  /** Corrige un registro equivocado: el candidato recupera su lugar mientras el cupo siga libre. La auditoría conserva lo registrado. */
  @Transactional
  public void restituir(int id, int idPostulacion) {
    exigirTurnoAbierto(id);
    Integer archivo = archivoDe(id, idPostulacion);
    jdbc.sql("DELETE FROM ayudantia.candidato_descartado WHERE id_ayudantia = :id AND id_postulacion = :postulacion").param("id", id).param("postulacion", idPostulacion).update();
    if (archivo != null) archivos.eliminar(archivo);
  }

  @Transactional(readOnly = true)
  public Archivos.Contenido respaldo(int id, int idPostulacion) {
    consulta.obtener(id);
    Integer archivo = archivoDe(id, idPostulacion);
    if (archivo == null) throw ReglaException.noEncontrado("No se adjuntó un documento.");
    return archivos.leer(archivo);
  }

  private void exigirTurnoAbierto(int id) {
    // El mismo bloqueo de una designación: mientras se registra, nadie ocupa el cupo
    jdbc.sql("SELECT 1 FROM seleccion.oferta WHERE id_oferta = (SELECT id_oferta FROM ayudantia.ayudantia JOIN seleccion.postulacion USING (id_postulacion) WHERE id_ayudantia = :id) FOR NO KEY UPDATE")
        .param("id", id).query(Integer.class).optional();
    String impedimento = obtener(id).impedimento();
    if (impedimento != null) throw ReglaException.conflicto(impedimento);
  }

  private Integer archivoDe(int id, int idPostulacion) {
    record Guardado(Integer idArchivo) {}
    return jdbc.sql("SELECT id_archivo FROM ayudantia.candidato_descartado WHERE id_ayudantia = :id AND id_postulacion = :postulacion").param("id", id).param("postulacion", idPostulacion)
        .query(Guardado.class).optional().orElseThrow(() -> ReglaException.noEncontrado("Ese registro ya no existe.")).idArchivo();
  }

  private Cupo cupo(int id) {
    return jdbc.sql("""
        SELECT o.id_oferta, o.cupos, c.id_periodo, n.max_ayudantias AS maximo, t.fecha_fin < soporte.fn_fecha_local() AS terminado,
               EXISTS (SELECT 1 FROM ayudantia.ayudantia x WHERE x.id_reemplaza_a = a.id_ayudantia) AS ocupado, ayudantia.fn_siguiente_reemplazo(a.id_ayudantia) AS siguiente
          FROM ayudantia.ayudantia a JOIN seleccion.postulacion p USING (id_postulacion) JOIN seleccion.oferta o USING (id_oferta) JOIN seleccion.convocatoria c USING (id_convocatoria)
          JOIN normativa.version_normativa n USING (id_version) JOIN academico.periodo_academico t USING (id_periodo) WHERE a.id_ayudantia = :id""").param("id", id).query(Cupo.class).single();
  }

  private String impedimento(Cupo c) {
    if (c.ocupado()) return "El cupo ya se ocupó.";
    if (c.terminado()) return "El período ya terminó.";
    return consulta.cuposOcupados(c.idOferta(), c.cupos());
  }

  private Candidato candidato(Fila f, int id, Cupo c) {
    String impedimento = null;
    Situacion s;
    if (f.idReemplazaA() != null && f.idReemplazaA() == id) s = Situacion.DESIGNADO;
    else if (f.motivo() != null) s = Situacion.DESCARTADO;
    else if (c.siguiente() != null && c.siguiente() == f.idPostulacion()) s = Situacion.SIGUIENTE;
    else {
      impedimento = f.estadoAyudantia() == null ? consulta.maximoAlcanzado(f.idEstudiante(), c.idPeriodo(), c.maximo())
          : f.estadoAyudantia().equals(Estado.ACTIVA.name()) ? "Ya es ayudante de esta asignatura." : "Ya fue ayudante de esta asignatura en este concurso.";
      s = impedimento == null ? Situacion.EN_ESPERA : Situacion.NO_DISPONIBLE;
    }
    return new Candidato(f.idPostulacion(), f.estudiante(), f.posicion(), f.puntaje(), s, impedimento,
        f.motivo() == null ? null : new Descarte(f.motivo(), f.respaldo(), f.registradoPor(), f.registradoEn()));
  }

  private int guardar(MultipartFile m) {
    try {
      return archivos.guardar("reemplazos", m.getOriginalFilename(), m.getBytes(), FORMATOS, maximo, "archivo");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
