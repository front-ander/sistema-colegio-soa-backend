package com.developerander.reporte.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

// ══════════════════════════════════════════════════════════════════════
// DTO: ResumenReporteDto
//
// Respuesta del endpoint GET /api/v1/reportes/resumen
// Agrega estadísticas de matrículas consultadas al microservice-colegio.
//
// @Builder = permite construir el objeto con sintaxis fluida:
//   ResumenReporteDto.builder().total(5).registradas(4).build()
// ══════════════════════════════════════════════════════════════════════
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResumenReporteDto {

    private int totalMatriculas;             // Total de matrículas en el sistema
    private int matriculasRegistradas;       // Con estado REGISTRADA
    private int matriculasPendientesPago;    // Con estado PENDIENTE_PAGO
    private int matriculasEnEspera;          // Con estado EN_ESPERA
    private int matriculasAnuladas;          // Con estado ANULADA

    // Desglose por mes: { "2026-11" -> 12, "2026-10" -> 8 }
    private Map<String, Long> matriculasPorMes;

    private String generadoEn;               // Timestamp de generación del reporte
    private String correlationId;            // Para trazabilidad SOA
}
