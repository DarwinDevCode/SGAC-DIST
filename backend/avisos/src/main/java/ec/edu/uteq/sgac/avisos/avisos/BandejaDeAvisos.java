package ec.edu.uteq.sgac.avisos.avisos;

import ec.edu.uteq.sgac.comun.datos.Pagina;
import ec.edu.uteq.sgac.comun.errores.ReglaException;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Avisos de quien ingresó, sin importar el rol con el que trabaje (CU-02; RF-018). */
@Service
public class BandejaDeAvisos {

  /** @param enlace pantalla del registro relacionado; nulo si no la hay */
  @Schema(name = "Aviso")
  public record Aviso(long id, String titulo, String mensaje, @Schema(nullable = true) String enlace, OffsetDateTime creadoEn, boolean leido) {}

  private final JdbcClient jdbc;

  BandejaDeAvisos(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional(readOnly = true)
  public Pagina<Aviso> listar(boolean soloSinLeer, int pagina, int tamano) {
    int numero = Math.max(0, pagina);
    int filas = Pagina.tamanoValido(tamano);
    String filtro = " FROM soporte.aviso WHERE id_usuario = :usuario" + (soloSinLeer ? " AND leido_en IS NULL" : "");
    int usuario = UsuarioActual.obligatorio().id();
    long total = jdbc.sql("SELECT count(*)" + filtro).param("usuario", usuario).query(Long.class).single();
    var contenido = jdbc.sql("SELECT id_aviso AS id, titulo, mensaje, enlace, creado_en, leido_en IS NOT NULL AS leido" + filtro
        + " ORDER BY creado_en DESC, id_aviso DESC LIMIT :filas OFFSET :desde")
        .param("usuario", usuario).param("filas", filas).param("desde", (long) numero * filas).query(Aviso.class).list();
    return new Pagina<>(contenido, numero, filas, total);
  }

  @Transactional(readOnly = true)
  public int sinLeer() {
    return jdbc.sql("SELECT count(*) FROM soporte.aviso WHERE id_usuario = :usuario AND leido_en IS NULL").param("usuario", UsuarioActual.obligatorio().id()).query(Integer.class).single();
  }

  /** Conserva la fecha de la primera lectura. */
  @Transactional
  public void leer(long id) {
    int propios = jdbc.sql("UPDATE soporte.aviso SET leido_en = coalesce(leido_en, now()) WHERE id_aviso = :id AND id_usuario = :usuario")
        .param("id", id).param("usuario", UsuarioActual.obligatorio().id()).update();
    if (propios == 0) throw ReglaException.noEncontrado("El aviso no existe.");
  }

  /** @param hasta el más reciente que la persona vio: uno que llegue mientras tanto sigue sin leer */
  @Transactional
  public void leerTodos(long hasta) {
    jdbc.sql("UPDATE soporte.aviso SET leido_en = now() WHERE id_usuario = :usuario AND id_aviso <= :hasta AND leido_en IS NULL")
        .param("usuario", UsuarioActual.obligatorio().id()).param("hasta", hasta).update();
  }
}
