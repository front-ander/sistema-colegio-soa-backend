package com.developerander.microservice.colegio.controller;

import com.developerander.microservice.colegio.entity.Aula;
import com.developerander.microservice.colegio.repository.AulaRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@CrossOrigin(origins = "*", exposedHeaders = {"X-Correlation-ID"})
@RequestMapping("/api/v1/aulas")
@Tag(name = "Aulas", description = "Consulta de aulas y vacantes disponibles en tiempo real")
public class AulaController {

    @Autowired
    private AulaRepository aulaRepository;

    @Operation(summary = "Listar todas las aulas con vacantes disponibles")
    @GetMapping
    public ResponseEntity<List<Aula>> listarAulas() {
        return ResponseEntity.ok(aulaRepository.findAllByOrderByPeriodoAscGradoAscSeccionAsc());
    }
}
