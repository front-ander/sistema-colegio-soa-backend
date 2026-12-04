package com.developerander.microservice.colegio.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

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

        migrarAnioLectivoMatriculas();
        migrarAulasSecundaria();
        actualizarPeriodoAulasSemilla();
    }

    private void migrarAnioLectivoMatriculas() {
        try {
            int actualizadas = jdbcTemplate.update(
                    "UPDATE matricula SET anio_lectivo = YEAR(fecha_matricula) WHERE anio_lectivo IS NULL"
            );
            if (actualizadas > 0) {
                log.info("✅ [SCHEMA] Año lectivo completado para {} matrícula(s) existentes.", actualizadas);
            }
        } catch (DataAccessException e) {
            log.warn("⚠️ [SCHEMA] No se pudo completar anio_lectivo: {}", e.getMessage());
        }
    }

    private void migrarAulasSecundaria() {
        actualizarAulaSemilla("550e8400-e29b-41d4-a716-446655440011",
                "3ro Primaria", "1ro Secundaria", 35, 30);
        actualizarAulaSemilla("550e8400-e29b-41d4-a716-446655440012",
                "4to Primaria", "2do Secundaria", 35, 28);
        actualizarAulaSemilla("550e8400-e29b-41d4-a716-446655440013",
                "5to Primaria", "4to Secundaria", 40, 7);

        insertarAulaSiNoExiste("550e8400-e29b-41d4-a716-446655440014",
                "3ro Secundaria", 35, 25);
        insertarAulaSiNoExiste("550e8400-e29b-41d4-a716-446655440015",
                "5to Secundaria", 35, 1);
    }

    private void actualizarPeriodoAulasSemilla() {
        for (String id : List.of(
                "550e8400-e29b-41d4-a716-446655440011",
                "550e8400-e29b-41d4-a716-446655440012",
                "550e8400-e29b-41d4-a716-446655440013",
                "550e8400-e29b-41d4-a716-446655440014",
                "550e8400-e29b-41d4-a716-446655440015")) {
            jdbcTemplate.update(
                    "UPDATE aulas SET periodo = '2027' WHERE id_aula = ? AND periodo = '2026'",
                    id
            );
        }
    }

    private void actualizarAulaSemilla(String id, String gradoAnterior, String gradoNuevo,
                                       int capacidad, int vacantes) {
        int actualizadas = jdbcTemplate.update(
                "UPDATE aulas SET periodo = '2027', grado = ?, seccion = 'A', capacidad_maxima = ?, vacantes = ? " +
                        "WHERE id_aula = ? AND grado = ?",
                gradoNuevo, capacidad, vacantes, id, gradoAnterior
        );
        if (actualizadas > 0) {
            log.info("✅ [AULAS] Aula semilla {} migrada a {}.", id, gradoNuevo);
        }
    }

    private void insertarAulaSiNoExiste(String id, String grado, int capacidad, int vacantes) {
        int insertadas = jdbcTemplate.update(
                "INSERT INTO aulas (id_aula, periodo, grado, seccion, capacidad_maxima, vacantes) " +
                        "VALUES (?, '2027', ?, 'A', ?, ?) ON DUPLICATE KEY UPDATE id_aula = VALUES(id_aula)",
                id, grado, capacidad, vacantes
        );
        if (insertadas > 0) {
            log.info("✅ [AULAS] Aula semilla {} creada: {}.", id, grado);
        }
    }
}
