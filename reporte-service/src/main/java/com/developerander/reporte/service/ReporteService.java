package com.developerander.reporte.service;

import com.developerander.reporte.client.MatriculaClient;
import com.developerander.reporte.dto.MatriculaDto;
import com.developerander.reporte.dto.ResumenReporteDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// ══════════════════════════════════════════════════════════════════════
// SERVICE: ReporteService
//
// Responsabilidad: agregar y transformar datos recibidos de otros
// microservicios para generar los reportes del colegio.
//
// NO tiene @Transactional porque no accede a ninguna BD.
// Toda la información proviene de llamadas HTTP a otros servicios.
// ══════════════════════════════════════════════════════════════════════
@Service
public class ReporteService {

    private static final Logger log = LoggerFactory.getLogger(ReporteService.class);

    @Autowired
    private MatriculaClient matriculaClient;

    // ── REPORTE RESUMEN ───────────────────────────────────────────────
    // Consulta TODAS las matrículas y calcula estadísticas agregadas:
    //   - Total de matrículas
    //   - Cuántas están REGISTRADAS vs ANULADAS
    //   - Desglose por mes (año-mes → cantidad)
    public ResumenReporteDto generarResumen(String authHeader) {
        log.info("📊 [REPORTE] Generando resumen de matrículas...");

        // Obtener todas las matrículas desde microservice-colegio
        List<MatriculaDto> todas = matriculaClient.obtenerTodasLasMatriculas(authHeader);

        // Calcular totales por estado
        long registradas = todas.stream()
                .filter(m -> "REGISTRADA".equalsIgnoreCase(m.getEstado()))
                .count();

        long anuladas = todas.stream()
                .filter(m -> "ANULADA".equalsIgnoreCase(m.getEstado()))
                .count();

        // Agrupar por mes: { "2026-11" -> 5, "2026-10" -> 3 }
        Map<String, Long> porMes = todas.stream()
                .filter(m -> m.getFechaMatricula() != null)
                .collect(Collectors.groupingBy(
                        m -> m.getFechaMatricula().getYear() + "-"
                                + String.format("%02d", m.getFechaMatricula().getMonthValue()),
                        Collectors.counting()
                ));

        log.info("📊 [REPORTE] Resumen: total={}, registradas={}, anuladas={}",
                todas.size(), registradas, anuladas);

        return ResumenReporteDto.builder()
                .totalMatriculas(todas.size())
                .matriculasRegistradas((int) registradas)
                .matriculasAnuladas((int) anuladas)
                .matriculasPorMes(porMes)
                .generadoEn(LocalDateTime.now().toString())
                .correlationId(MDC.get("correlationId"))
                .build();
    }

    // ── LISTADO COMPLETO ──────────────────────────────────────────────
    // Devuelve todas las matrículas tal cual vienen del servicio origen.
    // Útil para exportar o visualizar el detalle completo.
    public List<MatriculaDto> listarTodasLasMatriculas(String authHeader) {
        log.info("📋 [REPORTE] Listando todas las matrículas...");
        return matriculaClient.obtenerTodasLasMatriculas(authHeader);
    }

    // ── LISTADO POR ESTADO ────────────────────────────────────────────
    public List<MatriculaDto> listarPorEstado(String estado, String authHeader) {
        log.info("📋 [REPORTE] Listando matrículas con estado: {}", estado);
        return matriculaClient.obtenerPorEstado(estado.toUpperCase(), authHeader);
    }
}
