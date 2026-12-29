package ec.edu.uteq.sgac.gateway;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Instancias de un servicio, por turnos. Docker entrega una dirección por cada contenedor en marcha: al agregar o quitar uno no hay
 * que cambiar la configuración. La que acaba de fallar pasa al final durante unos segundos.
 */
class Instancias {
  private static final Duration DESCANSO = Duration.ofSeconds(10);

  private final List<URI> direcciones;
  private final AtomicInteger turno = new AtomicInteger();
  private final Map<URI, Instant> conFallas = new ConcurrentHashMap<>();

  Instancias(List<URI> direcciones) {
    this.direcciones = direcciones;
  }

  /** En el orden en que conviene intentarlas. */
  List<URI> porTurno() {
    var todas = new ArrayList<URI>();
    direcciones.forEach(d -> todas.addAll(resolver(d)));
    Collections.sort(todas);
    Collections.rotate(todas, -Math.floorMod(turno.getAndIncrement(), todas.size()));
    conFallas.values().removeIf(hasta -> hasta.isBefore(Instant.now()));
    todas.sort(Comparator.comparing(conFallas::containsKey));
    return todas;
  }

  void fallo(URI instancia) {
    conFallas.put(instancia, Instant.now().plus(DESCANSO));
  }

  private static List<URI> resolver(URI direccion) {
    try {
      var uris = new ArrayList<URI>();
      for (InetAddress ip : InetAddress.getAllByName(direccion.getHost())) {
        String host = ip.getHostAddress();
        uris.add(UriComponentsBuilder.fromUri(direccion).host(host.contains(":") ? "[" + host + "]" : host).build(true).toUri());
      }
      return uris;
    } catch (UnknownHostException e) {
      // Ninguna en marcha: el intento falla con la dirección original y la persona recibe el mensaje de servicio no disponible
      return List.of(direccion);
    }
  }
}
