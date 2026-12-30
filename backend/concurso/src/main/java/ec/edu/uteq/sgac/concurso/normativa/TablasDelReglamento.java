package ec.edu.uteq.sgac.concurso.normativa;

import ec.edu.uteq.sgac.comun.archivos.Archivos.Formato;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Causal;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Cargo;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Componente;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Criterio;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Documento;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Modalidad;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Rango;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Requisito;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Responsable;
import ec.edu.uteq.sgac.concurso.normativa.Contenido.Rubro;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Lee y escribe el contenido de una versión, que ocupa once tablas. */
@Repository
class TablasDelReglamento {
  private static final String CONDICIONES = """
      nombre = :nombre, puntaje_minimo = :puntajeMinimo, max_postulaciones = :maxPostulaciones, max_ayudantias = :maxAyudantias, quorum_comision = :quorum, dias_inscripcion = :diasInscripcion,
      dias_citacion = :diasCitacion, minutos_exposicion = :minutosExposicion, minutos_preguntas = :minutosPreguntas, periodicidad_informe = :periodicidad, umbral_incumplimientos = :umbral,
      meses_inhabilitacion = :mesesInhabilitacion""";

  private record Condiciones(String nombre, BigDecimal puntajeMinimo, Integer maxPostulaciones, Integer maxAyudantias, Integer quorum, Integer diasInscripcion, Integer diasCitacion,
      Integer minutosExposicion, Integer minutosPreguntas, Contenido.Periodicidad periodicidad, Integer umbral, Integer mesesInhabilitacion) {}

  private final JdbcClient jdbc;

  TablasDelReglamento(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  Contenido leer(int id) {
    Condiciones c = jdbc.sql("""
        SELECT nombre, puntaje_minimo, max_postulaciones, max_ayudantias, quorum_comision AS quorum, dias_inscripcion, dias_citacion, minutos_exposicion, minutos_preguntas,
               periodicidad_informe AS periodicidad, umbral_incumplimientos AS umbral, meses_inhabilitacion FROM normativa.version_normativa WHERE id_version = :id""")
        .param("id", id).query(Condiciones.class).single();
    List<Requisito> requisitos = jdbc.sql("""
        SELECT literal, descripcion, articulo, obligatorio, condicion = 'PRACTICA_LABORAL' AS solo_practica_laboral, responsable FROM normativa.requisito WHERE id_version = :id ORDER BY literal""")
        .param("id", id).query(Requisito.class).list();
    List<Documento> documentos = jdbc.sql("""
        SELECT nombre, obligatorio, tamano_max_kb, ARRAY(SELECT formato FROM normativa.formato_documento f WHERE f.id_tipo_documento = d.id_tipo_documento),
               ARRAY(SELECT r.literal FROM normativa.requisito_documento JOIN normativa.requisito r USING (id_requisito) WHERE id_tipo_documento = d.id_tipo_documento)
          FROM normativa.tipo_documento d WHERE id_version = :id ORDER BY orden, nombre""").param("id", id)
        .query((f, i) -> new Documento(f.getString(1), f.getBoolean(2), f.getInt(3), Arrays.stream((String[]) f.getArray(4).getArray()).map(Formato::valueOf).toList(),
            List.of((String[]) f.getArray(5).getArray()))).list();
    List<Criterio> desempate = jdbc.sql("""
        SELECT d.descripcion, c.nombre AS componente FROM normativa.criterio_desempate d LEFT JOIN normativa.componente_evaluacion c USING (id_componente) WHERE d.id_version = :id ORDER BY d.orden""")
        .param("id", id).query(Criterio.class).list();
    return new Contenido(c.nombre(), c.puntajeMinimo(), c.maxPostulaciones(), c.maxAyudantias(), c.quorum(), c.diasInscripcion(), c.diasCitacion(), c.minutosExposicion(), c.minutosPreguntas(),
        c.periodicidad(), c.umbral(), c.mesesInhabilitacion(), requisitos, documentos, componentes(id), desempate,
        jdbc.sql("SELECT nombre, horas_min, horas_max, practica_laboral FROM normativa.modalidad WHERE id_version = :id ORDER BY id_modalidad").param("id", id).query(Modalidad.class).list(),
        jdbc.sql("SELECT nombre, descripcion, cantidad FROM normativa.cargo_comision WHERE id_version = :id ORDER BY id_cargo").param("id", id).query(Cargo.class).list(),
        jdbc.sql("SELECT tipo, descripcion, articulo FROM normativa.causal_terminacion WHERE id_version = :id ORDER BY tipo DESC, id_causal").param("id", id).query(Causal.class).list());
  }

  private List<Componente> componentes(int id) {
    Map<Integer, List<Rango>> rangos = new HashMap<>();
    jdbc.sql("""
        SELECT id_rubro, desde, hasta, puntos FROM normativa.rango_rubro JOIN normativa.rubro USING (id_rubro) JOIN normativa.componente_evaluacion USING (id_componente)
         WHERE id_version = :id ORDER BY desde DESC""").param("id", id)
        .query((f, i) -> rangos.computeIfAbsent(f.getInt(1), x -> new ArrayList<>()).add(new Rango(f.getBigDecimal(2), f.getBigDecimal(3), f.getBigDecimal(4)))).list();
    Map<Integer, List<Rubro>> rubros = new HashMap<>();
    jdbc.sql("""
        SELECT r.id_componente, r.id_rubro, r.literal, r.nombre, r.tipo_calculo, r.puntaje_maximo, r.puntos_por_unidad, r.ventana_meses FROM normativa.rubro r
          JOIN normativa.componente_evaluacion USING (id_componente) WHERE id_version = :id ORDER BY r.literal""").param("id", id)
        .query((f, i) -> rubros.computeIfAbsent(f.getInt(1), x -> new ArrayList<>()).add(new Rubro(f.getString(3), f.getString(4), Contenido.Calculo.valueOf(f.getString(5)), f.getBigDecimal(6),
            f.getBigDecimal(7), f.getObject(8, Integer.class), rangos.get(f.getInt(2))))).list();
    return jdbc.sql("SELECT id_componente, nombre, puntaje_maximo, modo_calificacion FROM normativa.componente_evaluacion WHERE id_version = :id ORDER BY orden").param("id", id)
        .query((f, i) -> new Componente(f.getString(2), f.getBigDecimal(3), Contenido.Modo.valueOf(f.getString(4)), rubros.get(f.getInt(1)))).list();
  }

  /** @param origen versión de la que se copia; nulo si empieza desde cero */
  @Transactional(propagation = Propagation.MANDATORY)
  int crear(Contenido c, Integer origen) {
    int id = condiciones(jdbc.sql("""
        INSERT INTO normativa.version_normativa (nombre, puntaje_minimo, max_postulaciones, max_ayudantias, quorum_comision, dias_inscripcion, dias_citacion, minutos_exposicion, minutos_preguntas,
                                                 periodicidad_informe, umbral_incumplimientos, meses_inhabilitacion, id_version_origen)
        VALUES (:nombre, :puntajeMinimo, :maxPostulaciones, :maxAyudantias, :quorum, :diasInscripcion, :diasCitacion, :minutosExposicion, :minutosPreguntas, :periodicidad, :umbral,
                :mesesInhabilitacion, :origen) RETURNING id_version"""), c).param("origen", origen).query(Integer.class).single();
    insertarPostulacion(id, c);
    insertarEvaluacion(id, c);
    insertarModalidades(id, c.modalidades());
    insertarCargos(id, c.cargos());
    insertarCausales(id, c.causales());
    return id;
  }

  /** Solo escribe las partes que cambiaron: la auditoría muestra entonces lo que se modificó y no todo el reglamento. */
  @Transactional(propagation = Propagation.MANDATORY)
  void reemplazar(int id, Contenido anterior, Contenido nuevo) {
    if (!anterior.condiciones().equals(nuevo.condiciones())) condiciones(jdbc.sql("UPDATE normativa.version_normativa SET " + CONDICIONES + " WHERE id_version = :id"), nuevo).param("id", id).update();
    if (!anterior.requisitos().equals(nuevo.requisitos()) || !anterior.documentos().equals(nuevo.documentos())) {
      vaciarPostulacion(id);
      insertarPostulacion(id, nuevo);
    }
    if (!anterior.componentes().equals(nuevo.componentes()) || !anterior.desempate().equals(nuevo.desempate())) {
      vaciarEvaluacion(id);
      insertarEvaluacion(id, nuevo);
    }
    if (!anterior.modalidades().equals(nuevo.modalidades())) {
      vaciar("modalidad", id);
      insertarModalidades(id, nuevo.modalidades());
    }
    if (!anterior.cargos().equals(nuevo.cargos())) {
      vaciar("cargo_comision", id);
      insertarCargos(id, nuevo.cargos());
    }
    if (!anterior.causales().equals(nuevo.causales())) {
      vaciar("causal_terminacion", id);
      insertarCausales(id, nuevo.causales());
    }
  }

  @Transactional(propagation = Propagation.MANDATORY)
  void eliminar(int id) {
    vaciarPostulacion(id);
    vaciarEvaluacion(id);
    List.of("modalidad", "cargo_comision", "causal_terminacion", "version_normativa").forEach(t -> vaciar(t, id));
  }

  // Primero se elimina lo que cuelga de otra tabla: su protección busca la versión en el registro del que depende

  private void vaciarPostulacion(int id) {
    String propios = " WHERE id_tipo_documento IN (SELECT id_tipo_documento FROM normativa.tipo_documento WHERE id_version = :id)";
    jdbc.sql("DELETE FROM normativa.requisito_documento" + propios).param("id", id).update();
    jdbc.sql("DELETE FROM normativa.formato_documento" + propios).param("id", id).update();
    vaciar("tipo_documento", id);
    vaciar("requisito", id);
  }

  private void vaciarEvaluacion(int id) {
    String rubros = " FROM normativa.rubro WHERE id_componente IN (SELECT id_componente FROM normativa.componente_evaluacion WHERE id_version = :id)";
    vaciar("criterio_desempate", id);
    jdbc.sql("DELETE FROM normativa.rango_rubro WHERE id_rubro IN (SELECT id_rubro" + rubros + ")").param("id", id).update();
    jdbc.sql("DELETE" + rubros).param("id", id).update();
    vaciar("componente_evaluacion", id);
  }

  private void vaciar(String tabla, int id) {
    jdbc.sql("DELETE FROM normativa." + tabla + " WHERE id_version = :id").param("id", id).update();
  }

  private static JdbcClient.StatementSpec condiciones(JdbcClient.StatementSpec s, Contenido c) {
    return s.param("nombre", c.nombre()).param("puntajeMinimo", c.puntajeMinimo()).param("maxPostulaciones", c.maxPostulaciones()).param("maxAyudantias", c.maxAyudantias()).param("quorum", c.quorum())
        .param("diasInscripcion", c.diasInscripcion()).param("diasCitacion", c.diasCitacion()).param("minutosExposicion", c.minutosExposicion()).param("minutosPreguntas", c.minutosPreguntas())
        .param("periodicidad", c.periodicidad().name()).param("umbral", c.umbral()).param("mesesInhabilitacion", c.mesesInhabilitacion());
  }

  private void insertarPostulacion(int id, Contenido c) {
    Map<String, Integer> requisitos = new HashMap<>();
    for (Requisito r : c.requisitos()) {
      requisitos.put(r.literal(), jdbc.sql("""
          INSERT INTO normativa.requisito (id_version, literal, descripcion, articulo, obligatorio, condicion, responsable)
          VALUES (:id, :literal, :descripcion, :articulo, :obligatorio, :condicion, :responsable) RETURNING id_requisito""").param("id", id).param("literal", r.literal())
          .param("descripcion", r.descripcion()).param("articulo", r.articulo()).param("obligatorio", r.obligatorio()).param("condicion", r.soloPracticaLaboral() ? "PRACTICA_LABORAL" : "SIEMPRE")
          .param("responsable", nombre(r.responsable())).query(Integer.class).single());
    }
    int orden = 0;
    for (Documento d : c.documentos()) {
      int documento = jdbc.sql("""
          INSERT INTO normativa.tipo_documento (id_version, nombre, tamano_max_kb, obligatorio, orden) VALUES (:id, :nombre, :tamano, :obligatorio, :orden) RETURNING id_tipo_documento""")
          .param("id", id).param("nombre", d.nombre()).param("tamano", d.tamanoMaximoKb()).param("obligatorio", d.obligatorio()).param("orden", ++orden).query(Integer.class).single();
      d.formatos().forEach(f -> jdbc.sql("INSERT INTO normativa.formato_documento VALUES (:documento, :formato)").param("documento", documento).param("formato", f.name()).update());
      d.respalda().forEach(r -> jdbc.sql("INSERT INTO normativa.requisito_documento VALUES (:requisito, :documento)").param("requisito", requisitos.get(r)).param("documento", documento).update());
    }
  }

  private void insertarEvaluacion(int id, Contenido c) {
    Map<String, Integer> componentes = new HashMap<>();
    for (Componente x : c.componentes()) {
      int componente = jdbc.sql("""
          INSERT INTO normativa.componente_evaluacion (id_version, nombre, puntaje_maximo, modo_calificacion, orden) VALUES (:id, :nombre, :maximo, :modo, :orden) RETURNING id_componente""")
          .param("id", id).param("nombre", x.nombre()).param("maximo", x.puntajeMaximo()).param("modo", x.modo().name()).param("orden", componentes.size() + 1).query(Integer.class).single();
      componentes.put(x.nombre(), componente);
      for (Rubro r : x.rubros()) {
        int rubro = jdbc.sql("""
            INSERT INTO normativa.rubro (id_componente, literal, nombre, tipo_calculo, puntaje_maximo, puntos_por_unidad, ventana_meses)
            VALUES (:componente, :literal, :nombre, :calculo, :maximo, :unidad, :meses) RETURNING id_rubro""").param("componente", componente).param("literal", r.literal()).param("nombre", r.nombre())
            .param("calculo", r.calculo().name()).param("maximo", r.puntajeMaximo()).param("unidad", r.puntosPorUnidad()).param("meses", r.ventanaMeses()).query(Integer.class).single();
        r.rangos().forEach(g -> jdbc.sql("INSERT INTO normativa.rango_rubro (id_rubro, desde, hasta, puntos) VALUES (:rubro, :desde, :hasta, :puntos)").param("rubro", rubro)
            .param("desde", g.desde()).param("hasta", g.hasta()).param("puntos", g.puntos()).update());
      }
    }
    int orden = 0;
    for (Criterio d : c.desempate()) {
      jdbc.sql("INSERT INTO normativa.criterio_desempate (id_version, orden, descripcion, id_componente) VALUES (:id, :orden, :descripcion, :componente)").param("id", id).param("orden", ++orden)
          .param("descripcion", d.descripcion()).param("componente", d.componente() == null ? null : componentes.get(d.componente())).update();
    }
  }

  private void insertarModalidades(int id, List<Modalidad> modalidades) {
    modalidades.forEach(m -> jdbc.sql("INSERT INTO normativa.modalidad (id_version, nombre, horas_min, horas_max, practica_laboral) VALUES (:id, :nombre, :minimo, :maximo, :practica)").param("id", id)
        .param("nombre", m.nombre()).param("minimo", m.horasMin()).param("maximo", m.horasMax()).param("practica", m.practicaLaboral()).update());
  }

  private void insertarCargos(int id, List<Cargo> cargos) {
    cargos.forEach(g -> jdbc.sql("INSERT INTO normativa.cargo_comision (id_version, nombre, descripcion, cantidad) VALUES (:id, :nombre, :descripcion, :cantidad)").param("id", id)
        .param("nombre", g.nombre()).param("descripcion", g.descripcion()).param("cantidad", g.cantidad()).update());
  }

  private void insertarCausales(int id, List<Causal> causales) {
    causales.forEach(x -> jdbc.sql("INSERT INTO normativa.causal_terminacion (id_version, tipo, descripcion, articulo) VALUES (:id, :tipo, :descripcion, :articulo)").param("id", id)
        .param("tipo", x.tipo().name()).param("descripcion", x.descripcion()).param("articulo", x.articulo()).update());
  }

  private static String nombre(Responsable r) {
    return r == null ? null : r.name();
  }
}
