package com.developerander.microservice.colegio.dto;

import lombok.Data;

/**
 * DTO para deserializar la respuesta de alumnos-service (/api/v1/estudiantes/{id}).
 */
@Data
public class EstudianteResponse {
    private String idEstudiante;
    private String codigoEstudiante;
    private String dni;
    private String nombres;
    private String apellidos;
    private ApoderadoResponse apoderado;
}
