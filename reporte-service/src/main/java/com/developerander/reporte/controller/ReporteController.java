package com.developerander.reporte.controller;

import com.developerander.reporte.dto.MatriculaDto;
import com.developerander.reporte.dto.ResumenReporteDto;
import com.developerander.reporte.service.ReporteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

// ══════════════════════════════════════════════════════════════════════
// CONTROLLER: ReporteController
//
// Prefijo: /api/v1/reportes
// Puerto: 8084
//
// Endpoints de solo-lectura que agregan información de otros servicios.
// No modifica datos — solo consulta y presenta estadísticas.
// ══════════════════════════════════════════════════════════════════════
@RestController
// exposedHeaders → permite que el JS del frontend lea X-Correlation-ID
// y Content-Disposition desde response.headers.get() después del fetch().
// Sin esto el browser bloquea la lectura por política CORS.
@CrossOrigin(origins = "*", exposedHeaders = {"X-Correlation-ID", "Content-Disposition"})
@RequestMapping("/api/v1/reportes")
@Tag(name = "Reportes", description = "Consultas y estadísticas agregadas de matrículas escolares")
public class ReporteController {

    @Autowired
    private ReporteService reporteService;

    // ══════════════════════════════════════════════════════════════════
    // GET /api/v1/reportes/resumen
    // Resumen estadístico: total, registradas, anuladas, desglose por mes
    // ══════════════════════════════════════════════════════════════════
    @Operation(
        summary = "Resumen estadístico de matrículas",
        description = "Consulta todas las matrículas del sistema y retorna un resumen con totales, "
                    + "cantidad por estado (REGISTRADA/ANULADA) y desglose por mes."
    )
    @ApiResponse(responseCode = "200", description = "Resumen generado exitosamente")
    @GetMapping("/resumen")
    public ResponseEntity<ResumenReporteDto> obtenerResumen(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        ResumenReporteDto resumen = reporteService.generarResumen(authHeader);
        return ResponseEntity.ok()
                .header("X-Correlation-ID", safeCorr())
                .body(resumen);
    }

    // ══════════════════════════════════════════════════════════════════
    // GET /api/v1/reportes/matriculas
    // Lista completa de todas las matrículas (detalle)
    // ══════════════════════════════════════════════════════════════════
    @Operation(
        summary = "Listado completo de matrículas",
        description = "Retorna el detalle de todas las matrículas consultadas al microservice-colegio."
    )
    @ApiResponse(responseCode = "200", description = "Lista obtenida exitosamente")
    @GetMapping("/matriculas")
    public ResponseEntity<List<MatriculaDto>> listarMatriculas(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        List<MatriculaDto> lista = reporteService.listarTodasLasMatriculas(authHeader);
        return ResponseEntity.ok()
                .header("X-Correlation-ID", safeCorr())
                .body(lista);
    }

    // ══════════════════════════════════════════════════════════════════
    // GET /api/v1/reportes/matriculas/estado/{estado}
    // Filtra matrículas por estado: REGISTRADA o ANULADA
    // ══════════════════════════════════════════════════════════════════
    @Operation(
        summary = "Matrículas filtradas por estado",
        description = "Filtra las matrículas por estado: REGISTRADA o ANULADA."
    )
    @ApiResponse(responseCode = "200", description = "Lista filtrada obtenida exitosamente")
    @GetMapping("/matriculas/estado/{estado}")
    public ResponseEntity<List<MatriculaDto>> listarPorEstado(
            @Parameter(description = "Estado: REGISTRADA | ANULADA", required = true)
            @PathVariable String estado,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        List<MatriculaDto> lista = reporteService.listarPorEstado(estado, authHeader);
        return ResponseEntity.ok()
                .header("X-Correlation-ID", safeCorr())
                .body(lista);
    }

    // ══════════════════════════════════════════════════════════════════
    // GET /api/v1/reportes/matriculas/csv
    // Descarga el listado de matrículas como archivo CSV.
    // Parámetro opcional ?estado=REGISTRADA|ANULADA  (sin valor = todas)
    // ══════════════════════════════════════════════════════════════════
    @Operation(
        summary = "Descargar reporte en CSV",
        description = "Genera y descarga un archivo CSV con el listado de matrículas. "
                    + "Parámetro opcional 'estado' para filtrar: REGISTRADA | ANULADA. "
                    + "Sin parámetro descarga todas."
    )
    @ApiResponse(responseCode = "200", description = "Archivo CSV generado exitosamente")
    @GetMapping("/matriculas/csv")
    public ResponseEntity<byte[]> descargarCsv(
            @Parameter(description = "Filtro opcional de estado: REGISTRADA | ANULADA")
            @RequestParam(required = false) String estado,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        byte[] csv = reporteService.generarCsv(estado, authHeader);

        String sufijo  = (estado != null && !estado.isBlank()) ? "_" + estado.toLowerCase() : "_todas";
        String archivo = "matriculas" + sufijo + "_" + LocalDate.now() + ".csv";

        return ResponseEntity.ok()
                .header("Content-Type", "text/csv; charset=UTF-8")
                .header("Content-Disposition", "attachment; filename=\"" + archivo + "\"")
                .header("X-Correlation-ID", safeCorr())
                .body(csv);
    }

    // ── Helper: evita NullPointerException si el MDC no tiene valor ──
    private String safeCorr() {
        String v = MDC.get("correlationId");
        return v != null ? v : "";
    }
}
