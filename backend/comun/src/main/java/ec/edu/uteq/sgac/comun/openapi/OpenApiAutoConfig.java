package ec.edu.uteq.sgac.comun.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.ArrayList;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(OpenApiCustomizer.class)
public class OpenApiAutoConfig {

  @Bean
  OpenAPI descripcionDeLaApi(@Value("${spring.application.name}") String servicio) {
    return new OpenAPI()
        .info(new Info().title("SGAC · " + servicio).version("v1"))
        .servers(List.of())
        .addSecurityItem(new SecurityRequirement().addList("token"))
        .components(new Components().addSecuritySchemes("token",
            new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
  }

  /** Los registros de Java siempre envían todos sus campos; los que admiten nulo se marcan en el propio esquema. */
  @Bean
  OpenApiCustomizer camposSiemprePresentes() {
    return api -> {
      if (api.getComponents() == null || api.getComponents().getSchemas() == null) return;
      api.getComponents().getSchemas().values().forEach(e -> {
        if (e.getProperties() != null) e.setRequired(new ArrayList<>(e.getProperties().keySet()));
      });
    };
  }
}
