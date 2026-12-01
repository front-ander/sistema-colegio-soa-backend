package com.developerander.reporte.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// ══════════════════════════════════════════════════════════════════════
// CONFIG: SwaggerConfig
//
// Configura Swagger UI con:
//   - Información del servicio (nombre, versión, contacto)
//   - Esquema de seguridad JWT (botón "Authorize" en Swagger UI)
//
// Acceso: http://localhost:8084/swagger-ui.html
// ══════════════════════════════════════════════════════════════════════
@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Reporte Service API")
                        .description("Microservicio de Reportes SOA — Genera estadísticas y listados "
                                + "de matrículas escolares consultando otros servicios del ecosistema.")
                        .version("v1.0")
                        .contact(new Contact()
                                .name("DeveloperAnder")
                                .url("https://github.com/developerander")))
                .addSecurityItem(new SecurityRequirement().addList("Bearer Auth"))
                .components(new Components()
                        .addSecuritySchemes("Bearer Auth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
