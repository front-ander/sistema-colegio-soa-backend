package com.developerander.alumnos.repository;

import com.developerander.alumnos.entity.EstudianteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EstudianteRepository extends JpaRepository<EstudianteEntity, String> {

    Optional<EstudianteEntity> findByDni(String dni);

    Optional<EstudianteEntity> findByCodigoEstudiante(String codigoEstudiante);

    boolean existsByDni(String dni);

    boolean existsByCodigoEstudiante(String codigoEstudiante);

    boolean existsByDniAndIdEstudianteNot(String dni, String idEstudiante);

    boolean existsByCodigoEstudianteAndIdEstudianteNot(String codigoEstudiante, String idEstudiante);

    boolean existsByIdApoderado(String idApoderado);

    List<EstudianteEntity> findAllByOrderByApellidosAscNombresAsc();
}
