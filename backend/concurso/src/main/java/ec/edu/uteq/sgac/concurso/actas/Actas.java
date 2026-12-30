package ec.edu.uteq.sgac.concurso.actas;

import ec.edu.uteq.sgac.comun.documentos.Plantilla;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import ec.edu.uteq.sgac.comun.archivos.Archivos;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Acta de la comisión por asignatura, para firmarla fuera del sistema (CU-28; RF-025). Se genera en segundo plano (RNF-022). */
@Service
public class Actas {
  private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

  record Pedido(int idOferta, int idUsuario) {}

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;
  private final Archivos archivos;

  Actas(JdbcClient jdbc, BandejaSalida bandeja, Archivos archivos) {
    this.jdbc = jdbc;
    this.bandeja = bandeja;
    this.archivos = archivos;
  }

  /** Queda pedida en la misma transacción del cierre: si RabbitMQ no responde, se genera cuando vuelva. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void pedir(int idOferta) {
    bandeja.registrar(Topologia.ACTA_PEDIDA, "seleccion.oferta", idOferta, new Pedido(idOferta, UsuarioActual.obligatorio().id()));
  }

  /** Vuelve a generar las de todas las asignaturas cerradas. Devuelve cuántas. */
  @Transactional
  public int pedirTodas(int idConvocatoria) {
    List<Integer> cerradas = jdbc.sql("SELECT id_oferta FROM seleccion.oferta WHERE id_convocatoria = :id AND estado IN ('CONSOLIDADA', 'DESIERTA') ORDER BY id_oferta")
        .param("id", idConvocatoria).query(Integer.class).list();
    if (cerradas.isEmpty()) throw ReglaException.conflicto("Todavía no hay asignaturas con la calificación cerrada.");
    cerradas.forEach(this::pedir);
    return cerradas.size();
  }

  /** Quien llama ya comprobó que la persona puede verla. */
  @Transactional(readOnly = true)
  public Archivos.Contenido leer(int idOferta) {
    return archivos.leer(archivos.enCarpeta(carpeta(idOferta)).stream().findFirst()
        .orElseThrow(() -> ReglaException.conflicto("El acta todavía no está lista. Inténtalo en unos segundos.")));
  }

  /** Reemplaza la anterior. El bloqueo evita dos actas de una asignatura si dos instancias atienden pedidos a la vez. */
  @Transactional(propagation = Propagation.MANDATORY)
  void generar(Pedido p) {
    jdbc.sql("SELECT 1 FROM seleccion.oferta WHERE id_oferta = :id FOR NO KEY UPDATE").param("id", p.idOferta()).query(Integer.class).single();
    Map<String, Object> datos = datos(p.idOferta());
    String plantilla = jdbc.sql("SELECT contenido FROM normativa.plantilla_documento WHERE tipo = 'ACTA' AND vigente").query(String.class).single();
    byte[] pdf = Plantilla.pdf(plantilla, datos);
    archivos.enCarpeta(carpeta(p.idOferta())).forEach(archivos::eliminar);
    archivos.guardarGenerado(carpeta(p.idOferta()), "Acta " + datos.get("asignatura") + ".pdf", pdf, p.idUsuario());
  }

  private static String carpeta(int idOferta) {
    return "actas/" + idOferta;
  }

  private Map<String, Object> datos(int idOferta) {
    Map<String, Object> d = new HashMap<>(jdbc.sql("""
        SELECT u.nombre AS unidad, k.nombre AS carrera, c.nombre AS convocatoria, a.nombre AS asignatura, o.cupos, o.estado, n.puntaje_minimo, o.consolidada_en, c.id_version,
               r.organo, r.numero, r.fecha
          FROM seleccion.oferta o JOIN seleccion.convocatoria c USING (id_convocatoria) JOIN academico.carrera k USING (id_carrera) JOIN academico.unidad_academica u USING (id_unidad)
          JOIN academico.asignatura a USING (id_asignatura) JOIN normativa.version_normativa n USING (id_version) JOIN seleccion.comision x USING (id_convocatoria)
          JOIN soporte.resolucion r ON r.id_resolucion = x.id_resolucion WHERE o.id_oferta = :id""").param("id", idOferta).query(Actas::encabezado).single());
    d.put("componentes", componentes((int) d.get("version")));
    List<Map<String, Object>> puestos = puestos(idOferta);
    d.put("puestos", puestos);
    d.put("ausentes", ausentes(idOferta));
    d.put("integrantes", jdbc.sql("""
        SELECT concat_ws(' ', u.titulo, u.nombres, u.apellidos), k.nombre FROM seleccion.integrante_comision i JOIN seleccion.oferta o USING (id_convocatoria)
          JOIN seguridad.usuario u USING (id_usuario) JOIN normativa.cargo_comision k USING (id_cargo) WHERE o.id_oferta = :id AND i.hasta IS NULL ORDER BY k.id_cargo, i.id_integrante""")
        .param("id", idOferta).query((f, i) -> Map.of("nombre", f.getString(1), "cargo", f.getString(2))).list());
    List<Object> ganadores = puestos.stream().filter(p -> p.get("resultado").equals("Ganador")).map(p -> p.get("estudiante")).toList();
    d.put("conclusion", ganadores.isEmpty() ? "El concurso de la asignatura se declara desierto."
        : (ganadores.size() == 1 ? "Resultado: gana el concurso " : "Resultado: ganan el concurso ") + String.join(" y ", ganadores.stream().map(String::valueOf).toList()) + ".");
    return d;
  }

  private static Map<String, Object> encabezado(ResultSet f, int fila) throws SQLException {
    Map<String, Object> d = new HashMap<>();
    for (String campo : List.of("unidad", "carrera", "convocatoria", "asignatura", "organo", "numero")) d.put(campo, f.getString(campo));
    d.put("cupos", f.getInt("cupos"));
    d.put("minimo", entero(f.getBigDecimal("puntaje_minimo")));
    d.put("cierre", DIA.format(f.getObject("consolidada_en", OffsetDateTime.class).atZoneSameInstant(ZONA)));
    d.put("fechaResolucion", DIA.format(f.getObject("fecha", LocalDate.class)));
    d.put("version", f.getInt("id_version"));
    return d;
  }

  List<Map<String, String>> componentes(int idVersion) {
    return jdbc.sql("SELECT nombre, puntaje_maximo FROM normativa.componente_evaluacion WHERE id_version = :version ORDER BY orden").param("version", idVersion)
        .query((f, i) -> Map.of("nombre", f.getString(1), "maximo", entero(f.getBigDecimal(2)))).list();
  }

  List<Map<String, String>> ausentes(int idOferta) {
    return jdbc.sql("""
        SELECT u.apellidos || ' ' || u.nombres FROM seleccion.postulacion p JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
         WHERE p.id_oferta = :id AND p.estado = 'NO_SE_PRESENTO' ORDER BY p.enviada_en, p.id_postulacion""").param("id", idOferta).query((f, i) -> Map.of("nombre", f.getString(1))).list();
  }

  List<Map<String, Object>> puestos(int idOferta) {
    Map<Integer, List<Map<String, Object>>> puntajes = new HashMap<>();
    jdbc.sql("""
        SELECT v.id_postulacion, v.puntaje FROM seleccion.v_puntaje_componente v JOIN seleccion.postulacion p USING (id_postulacion)
          JOIN normativa.componente_evaluacion c USING (id_componente) WHERE p.id_oferta = :id ORDER BY c.orden""").param("id", idOferta)
        .query((f, i) -> puntajes.computeIfAbsent(f.getInt(1), x -> new ArrayList<>()).add(Map.of("puntaje", decimal(f.getBigDecimal(2))))).list();
    return jdbc.sql("""
        SELECT r.posicion, p.id_postulacion, u.apellidos || ' ' || u.nombres AS estudiante, r.puntaje_total, p.estado, coalesce(d.descripcion, '') AS criterio
          FROM seleccion.resultado r JOIN seleccion.postulacion p USING (id_postulacion) JOIN seguridad.usuario u ON u.id_usuario = p.id_estudiante
          LEFT JOIN normativa.criterio_desempate d USING (id_criterio) WHERE p.id_oferta = :id ORDER BY r.posicion""").param("id", idOferta)
        .query((f, i) -> Map.<String, Object>of("posicion", f.getInt(1), "puntajes", puntajes.getOrDefault(f.getInt(2), List.of()), "estudiante", f.getString(3), "total", decimal(f.getBigDecimal(4)),
            "resultado", switch (f.getString(5)) { case "GANADORA" -> "Ganador"; case "DESIERTA" -> "No alcanza el mínimo"; default -> "No ganador"; }, "criterio", f.getString(6))).list();
  }

  private static String decimal(BigDecimal n) {
    return n.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
  }

  private static String entero(BigDecimal n) {
    return n.stripTrailingZeros().toPlainString().replace('.', ',');
  }
}
