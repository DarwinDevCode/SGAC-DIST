package ec.edu.uteq.sgac.concurso;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.comun.pruebas.Contratos;
import ec.edu.uteq.sgac.comun.pruebas.LlavesDePrueba;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;

/** CU-16 y CU-17: postular y consultar el estado (RF-011 a RF-013, RF-017). */
class PostulacionesTest extends PruebaDePostulaciones {

  @Test
  @DisplayName("Registra la postulación completa, con sus datos declarados, sus documentos y la fecha de envío")
  void postular() {
    assertThat(condiciones().get("motivo").isNull()).isTrue();
    assertThat(condiciones().get("idCarrera").asInt()).isEqualTo(carrera);
    var archivos = documentos();
    archivos.set(1, new Archivo(archivos.get(1).tipo(), "sanción.png", PNG));
    var r = postular(token, datos(), archivos);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    var p = r.cuerpo();
    assertThat(p.get("estado").asString()).isEqualTo("ENVIADA");
    assertThat(p.get("enviadaEn").asString()).isNotEmpty();
    assertThat(p.get("declarados").get("calificacion").asDouble()).isEqualTo(9.35);
    assertThat(p.get("documentos").size()).isEqualTo(3);
    assertThat(p.get("documentos").get(0).get("estado").asString()).isEqualTo("PENDIENTE");
    assertThat(p.get("historial").size()).isOne();
    assertThat(p.get("historial").get(0).get("estado").asString()).isEqualTo("ENVIADA");

    var png = p.get("documentos").get(1);
    assertThat(png.get("nombre").asString()).isEqualTo("sanción.png");
    var descarga = obtener(RUTA + "/" + p.get("id").asInt() + "/documentos/" + png.get("id").asInt(), token).original();
    assertThat(descarga.getContentAsByteArray()).isEqualTo(PNG);
    assertThat(descarga.getContentType()).isEqualTo("image/png");
    assertThat(condiciones().get("idPostulacion").asInt()).isEqualTo(p.get("id").asInt());
    assertThat(condiciones().get("motivo").asString()).isEqualTo("Ya tienes una postulación en esta convocatoria.");
  }

  @Test
  @DisplayName("RN-04: con varios envíos simultáneos queda una sola postulación y se conserva la primera")
  void simultaneas() {
    var estados = IntStream.range(0, 6).mapToObj(i -> CompletableFuture.supplyAsync(() -> postular(token, datos(), documentos()).estado()))
        .toList().stream().map(CompletableFuture::join).toList();
    assertThat(estados).containsOnlyOnce(201);
    assertThat(estados.stream().filter(e -> e == 409)).hasSize(5);
    assertThat(obtener(RUTA, token).cuerpo().get("total").asInt()).isOne();
  }

  @Test
  @DisplayName("RN-01: no se postula antes ni después del plazo, ni a una convocatoria sin publicar o una asignatura retirada")
  void fueraDePlazo() {
    fechas(HOY.plusDays(2) + "", HOY.plusDays(8) + "");
    assertThat(postular(token, datos(), documentos()).detalle()).startsWith("La inscripción empieza el ");
    fechas(HOY.minusDays(8) + "", HOY.minusDays(1) + "");
    var r = postular(token, datos(), documentos());
    assertThat(r.estado()).isEqualTo(409);
    assertThat(r.detalle()).startsWith("La inscripción terminó el ").isEqualTo(condiciones().get("motivo").asString());
    fechas(HOY + "", HOY + "");
    assertThat(condiciones().get("motivo").isNull()).as("el último día todavía se admite").isTrue();

    forzar("UPDATE seleccion.convocatoria SET estado = 'BORRADOR' WHERE id_convocatoria = " + convocatoria);
    assertThat(postular(token, datos(), documentos()).estado()).isEqualTo(404);
    assertThat(obtener(RUTA + "/condiciones?idConvocatoria=" + convocatoria, token).estado()).isEqualTo(404);
    forzar("UPDATE seleccion.convocatoria SET estado = 'PUBLICADA' WHERE id_convocatoria = " + convocatoria);
    forzar("WITH m AS (INSERT INTO seleccion.modificacion_convocatoria (id_convocatoria, tipo, motivo, id_autor) VALUES (%d, 'RETIRO', 'Prueba', %d) RETURNING id_modificacion) "
        .formatted(convocatoria, estudiante) + "UPDATE seleccion.oferta SET estado = 'RETIRADA', id_modificacion_retiro = m.id_modificacion FROM m WHERE id_oferta = " + oferta);
    assertThat(postular(token, datos(), documentos()).detalle()).isEqualTo("La asignatura ya no forma parte de la convocatoria.");
  }

  @Test
  @DisplayName("RN-05: quien perdió una ayudantía no puede volver a postular")
  void inhabilitado() {
    int anterior = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'GANADORA' WHERE id_postulacion = " + anterior);
    int ayudantia = numero();
    int causal = PROPIETARIO.sql("SELECT min(id_causal) FROM normativa.causal_terminacion WHERE tipo = 'PERDIDA'").query(Integer.class).single();
    ObjectNode perdida = (ObjectNode) json.readTree(Contratos.leer("eventos/ayudantia.terminada.v1.json")).get("datos");
    perdida.put("idAyudantia", ayudantia).put("idPostulacion", anterior).put("idCausal", causal).put("fecha", HOY.toString());
    enviarEvento(UUID.randomUUID(), Topologia.AYUDANTIA_TERMINADA, 5, perdida);
    // Uno más antiguo que llega tarde no cambia lo registrado
    enviarEvento(UUID.randomUUID(), Topologia.AYUDANTIA_TERMINADA, 4, perdida.deepCopy().put("estado", "FINALIZADA_ANTICIPADA"));
    testigo();
    int periodo = periodo();
    int asignatura = asignatura(carrera);
    responsable(asignatura, periodo, docente());
    var otra = publicada(coordinador(carrera), periodo, asignatura);
    var r = postular(token, con(datos(), "idOferta", otra.get("ofertas").get(0).get("id").asInt()), documentos());
    assertThat(r.estado()).isEqualTo(409);
    assertThat(r.detalle()).contains("perdiste una ayudantía");
  }

  @Test
  @DisplayName("Rechaza datos fuera de rango y documentos que faltan, y lo informa a la vez")
  void datosInvalidos() {
    var d = datos();
    d.putAll(Map.of("semestre", 13, "porcentajeMalla", 100.5, "calificacion", 9.355, "horasDisponibles", 0, "idCarrera", 999_999));
    var solo = documentos().subList(0, 1);
    var r = postular(token, d, solo);
    assertThat(r.estado()).isEqualTo(400);
    var obligatorios = documentos();
    assertThat(r.cuerpo().get("errores").propertyNames()).containsExactlyInAnyOrder("semestre", "porcentajeMalla", "calificacion", "horasDisponibles", "idCarrera",
        "documentos[" + obligatorios.get(1).tipo() + "]", "documentos[" + obligatorios.get(2).tipo() + "]");
    var repetidos = List.of(obligatorios.get(0), obligatorios.get(0));
    assertThat(postular(token, datos(), repetidos).error("documentos")).isNotEmpty();
    assertThat(postular(token, datos(), List.of(new Archivo(999_999, "x.pdf", PDF))).error("documentos")).isNotEmpty();
  }

  @Test
  @DisplayName("Rechaza un archivo con extensión falsa o demasiado grande, y no guarda nada de la postulación")
  void archivosInvalidos() {
    long antes = archivosEn("postulaciones");
    int tipo = documentos().get(2).tipo();
    byte[] grande = new byte[5 * 1024 * 1024 + 1];
    System.arraycopy(PDF, 0, grande, 0, PDF.length);
    Map<Archivo, String> casos = new LinkedHashMap<>();
    casos.put(new Archivo(tipo, "record.pdf", "MZ programa".getBytes(StandardCharsets.US_ASCII)), "no es un");
    casos.put(new Archivo(tipo, "record.pdf", PNG), "no corresponde a su extensión");
    casos.put(new Archivo(tipo, "record.exe", PDF), "no corresponde a su extensión");
    casos.put(new Archivo(tipo, "record.pdf", grande), "5 MB");
    casos.put(new Archivo(tipo, "record.pdf", new byte[0]), "vacío");
    casos.forEach((archivo, mensaje) -> {
      var archivos = documentos();
      archivos.set(2, archivo);
      var r = postular(token, datos(), archivos);
      assertThat(r.estado()).isEqualTo(400);
      assertThat(r.error("documentos[" + tipo + "]")).contains(mensaje);
    });
    assertThat(archivosEn("postulaciones")).as("los documentos válidos tampoco quedan").isEqualTo(antes);
    assertThat(obtener(RUTA, token).cuerpo().get("total").asInt()).isZero();
  }

  @Test
  @DisplayName("Una modalidad de práctica laboral exige sus requisitos aunque no se declare")
  void practicaLaboral() {
    forzar("UPDATE seleccion.oferta SET id_modalidad = " + modalidad("Práctica laboral") + " WHERE id_oferta = " + oferta);
    assertThat(postular(token, datos(), documentos()).cuerpo().get("declarados").get("practicaLaboral").asBoolean()).isTrue();
  }

  @Test
  @DisplayName("RNF-004: solo su dueño ve una postulación; otros roles no usan estas operaciones")
  void permisos() {
    var p = postular(token, datos(), documentos()).cuerpo();
    String ruta = RUTA + "/" + p.get("id").asInt();
    String documento = ruta + "/documentos/" + p.get("documentos").get(0).get("id").asInt();
    String otro = LlavesDePrueba.token(estudiante(carrera), "ESTUDIANTE");
    for (String r : List.of(ruta, documento)) assertThat(obtener(r, otro).estado()).as(r).isEqualTo(404);
    assertThat(obtener(RUTA, otro).cuerpo().get("total").asInt()).isZero();
    for (String rol : List.of("ADMINISTRADOR", "DECANO", "GESTOR_NORMATIVO")) {
      String ajeno = LlavesDePrueba.token(persona(rol, null), rol);
      for (String r : List.of(RUTA, ruta, documento)) assertThat(obtener(r, ajeno).estado()).as(rol + " " + r).isEqualTo(403);
      assertThat(postular(ajeno, datos(), documentos()).estado()).as(rol).isEqualTo(403);
    }
    assertThat(obtener(ruta, null).estado()).isEqualTo(401);
  }

  @Test
  @DisplayName("La lista propia se entrega por páginas, de la más reciente a la más antigua")
  void paginacion() {
    var primera = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'DESISTIDA', enviada_en = enviada_en - interval '1 hour' WHERE id_postulacion = " + primera);
    var segunda = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    var pagina = obtener(RUTA + "?tamano=1", token).cuerpo();
    assertThat(pagina.get("total").asInt()).isEqualTo(2);
    assertThat(pagina.get("contenido").size()).isOne();
    assertThat(pagina.get("contenido").get(0).get("id").asInt()).isEqualTo(segunda);
    assertThat(obtener(RUTA + "?tamano=1&pagina=1", token).cuerpo().get("contenido").get(0).get("id").asInt()).isEqualTo(primera);
  }

  @Test
  @DisplayName("RF-059: se desiste antes de la citación y se puede volver a postular si la inscripción sigue abierta")
  void desistir() {
    var p = postular(token, datos(), documentos()).cuerpo();
    String ruta = RUTA + "/" + p.get("id").asInt();
    assertThat(p.get("puedeDesistir").asBoolean()).isTrue();
    assertThat(enviar(ruta + "/desistimiento", LlavesDePrueba.token(estudiante(carrera), "ESTUDIANTE"), Map.of("motivo", "")).estado()).as("de otra persona").isEqualTo(404);
    assertThat(enviar(ruta + "/desistimiento", token, Map.of("motivo", "x".repeat(501))).error("motivo")).isNotEmpty();
    var r = enviar(ruta + "/desistimiento", token, Map.of("motivo", " Conseguí un trabajo. "));
    assertThat(r.estado()).isEqualTo(200);
    assertThat(r.cuerpo().get("estado").asString()).isEqualTo("DESISTIDA");
    assertThat(r.cuerpo().get("motivoEstado").asString()).isEqualTo("Conseguí un trabajo.");
    assertThat(r.cuerpo().get("historial").get(0).get("estado").asString()).as("el cambio queda registrado").isEqualTo("DESISTIDA");
    assertThat(r.cuerpo().get("puedeDesistir").asBoolean()).isFalse();
    assertThat(enviar(ruta + "/desistimiento", token, new HashMap<>()).estado()).as("otra vez").isEqualTo(409);
    assertThat(eventos(Topologia.POSTULACION_ESTADO_CAMBIADO, p.get("id").asInt())).as("un solo aviso").hasSize(1);
    assertThat(postular(token, datos(), documentos()).estado()).as("vuelve a postular").isEqualTo(201);
  }

  @Test
  @DisplayName("RF-059: después de la citación ya no se desiste")
  void desistirCitada() {
    int id = postular(token, datos(), documentos()).cuerpo().get("id").asInt();
    forzar("UPDATE seleccion.postulacion SET estado = 'ADMITIDA' WHERE id_postulacion = " + id);
    assertThat(obtener(RUTA + "/" + id, token).cuerpo().get("puedeDesistir").asBoolean()).isTrue();
    forzar("INSERT INTO seleccion.oposicion (id_postulacion, tema, fecha_hora, lugar, id_registrado_por) VALUES (%d, 'Árboles', now() + interval '3 days', 'Aula 1', %d)".formatted(id, estudiante));
    var r = enviar(RUTA + "/" + id + "/desistimiento", token, new HashMap<>());
    assertThat(r.estado()).isEqualTo(409);
    assertThat(r.detalle()).contains("te citaron");
    assertThat(obtener(RUTA + "/" + id, token).cuerpo().get("puedeDesistir").asBoolean()).isFalse();
  }

  @Test
  @DisplayName("RF-012: reemplaza solo un documento observado y mientras la inscripción siga abierta; el anterior se conserva")
  void reemplazar() {
    var p = postular(token, datos(), documentos()).cuerpo();
    int id = p.get("id").asInt();
    int documento = p.get("documentos").get(0).get("id").asInt();
    assertThat(p.get("documentos").get(0).get("correccion").isNull()).isTrue();
    assertThat(reemplazar(token, id, documento, "otro.pdf", PDF).detalle()).as("sin observación").contains("observado");
    observar(documento);

    var observado = obtener(RUTA + "/" + id, token).cuerpo().get("documentos").get(0);
    assertThat(observado.get("correccion").get("formatos").size()).isPositive();
    assertThat(reemplazar(LlavesDePrueba.token(estudiante(carrera), "ESTUDIANTE"), id, documento, "otro.pdf", PDF).estado()).as("de otra persona").isEqualTo(404);
    assertThat(reemplazar(token, id, documento, "falso.pdf", "MZ programa".getBytes(StandardCharsets.US_ASCII)).error("archivo")).isNotEmpty();
    fechas(HOY.minusDays(8) + "", HOY.minusDays(1) + "");
    assertThat(obtener(RUTA + "/" + id, token).cuerpo().get("documentos").get(0).get("correccion").isNull()).isTrue();
    assertThat(reemplazar(token, id, documento, "tarde.pdf", PDF).detalle()).contains("La inscripción terminó");
    fechas(HOY + "", HOY + "");

    var r = reemplazar(token, id, documento, "corregido.pdf", PDF);
    assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    var nuevo = r.cuerpo().get("documentos").get(0);
    assertThat(r.cuerpo().get("documentos").size()).isEqualTo(3);
    assertThat(nuevo.get("nombre").asString()).isEqualTo("corregido.pdf");
    assertThat(nuevo.get("estado").asString()).isEqualTo("PENDIENTE");
    assertThat(PROPIETARIO.sql("SELECT vigente::text || estado FROM seleccion.documento_postulacion WHERE id_documento = :id").param("id", documento).query(String.class).single())
        .isEqualTo("falseOBSERVADO");
    assertThat(reemplazar(token, id, documento, "otra-vez.pdf", PDF).estado()).as("ya reemplazado").isEqualTo(409);
  }

  @Test
  @DisplayName("Dos reemplazos simultáneos del mismo documento dejan uno solo")
  void reemplazosSimultaneos() {
    var p = postular(token, datos(), documentos()).cuerpo();
    int id = p.get("id").asInt();
    int documento = p.get("documentos").get(0).get("id").asInt();
    observar(documento);
    var estados = IntStream.range(0, 4).mapToObj(i -> CompletableFuture.supplyAsync(() -> reemplazar(token, id, documento, "n" + i + ".pdf", PDF).estado()))
        .toList().stream().map(CompletableFuture::join).toList();
    assertThat(estados).containsOnlyOnce(200);
    assertThat(obtener(RUTA + "/" + id, token).cuerpo().get("documentos").size()).isEqualTo(3);
  }

  private void observar(int documento) {
    PROPIETARIO.sql("UPDATE seleccion.documento_postulacion SET estado = 'OBSERVADO', observacion = 'No se lee.', id_revisor = :quien, revisado_en = now() WHERE id_documento = :id")
        .param("quien", estudiante).param("id", documento).update();
  }
}
