package ec.edu.uteq.sgac.concurso.archivos;

import java.nio.charset.StandardCharsets;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Respuesta con un archivo. Se descarga siempre: el navegador no lo abre dentro del sitio. */
public final class Descarga {

  private Descarga() {}

  public static ResponseEntity<Resource> de(Archivos.Contenido c) {
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(c.tipoMime())).contentLength(c.tamano())
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(c.nombre(), StandardCharsets.UTF_8).build().toString())
        .body(new InputStreamResource(c.datos()));
  }
}
