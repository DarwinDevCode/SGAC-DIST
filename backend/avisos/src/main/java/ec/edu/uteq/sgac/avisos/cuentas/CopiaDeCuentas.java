package ec.edu.uteq.sgac.avisos.cuentas;

import ec.edu.uteq.sgac.comun.eventos.BandejaEntrada;
import ec.edu.uteq.sgac.comun.eventos.SobreEvento;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Mantiene la copia mínima de las cuentas con los eventos de Acceso (ADR-005). Nadie más la modifica. */
@Component
class CopiaDeCuentas {
  private static final String CONSUMIDOR = "avisos.cuentas";

  /** Solo lo que necesita Avisos; los demás campos del evento se ignoran (RNF-004). */
  record Cuenta(int idUsuario, String nombres, String apellidos, String correo, String estado) {}

  private final BandejaEntrada bandeja;
  private final JdbcClient jdbc;
  private final JsonMapper json;

  CopiaDeCuentas(BandejaEntrada bandeja, JdbcClient jdbc, JsonMapper json) {
    this.bandeja = bandeja;
    this.jdbc = jdbc;
    this.json = json;
  }

  @RabbitListener(queues = Topologia.COLA_AVISOS)
  void recibir(Message mensaje) {
    bandeja.recibir(CONSUMIDOR, mensaje.getBody(), this::aplicar);
  }

  private void aplicar(SobreEvento e) {
    if (!Topologia.CUENTA_ACTUALIZADA.equals(e.tipo())) throw new IllegalArgumentException("Tipo de evento no esperado: " + e.tipo());
    Cuenta c = json.treeToValue(e.datos(), Cuenta.class);
    // La condición final descarta un cambio más antiguo que el que ya se aplicó
    jdbc.sql("""
        INSERT INTO seguridad.usuario AS u (id_usuario, nombres, apellidos, correo, estado, secuencia_origen)
        VALUES (:id, :nombres, :apellidos, :correo, :estado, :secuencia)
        ON CONFLICT (id_usuario) DO UPDATE SET nombres = excluded.nombres, apellidos = excluded.apellidos, correo = excluded.correo,
               estado = excluded.estado, secuencia_origen = excluded.secuencia_origen
         WHERE u.secuencia_origen < excluded.secuencia_origen""")
        .param("id", c.idUsuario()).param("nombres", c.nombres()).param("apellidos", c.apellidos()).param("correo", c.correo())
        .param("estado", c.estado()).param("secuencia", e.secuencia()).update();
  }
}
