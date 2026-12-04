package com.developerander.microservice.colegio.repository;

import com.developerander.microservice.colegio.entity.MatriEntity;
import com.developerander.microservice.colegio.entity.EstadoMatricula;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MatriRepository extends JpaRepository<MatriEntity, UUID> {

    List<MatriEntity> findByEstado(EstadoMatricula estado);

    List<MatriEntity> findByIdEstudiante(UUID idEstudiante);

    Optional<MatriEntity> findByIdCargo(UUID idCargo);

    boolean existsByIdEstudianteAndIdAulaAndEstado(UUID idEstudiante, UUID idAula, EstadoMatricula estado);

    // Verifica si el estudiante ya cuenta con una matrícula activa (REGISTRADA) en cualquier aula
    boolean existsByIdEstudianteAndEstado(UUID idEstudiante, EstadoMatricula estado);

    boolean existsByIdEstudianteAndIdAulaAndEstadoIn(UUID idEstudiante, UUID idAula, Collection<EstadoMatricula> estados);

    boolean existsByIdEstudianteAndAnioLectivoAndEstadoIn(
            UUID idEstudiante,
            Integer anioLectivo,
            Collection<EstadoMatricula> estados);

}
