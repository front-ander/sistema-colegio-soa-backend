package com.developerander.alumnos.dto;

import com.developerander.alumnos.entity.ApoderadoEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EstudianteResponse {

    private String idEstudiante;
    private String codigoEstudiante;
    private String dni;
    private String nombres;
    private String apellidos;
    private LocalDate fechaNacimiento;
    private String sexo;
    private String direccion;
    private String idApoderado;
    private String parentesco;
    private ApoderadoEntity apoderado;
}
