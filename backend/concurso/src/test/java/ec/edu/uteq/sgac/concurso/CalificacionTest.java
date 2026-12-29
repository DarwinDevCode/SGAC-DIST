package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-24 y CU-26: calificar méritos y oposición (RF-020, RF-021, RF-023, RF-054, RF-060). */
class CalificacionTest extends PruebaDeSeleccion {
  private int id;

  @BeforeEach
  void postulante() {
    id = admitida();
  }

  @Test
  @DisplayName("Los méritos se calculan con las tablas y los topes del reglamento, y consta quién los registró")
  void meritos() {
    int documento = obtener(SELECCION + "/postulaciones/" + id, comision.getFirst()).cuerpo().get("documentos").get(0).get("id").asInt();
    var completos = List.of(rubroCon(rubro(meritos, "a"), dato("9.35")), rubroCon(rubro(meritos, "b"), dato("9.5"), dato("8.70"), dato("7.10"), dato("6")),
        rubroCon(rubro(meritos, "c"), Map.of("descripcion", "2025-2026 (I)", "valor", 1), Map.of("descripcion", "2025-2026 (II)", "valor", 1), Map.of("descripcion", "2026-2027 (I)", "valor", 1)),
        rubroCon(rubro(meritos, "d"), Map.of("descripcion", "Seminario de bases de datos", "valor", 1, "idDocumento", documento)));
    var r = cambiar(SELECCION + "/postulaciones/" + id + "/calificaciones/" + meritos, comision.get(1), completos);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    var m = componente(r.cuerpo(), meritos);
    assertThat(m.get("puntaje").get("puntaje").decimalValue()).as("9 + 1,60 + 4 + 1").isEqualByComparingTo("15.60");
    assertThat(m.get("puntaje").get("completo").asBoolean()).isTrue();
    var c = m.get("calificaciones").get(0);
    assertThat(c.get("integrante").asString()).isEqualTo("Ing. Nombre" + personas.get(1) + " Apellido" + personas.get(1));
    assertThat(c.get("rubros").get(3).get("datos").get(0).get("idDocumento").asInt()).isEqualTo(documento);

    assertThat(calificarMeritos(comision.get(2), id, "8", "9").estado()).as("se corrige mientras no se cierre").isEqualTo(200);
    m = componente(obtener(SELECCION + "/postulaciones/" + id, comision.getFirst()).cuerpo(), meritos);
    assertThat(m.get("calificaciones").size()).isEqualTo(1);
    assertThat(m.get("puntaje").get("puntaje").decimalValue()).as("7 + 0,75").isEqualByComparingTo("7.75");
  }

  @Test
  @DisplayName("Rechaza valores fuera de rango, datos que faltan y documentos de otra persona")
  void rechazos() {
    int a = rubro(meritos, "a");
    int b = rubro(meritos, "b");
    var r = calificarMeritos(comision.getFirst(), id, "10.5", "9", "11");
    assertThat(r.error("rubros[" + a + "]")).contains("fuera de rango");
    assertThat(r.error("rubros[" + b + "][1]")).contains("fuera de rango");
    var vacia = cambiar(SELECCION + "/postulaciones/" + id + "/calificaciones/" + meritos, comision.getFirst(), List.of(rubroCon(rubro(meritos, "c"), Map.of("valor", 1, "idDocumento", 999999))));
    assertThat(vacia.error("rubros[" + a + "]")).isNotEmpty();
    assertThat(vacia.error("rubros[" + b + "]")).isNotEmpty();
    assertThat(vacia.error("rubros[" + rubro(meritos, "c") + "][0]")).isNotEmpty();
    opositar(id);
    assertThat(calificarOposicion(comision.getFirst(), id, "10", "4.5", "6").error("rubros[" + rubro(oposicion, "b") + "]")).isEqualTo("Está fuera de rango: el máximo es 4.");
  }

  @Test
  @DisplayName("La oposición es el promedio de los integrantes y solo está completa cuando calificaron todos")
  void oposicion() {
    assertThat(calificarOposicion(comision.getFirst(), id, "9", "4", "5").detalle()).isEqualTo("Todavía no tiene fecha de oposición.");
    opositar(id);
    assertThat(calificarOposicion(comision.getFirst(), id, "9", "4", "5").estado()).isEqualTo(200);
    var parcial = componente(calificarOposicion(comision.get(1), id, "8", "3.5", "5").cuerpo(), oposicion);
    assertThat(parcial.get("puntaje").get("completo").asBoolean()).isFalse();
    var o = componente(calificarOposicion(comision.get(2), id, "10", "3", "6").cuerpo(), oposicion);
    assertThat(o.get("puntaje").get("completo").asBoolean()).isTrue();
    assertThat(o.get("puntaje").get("puntaje").decimalValue()).as("(18 + 16,5 + 19) / 3").isEqualByComparingTo("17.83");
    assertThat(o.get("calificaciones").valueStream().filter(c -> c.get("propia").asBoolean()).count()).isEqualTo(1);
  }

  @Test
  @DisplayName("Solo accede quien integra la comisión hoy; quien fue reemplazado deja de ver y su calificación se conserva")
  void acceso() {
    opositar(id);
    calificarOposicion(comision.getFirst(), id, "9", "4", "5");
    assertThat(obtener(SELECCION, LlavesDePrueba.token(docente, "DOCENTE")).cuerpo().isEmpty()).isTrue();
    assertThat(obtener(SELECCION + "/postulaciones/" + id, LlavesDePrueba.token(docente, "DOCENTE")).estado()).isEqualTo(404);
    assertThat(obtener(SELECCION + "/ofertas/" + oferta, coordinador).estado()).as("coordinar la carrera no basta").isEqualTo(404);
    assertThat(obtener(SELECCION, token).estado()).isEqualTo(403);

    int entra = docente();
    var integrantes = obtener("/api/v1/convocatorias/" + convocatoria + "/comision", coordinador).cuerpo().get("integrantes");
    int sale = integrantes.valueStream().filter(i -> i.get("idUsuario").asInt() == personas.getFirst()).findFirst().orElseThrow().get("id").asInt();
    enviar("/api/v1/convocatorias/" + convocatoria + "/comision/reemplazos", coordinador, Map.of("idIntegrante", sale, "idUsuario", entra, "motivo", "Excusa", "documento", "Memo 1"));
    assertThat(obtener(SELECCION + "/postulaciones/" + id, comision.getFirst()).estado()).isEqualTo(404);
    String nuevo = LlavesDePrueba.token(entra, "DOCENTE");
    assertThat(calificarOposicion(nuevo, id, "1", "1", "1").detalle()).startsWith("Ya la calificó");
    assertThat(componente(obtener(SELECCION + "/postulaciones/" + id, nuevo).cuerpo(), oposicion).get("puntaje").get("puntaje").decimalValue()).isEqualByComparingTo("18");
  }

  @Test
  @DisplayName("Con la comisión incompleta no se califica")
  void incompleta() {
    PROPIETARIO.sql("DELETE FROM seleccion.integrante_comision WHERE id_usuario = :id").param("id", personas.get(2)).update();
    assertThat(calificarMeritos(comision.getFirst(), id, "9", "9").detalle()).isEqualTo("La comisión todavía no está completa.");
    assertThat(obtener(SELECCION + "/ofertas/" + oferta, comision.getFirst()).cuerpo().get("faltantes").size()).isEqualTo(1);
  }

  @Test
  @DisplayName("La inasistencia se registra después de la fecha de la oposición, avisa una vez y ya no se califica")
  void inasistencia() {
    String ruta = SELECCION + "/postulaciones/" + id + "/inasistencia";
    assertThat(enviar(ruta, comision.getFirst(), null).detalle()).isEqualTo("Todavía no tiene fecha de oposición.");
    opositar(id);
    assertThat(enviar(ruta, comision.getFirst(), null).cuerpo().get("estado").asString()).isEqualTo("NO_SE_PRESENTO");
    assertThat(enviar(ruta, comision.get(1), null).estado()).isEqualTo(409);
    assertThat(calificarOposicion(comision.getFirst(), id, "9", "4", "5").detalle()).isEqualTo("No se presentó a la oposición.");
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, id)).hasSize(1);
    int otra = admitida();
    opositar(otra);
    calificarOposicion(comision.getFirst(), otra, "9", "4", "5");
    assertThat(enviar(SELECCION + "/postulaciones/" + otra + "/inasistencia", comision.get(1), null).detalle()).contains("ya calificó");
  }

  @Test
  @DisplayName("La lista sigue el orden de inscripción, se pagina y muestra lo calificado")
  void lista() {
    int segunda = admitida();
    calificarMeritos(comision.getFirst(), segunda, "9.5", "9.5");
    var pagina = obtener(SELECCION + "/ofertas/" + oferta + "/postulaciones?tamano=1&pagina=1", comision.get(1)).cuerpo();
    assertThat(pagina.get("total").asInt()).isEqualTo(2);
    var fila = pagina.get("contenido").get(0);
    assertThat(fila.get("id").asInt()).isEqualTo(segunda);
    assertThat(fila.get("orden").asInt()).isEqualTo(2);
    assertThat(fila.get("puntajes").get(0).get("puntaje").decimalValue()).isEqualByComparingTo("11");
    assertThat(fila.get("puntajes").get(1).get("puntaje").isNull()).isTrue();
    var asignatura = obtener(SELECCION, comision.getFirst()).cuerpo().get(0).get("asignaturas").valueStream().filter(a -> a.get("idOferta").asInt() == oferta).findFirst().orElseThrow();
    assertThat(asignatura.get("postulantes").asInt()).isEqualTo(2);
  }
}
