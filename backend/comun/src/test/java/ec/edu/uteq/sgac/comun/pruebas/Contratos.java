package ec.edu.uteq.sgac.comun.pruebas;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Compara lo que hace el servicio con los contratos guardados en la carpeta «contratos». Si un cambio es intencional,
 * se regeneran con «mvnw test -Dcontratos.actualizar=true» y se revisan en el mismo commit.
 */
public final class Contratos {
  private static final Path CARPETA = Path.of("..", "..", "contratos").toAbsolutePath().normalize();
  private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();

  private Contratos() {}

  public static void comprobarApi(String archivo, String actual) {
    Path ruta = CARPETA.resolve(archivo);
    String texto = JSON.writeValueAsString(JSON.treeToValue(JSON.readTree(actual), Object.class)).replace("\r\n", "\n") + "\n";
    if (Boolean.getBoolean("contratos.actualizar")) {
      escribir(ruta, texto);
      return;
    }
    assertThat(texto).as("La API cambió respecto de contratos/" + archivo).isEqualTo(leer(archivo));
  }

  public static String leer(String archivo) {
    try {
      return Files.readString(CARPETA.resolve(archivo)).replace("\r\n", "\n");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** El evento tiene exactamente los campos del ejemplo del contrato, con los mismos tipos. Un valor nulo es válido en los que el ejemplo marca con nulo u objeto. */
  public static void comprobarEvento(String archivoEjemplo, String evento) {
    assertThat(estructura("", JSON.readTree(evento))).as("Estructura de " + archivoEjemplo).isEqualTo(estructura("", JSON.readTree(leer(archivoEjemplo))));
  }

  private static Set<String> estructura(String ruta, JsonNode n) {
    Set<String> s = new LinkedHashSet<>();
    if (n.isObject()) {
      n.properties().stream().sorted(java.util.Map.Entry.comparingByKey()).forEach(e -> s.addAll(estructura(ruta + "." + e.getKey(), e.getValue())));
    } else if (n.isArray()) {
      if (n.isEmpty()) s.add(ruta + "[]");
      n.forEach(x -> s.addAll(estructura(ruta + "[]", x)));
    } else {
      s.add(ruta + ":" + n.getNodeType());
    }
    return s;
  }

  private static void escribir(Path ruta, String texto) {
    try {
      Files.createDirectories(ruta.getParent());
      Files.writeString(ruta, texto);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
