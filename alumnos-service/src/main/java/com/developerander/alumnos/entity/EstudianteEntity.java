package com.developerander.alumnos.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;

@Data
@Entity
@Table(name = "estudiantes")
public class EstudianteEntity {

    @Id
    @Column(name = "id_estudiante", length = 36)
    private String idEstudiante;

    @Column(name = "codigo_estudiante", nullable = false, unique = true, length = 20)
    private String codigoEstudiante;

    @Column(nullable = false, unique = true, length = 8)
    private String dni;

    @Column(nullable = false, length = 100)
    private String nombres;

    @Column(nullable = false, length = 100)
    private String apellidos;

    @Column(name = "fecha_nacimiento", nullable = false)
    private LocalDate fechaNacimiento;

    @Column(nullable = false, length = 1)
    private String sexo;

    @Column(length = 200)
    private String direccion;

    @Column(name = "id_apoderado", nullable = false, length = 36)
    private String idApoderado;

    @Column(nullable = false, length = 30)
    private String parentesco;
}
