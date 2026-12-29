package ec.edu.uteq.sgac.concurso.archivos;

import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;

/** Registro y contenido de los archivos. Se admite un archivo por lo que contiene, no por su extensión (RNF-006). */
@Service
public class Archivos {
  private static final Logger REGISTRO = LoggerFactory.getLogger(Archivos.class);
  private static final int NOMBRE_MAXIMO = 200;

  /** Formatos que se reconocen, con los primeros bytes que los identifican. */
  public enum Formato {
    PDF("application/pdf", "%PDF-".getBytes(StandardCharsets.US_ASCII));

    final String tipoMime;
    private final byte[] firma;

    Formato(String tipoMime, byte[] firma) {
      this.tipoMime = tipoMime;
      this.firma = firma;
    }

    boolean reconoce(byte[] contenido) {
      return contenido.length > firma.length && Arrays.equals(contenido, 0, firma.length, firma, 0, firma.length);
    }
  }

  public record Contenido(String nombre, String tipoMime, long tamano, InputStream datos) {}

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
    if (contenido.length > maximo.toBytes()) throw rechazo(campo, "El archivo supera el máximo de " + maximo.toMegabytes() + " MB.");
    Formato formato = admitidos.stream().filter(f -> f.reconoce(contenido)).findFirst()
        .orElseThrow(() -> rechazo(campo, "El archivo no es un " + String.join(" o ", admitidos.stream().map(Enum::name).toList()) + " válido."));
    String clave = carpeta + "/" + UUID.randomUUID();
    alTerminar(TransactionSynchronization.STATUS_ROLLED_BACK, clave);
    almacen.guardar(clave, contenido);
    return jdbc.sql("""
        INSERT INTO soporte.archivo (clave, nombre_original, tipo_mime, tamano_bytes, sha256, id_subido_por)
        VALUES (:clave, :nombre, :tipo, :tamano, :huella, :usuario) RETURNING id_archivo""")
        .param("clave", clave).param("nombre", nombreSeguro(nombre)).param("tipo", formato.tipoMime).param("tamano", contenido.length)
        .param("huella", huella(contenido)).param("usuario", UsuarioActual.obligatorio().id()).query(Integer.class).single();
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
