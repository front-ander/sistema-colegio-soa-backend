package com.developerander.alumnos.entity;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "apoderados")
public class ApoderadoEntity {

    @Id
    @Column(name = "id_apoderado", length = 36)
    private String idApoderado;

    @Column(nullable = false, unique = true, length = 8)
    private String dni;

    @Column(nullable = false, length = 100)
    private String nombres;

    @Column(nullable = false, length = 100)
    private String apellidos;

    @Column(nullable = false, length = 15)
    private String celular;

    @Column(nullable = false, length = 120)
    private String correo;
}
