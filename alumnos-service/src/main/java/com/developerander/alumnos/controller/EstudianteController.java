package com.developerander.alumnos.controller;

import com.developerander.alumnos.dto.EstudianteRequest;
import com.developerander.alumnos.dto.EstudianteResponse;
import com.developerander.alumnos.service.EstudianteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@CrossOrigin(origins = "*", exposedHeaders = {"X-Correlation-ID"})
@RequestMapping("/api/v1/estudiantes")
@Tag(name = "Estudiantes", description = "Gestión de estudiantes reales en colegio_estudiante_db")
public class EstudianteController {

    @Autowired
    private EstudianteService estudianteService;

    @Operation(summary = "Listar estudiantes", description = "Retorna todos los estudiantes ordenados por apellidos. Soporta filtro opcional ?q=")
    @GetMapping
    public ResponseEntity<List<EstudianteResponse>> listar(@RequestParam(required = false) String q) {
        return ResponseEntity.ok(estudianteService.listarEstudiantes(q));
    }

    @Operation(summary = "Buscar estudiante por ID")
    @GetMapping("/{id}")
    public ResponseEntity<EstudianteResponse> obtenerPorId(@PathVariable String id) {
        return ResponseEntity.ok(estudianteService.obtenerPorId(id));
    }

    @Operation(summary = "Buscar estudiante por DNI")
    @GetMapping("/dni/{dni}")
    public ResponseEntity<EstudianteResponse> obtenerPorDni(@PathVariable String dni) {
        return ResponseEntity.ok(estudianteService.obtenerPorDni(dni));
    }

    @Operation(summary = "Registrar nuevo estudiante", description = "Valida unicidad de DNI y código de estudiante; permite vincular apoderado existente o crear uno nuevo.")
    @PostMapping
    public ResponseEntity<EstudianteResponse> crear(@Valid @RequestBody EstudianteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(estudianteService.crearEstudiante(request));
    }

    @Operation(summary = "Actualizar estudiante existente")
    @PutMapping("/{id}")
    public ResponseEntity<EstudianteResponse> actualizar(
            @PathVariable String id,
            @Valid @RequestBody EstudianteRequest request) {
        return ResponseEntity.ok(estudianteService.actualizarEstudiante(id, request));
    }

    @Operation(summary = "Eliminar estudiante")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id, HttpServletRequest request) {
        String rol = (String) request.getAttribute("jwt-rol");
        if (!"SECRETARIA".equals(rol) && !"DIRECCION".equals(rol)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        estudianteService.eliminarEstudiante(id, request.getHeader("Authorization"));
        return ResponseEntity.noContent().build();
    }
}
