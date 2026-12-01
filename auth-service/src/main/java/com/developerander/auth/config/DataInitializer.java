package com.developerander.auth.config;

import com.developerander.auth.entity.RolUsuario;
import com.developerander.auth.entity.UsuarioEntity;
import com.developerander.auth.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    public CommandLineRunner initUsers(UsuarioRepository repo, PasswordEncoder encoder, JdbcTemplate jdbcTemplate) {
        return args -> {
            // Asegura que la columna `rol` soporte ESTUDIANTE en bases MySQL creadas con ENUM
            try {
                jdbcTemplate.execute("ALTER TABLE usuarios MODIFY COLUMN rol VARCHAR(30) NOT NULL");
            } catch (Exception e) {
                log.warn("⚠️ [AUTH-SCHEMA] No se pudo ajustar columna rol: {}", e.getMessage());
            }

            String passHash = encoder.encode("123456");

            if (repo.count() == 0) {
                repo.save(crear("a0000000-0000-0000-0000-000000000001", "secretaria", passHash, "María Elena Gómez (Secretaría)", RolUsuario.SECRETARIA, null));
                repo.save(crear("a0000000-0000-0000-0000-000000000002", "tesoreria",  passHash, "Carlos Alberto Ruiz (Tesorería)", RolUsuario.TESORERIA, null));
                repo.save(crear("a0000000-0000-0000-0000-000000000003", "docente",    passHash, "Lucía Fernanda Torres (Docente)", RolUsuario.DOCENTE, null));
                repo.save(crear("a0000000-0000-0000-0000-000000000004", "direccion",  passHash, "Mg. Roberto Chávez (Dirección)", RolUsuario.DIRECCION, null));
                repo.save(crear("a0000000-0000-0000-0000-000000000005", "apoderado",  passHash, "Carlos García (Apoderado)", RolUsuario.APODERADO, null));
                log.info("✅ Usuarios administrativos semilla creados en colegio_auth_db (password: 123456)");
            }

            // Usuarios semilla para Portal del Estudiante (si no existen aún)
            if (repo.findByUsername("estudiante").isEmpty()) {
                repo.save(crear(
                        "a0000000-0000-0000-0000-000000000006",
                        "estudiante",
                        passHash,
                        "María Fernanda García López",
                        RolUsuario.ESTUDIANTE,
                        "550e8400-e29b-41d4-a716-446655440001"
                ));
            }
            if (repo.findByUsername("estudiante_deuda").isEmpty()) {
                repo.save(crear(
                        "a0000000-0000-0000-0000-000000000007",
                        "estudiante_deuda",
                        passHash,
                        "Andrea Nicole Silva Morales",
                        RolUsuario.ESTUDIANTE,
                        "550e8400-e29b-41d4-a716-446655440003"
                ));
            }
            // Cuentas por DNI para estudiantes semilla (usuario = DNI, contraseña = mismo DNI)
            crearSiNoExiste(repo, encoder, "a0000000-0000-0000-0000-000000000008", "73215489", "73215489",
                    "María Fernanda García López", RolUsuario.ESTUDIANTE, "550e8400-e29b-41d4-a716-446655440001");
            crearSiNoExiste(repo, encoder, "a0000000-0000-0000-0000-000000000009", "74581290", "74581290",
                    "Juan Carlos Pérez Ramos", RolUsuario.ESTUDIANTE, "550e8400-e29b-41d4-a716-446655440002");
            crearSiNoExiste(repo, encoder, "a0000000-0000-0000-0000-000000000010", "76123498", "76123498",
                    "Andrea Nicole Silva Morales", RolUsuario.ESTUDIANTE, "550e8400-e29b-41d4-a716-446655440003");
        };
    }

    private void crearSiNoExiste(UsuarioRepository repo, PasswordEncoder encoder,
                                 String id, String username, String rawPass, String nombre, RolUsuario rol, String idEstudiante) {
        if (repo.findByUsername(username).isEmpty()) {
            repo.save(crear(id, username, encoder.encode(rawPass), nombre, rol, idEstudiante));
        }
    }

    private UsuarioEntity crear(String id, String username, String passHash, String nombre, RolUsuario rol, String idEstudiante) {
        UsuarioEntity u = new UsuarioEntity();
        u.setIdUsuario(id);
        u.setUsername(username);
        u.setPassword(passHash);
        u.setNombreCompleto(nombre);
        u.setRol(rol);
        u.setIdEstudiante(idEstudiante);
        u.setActivo(true);
        return u;
    }
}
