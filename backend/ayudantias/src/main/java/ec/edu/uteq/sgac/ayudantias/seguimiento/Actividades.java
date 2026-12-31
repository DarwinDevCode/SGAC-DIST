package ec.edu.uteq.sgac.ayudantias.seguimiento;

import ec.edu.uteq.sgac.ayudantias.designacion.Alcance;
import ec.edu.uteq.sgac.ayudantias.seguimiento.ConsultaActividades.Estado;
import ec.edu.uteq.sgac.ayudantias.seguimiento.ConsultaActividades.Modalidad;
import ec.edu.uteq.sgac.comun.archivos.Archivos;
import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

/** Registro de actividades del ayudante y su validación por el docente (CU-35 y CU-36; RF-029, RF-030, RN-21). */
@Service
public class Actividades {
  private static final List<Archivos.Formato> FORMATOS = List.of(Archivos.Formato.PDF, Archivos.Formato.JPG, Archivos.Formato.PNG);
  private static final int TEMA_MAXIMO = 300;
  private static final int DESCRIPCION_MAXIMO = 2000;
  static final int OBSERVACION_MAXIMO = 500;
  private static final int ASISTENTES_MAXIMO = 1000;
  private static final int POR_REVISION = 100;

  @Schema(name = "TipoDeActividad")
  public record Tipo(int id, String nombre) {}

  @Schema(name = "OpcionesDeActividad")
  public record Opciones(List<Tipo> tipos, List<String> formatos, double maximoMb, int maximoEvidencias) {}

  /**
   * @param idSesion la planificada que se realizó, si parte de una
   * @param conservar evidencias que se mantienen al corregir
   * @param revision con la que se leyó la actividad que se corrige
   */
  @Schema(name = "DatosActividad")
  public record DatosActividad(@Schema(nullable = true) Integer idSesion, @Schema(nullable = true) LocalDate fecha, @Schema(type = "string", nullable = true) LocalTime horaInicio,
      @Schema(type = "string", nullable = true) LocalTime horaFin, @Schema(nullable = true) Modalidad modalidad, @Schema(nullable = true) Integer idTipoActividad, String tema,
      @Schema(nullable = true) String descripcion, @Schema(nullable = true) Integer numAsistentes, @Schema(nullable = true) List<Integer> conservar, @Schema(nullable = true) Integer revision) {}

  /** @param revision con la que se leyó */
  @Schema(name = "ActividadRevisada")
  public record Revisada(int id, int revision) {}

  @Schema(name = "RevisionDeActividades")
  public record Revision(List<Revisada> actividades, @Schema(allowableValues = {"APROBADA", "OBSERVADA"}) Estado decision, @Schema(nullable = true) String observacion) {}

  private record Guardada(int id, int idAyudantia, LocalDate fecha, Estado estado, int revision) {}

  private final JdbcClient jdbc;
  private final AyudantiaPropia ayudantias;
  private final Archivos archivos;
  private final DataSize maximo;
  private final int cantidad;

  Actividades(JdbcClient jdbc, AyudantiaPropia ayudantias, Archivos archivos, @Value("${sgac.ayudantias.evidencias.maximo}") DataSize maximo,
      @Value("${sgac.ayudantias.evidencias.cantidad}") int cantidad) {
    this.jdbc = jdbc;
    this.ayudantias = ayudantias;
    this.archivos = archivos;
    this.maximo = maximo;
    this.cantidad = cantidad;
  }

  @Transactional(readOnly = true)
  public Opciones opciones() {
    var tipos = jdbc.sql("SELECT id_tipo_actividad AS id, nombre FROM ayudantia.tipo_actividad WHERE activo ORDER BY id_tipo_actividad").query(Tipo.class).list();
    return new Opciones(tipos, FORMATOS.stream().map(Enum::name).toList(), maximo.toKilobytes() / 1024.0, cantidad);
  }

  @Transactional
  public int registrar(int idAyudantia, DatosActividad d, List<MultipartFile> nuevos) {
    var a = ayudantias.bloquear(idAyudantia);
    a.exigirActiva();
    validar(a, d, 0, nuevos.size());
    if (d.idSesion() != null && jdbc.sql("SELECT 1 FROM ayudantia.sesion s WHERE id_sesion = :sesion AND id_ayudantia = :id AND NOT EXISTS (SELECT 1 FROM ayudantia.actividad x WHERE x.id_sesion = s.id_sesion)")
        .param("sesion", d.idSesion()).param("id", a.id()).query(Integer.class).optional().isEmpty()) {
      throw ReglaException.conflicto("Esa actividad planificada ya se registró o cambió. Vuelve a abrir tu planificación.");
    }
    int id = jdbc.sql("""
        INSERT INTO ayudantia.actividad (id_ayudantia, id_sesion, id_tipo_actividad, fecha, hora_inicio, hora_fin, modalidad, tema, descripcion, num_asistentes)
        VALUES (:ayudantia, :sesion, :tipo, :fecha, :inicio, :fin, :modalidad, :tema, :descripcion, :asistentes) RETURNING id_actividad""")
        .param("ayudantia", a.id()).param("sesion", d.idSesion()).param("tipo", d.idTipoActividad()).param("fecha", d.fecha()).param("inicio", d.horaInicio()).param("fin", d.horaFin())
        .param("modalidad", d.modalidad().name()).param("tema", d.tema().strip()).param("descripcion", opcional(d.descripcion())).param("asistentes", d.numAsistentes()).query(Integer.class).single();
    adjuntar(id, nuevos);
    return id;
  }

  /** Corrige una actividad que no está aprobada. Vuelve a esperar la validación y conserva la última observación para el docente. */
  @Transactional
  public void corregir(int id, DatosActividad d, List<MultipartFile> nuevos) {
    var a = ayudantias.bloquear(ayudantiaDe(id));
    Guardada g = guardada(id);
    if (a.certificada()) throw ReglaException.conflicto("El certificado ya se emitió con las horas aprobadas.");
    if (g.estado() == Estado.APROBADA) throw ReglaException.conflicto("El docente ya aprobó esta actividad.");
    // Cambiarle la fecha para poder corregirla obligaría a registrar un día que no es el real
    ayudantias.informeAprobado(a, g.fecha()).ifPresent(i -> { throw ReglaException.conflicto(cerrada(i)); });
    if (d.revision() == null || d.revision() != g.revision()) throw ReglaException.conflicto("La actividad cambió mientras la editabas. Vuelve a abrirla.");
    var actuales = jdbc.sql("SELECT id_archivo FROM ayudantia.evidencia WHERE id_actividad = :id").param("id", id).query(Integer.class).list();
    var quitar = actuales.stream().filter(x -> d.conservar() == null || !d.conservar().contains(x)).toList();
    validar(a, d, id, actuales.size() - quitar.size() + nuevos.size());
    jdbc.sql("""
        UPDATE ayudantia.actividad SET id_tipo_actividad = :tipo, fecha = :fecha, hora_inicio = :inicio, hora_fin = :fin, modalidad = :modalidad, tema = :tema, descripcion = :descripcion,
               num_asistentes = :asistentes, estado = 'PENDIENTE', id_docente = NULL, revisada_en = NULL, revision = revision + 1 WHERE id_actividad = :id""")
        .param("tipo", d.idTipoActividad()).param("fecha", d.fecha()).param("inicio", d.horaInicio()).param("fin", d.horaFin()).param("modalidad", d.modalidad().name()).param("tema", d.tema().strip())
        .param("descripcion", opcional(d.descripcion())).param("asistentes", d.numAsistentes()).param("id", id).update();
    for (int archivo : quitar) {
      jdbc.sql("DELETE FROM ayudantia.evidencia WHERE id_actividad = :id AND id_archivo = :archivo").param("id", id).param("archivo", archivo).update();
      archivos.eliminar(archivo);
    }
    adjuntar(id, nuevos);
  }

  /** Aprueba u observa una o varias que esperan la validación. Lo aprobado es definitivo: son horas validadas (RN-21). Si una no puede revisarse, no se guarda ninguna; cada una queda en la auditoría por separado (OM-9). */
  @Transactional
  public void revisar(Revision r) {
    boolean observa = r.decision() == Estado.OBSERVADA;
    if (r.decision() == null || r.decision() == Estado.PENDIENTE || r.actividades() == null || r.actividades().isEmpty()) throw ReglaException.conflicto("Elige las actividades y la decisión.");
    if (r.actividades().size() > POR_REVISION) throw ReglaException.conflicto("Revisa como máximo " + POR_REVISION + " actividades a la vez.");
    if (observa) new Errores().texto(r.observacion(), OBSERVACION_MAXIMO, "observacion", "Escribe la observación para el ayudante.").lanzar();
    var ids = r.actividades().stream().map(Revisada::id).collect(Collectors.toCollection(java.util.TreeSet::new));
    // Siempre en el mismo orden: dos revisiones a la vez no se bloquean entre sí
    jdbc.sql("SELECT 1 FROM ayudantia.ayudantia WHERE id_ayudantia IN (SELECT id_ayudantia FROM ayudantia.actividad WHERE id_actividad IN (:ids)) ORDER BY id_ayudantia FOR NO KEY UPDATE")
        .param("ids", ids).query(Integer.class).list();
    int propias = jdbc.sql("SELECT count(*)" + ConsultaActividades.ACTIVIDADES + Alcance.condicion() + " AND x.id_actividad IN (:ids)").params(Alcance.valores()).param("ids", ids).query(Integer.class).single();
    if (propias != ids.size()) throw ReglaException.noEncontrado("La actividad no existe o ya no está a tu cargo.");
    for (var x : r.actividades()) {
      Guardada g = guardada(x.id());
      if (g.estado() == Estado.APROBADA) throw ReglaException.conflicto("La actividad del " + Horario.fecha(g.fecha()) + " ya está aprobada y no puede cambiar.");
      if (g.estado() != Estado.PENDIENTE || g.revision() != x.revision()) throw ReglaException.conflicto("La actividad del " + Horario.fecha(g.fecha()) + " cambió mientras la revisabas. Vuelve a abrirla.");
      if (!observa) exigirContable(g);
      // Un informe lista exactamente las actividades aprobadas de su período (RF-032): aprobado, ya no cambia
      record Informe(int id, boolean aprobado) {}
      Optional<Informe> informe = jdbc.sql("SELECT id_informe AS id, estado = 'APROBADO' AS aprobado FROM ayudantia.informe_labores WHERE id_ayudantia = :ayudantia AND :fecha BETWEEN desde AND hasta")
          .param("ayudantia", g.idAyudantia()).param("fecha", g.fecha()).query(Informe.class).optional();
      if (!observa && informe.filter(Informe::aprobado).isPresent()) {
        throw ReglaException.conflicto("El informe que incluye el " + Horario.fecha(g.fecha()) + " ya está aprobado: esta actividad ya no puede sumarse.");
      }
      jdbc.sql("""
          UPDATE ayudantia.actividad SET estado = :estado, observacion = :observacion, id_docente = :docente, revisada_en = now(), id_informe = :informe, revision = revision + 1
           WHERE id_actividad = :id""").param("estado", r.decision().name()).param("observacion", observa ? r.observacion().strip() : null).param("docente", UsuarioActual.obligatorio().id())
          .param("informe", observa ? null : informe.map(Informe::id).orElse(null)).param("id", g.id()).update();
    }
  }

  /** Con el certificado emitido las horas ya no cambian, y después de una terminación no hubo ayudantía. */
  private void exigirContable(Guardada g) {
    var a = ayudantias.obtener(g.idAyudantia());
    if (a.certificada()) throw ReglaException.conflicto("El certificado ya se emitió con las horas aprobadas.");
    if (g.fecha().isAfter(a.fin())) throw ReglaException.conflicto("La ayudantía terminó el " + Horario.fecha(a.fin()) + ": la actividad del " + Horario.fecha(g.fecha()) + " no puede aprobarse.");
  }

  static String cerrada(String informe) {
    return "El informe " + informe + " ya está aprobado: esta actividad quedó observada y no se suma.";
  }

  private void validar(AyudantiaPropia.Datos a, DatosActividad d, int id, int evidencias) {
    LocalDate hasta = a.hoy().isBefore(a.fin()) ? a.hoy() : a.fin();
    boolean fechaValida = d.fecha() != null && !d.fecha().isBefore(a.inicio()) && !d.fecha().isAfter(hasta);
    boolean horasValidas = d.horaInicio() != null && d.horaFin() != null && d.horaFin().isAfter(d.horaInicio());
    var errores = new Errores().si(d.fecha() == null, "fecha", "Indica la fecha.")
        .si(d.fecha() != null && d.fecha().isAfter(a.hoy()), "fecha", "No puede ser una fecha futura.")
        .si(!fechaValida, "fecha", "Debe estar entre el " + Horario.fecha(a.inicio()) + " y el " + Horario.fecha(hasta) + ".")
        .si(d.horaInicio() == null, "horaInicio", "Indica la hora.").si(d.horaFin() == null, "horaFin", "Indica la hora.")
        .si(d.horaInicio() != null && d.horaFin() != null && !horasValidas, "horaFin", "Debe ser después de la hora de inicio.")
        .si(d.modalidad() == null, "modalidad", "Elige la modalidad.")
        .si(d.idTipoActividad() == null || !tipoDisponible(d.idTipoActividad(), id), "idTipoActividad", "Elige el tipo de actividad.")
        .texto(d.tema(), TEMA_MAXIMO, "tema", "Escribe el tema.")
        .si(d.descripcion() != null && d.descripcion().strip().length() > DESCRIPCION_MAXIMO, "descripcion", "Usa como máximo " + DESCRIPCION_MAXIMO + " caracteres.")
        .si(d.numAsistentes() != null && (d.numAsistentes() < 0 || d.numAsistentes() > ASISTENTES_MAXIMO), "numAsistentes", "Escribe un número entre 0 y " + ASISTENTES_MAXIMO + ".")
        .si(evidencias > cantidad, "archivos", "Adjunta como máximo " + cantidad + " archivos.");
    if (fechaValida) {
      ayudantias.informeAprobado(a, d.fecha())
          .ifPresent(i -> errores.si(true, "fecha", "El informe " + i + " ya está aprobado: registra la actividad con su fecha real o consulta con tu docente."));
    }
    if (fechaValida && horasValidas) {
      record Otra(LocalTime inicio, LocalTime fin) {}
      jdbc.sql("""
          SELECT hora_inicio AS inicio, hora_fin AS fin FROM ayudantia.actividad WHERE id_ayudantia = :ayudantia AND id_actividad <> :id AND fecha = :fecha AND hora_inicio < :fin AND hora_fin > :inicio
           ORDER BY hora_inicio LIMIT 1""").param("ayudantia", a.id()).param("id", id).param("fecha", d.fecha()).param("inicio", d.horaInicio()).param("fin", d.horaFin()).query(Otra.class).optional()
          .ifPresent(o -> errores.si(true, "horaInicio", "Ya registraste una actividad " + new Horario(d.fecha(), o.inicio(), o.fin()).enTexto() + " ese día."));
    }
    errores.lanzar();
  }

  /** Un tipo que se dejó de usar se admite en la actividad que ya lo tenía. */
  private boolean tipoDisponible(int tipo, int idActividad) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM ayudantia.tipo_actividad y WHERE id_tipo_actividad = :tipo AND (activo OR EXISTS (SELECT 1 FROM ayudantia.actividad x WHERE x.id_actividad = :id AND x.id_tipo_actividad = y.id_tipo_actividad)))")
        .param("tipo", tipo).param("id", idActividad).query(Boolean.class).single();
  }

  private void adjuntar(int id, List<MultipartFile> nuevos) {
    for (int i = 0; i < nuevos.size(); i++) {
      try {
        MultipartFile m = nuevos.get(i);
        int archivo = archivos.guardar("evidencias", m.getOriginalFilename(), m.getBytes(), FORMATOS, maximo, "archivos[" + i + "]");
        jdbc.sql("INSERT INTO ayudantia.evidencia (id_actividad, id_archivo) VALUES (:id, :archivo)").param("id", id).param("archivo", archivo).update();
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
  }

  private int ayudantiaDe(int id) {
    return jdbc.sql("SELECT id_ayudantia FROM ayudantia.actividad WHERE id_actividad = :id").param("id", id).query(Integer.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La actividad no existe."));
  }

  private Guardada guardada(int id) {
    return jdbc.sql("SELECT id_actividad AS id, id_ayudantia, fecha, estado, revision FROM ayudantia.actividad WHERE id_actividad = :id").param("id", id).query(Guardada.class).single();
  }

  private static String opcional(String texto) {
    return texto == null || texto.isBlank() ? null : texto.strip();
  }
}
