package com.developerander.alumnos.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ApoderadoRequest {

    @NotBlank(message = "El DNI del apoderado es obligatorio")
    @Pattern(regexp = "\\d{8}", message = "El DNI del apoderado debe tener exactamente 8 dígitos")
    private String dni;

    @NotBlank(message = "Los nombres del apoderado son obligatorios")
    @Size(max = 100)
    private String nombres;

    @NotBlank(message = "Los apellidos del apoderado son obligatorios")
    @Size(max = 100)
    private String apellidos;

    @NotBlank(message = "El celular del apoderado es obligatorio")
    @Size(max = 15)
    private String celular;

    @NotBlank(message = "El correo del apoderado es obligatorio")
    @Email(message = "El correo del apoderado no es válido")
    @Size(max = 120)
    private String correo;
}
