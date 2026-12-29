package ec.edu.uteq.sgac.comun.datos;

import com.zaxxer.hikari.HikariDataSource;
import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.postgresql.PGConnection;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Al abrir cada transacción indica a la base quién la hace y desde dónde. Los disparadores de auditoría lo leen (RNF-003).
 * Los valores duran solo esa transacción, así que una conexión reutilizada no conserva al usuario anterior.
 * Mientras responda la réplica, las conexiones se renuevan cada pocos segundos: así pasan a la base principal en cuanto vuelve.
 */
public class TransaccionesAuditadas extends JdbcTransactionManager {

  private static final long ESPERA_NS = Duration.ofSeconds(2).toNanos();

  private final HikariDataSource pozo;
  private final AtomicLong renovadas = new AtomicLong(System.nanoTime() - ESPERA_NS);

  public TransaccionesAuditadas(HikariDataSource origen) {
    super(origen);
    this.pozo = origen;
  }

  @Override
  protected void prepareTransactionalConnection(Connection conexion, TransactionDefinition definicion) throws SQLException {
    super.prepareTransactionalConnection(conexion, definicion);
    if (soloConsulta(conexion)) renovarConexiones();
    if (definicion.isReadOnly()) return;
    try (var s = conexion.prepareStatement("SELECT set_config('sgac.id_usuario', ?, true), set_config('sgac.ip', ?, true)")) {
      s.setString(1, UsuarioActual.siHay().map(u -> String.valueOf(u.id())).orElse(""));
      s.setString(2, ip());
      s.execute();
    }
  }

  /** Las que están en uso se cierran al devolverlas. */
  private void renovarConexiones() {
    long ahora = System.nanoTime();
    long antes = renovadas.get();
    if (ahora - antes > ESPERA_NS && renovadas.compareAndSet(antes, ahora)) pozo.getHikariPoolMXBean().softEvictConnections();
  }

  /** PostgreSQL informa estos valores al conectarse y cuando cambian: leerlos no hace una consulta. */
  private static boolean soloConsulta(Connection conexion) throws SQLException {
    var pg = conexion.unwrap(PGConnection.class);
    return "on".equals(pg.getParameterStatus("in_hot_standby")) || "on".equals(pg.getParameterStatus("default_transaction_read_only"));
  }

  private static String ip() {
    return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a ? a.getRequest().getRemoteAddr() : "";
  }
}
