package com.developerander.alumnos.controller;

import com.developerander.alumnos.dto.ApoderadoRequest;
import com.developerander.alumnos.entity.ApoderadoEntity;
import com.developerander.alumnos.service.EstudianteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@CrossOrigin(origins = "*", exposedHeaders = {"X-Correlation-ID"})
@RequestMapping("/api/v1/apoderados")
@Tag(name = "Apoderados", description = "Gestión de apoderados en colegio_estudiante_db")
public class ApoderadoController {

    @Autowired
    private EstudianteService estudianteService;

    @Operation(summary = "Listar todos los apoderados")
    @GetMapping
    public ResponseEntity<List<ApoderadoEntity>> listar() {
        return ResponseEntity.ok(estudianteService.listarApoderados());
    }

    @Operation(summary = "Buscar apoderado por ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApoderadoEntity> obtenerPorId(@PathVariable String id) {
        return ResponseEntity.ok(estudianteService.obtenerApoderado(id));
    }

    @Operation(summary = "Registrar nuevo apoderado", description = "Valida que no exista otro apoderado con el mismo DNI.")
    @PostMapping
    public ResponseEntity<ApoderadoEntity> crear(@Valid @RequestBody ApoderadoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(estudianteService.crearApoderado(request));
    }

    @Operation(summary = "Actualizar apoderado")
    @PutMapping("/{id}")
    public ResponseEntity<ApoderadoEntity> actualizar(
            @PathVariable String id,
            @Valid @RequestBody ApoderadoRequest request) {
        return ResponseEntity.ok(estudianteService.actualizarApoderado(id, request));
    }

    @Operation(summary = "Eliminar apoderado")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        estudianteService.eliminarApoderado(id);
        return ResponseEntity.noContent().build();
    }
}
