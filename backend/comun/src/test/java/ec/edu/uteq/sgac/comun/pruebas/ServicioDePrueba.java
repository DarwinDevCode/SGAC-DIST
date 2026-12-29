package ec.edu.uteq.sgac.comun.pruebas;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Servidor HTTP que ocupa el lugar de otro servicio y responde lo que indique cada prueba. */
public class ServicioDePrueba {
  private final HttpServer servidor;
  private final AtomicInteger recibidas = new AtomicInteger();
  private final AtomicInteger porCortar = new AtomicInteger();
  private volatile int estado = 200;
  private volatile String cuerpo = "{}";
  private volatile long demoraMs;
  private volatile String autorizacion;
  private volatile String traza;

  public ServicioDePrueba() {
    try {
      servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    servidor.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    servidor.createContext("/", x -> {
      recibidas.incrementAndGet();
      autorizacion = x.getRequestHeaders().getFirst("Authorization");
      traza = x.getRequestHeaders().getFirst("traceparent");
      byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
      try (x) {
        if (porCortar.getAndUpdate(n -> Math.max(0, n - 1)) > 0) return;
        Thread.sleep(demoraMs);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(estado, b.length);
        x.getResponseBody().write(b);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    });
    servidor.start();
  }

  public String url() {
    return "http://127.0.0.1:" + servidor.getAddress().getPort();
  }

  public void responder(int estado, String cuerpo, long demoraMs) {
    this.estado = estado;
    this.cuerpo = cuerpo;
    this.demoraMs = demoraMs;
  }

  /** Las siguientes solicitudes se quedan sin respuesta: la conexión se cierra, como al reiniciar el servicio. */
  public void cortar(int solicitudes) {
    porCortar.set(solicitudes);
  }

  public void detener() {
    servidor.stop(0);
  }

  public int recibidas() {
    return recibidas.get();
  }

  public String ultimaAutorizacion() {
    return autorizacion;
  }

  public String ultimaTraza() {
    return traza;
  }
}
