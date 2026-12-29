package ec.edu.uteq.sgac.comun.eventos;

import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration(afterName = {
    "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration",
    "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration",
    "org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.OpenTelemetryTracingAutoConfiguration"})
@ConditionalOnClass({RabbitTemplate.class, JdbcClient.class})
@EnableScheduling
public class EventosAutoConfig {

  @Bean
  Declarables topologiaDeEventos() {
    return Topologia.declarar();
  }

  @Bean
  TrazaActual trazaActual(Tracer rastreador, Propagator propagador) {
    return new TrazaActual(rastreador, propagador);
  }

  @Bean
  BandejaEntrada bandejaEntrada(JdbcClient jdbc, PlatformTransactionManager t, JsonMapper json) {
    return new BandejaEntrada(jdbc, new TransactionTemplate(t), json);
  }

  /** Solo en los servicios que publican: Avisos no tiene bandeja de salida. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnProperty("sgac.eventos.publica")
  static class Salida {
    @Bean
    BandejaSalida bandejaSalida(JdbcClient jdbc, JsonMapper json, TrazaActual traza) {
      return new BandejaSalida(jdbc, json, traza);
    }

    @Bean
    PublicadorSalida publicadorSalida(JdbcClient jdbc, RabbitTemplate rabbit, PlatformTransactionManager t, JsonMapper json, TrazaActual traza,
        @Value("${spring.application.name}") String productor) {
      return new PublicadorSalida(jdbc, rabbit, new TransactionTemplate(t), json, traza, productor);
    }
  }
}
