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

        long pendientesPago = todas.stream()
                .filter(m -> "PENDIENTE_PAGO".equalsIgnoreCase(m.getEstado()))
                .count();

        long enEspera = todas.stream()
                .filter(m -> "EN_ESPERA".equalsIgnoreCase(m.getEstado()))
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

        log.info("📊 [REPORTE] Resumen: total={}, registradas={}, pendientesPago={}, enEspera={}, anuladas={}",
                todas.size(), registradas, pendientesPago, enEspera, anuladas);

        return ResumenReporteDto.builder()
                .totalMatriculas(todas.size())
                .matriculasRegistradas((int) registradas)
                .matriculasPendientesPago((int) pendientesPago)
                .matriculasEnEspera((int) enEspera)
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

    // ── GENERAR CSV ───────────────────────────────────────────────────
    // Convierte el listado de matrículas en bytes UTF-8 de un CSV con BOM
    // para que Excel lo abra correctamente con tildes y ñ.
    // Si estado == null o vacío, exporta todas.
    public byte[] generarCsv(String estado, String authHeader) {
        log.info("📥 [REPORTE] Generando CSV, estado='{}' ...", estado);

        List<MatriculaDto> lista;
        if (estado != null && !estado.isBlank()) {
            lista = matriculaClient.obtenerPorEstado(estado.toUpperCase(), authHeader);
        } else {
            lista = matriculaClient.obtenerTodasLasMatriculas(authHeader);
        }

        StringBuilder sb = new StringBuilder();
        // BOM UTF-8 — necesario para que Excel reconozca tildes y ñ al abrir el CSV
        sb.append('\uFEFF');
        // Cabecera
        sb.append("ID_MATRICULA,ID_ESTUDIANTE,ID_CARGO,ID_AULA,FECHA_MATRICULA,ESTADO\n");
        // Filas
        for (MatriculaDto m : lista) {
            sb.append(safeObj(m.getIdMatricula())).append(',')
              .append(safeObj(m.getIdEstudiante())).append(',')
              .append(safeObj(m.getIdCargo())).append(',')
              .append(safeObj(m.getIdAula())).append(',')
              .append(m.getFechaMatricula() != null ? m.getFechaMatricula().toString() : "").append(',')
              .append(safeObj(m.getEstado())).append('\n');
        }

        log.info("📥 [REPORTE] CSV generado con {} filas", lista.size());
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private String safeObj(Object val) {
        return val != null ? val.toString() : "";
    }

    private String safe(String val) {
        return val != null ? val : "";
    }
}
