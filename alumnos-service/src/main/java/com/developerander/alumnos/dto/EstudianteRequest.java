package com.developerander.alumnos.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class EstudianteRequest {

    @Size(max = 20, message = "El código de estudiante no puede superar 20 caracteres")
    private String codigoEstudiante;

    @NotBlank(message = "El DNI del estudiante es obligatorio")
    @Pattern(regexp = "\\d{8}", message = "El DNI debe tener exactamente 8 dígitos")
    private String dni;

    @NotBlank(message = "Los nombres son obligatorios")
    @Size(max = 100)
    private String nombres;

    @NotBlank(message = "Los apellidos son obligatorios")
    @Size(max = 100)
    private String apellidos;

    @NotNull(message = "La fecha de nacimiento es obligatoria")
    private LocalDate fechaNacimiento;

    @NotBlank(message = "El sexo es obligatorio (M o F)")
    @Pattern(regexp = "[MFmf]", message = "El sexo debe ser M o F")
    private String sexo;

    @Size(max = 200)
    private String direccion;

    /**
     * Se puede enviar idApoderado (si ya existe) o el objeto apoderado (para crear o reutilizar por DNI).
     */
    private String idApoderado;

    @NotBlank(message = "El parentesco es obligatorio")
    @Size(max = 30)
    private String parentesco;

    @Valid
    private ApoderadoRequest apoderado;
}
