package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** CU-20 a CU-22: documentos, aval, requisitos y admisión (RF-014 a RF-016, RNF-019). */
class RevisionTest extends PruebaDePostulaciones {
  private static final String REVISION = "/api/v1/revision/postulaciones";
  private int id;
  private String ruta;
  private List<Integer> documentos;

  @BeforeEach
  void postulacionEnviada() {
    var p = postular(token, datos(), documentos()).cuerpo();
    id = p.get("id").asInt();
    ruta = REVISION + "/" + id;
    documentos = p.get("documentos").valueStream().map(d -> d.get("id").asInt()).toList();
  }

  @Test
  @DisplayName("RF-014: aprueba y observa documentos, guarda quién y cuándo, y avisa una sola vez al estudiante")
  void revisarDocumentos() {
    assertThat(lista(coordinador, "tarea=DOCUMENTOS").get("contenido").get(0).get("documentosPorRevisar").asInt()).isEqualTo(3);
    var r = revisar(coordinador, aprobado(0), observado(1, " No se lee la firma. "), observado(2, "Es del período anterior."));
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    var d = r.cuerpo().get("documentos");
    assertThat(d.get(0).get("estado").asString()).isEqualTo("APROBADO");
    assertThat(d.get(0).get("revisor").asString()).startsWith("Ing. Nombre");
    assertThat(d.get(1).get("observacion").asString()).isEqualTo("No se lee la firma.");
    assertThat(d.get(1).get("revisadoEn").asString()).isNotEmpty();
    var evento = eventos(Topologia.DOCUMENTO_OBSERVADO, id);
    assertThat(evento).hasSize(1);
    assertThat(evento.getFirst().get("documentos").size()).isEqualTo(2);
    assertThat(evento.getFirst().get("destinatarios").toString()).isEqualTo("[" + estudiante + "]");

    revisar(coordinador, aprobado(0), observado(1, "No se lee la firma."), observado(2, "Es del período anterior."));
    revisar(coordinador, aprobado(2));
    assertThat(eventos(Topologia.DOCUMENTO_OBSERVADO, id)).as("guardar lo mismo o aprobar no avisa").hasSize(1);
    assertThat(lista(coordinador, "tarea=DOCUMENTOS").get("total").asInt()).isZero();
  }

  @Test
  @DisplayName("No guarda ninguna decisión si una observación está vacía o es demasiado larga")
  void observacionObligatoria() {
    var r = revisar(coordinador, aprobado(0), observado(1, "  "), observado(2, "x".repeat(501)));
    assertThat(r.estado()).isEqualTo(400);
    assertThat(r.cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("documentos[" + documentos.get(1) + "]", "documentos[" + documentos.get(2) + "]");
    assertThat(revisar(coordinador, documento(0, "PENDIENTE", null)).estado()).isEqualTo(400);
    assertThat(obtener(ruta, coordinador).cuerpo().get("documentos").valueStream().map(d -> d.get("estado").asString())).containsOnly("PENDIENTE");
    assertThat(eventos(Topologia.DOCUMENTO_OBSERVADO, id)).isEmpty();
  }

  @Test
  @DisplayName("Un documento reemplazado vuelve a revisión, y no se acepta una decisión sobre el anterior")
  void despuesDeReemplazar() {
    revisar(coordinador, aprobado(0), aprobado(1), observado(2, "No se lee."));
    assertThat(reemplazar(token, id, documentos.get(2), "corregido.pdf", PDF).estado()).isEqualTo(200);
    assertThat(revisar(coordinador, aprobado(2)).detalle()).contains("reemplazó un documento");
    var pendiente = lista(coordinador, "tarea=DOCUMENTOS").get("contenido").get(0);
    assertThat(pendiente.get("id").asInt()).isEqualTo(id);
    assertThat(pendiente.get("documentosPorRevisar").asInt()).isOne();
  }

  @Test
  @DisplayName("Si el estudiante desiste mientras se revisa, la postulación queda desistida y la revisión se guarda antes o se rechaza")
  void mientrasDesiste() {
    var desistimiento = CompletableFuture.supplyAsync(() -> enviar(RUTA + "/" + id + "/desistimiento", token, new HashMap<>()).estado());
    int revision = revisar(coordinador, observado(0, "No se lee.")).estado();
    assertThat(desistimiento.join()).isEqualTo(200);
    assertThat(revision).isIn(200, 409);
    assertThat(obtener(ruta, coordinador).cuerpo().get("estado").asString()).isEqualTo("DESISTIDA");
    assertThat(revisar(coordinador, aprobado(0)).estado()).isEqualTo(409);
  }

  @Test
  @DisplayName("RF-015: el docente responsable registra su aval y puede corregirlo mientras la postulación siga en revisión")
  void aval() {
    String suDocente = LlavesDePrueba.token(docente, "DOCENTE");
    assertThat(lista(suDocente, "tarea=AVAL").get("contenido").get(0).get("avalFavorable").isNull()).isTrue();
    assertThat(avalar(suDocente, null, null).error("favorable")).isNotEmpty();
    assertThat(avalar(suDocente, true, "x".repeat(501)).error("observacion")).isNotEmpty();
    var r = avalar(suDocente, false, " Aún no domina el tema. ");
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    assertThat(r.cuerpo().get("aval").get("observacion").asString()).isEqualTo("Aún no domina el tema.");
    assertThat(r.cuerpo().get("aval").get("docente").asString()).isEqualTo("Ing. Nombre%d Apellido%d".formatted(docente, docente));
    assertThat(lista(suDocente, "tarea=AVAL").get("total").asInt()).isZero();
    assertThat(avalar(suDocente, true, "").cuerpo().get("aval").get("favorable").asBoolean()).isTrue();
    assertThat(obtener(ruta, coordinador).cuerpo().get("aval").get("observacion").isNull()).isTrue();

    assertThat(avalar(LlavesDePrueba.token(docente(), "DOCENTE"), true, null).estado()).as("de otra asignatura").isEqualTo(404);
    assertThat(avalar(coordinador, true, null).estado()).isEqualTo(403);
    enviar(RUTA + "/" + id + "/desistimiento", token, new HashMap<>());
    assertThat(avalar(suDocente, false, null).estado()).isEqualTo(409);
  }

  @Test
  @DisplayName("RF-016: admite solo con los documentos revisados, el aval favorable y todos los requisitos cumplidos, y avisa una vez")
  void admitir() {
    var falta = obtener(ruta, coordinador).cuerpo().get("faltaParaAdmitir").valueStream().map(JsonNode::asString).toList();
    assertThat(falta).contains("Hay documentos sin revisar", "No hay aval favorable del docente", "El requisito a no está verificado como cumplido").hasSize(8);
    assertThat(falta).as("solo se exige en la práctica laboral").noneMatch(f -> f.contains("requisito b"));
    assertThat(decidir(true, null).detalle()).startsWith("Todavía no puedes admitirla. Hay documentos sin revisar.");

    revisar(coordinador, aprobado(0), aprobado(1), aprobado(2));
    assertThat(verificar(requisito("f", "CUMPLE")).error("requisitos[" + idRequisito("f") + "]")).contains("aval favorable");
    avalar(LlavesDePrueba.token(docente, "DOCENTE"), true, null);
    assertThat(lista(coordinador, "tarea=ADMISION").get("total").asInt()).isOne();
    var c = requisito("c", "CUMPLE");
    c.putAll(Map.of("idDocumento", documentos.get(1), "observacion", " Sin sanciones. "));
    assertThat(verificar(requisito("a", "CUMPLE"), c, requisito("d", "CUMPLE"), requisito("e", "CUMPLE"), requisito("f", "CUMPLE"), requisito("g", "NO_CUMPLE")).estado()).isEqualTo(200);
    assertThat(decidir(true, null).detalle()).isEqualTo("Todavía no puedes admitirla. El requisito g no está verificado como cumplido.");
    var r = verificar(requisito("g", "CUMPLE")).cuerpo();
    assertThat(r.get("faltaParaAdmitir").size()).isZero();
    var verificado = r.get("requisitos").valueStream().filter(x -> x.get("literal").asString().equals("c")).findFirst().orElseThrow();
    assertThat(verificado.get("observacion").asString()).isEqualTo("Sin sanciones.");
    assertThat(verificado.get("verificador").asString()).startsWith("Ing.");
    assertThat(verificado.get("idDocumento").asInt()).isEqualTo(documentos.get(1));

    assertThat(decidir(true, null).cuerpo().get("estado").asString()).isEqualTo("ADMITIDA");
    var evento = eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, id);
    assertThat(evento).hasSize(1);
    assertThat(evento.getFirst().get("estado").asString()).isEqualTo("ADMITIDA");
    assertThat(decidir(false, "Error").estado()).as("ya decidida").isEqualTo(409);
    assertThat(verificar(requisito("g", "NO_CUMPLE")).estado()).isEqualTo(409);
  }

  @Test
  @DisplayName("Un aval que deja de ser favorable impide admitir aunque el requisito ya estuviera marcado")
  void avalRetirado() {
    prepararAdmision();
    avalar(LlavesDePrueba.token(docente, "DOCENTE"), false, null);
    assertThat(decidir(true, null).detalle()).contains("No hay aval favorable del docente");
  }

  @Test
  @DisplayName("CU-22, A1: no admite con un motivo que el estudiante puede leer")
  void noAdmitir() {
    assertThat(decidir(null, null).error("admitida")).isNotEmpty();
    assertThat(decidir(false, " ").error("motivo")).isNotEmpty();
    assertThat(decidir(false, "No alcanza el 25 % de la malla.").cuerpo().get("estado").asString()).isEqualTo("NO_ADMITIDA");
    assertThat(obtener(RUTA + "/" + id, token).cuerpo().get("motivoEstado").asString()).isEqualTo("No alcanza el 25 % de la malla.");
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, id)).hasSize(1);
  }

  @Test
  @DisplayName("Guarda la verificación por partes, permite deshacerla y no acepta requisitos ni documentos ajenos")
  void verificarPorPartes() {
    verificar(requisito("a", "CUMPLE"));
    var antes = verificadoEn("a");
    verificar(requisito("a", "CUMPLE"), requisito("c", "NO_CUMPLE"));
    assertThat(verificadoEn("a")).as("lo que no cambia conserva su fecha").isEqualTo(antes);
    verificar(requisito("c", null));
    assertThat(verificadoEn("c")).isEmpty();
    assertThat(verificar(requisito("b", "CUMPLE")).estado()).as("no se exige en esta postulación").isEqualTo(400);
    var ajeno = requisito("a", "CUMPLE");
    ajeno.put("idDocumento", 999_999);
    assertThat(verificar(ajeno).estado()).isEqualTo(400);
    String suDocente = LlavesDePrueba.token(docente, "DOCENTE");
    assertThat(obtener(ruta, suDocente).cuerpo().get("requisitos").size()).as("el docente no verifica requisitos").isZero();
    assertThat(enviar(ruta + "/admision", suDocente, Map.of("admitida", true)).estado()).isEqualTo(403);
    assertThat(cambiar(ruta + "/requisitos", coordinador(carrera()), List.of()).estado()).isEqualTo(404);
  }

  @Test
  @DisplayName("Si se admite y se desiste a la vez, los dos cambios se atienden uno después del otro")
  void admisionYDesistimiento() {
    prepararAdmision();
    var desistimiento = CompletableFuture.supplyAsync(() -> enviar(RUTA + "/" + id + "/desistimiento", token, new HashMap<>()).estado());
    int admision = decidir(true, null).estado();
    assertThat(desistimiento.join()).isEqualTo(200);
    assertThat(admision).isIn(200, 409);
    assertThat(obtener(ruta, coordinador).cuerpo().get("estado").asString()).isEqualTo("DESISTIDA");
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, id)).hasSize(admision == 200 ? 2 : 1);
  }

  @Test
  @DisplayName("RNF-019: el coordinador solo ve las de su carrera y el docente solo las de sus asignaturas; los demás no entran")
  void permisos() {
    String archivo = ruta + "/documentos/" + documentos.getFirst();
    String suDocente = LlavesDePrueba.token(docente, "DOCENTE");
    for (String t : List.of(coordinador, suDocente)) {
      assertThat(obtener(ruta, t).estado()).isEqualTo(200);
      assertThat(obtener(archivo, t).original().getContentAsByteArray()).isEqualTo(PDF);
      assertThat(lista(t, "").get("total").asInt()).isOne();
      assertThat(obtener(REVISION + "/convocatorias", t).cuerpo().get(0).get("asignaturas").get(0).get("idOferta").asInt()).isEqualTo(oferta);
    }
    for (String t : List.of(coordinador(carrera()), LlavesDePrueba.token(docente(), "DOCENTE"))) {
      for (String r : List.of(ruta, archivo)) assertThat(obtener(r, t).estado()).isEqualTo(404);
      assertThat(lista(t, "").get("total").asInt()).isZero();
      assertThat(obtener(REVISION + "/convocatorias", t).cuerpo().size()).isZero();
    }
    assertThat(revisar(coordinador(carrera()), aprobado(0)).estado()).isEqualTo(404);
    assertThat(revisar(suDocente, aprobado(0)).estado()).isEqualTo(403);
    for (String rol : List.of("ADMINISTRADOR", "DECANO", "GESTOR_NORMATIVO", "ESTUDIANTE")) {
      for (String r : List.of(REVISION, ruta, archivo)) assertThat(obtener(r, LlavesDePrueba.token(estudiante, rol)).estado()).as(rol + " " + r).isEqualTo(403);
    }
    assertThat(obtener(ruta, null).estado()).isEqualTo(401);
  }

  @Test
  @DisplayName("La lista se filtra y se entrega por páginas, en el orden en que se enviaron")
  void lista() {
    int otro = estudiante(carrera);
    int segunda = postular(LlavesDePrueba.token(otro, "ESTUDIANTE"), datos(), documentos()).cuerpo().get("id").asInt();
    var pagina = lista(coordinador, "tamano=1&pagina=1");
    assertThat(pagina.get("total").asInt()).isEqualTo(2);
    assertThat(pagina.get("contenido").get(0).get("id").asInt()).isEqualTo(segunda);
    assertThat(lista(coordinador, "buscar=nombre" + otro).get("contenido").get(0).get("id").asInt()).isEqualTo(segunda);
    assertThat(lista(coordinador, "buscar=%25").get("total").asInt()).as("un comodín se busca como texto").isZero();
    assertThat(lista(coordinador, "idConvocatoria=" + convocatoria + "&idOferta=" + oferta + "&estado=ENVIADA").get("total").asInt()).isEqualTo(2);
    assertThat(lista(coordinador, "estado=ADMITIDA").get("total").asInt()).isZero();
    assertThat(lista(coordinador, "idOferta=" + (oferta + 1)).get("total").asInt()).isZero();
  }

  private Map<String, Object> documento(int i, String estado, String observacion) {
    var d = new HashMap<String, Object>(Map.of("id", documentos.get(i), "estado", estado));
    d.put("observacion", observacion);
    return d;
  }

  private Map<String, Object> aprobado(int i) {
    return documento(i, "APROBADO", null);
  }

  private Map<String, Object> observado(int i, String observacion) {
    return documento(i, "OBSERVADO", observacion);
  }

  @SafeVarargs
  private Respuesta revisar(String quien, Map<String, Object>... revisados) {
    return cambiar(ruta + "/documentos", quien, List.of(revisados));
  }

  private Respuesta avalar(String quien, Boolean favorable, String observacion) {
    var d = new HashMap<String, Object>();
    d.put("favorable", favorable);
    d.put("observacion", observacion);
    return cambiar(ruta + "/aval", quien, d);
  }

  private void prepararAdmision() {
    revisar(coordinador, aprobado(0), aprobado(1), aprobado(2));
    avalar(LlavesDePrueba.token(docente, "DOCENTE"), true, null);
    verificar(requisito("a", "CUMPLE"), requisito("c", "CUMPLE"), requisito("d", "CUMPLE"), requisito("e", "CUMPLE"), requisito("f", "CUMPLE"), requisito("g", "CUMPLE"));
  }

  private static int idRequisito(String literal) {
    return PROPIETARIO.sql("SELECT id_requisito FROM normativa.requisito WHERE id_version = 1 AND literal = :l").param("l", literal).query(Integer.class).single();
  }

  private static Map<String, Object> requisito(String literal, String resultado) {
    var r = new HashMap<String, Object>(Map.of("id", idRequisito(literal)));
    r.put("resultado", resultado);
    return r;
  }

  @SafeVarargs
  private Respuesta verificar(Map<String, Object>... verificados) {
    return cambiar(ruta + "/requisitos", coordinador, List.of(verificados));
  }

  private String verificadoEn(String literal) {
    return obtener(ruta, coordinador).cuerpo().get("requisitos").valueStream().filter(r -> r.get("literal").asString().equals(literal)).findFirst().orElseThrow().get("verificadoEn").asString("");
  }

  private Respuesta decidir(Boolean admitida, String motivo) {
    var d = new HashMap<String, Object>();
    d.put("admitida", admitida);
    d.put("motivo", motivo);
    return enviar(ruta + "/admision", coordinador, d);
  }

  private JsonNode lista(String quien, String filtro) {
    return obtener(REVISION + "?" + filtro, quien).cuerpo();
  }
}
