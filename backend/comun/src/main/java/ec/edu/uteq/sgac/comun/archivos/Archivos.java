package ec.edu.uteq.sgac.comun.archivos;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;

/**
 * Registro y contenido de los archivos de un servicio, en su base y su volumen. Se admite un archivo por lo que contiene, no por su extensión (RNF-006).
 */
public class Archivos {
  private static final Logger REGISTRO = LoggerFactory.getLogger(Archivos.class);
  private static final int NOMBRE_MAXIMO = 200;

  /** Formatos que se reconocen, con los primeros bytes que los identifican. */
  public enum Formato {
    PDF("application/pdf", "%PDF-".getBytes(StandardCharsets.US_ASCII), "pdf"),
    JPG("image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "jpg", "jpeg"),
    PNG("image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'}, "png");

    final String tipoMime;
    private final byte[] firma;
    private final List<String> extensiones;

    Formato(String tipoMime, byte[] firma, String... extensiones) {
      this.tipoMime = tipoMime;
      this.firma = firma;
      this.extensiones = List.of(extensiones);
    }

    /** Un nombre sin extensión se admite: algunos teléfonos los generan así. */
    boolean corresponde(String nombre) {
      int punto = nombre.lastIndexOf('.');
      return punto < 0 || extensiones.contains(nombre.substring(punto + 1).toLowerCase(Locale.ROOT));
    }

    boolean reconoce(byte[] contenido) {
      return contenido.length > firma.length && Arrays.equals(contenido, 0, firma.length, firma, 0, firma.length);
    }
  }

  /** Cada servicio que guarde archivos la importa. */
  @Configuration
  public static class Configuracion {
    @Bean
    Archivos archivos(JdbcClient jdbc, @Value("${sgac.archivos}") Path raiz) {
      return new Archivos(jdbc, new AlmacenEnDisco(raiz));
    }
  }

  public record Contenido(String nombre, String tipoMime, long tamano, InputStream datos) {
    /** Un documento que se genera al pedirlo y no se guarda. */
    public static Contenido pdf(String nombre, byte[] pdf) {
      return new Contenido(nombre, Formato.PDF.tipoMime, pdf.length, new ByteArrayInputStream(pdf));
    }
  }

  private record Fila(String clave, String nombreOriginal, String tipoMime, long tamanoBytes) {}

  private final JdbcClient jdbc;
  private final Almacen almacen;

  Archivos(JdbcClient jdbc, Almacen almacen) {
    this.jdbc = jdbc;
    this.almacen = almacen;
  }

  /**
   * Guarda el archivo y devuelve su identificador. Si la transacción se deshace, el contenido también se elimina.
   *
   * @param carpeta agrupa los archivos del mismo tipo
   * @param campo donde se muestra el error si el archivo no se admite
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public int guardar(String carpeta, String nombre, byte[] contenido, List<Formato> admitidos, DataSize maximo, String campo) {
    if (contenido.length == 0) throw rechazo(campo, "El archivo está vacío.");
    if (contenido.length > maximo.toBytes()) throw rechazo(campo, "El archivo supera el máximo de " + enMegabytes(maximo) + " MB.");
    Formato formato = admitidos.stream().filter(f -> f.reconoce(contenido)).findFirst()
        .orElseThrow(() -> rechazo(campo, "El archivo no es un " + enumerar(admitidos) + " válido."));
    String nombreFinal = nombreSeguro(nombre);
    if (!formato.corresponde(nombreFinal)) throw rechazo(campo, "El contenido del archivo es " + formato + " y no corresponde a su extensión.");
    String clave = carpeta + "/" + UUID.randomUUID();
    return guardar(clave, nombreFinal, formato, contenido, UsuarioActual.obligatorio().id());
  }

  /** Un PDF que produce el propio sistema a pedido de una persona. */
  @Transactional(propagation = Propagation.MANDATORY)
  public int guardarGenerado(String carpeta, String nombre, byte[] pdf, int idUsuario) {
    return guardar(carpeta + "/" + UUID.randomUUID(), nombreSeguro(nombre), Formato.PDF, pdf, idUsuario);
  }

  /** Los de la carpeta, del más reciente al más antiguo. */
  @Transactional(readOnly = true)
  public List<Integer> enCarpeta(String carpeta) {
    return jdbc.sql("SELECT id_archivo FROM soporte.archivo WHERE starts_with(clave, :carpeta) ORDER BY id_archivo DESC").param("carpeta", carpeta + "/").query(Integer.class).list();
  }

  private int guardar(String clave, String nombre, Formato formato, byte[] contenido, int idUsuario) {
    alTerminar(TransactionSynchronization.STATUS_ROLLED_BACK, clave);
    almacen.guardar(clave, contenido);
    return jdbc.sql("""
        INSERT INTO soporte.archivo (clave, nombre_original, tipo_mime, tamano_bytes, sha256, id_subido_por)
        VALUES (:clave, :nombre, :tipo, :tamano, :huella, :usuario) RETURNING id_archivo""")
        .param("clave", clave).param("nombre", nombre).param("tipo", formato.tipoMime).param("tamano", contenido.length)
        .param("huella", huella(contenido)).param("usuario", idUsuario).query(Integer.class).single();
  }

  @Transactional(readOnly = true)
  public Contenido leer(int id) {
    Fila f = fila(id);
    return new Contenido(f.nombreOriginal(), f.tipoMime(), f.tamanoBytes(), almacen.leer(f.clave()));
  }

  /** El contenido se elimina cuando la transacción se confirma: si se deshace, el archivo sigue completo. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void eliminar(int id) {
    String clave = fila(id).clave();
    jdbc.sql("DELETE FROM soporte.archivo WHERE id_archivo = :id").param("id", id).update();
    alTerminar(TransactionSynchronization.STATUS_COMMITTED, clave);
  }

  private Fila fila(int id) {
    return jdbc.sql("SELECT clave, nombre_original, tipo_mime, tamano_bytes FROM soporte.archivo WHERE id_archivo = :id").param("id", id).query(Fila.class).single();
  }

  private void alTerminar(int resultado, String clave) {
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override
      public void afterCompletion(int estado) {
        if (estado != resultado) return;
        try {
          almacen.eliminar(clave);
        } catch (RuntimeException e) {
          REGISTRO.warn("Quedó un archivo sin registro: {}", clave, e);
        }
      }
    });
  }

  /** PDF; JPG o PDF; JPG, PDF o PNG. */
  private static String enumerar(List<Formato> formatos) {
    var nombres = formatos.stream().map(Enum::name).toList();
    int ultimo = nombres.size() - 1;
    return ultimo == 0 ? nombres.getFirst() : String.join(", ", nombres.subList(0, ultimo)) + " o " + nombres.get(ultimo);
  }

  private static String enMegabytes(DataSize d) {
    return BigDecimal.valueOf(d.toKilobytes()).divide(BigDecimal.valueOf(1024), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',');
  }

  private static ReglaException rechazo(String campo, String mensaje) {
    return ReglaException.campos(Map.of(campo, mensaje));
  }

  /** Algunos navegadores envían la ruta completa. Los caracteres de control no son parte de un nombre. */
  private static String nombreSeguro(String nombre) {
    String n = nombre == null ? "" : nombre.replaceAll(".*[/\\\\]", "").replaceAll("\\p{Cntrl}", "").strip();
    if (n.isEmpty()) return "archivo";
    return n.length() <= NOMBRE_MAXIMO ? n : n.substring(n.length() - NOMBRE_MAXIMO);
  }

  private static String huella(byte[] contenido) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
