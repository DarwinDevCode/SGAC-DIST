package ec.edu.uteq.sgac.concurso.postulaciones;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.concurso.archivos.Archivos;
import ec.edu.uteq.sgac.concurso.archivos.Archivos.Formato;
import ec.edu.uteq.sgac.concurso.normativa.Versiones;
import ec.edu.uteq.sgac.concurso.normativa.Versiones.Documento;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

/** Envío y desistimiento de la postulación de un estudiante (CU-16, CU-19; RF-011 a RF-013, RF-059). */
@Service
public class Postulaciones {
  private static final BigDecimal HORAS_DE_LA_SEMANA = BigDecimal.valueOf(168);

  private record Oferta(int idConvocatoria, int idVersion, String estado, boolean practicaLaboral) {}

  private final JdbcClient jdbc;
  private final Inscripcion inscripcion;
  private final Versiones versiones;
  private final Archivos archivos;

  Postulaciones(JdbcClient jdbc, Inscripcion inscripcion, Versiones versiones, Archivos archivos) {
    this.jdbc = jdbc;
    this.inscripcion = inscripcion;
    this.versiones = versiones;
    this.archivos = archivos;
  }

  /** Registra los datos y los documentos juntos: si algo falla, no queda nada guardado. */
  @Transactional
  public int enviar(DatosPostulacion d, List<MultipartFile> adjuntos) {
    int estudiante = UsuarioActual.obligatorio().id();
    // Dos envíos simultáneos de la misma persona se atienden uno después del otro (RN-04)
    jdbc.sql("SELECT id_estudiante FROM academico.estudiante WHERE id_estudiante = :id FOR UPDATE").param("id", estudiante).query(Integer.class).optional()
        .orElseThrow(() -> ReglaException.conflicto("Tu cuenta no está registrada como estudiante. Solicita al administrador que la corrija."));
    Oferta oferta = oferta(d.idOferta());
    inscripcion.exigir(oferta.idConvocatoria(), estudiante);
    if (!oferta.estado().equals("ACTIVA")) throw ReglaException.conflicto("La asignatura ya no forma parte de la convocatoria.");
    Map<Integer, Documento> exigidos = versiones.obtener(oferta.idVersion()).documentos().stream().collect(Collectors.toMap(Documento::id, Function.identity()));
    comprobar(d, adjuntos, exigidos);

    int id = jdbc.sql("""
        INSERT INTO seleccion.postulacion (id_oferta, id_estudiante, id_carrera, semestre, porcentaje_malla, calificacion_asignatura, horas_disponibles, practica_laboral)
        VALUES (:oferta, :estudiante, :carrera, :semestre, :malla, :calificacion, :horas, :practica) RETURNING id_postulacion""")
        .param("oferta", d.idOferta()).param("estudiante", estudiante).param("carrera", d.idCarrera()).param("semestre", d.semestre())
        .param("malla", d.porcentajeMalla()).param("calificacion", d.calificacion()).param("horas", d.horasDisponibles())
        // Si la modalidad ya es práctica laboral, se exigen sus requisitos aunque no lo declare
        .param("practica", d.practicaLaboral() || oferta.practicaLaboral()).query(Integer.class).single();
    for (int i = 0; i < adjuntos.size(); i++) guardarDocumento(id, exigidos.get(d.documentos().get(i)), adjuntos.get(i));
    return id;
  }

  /** Solo antes de la citación a la oposición. Deja de contar para el máximo, así que puede volver a postular si la inscripción sigue abierta. */
  @Transactional
  public void desistir(int id, String motivo) {
    String texto = motivo == null || motivo.isBlank() ? null : motivo.strip();
    new Errores().si(texto != null && texto.length() > 500, "motivo", "Usa hasta 500 caracteres.").lanzar();
    // El bloqueo evita que lo citen o lo admitan mientras desiste
    String estado = jdbc.sql("SELECT estado FROM seleccion.postulacion WHERE id_postulacion = :id AND id_estudiante = :estudiante FOR UPDATE")
        .param("id", id).param("estudiante", UsuarioActual.obligatorio().id()).query(String.class).optional().orElseThrow(ConsultaPostulaciones::noExiste);
    if (!estado.equals("ENVIADA") && !estado.equals("ADMITIDA")) throw ReglaException.conflicto("Ya no puedes desistir de esta postulación.");
    boolean citada = jdbc.sql("SELECT EXISTS (SELECT 1 FROM seleccion.oposicion WHERE id_postulacion = :id)").param("id", id).query(Boolean.class).single();
    if (citada) throw ReglaException.conflicto("Ya no puedes desistir porque te citaron a la oposición.");
    jdbc.sql("UPDATE seleccion.postulacion SET estado = 'DESISTIDA', motivo_estado = :motivo, revision = revision + 1 WHERE id_postulacion = :id")
        .param("motivo", texto).param("id", id).update();
  }

  private void guardarDocumento(int idPostulacion, Documento tipo, MultipartFile adjunto) {
    byte[] contenido;
    try {
      contenido = adjunto.getBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    int archivo = archivos.guardar("postulaciones", adjunto.getOriginalFilename(), contenido, tipo.formatos().stream().map(Formato::valueOf).toList(),
        DataSize.ofKilobytes(tipo.tamanoMaximoKb()), campo(tipo.id()));
    jdbc.sql("INSERT INTO seleccion.documento_postulacion (id_postulacion, id_tipo_documento, id_archivo) VALUES (:postulacion, :tipo, :archivo)")
        .param("postulacion", idPostulacion).param("tipo", tipo.id()).param("archivo", archivo).update();
  }

  /** El bloqueo impide que la asignatura se retire o que la convocatoria cambie mientras se registra la postulación. */
  private Oferta oferta(int id) {
    return jdbc.sql("""
        SELECT o.id_convocatoria, c.id_version, o.estado, m.practica_laboral
          FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN normativa.modalidad m USING (id_modalidad)
         WHERE o.id_oferta = :id AND c.estado <> 'BORRADOR' FOR SHARE OF o, c""").param("id", id).query(Oferta.class).optional()
        .orElseThrow(() -> ReglaException.noEncontrado("La asignatura no está en una convocatoria publicada."));
  }

  private void comprobar(DatosPostulacion d, List<MultipartFile> adjuntos, Map<Integer, Documento> exigidos) {
    if (d.documentos().size() != adjuntos.size() || !exigidos.keySet().containsAll(d.documentos()) || new HashSet<>(d.documentos()).size() != adjuntos.size()) {
      throw ReglaException.campos(Map.of("documentos", "Los documentos no corresponden a los que pide la convocatoria."));
    }
    var e = new Errores()
        .si(d.idCarrera() == null || !carreraActiva(d.idCarrera()), "idCarrera", "Elige la carrera que cursas.")
        .si(d.semestre() == null || d.semestre() < 1 || d.semestre() > 12, "semestre", "Indica un semestre entre 1 y 12.")
        .si(!entre(d.porcentajeMalla(), BigDecimal.valueOf(100), 2), "porcentajeMalla", "Indica un porcentaje entre 0 y 100, con hasta dos decimales.")
        .si(!entre(d.calificacion(), BigDecimal.TEN, 2), "calificacion", "Indica una calificación entre 0 y 10, con hasta dos decimales.")
        .si(!entre(d.horasDisponibles(), HORAS_DE_LA_SEMANA, 1) || d.horasDisponibles().signum() == 0, "horasDisponibles", "Indica las horas semanales, con hasta un decimal.");
    exigidos.values().forEach(x -> e.si(x.obligatorio() && !d.documentos().contains(x.id()), campo(x.id()), "Adjunta el archivo."));
    e.lanzar();
  }

  private static boolean entre(BigDecimal n, BigDecimal maximo, int decimales) {
    return n != null && n.signum() >= 0 && n.compareTo(maximo) <= 0 && n.stripTrailingZeros().scale() <= decimales;
  }

  private boolean carreraActiva(int id) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM academico.carrera WHERE id_carrera = :id AND activo)").param("id", id).query(Boolean.class).single();
  }

  private static String campo(int idTipo) {
    return "documentos[" + idTipo + "]";
  }
}
