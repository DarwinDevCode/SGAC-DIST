package ec.edu.uteq.sgac.comun.archivos;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Volumen propio del servicio. Las claves las genera el sistema: nunca salen del nombre que envía la persona. */
class AlmacenEnDisco implements Almacen {
  private final Path raiz;

  AlmacenEnDisco(Path raiz) {
    this.raiz = raiz;
  }

  @Override
  public void guardar(String clave, byte[] contenido) {
    try {
      Path destino = raiz.resolve(clave);
      Files.createDirectories(destino.getParent());
      Files.write(destino, contenido);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public InputStream leer(String clave) {
    try {
      return Files.newInputStream(raiz.resolve(clave));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public void eliminar(String clave) {
    try {
      Files.deleteIfExists(raiz.resolve(clave));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
