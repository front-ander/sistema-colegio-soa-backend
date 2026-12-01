package com.developerander.reporte.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

// ══════════════════════════════════════════════════════════════════════
// DTO: MatriculaDto
//
// Representa UNA matrícula recibida desde microservice-colegio (8080).
// Solo incluye los campos que el reporte-service necesita mostrar.
// No tiene anotaciones JPA porque este servicio no tiene BD.
// ══════════════════════════════════════════════════════════════════════
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MatriculaDto {

    private UUID idMatricula;
    private UUID idEstudiante;
    private UUID idAula;
    private UUID idCargo;
    private LocalDate fechaMatricula;
    private String estado;          // "REGISTRADA" o "ANULADA"
}
