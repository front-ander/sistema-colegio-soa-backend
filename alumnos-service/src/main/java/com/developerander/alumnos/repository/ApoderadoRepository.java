package com.developerander.alumnos.repository;

import com.developerander.alumnos.entity.ApoderadoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ApoderadoRepository extends JpaRepository<ApoderadoEntity, String> {

    Optional<ApoderadoEntity> findByDni(String dni);

    boolean existsByDni(String dni);

    boolean existsByDniAndIdApoderadoNot(String dni, String idApoderado);

    List<ApoderadoEntity> findAllByOrderByApellidosAscNombresAsc();
}
