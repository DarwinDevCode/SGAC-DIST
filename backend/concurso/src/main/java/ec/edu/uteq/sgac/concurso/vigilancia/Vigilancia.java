package ec.edu.uteq.sgac.concurso.vigilancia;

import ec.edu.uteq.sgac.comun.datos.BaseSinCambios;
import ec.edu.uteq.sgac.comun.eventos.BandejaSalida;
import ec.edu.uteq.sgac.comun.eventos.Topologia;
import ec.edu.uteq.sgac.concurso.cuentas.Administradores;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

/**
 * Comprueba los otros servicios y las colas de descartes, y avisa a los administradores tras tres fallos seguidos (RNF-025).
 * El aviso sale por la bandeja de salida: si el caído es Avisos o RabbitMQ, llega cuando se recupera, y mientras tanto queda en el registro.
 */
@Component
public class Vigilancia {
  private static final Logger log = LoggerFactory.getLogger(Vigilancia.class);
  private static final int FALLOS = 3;
  private static final Duration ESPERA = Duration.ofSeconds(2);
  private static final int CLAVE_DE_BLOQUEO = 25;

  /** @param problema lo identifica: el mismo no se vuelve a avisar en 24 horas */
  private record DatosEvento(String problema, String titulo, String mensaje, List<Integer> destinatarios) {}

  private interface Comprobacion {
    /** Devuelve qué falla, o nulo si todo está bien. */
    String fallo();
  }

  private final JdbcClient jdbc;
  private final BandejaSalida bandeja;
  private final Administradores administradores;
  private final AmqpAdmin rabbit;
  private final RestClient http;
  private final TransactionTemplate transaccion;
  private final Map<String, String> servicios;
  private final boolean conReplica;
  private final Map<String, Integer> seguidos = new ConcurrentHashMap<>();

  Vigilancia(JdbcClient jdbc, BandejaSalida bandeja, Administradores administradores, AmqpAdmin rabbit, RestClient.Builder constructor, PlatformTransactionManager t,
      @Value("${sgac.acceso.url}") String acceso, @Value("${sgac.avisos.url}") String avisos,
      @Value("${sgac.ayudantias.url}") String ayudantias, @Value("${sgac.concurso.perfiles}") Set<String> perfiles) {
    this.conReplica = perfiles.contains("replica");
    this.jdbc = jdbc;
    this.bandeja = bandeja;
    this.administradores = administradores;
    this.rabbit = rabbit;
    this.transaccion = new TransactionTemplate(t);
    this.servicios = Map.of("Acceso", acceso, "Avisos", avisos, "Ayudantías", ayudantias);
    var fabrica = new JdkClientHttpRequestFactory();
    fabrica.setReadTimeout(ESPERA);
    this.http = constructor.requestFactory(fabrica).build();
  }

  @Scheduled(initialDelayString = "${sgac.concurso.vigilancia}", fixedDelayString = "${sgac.concurso.vigilancia}")
  public void revisar() {
    servicios.forEach((nombre, url) -> comprobar("servicio:" + nombre, "El servicio " + nombre + " no responde", () -> salud(nombre, url)));
    if (conReplica) comprobar("replica", "La réplica del concurso no está al día", this::replica);
    comprobar("descartes:" + Topologia.COLA_AVISOS, "Hay avisos sin entregar", () -> descartes(Topologia.COLA_AVISOS, "Avisos"));
    comprobar("descartes:" + Topologia.COLA_CONCURSO, "Hay cambios sin aplicar en Concurso", () -> descartes(Topologia.COLA_CONCURSO, "Concurso"));
    comprobar("descartes:" + Topologia.COLA_AYUDANTIAS, "Hay cambios sin aplicar en Ayudantías", () -> descartes(Topologia.COLA_AYUDANTIAS, "Ayudantías"));
    comprobar("descartes:" + Topologia.COLA_DOCUMENTOS, "Hay actas sin generar", () -> descartes(Topologia.COLA_DOCUMENTOS, "Concurso"));
  }

  /** La réplica solo sirve si recibe los cambios: detenida, nadie lo nota hasta que hace falta. */
  private String replica() {
    try {
      int conectadas = jdbc.sql("SELECT count(*) FROM pg_stat_replication WHERE usename = 'replicador'").query(Integer.class).single();
      return conectadas > 0 ? null : "La base principal funciona, pero su copia no recibe los cambios. Revisa el contenedor bd-concurso-replica o créala de nuevo con infra\\replica.ps1 -Crear.";
    } catch (DataAccessException e) {
      return null;
    }
  }

  private String salud(String nombre, String url) {
    try {
      http.get().uri(url + "/actuator/health/readiness").retrieve().toBodilessEntity();
      return null;
    } catch (Exception e) {
      return "Lleva varios minutos sin responder. Revisa el contenedor y los registros de " + nombre + ".";
    }
  }

  private String descartes(String cola, String servicio) {
    try {
      var estado = rabbit.getQueueInfo(cola + Topologia.DESCARTES);
      long cantidad = estado == null ? 0 : estado.getMessageCount();
      return cantidad == 0 ? null : "La cola %s%s tiene %d %s que %s no pudo procesar. Revisa sus registros.".formatted(cola, Topologia.DESCARTES, cantidad, cantidad == 1 ? "mensaje" : "mensajes", servicio);
    } catch (Exception e) {
      return "RabbitMQ no responde, así que los avisos y los cambios entre servicios esperan. Revisa su contenedor.";
    }
  }

  private void comprobar(String problema, String titulo, Comprobacion c) {
    String fallo = c.fallo();
    if (fallo == null) {
      seguidos.remove(problema);
      return;
    }
    if (seguidos.merge(problema, 1, Integer::sum) != FALLOS) return;
    log.error("{}. {}", titulo, fallo);
    try {
      avisar(problema, titulo, fallo);
    } catch (RuntimeException e) {
      if (!BaseSinCambios.pasajero(e)) throw e;
      // Sin base no se puede guardar el aviso: se intenta en la siguiente revisión
      seguidos.put(problema, FALLOS - 1);
    }
  }

  /** Las dos instancias de Concurso vigilan: el bloqueo hace que solo una avise. */
  private void avisar(String problema, String titulo, String mensaje) {
    transaccion.executeWithoutResult(s -> {
      jdbc.sql("SELECT pg_advisory_xact_lock(:clave)").param("clave", CLAVE_DE_BLOQUEO).query((f, i) -> true).single();
      boolean reciente = jdbc.sql("""
          SELECT EXISTS (SELECT 1 FROM soporte.evento WHERE tipo = :tipo AND datos->'datos'->>'problema' = :problema AND creado_en > now() - interval '24 hours')""")
          .param("tipo", Topologia.ALERTA_OPERACION).param("problema", problema).query(Boolean.class).single();
      if (!reciente) bandeja.registrar(Topologia.ALERTA_OPERACION, "operacion", 0, new DatosEvento(problema, titulo, mensaje, administradores.activos()));
    });
  }
}
