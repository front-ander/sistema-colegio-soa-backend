package com.developerander.microservice.colegio.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Asegura que la columna `matricula.estado` soporte los nuevos estados
 * (PENDIENTE_PAGO, EN_ESPERA) en bases MySQL creadas previamente con ENUM('REGISTRADA','ANULADA').
 */
@Component
public class SchemaMigrationRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaMigrationRunner.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        try {
            jdbcTemplate.execute(
                    "ALTER TABLE matricula MODIFY COLUMN estado VARCHAR(25) NOT NULL DEFAULT 'REGISTRADA'"
            );
            log.info("✅ [SCHEMA] Columna matricula.estado verificada como VARCHAR(25).");
        } catch (Exception e) {
            log.warn("⚠️ [SCHEMA] No se pudo ajustar matricula.estado (puede que aún no exista): {}", e.getMessage());
        }
    }
}
