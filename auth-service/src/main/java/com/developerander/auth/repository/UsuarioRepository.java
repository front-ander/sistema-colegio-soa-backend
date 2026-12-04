package com.developerander.auth.repository;

import com.developerander.auth.entity.UsuarioEntity;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<UsuarioEntity, String> {
    Optional<UsuarioEntity> findByUsername(String username);

    @Modifying
    @Transactional
    @Query("DELETE FROM UsuarioEntity u WHERE u.idEstudiante = :idEstudiante")
    int deleteByIdEstudiante(@Param("idEstudiante") String idEstudiante);
}
