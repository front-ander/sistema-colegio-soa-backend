package com.developerander.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegistroEstudianteRequest {

    private String username; // Opcional: si no se envía, se usa el DNI

    @NotBlank(message = "La contraseña es obligatoria")
    @Size(min = 8, message = "La contraseña debe tener al menos 8 caracteres")
    private String password;

    @NotBlank(message = "El DNI es obligatorio")
    @Pattern(regexp = "\\d{8}", message = "El DNI debe tener 8 dígitos")
    private String dni;

    @NotBlank(message = "Los nombres son obligatorios")
    private String nombres;

    @NotBlank(message = "Los apellidos son obligatorios")
    private String apellidos;

    private String fechaNacimiento; // YYYY-MM-DD (opcional, default 2012-01-01)
    private String sexo;            // M o F (opcional, default M)
    private String direccion;

    @NotBlank(message = "El parentesco con el apoderado es obligatorio")
    private String parentesco;

    @Valid
    @NotNull(message = "Los datos del apoderado son obligatorios")
    private RegistroApoderadoRequest apoderado;
}
