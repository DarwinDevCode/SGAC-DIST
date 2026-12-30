package ec.edu.uteq.sgac.concurso.seleccion;

import ec.edu.uteq.sgac.comun.errores.Errores;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.concurso.convocatorias.ConsultaConvocatorias.EstadoOferta;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Citacion;
import ec.edu.uteq.sgac.concurso.postulaciones.ConsultaPostulaciones.Estado;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tema sorteado, fecha y lugar de la oposición de cada postulante (CU-25; RF-022, RN-07). */
@Service
public class Citaciones {
  private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  @Schema(name = "CitacionDePostulante")
  public record CitacionDePostulante(int idPostulacion, String tema, OffsetDateTime fechaHora, String lugar) {}

  private record DatosEvento(int idPostulacion, String asignatura, String convocatoria, OffsetDateTime fechaHora, String lugar, String tema, List<Integer> destinatarios) {}

  private record Fila(int id, int idEstudiante, Estado estado, int orden, boolean calificada) {}

  private final JdbcClient jdbc;
  private final ConsultaSeleccion consulta;
  private final BandejaSalida bandeja;

  Citaciones(JdbcClient jdbc, ConsultaSeleccion consulta, BandejaSalida bandeja) {
    this.jdbc = jdbc;
    this.consulta = consulta;
    this.bandeja = bandeja;
  }

  /** Quien ya tenía citación la cambia y recibe otro aviso; el plazo se cuenta otra vez desde hoy. */
  @Transactional
  public void registrar(int idOferta, List<CitacionDePostulante> citaciones) {
    // Espera a una prórroga en curso, que bloquea la misma fila: después se lee la fecha con que quedó
    jdbc.sql("SELECT 1 FROM seleccion.oferta WHERE id_oferta = :id FOR SHARE").param("id", idOferta).query(Integer.class).optional();
    var o = consulta.oferta(idOferta);
    if (o.estado() != EstadoOferta.ACTIVA) throw ReglaException.conflicto("La calificación de esta asignatura ya se cerró.");
    if (!o.inscripcionCerrada()) throw ReglaException.conflicto("Podrás citar cuando termine la inscripción, el " + DIA.format(o.inscripcionHasta()) + ".");
    if (citaciones.isEmpty()) throw ReglaException.campos(Map.of("citaciones", "Indica a quién citar."));
    Map<Integer, Fila> filas = bloquear(idOferta);
    validar(citaciones, filas, LocalDate.now(ConsultaSeleccion.ZONA).plusDays(o.diasCitacion()));
    int usuario = ConsultaSeleccion.usuario();
    for (CitacionDePostulante c : citaciones) {
      var nueva = new Citacion(c.tema().strip(), c.fechaHora(), c.lugar().strip());
      if (igual(consulta.citacion(c.idPostulacion()), nueva)) continue;
      jdbc.sql("""
          INSERT INTO seleccion.oposicion (id_postulacion, tema, fecha_hora, lugar, id_registrado_por) VALUES (:id, :tema, :fecha, :lugar, :usuario)
          ON CONFLICT (id_postulacion) DO UPDATE SET tema = excluded.tema, fecha_hora = excluded.fecha_hora, lugar = excluded.lugar, id_registrado_por = excluded.id_registrado_por""")
          .param("id", c.idPostulacion()).param("tema", nueva.tema()).param("fecha", nueva.fechaHora()).param("lugar", nueva.lugar()).param("usuario", usuario).update();
      bandeja.registrar(Topologia.OPOSICION_CITADA, "seleccion.postulacion", c.idPostulacion(), new DatosEvento(c.idPostulacion(), o.asignatura(), o.convocatoria(), nueva.fechaHora(),
          nueva.lugar(), nueva.tema(), List.of(filas.get(c.idPostulacion()).idEstudiante())));
    }
  }

  private Map<Integer, Fila> bloquear(int idOferta) {
    jdbc.sql("SELECT id_postulacion FROM seleccion.postulacion WHERE id_oferta = :id ORDER BY id_postulacion FOR UPDATE").param("id", idOferta).query(Integer.class).list();
    return jdbc.sql("""
        SELECT p.id_postulacion AS id, p.id_estudiante, p.estado, row_number() OVER (ORDER BY p.enviada_en, p.id_postulacion) AS orden,
               EXISTS (SELECT 1 FROM seleccion.calificacion x JOIN normativa.rubro USING (id_rubro) JOIN normativa.componente_evaluacion USING (id_componente)
                        WHERE x.id_postulacion = p.id_postulacion AND modo_calificacion = 'PROMEDIO') AS calificada
          FROM seleccion.postulacion p WHERE p.id_oferta = :id""").param("id", idOferta).query(Fila.class).stream().collect(Collectors.toMap(Fila::id, Function.identity()));
  }

  /** Las que llegan juntas siguen el orden de inscripción; a una sola persona se le puede cambiar la fecha sin mover a las demás. */
  private static void validar(List<CitacionDePostulante> citaciones, Map<Integer, Fila> filas, LocalDate desde) {
    var errores = new Errores();
    CitacionDePostulante anterior = null;
    for (int i = 0; i < citaciones.size(); i++) {
      CitacionDePostulante c = citaciones.get(i);
      String campo = "citaciones[" + i + "].";
      Fila f = filas.get(c.idPostulacion());
      errores.texto(c.tema(), 300, campo + "tema", "Escribe el tema sorteado.").texto(c.lugar(), 150, campo + "lugar", "Escribe el lugar.");
      errores.si(f == null || f.estado() != Estado.ADMITIDA, campo + "tema", "Solo se cita a postulantes admitidos.")
          .si(f != null && f.calificada(), campo + "fechaHora", "Su oposición ya tiene calificaciones.");
      if (c.fechaHora() == null) {
        errores.si(true, campo + "fechaHora", "Elige la fecha y la hora.");
        continue;
      }
      errores.si(c.fechaHora().atZoneSameInstant(ConsultaSeleccion.ZONA).toLocalDate().isBefore(desde), campo + "fechaHora", "La primera fecha posible es el " + DIA.format(desde) + ".");
      if (anterior != null && f != null && filas.containsKey(anterior.idPostulacion())) {
        boolean ordenadas = f.orden() > filas.get(anterior.idPostulacion()).orden() && c.fechaHora().isAfter(anterior.fechaHora());
        errores.si(!ordenadas, campo + "fechaHora", "La oposición sigue el orden de inscripción: debe ir después de la anterior.");
      }
      anterior = c;
    }
    errores.lanzar();
  }

  private static boolean igual(Citacion a, Citacion b) {
    return a != null && a.tema().equals(b.tema()) && a.lugar().equals(b.lugar()) && a.fechaHora().isEqual(b.fechaHora());
  }
}
