package com.developerander.reporte.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

// ══════════════════════════════════════════════════════════════════════
// CONFIG: RestTemplateConfig
//
// Declara el bean RestTemplate que MatriculaClient usa para llamadas HTTP.
// Al ser un @Bean centralizado, Spring lo inyecta donde se necesite.
// ══════════════════════════════════════════════════════════════════════
@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
