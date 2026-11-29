package com.developerander.reporte.controller;

import com.developerander.reporte.dto.MatriculaDto;
import com.developerander.reporte.dto.ResumenReporteDto;
import com.developerander.reporte.service.ReporteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
@CrossOrigin(origins = "*")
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
        return ResponseEntity.ok(resumen);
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
        return ResponseEntity.ok(lista);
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
        return ResponseEntity.ok(lista);
    }
}
