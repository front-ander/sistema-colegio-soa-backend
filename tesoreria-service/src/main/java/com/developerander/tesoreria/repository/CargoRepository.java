package com.developerander.tesoreria.repository;

import com.developerander.tesoreria.entity.CargoEntity;
import com.developerander.tesoreria.entity.EstadoCargo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CargoRepository extends JpaRepository<CargoEntity, String> {

    List<CargoEntity> findByEstado(EstadoCargo estado);

    List<CargoEntity> findByIdEstudiante(String idEstudiante);

    List<CargoEntity> findAllByOrderByFechaVencimientoDesc();
}
