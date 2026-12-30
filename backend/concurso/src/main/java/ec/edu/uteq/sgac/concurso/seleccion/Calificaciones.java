package ec.edu.uteq.sgac.concurso.seleccion;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.concurso.postulaciones.CambioDeEstado;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import ec.edu.uteq.sgac.concurso.seleccion.ConsultaSeleccion.Dato;
import ec.edu.uteq.sgac.concurso.seleccion.ConsultaSeleccion.Situacion;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Calculo;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Componente;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Modo;
import ec.edu.uteq.sgac.concurso.seleccion.Modelo.Rubro;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Calificación de méritos y de la oposición, e inasistencias (CU-24, CU-26; RF-021, RF-023, RF-054). */
@Service
public class Calificaciones {
  private static final int DESCRIPCION_MAXIMA = 120;
  private static final int DATOS_MAXIMOS = 30;

  /** @param datos una nota, una por semestre, una entrada por unidad o los puntos, según el cálculo del rubro */
  @Schema(name = "DatosDeRubro")
  public record DatosDeRubro(int idRubro, List<Dato> datos) {
    public DatosDeRubro {
      datos = datos == null ? List.of() : datos;
    }
  }

  private final JdbcClient jdbc;
  private final Modelo modelo;
  private final ConsultaSeleccion consulta;
  private final CambioDeEstado cambio;

  Calificaciones(JdbcClient jdbc, Modelo modelo, ConsultaSeleccion consulta, CambioDeEstado cambio) {
    this.jdbc = jdbc;
    this.modelo = modelo;
    this.consulta = consulta;
    this.cambio = cambio;
  }

  /** Registra el componente completo. Los puntos los calcula el servidor; se puede corregir hasta que se cierre la asignatura. */
  @Transactional
  public void registrar(int idPostulacion, int idComponente, List<DatosDeRubro> recibidos) {
    Situacion s = consulta.situacion(idPostulacion, true);
    Componente c = componente(s, idComponente);
    String impedimento = consulta.impedimento(s, c, consulta.citacion(idPostulacion));
    if (impedimento != null) throw ReglaException.conflicto(impedimento);
    var errores = new Errores();
    Map<Integer, List<Dato>> porRubro = validar(errores, s, c, recibidos);
    errores.lanzar();
    c.rubros().forEach(r -> guardar(s, c, r, porRubro.get(r.id())));
  }

  Componente componente(Situacion s, int idComponente) {
    return modelo.deVersion(s.idVersion()).stream().filter(x -> x.id() == idComponente).findFirst()
        .orElseThrow(() -> ReglaException.noEncontrado("Ese componente no es del modelo de evaluación de la convocatoria."));
  }

  /** Devuelve los datos de todos los rubros, listos para guardar si no hubo errores. */
  Map<Integer, List<Dato>> validar(Errores errores, Situacion s, Componente c, List<DatosDeRubro> recibidos) {
    Map<Integer, List<Dato>> porRubro = recibidos.stream().collect(Collectors.toMap(DatosDeRubro::idRubro, DatosDeRubro::datos, (a, b) -> b));
    List<Integer> documentos = jdbc.sql("SELECT id_documento FROM seleccion.documento_postulacion WHERE id_postulacion = :id").param("id", s.id()).query(Integer.class).list();
    Map<Integer, List<Dato>> validos = new HashMap<>();
    for (Rubro r : c.rubros()) {
      List<Dato> datos = porRubro.getOrDefault(r.id(), List.of());
      validar(errores, r, datos, documentos);
      validos.put(r.id(), completar(r, datos));
    }
    return validos;
  }

  /** Queda fuera del orden de mérito y no impide cerrar la asignatura. */
  @Transactional
  public void inasistencia(int idPostulacion) {
    Situacion s = consulta.situacion(idPostulacion, true);
    String impedimento = consulta.impideInasistencia(s, consulta.citacion(idPostulacion));
    if (impedimento != null) throw ReglaException.conflicto(impedimento);
    cambio.registrar(idPostulacion, Estado.NO_SE_PRESENTO, null);
  }

  private static void validar(Errores errores, Rubro r, List<Dato> datos, List<Integer> documentos) {
    String rubro = "rubros[" + r.id() + "]";
    boolean unSoloValor = r.calculo() == Calculo.RANGO || r.calculo() == Calculo.DIRECTO;
    errores.si(unSoloValor && datos.size() != 1, rubro, "Escribe el valor.")
        .si(r.calculo() == Calculo.RANGO_ACUMULADO && datos.isEmpty(), rubro, "Escribe al menos un valor.")
        .si(datos.size() > DATOS_MAXIMOS, rubro, "Registra como máximo " + DATOS_MAXIMOS + ".");
    for (int i = 0; i < datos.size(); i++) {
      Dato d = datos.get(i);
      String campo = unSoloValor ? rubro : rubro + "[" + i + "]";
      Puntos.rechazo(r, r.calculo() == Calculo.POR_UNIDAD ? BigDecimal.ONE : d.valor()).ifPresent(m -> errores.si(true, campo, m));
      if (r.calculo() == Calculo.POR_UNIDAD) errores.texto(d.descripcion(), DESCRIPCION_MAXIMA, campo, "Describe a qué corresponde.");
      errores.si(d.descripcion() != null && d.descripcion().strip().length() > DESCRIPCION_MAXIMA, campo, "Usa hasta " + DESCRIPCION_MAXIMA + " caracteres.")
          .si(d.idDocumento() != null && !documentos.contains(d.idDocumento()), campo, "Elige un documento de esta postulación.");
    }
  }

  private static List<Dato> completar(Rubro r, List<Dato> datos) {
    List<Dato> completos = new ArrayList<>();
    for (int i = 0; i < datos.size(); i++) {
      Dato d = datos.get(i);
      String descripcion = d.descripcion() == null || d.descripcion().isBlank() ? (r.calculo() == Calculo.RANGO_ACUMULADO ? "Semestre " + (i + 1) : "Valor") : d.descripcion().strip();
      completos.add(new Dato(descripcion, r.calculo() == Calculo.POR_UNIDAD ? BigDecimal.ONE : d.valor(), d.idDocumento()));
    }
    return completos;
  }

  /** En la calificación única se conserva la fila y cambia quién la registró; en el promedio, cada cargo tiene la suya y conserva a quien la puso. */
  void guardar(Situacion s, Componente c, Rubro r, List<Dato> completos) {
    BigDecimal puntos = Puntos.de(r, completos.stream().map(Dato::valor).toList());
    var actual = jdbc.sql("SELECT id_calificacion FROM seleccion.calificacion WHERE id_postulacion = :id AND id_rubro = :rubro" + (c.modo() == Modo.PROMEDIO ? " AND " + ConsultaSeleccion.MISMO_CARGO : ""))
        .param("id", s.id()).param("rubro", r.id()).param("integrante", s.idIntegrante()).query(Integer.class).optional();
    int id = actual.isPresent()
        ? jdbc.sql("UPDATE seleccion.calificacion SET puntos = :puntos, id_integrante = CASE WHEN :unica THEN :integrante ELSE id_integrante END, registrada_en = now() WHERE id_calificacion = :id RETURNING id_calificacion")
            .param("puntos", puntos).param("unica", c.modo() == Modo.UNICA).param("integrante", s.idIntegrante()).param("id", actual.get()).query(Integer.class).single()
        : jdbc.sql("INSERT INTO seleccion.calificacion (id_postulacion, id_rubro, id_integrante, puntos) VALUES (:id, :rubro, :integrante, :puntos) RETURNING id_calificacion")
            .param("id", s.id()).param("rubro", r.id()).param("integrante", s.idIntegrante()).param("puntos", puntos).query(Integer.class).single();
    if (r.calculo() == Calculo.DIRECTO) return;
    jdbc.sql("DELETE FROM seleccion.dato_calificacion WHERE id_calificacion = :id").param("id", id).update();
    for (int i = 0; i < completos.size(); i++) {
      Dato d = completos.get(i);
      jdbc.sql("INSERT INTO seleccion.dato_calificacion (id_calificacion, orden, descripcion, valor, id_documento) VALUES (:id, :orden, :descripcion, :valor, :documento)")
          .param("id", id).param("orden", i + 1).param("descripcion", d.descripcion()).param("valor", d.valor()).param("documento", d.idDocumento()).update();
    }
  }
}
