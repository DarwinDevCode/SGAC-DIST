package ec.edu.uteq.sgac.comun.datos;

import ec.edu.uteq.sgac.comun.seguridad.UsuarioActual;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Al abrir cada transacción indica a la base quién la hace y desde dónde. Los disparadores de auditoría lo leen (RNF-003).
 * Los valores duran solo esa transacción, así que una conexión reutilizada no conserva al usuario anterior.
 */
public class TransaccionesAuditadas extends JdbcTransactionManager {

  public TransaccionesAuditadas(DataSource origen) {
    super(origen);
  }

  @Override
  protected void prepareTransactionalConnection(Connection conexion, TransactionDefinition definicion) throws SQLException {
    super.prepareTransactionalConnection(conexion, definicion);
    if (definicion.isReadOnly()) return;
    try (var s = conexion.prepareStatement("SELECT set_config('sgac.id_usuario', ?, true), set_config('sgac.ip', ?, true)")) {
      s.setString(1, UsuarioActual.siHay().map(u -> String.valueOf(u.id())).orElse(""));
      s.setString(2, ip());
      s.execute();
    }
  }

  private static String ip() {
    return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a ? a.getRequest().getRemoteAddr() : "";
  }
}
