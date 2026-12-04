package com.developerander.auth.controller;

import com.developerander.auth.dto.LoginRequest;
import com.developerander.auth.dto.LoginResponse;
import com.developerander.auth.dto.RegistroEstudianteRequest;
import com.developerander.auth.entity.RolUsuario;
import com.developerander.auth.entity.UsuarioEntity;
import com.developerander.auth.repository.UsuarioRepository;
import com.developerander.auth.security.JwtService;
import io.jsonwebtoken.JwtException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticación", description = "Emisión de tokens JWT y registro rápido de estudiantes")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Value("${servicios.alumnos.url:http://localhost:8082}")
    private String alumnosUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    @Operation(summary = "Iniciar sesión", description = "Valida credenciales contra colegio_auth_db y devuelve token JWT, rol, nombre e idEstudiante.")
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        UsuarioEntity usuario = usuarioRepository.findByUsername(request.getUsername()).orElse(null);

        if (usuario == null || !usuario.isActivo() || !passwordEncoder.matches(request.getPassword(), usuario.getPassword())) {
            log.warn("🚫 Login fallido para usuario: {}", request.getUsername());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of(
                            "status", 401,
                            "error", "Unauthorized",
                            "mensaje", "Usuario o contraseña incorrectos"
                    ));
        }

        String token = jwtService.generarToken(usuario);
        log.info("✅ Login exitoso | Usuario: {} | Rol: {}", usuario.getUsername(), usuario.getRol());

        return ResponseEntity.ok(new LoginResponse(
                token,
                usuario.getRol().name(),
                usuario.getNombreCompleto(),
                usuario.getIdEstudiante()
        ));
    }

    @Operation(summary = "Registro rápido de estudiante",
               description = "Crea una cuenta de estudiante y registra sus datos de apoderado antes de retornar JWT.")
    @PostMapping("/registro-estudiante")
    public ResponseEntity<?> registrarEstudiante(@Valid @RequestBody RegistroEstudianteRequest req) {
        String dni = req.getDni().trim();
        String username = (req.getUsername() != null && !req.getUsername().isBlank())
                ? req.getUsername().trim().toLowerCase()
                : dni;
        String rawPass = req.getPassword();

        if (usuarioRepository.findByUsername(username).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of(
                            "status", 409,
                            "mensaje", "Ya existe una cuenta con estos datos. Inicia sesión o comunícate con Secretaría."
                    ));
        }

        UsuarioEntity nuevo = new UsuarioEntity();
        nuevo.setIdUsuario(UUID.randomUUID().toString());
        nuevo.setUsername(username);
        nuevo.setPassword(passwordEncoder.encode(rawPass));
        nuevo.setNombreCompleto(req.getNombres().trim() + " " + req.getApellidos().trim());
        nuevo.setRol(RolUsuario.ESTUDIANTE);
        nuevo.setActivo(true);

        String tempToken = jwtService.generarToken(nuevo);
        String idEstudiante = resolverORegistrarEnAlumnos(req, tempToken);

        // alumnos-service aprovisiona la cuenta por DNI al crear el estudiante; se reutiliza aquí.
        UsuarioEntity usuarioRegistrado = usuarioRepository.findByUsername(username).orElse(nuevo);
        usuarioRegistrado.setPassword(passwordEncoder.encode(rawPass));
        usuarioRegistrado.setNombreCompleto(req.getNombres().trim() + " " + req.getApellidos().trim());
        usuarioRegistrado.setRol(RolUsuario.ESTUDIANTE);
        usuarioRegistrado.setIdEstudiante(idEstudiante);
        usuarioRegistrado.setActivo(true);
        usuarioRepository.save(usuarioRegistrado);
        String finalToken = jwtService.generarToken(usuarioRegistrado);

        log.info("🎓 [AUTH] Nuevo estudiante registrado: {} (idEstudiante: {})", username, idEstudiante);

        return ResponseEntity.status(HttpStatus.CREATED).body(new LoginResponse(
                finalToken,
                usuarioRegistrado.getRol().name(),
                usuarioRegistrado.getNombreCompleto(),
                idEstudiante
        ));
    }

    @Operation(summary = "Aprovisionar acceso automático para estudiante registrado por Secretaría",
               description = "Crea (si no existe) la cuenta de estudiante con username = DNI y contraseña = DNI.")
    @PostMapping("/provisionar-estudiante")
    public ResponseEntity<?> provisionarEstudiante(@RequestBody Map<String, String> body) {
        String dni = body.get("dni") != null ? body.get("dni").trim() : "";
        String idEstudiante = body.get("idEstudiante") != null ? body.get("idEstudiante").trim() : "";
        String nombreCompleto = body.get("nombreCompleto") != null ? body.get("nombreCompleto").trim() : "Estudiante";

        if (dni.isBlank() || idEstudiante.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", "dni e idEstudiante son obligatorios"));
        }

        UsuarioEntity usuario = usuarioRepository.findByUsername(dni).orElse(null);
        if (usuario == null) {
            usuario = new UsuarioEntity();
            usuario.setIdUsuario(UUID.randomUUID().toString());
            usuario.setUsername(dni);
            usuario.setPassword(passwordEncoder.encode(dni)); // Contraseña = mismo DNI
            usuario.setNombreCompleto(nombreCompleto);
            usuario.setRol(RolUsuario.ESTUDIANTE);
            usuario.setIdEstudiante(idEstudiante);
            usuario.setActivo(true);
            usuarioRepository.save(usuario);
            log.info("🔑 [AUTH] Cuenta automática creada para estudiante DNI: {} (clave = DNI)", dni);
        } else {
            usuario.setNombreCompleto(nombreCompleto);
            usuario.setIdEstudiante(idEstudiante);
            usuarioRepository.save(usuario);
        }

        return ResponseEntity.ok(Map.of("username", usuario.getUsername(), "rol", usuario.getRol().name()));
    }

    @Operation(summary = "Eliminar acceso del estudiante", description = "Elimina las cuentas asociadas al ID de estudiante. Solo Secretaría o Dirección.")
    @DeleteMapping("/estudiante/{idEstudiante}")
    public ResponseEntity<Void> eliminarCuentaEstudiante(
            @PathVariable String idEstudiante,
            HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String rol;
        try {
            rol = jwtService.extraerRol(authorization.substring(7));
        } catch (JwtException | IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!"SECRETARIA".equals(rol) && !"DIRECCION".equals(rol)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        usuarioRepository.deleteByIdEstudiante(idEstudiante);
        return ResponseEntity.noContent().build();
    }

    private String resolverORegistrarEnAlumnos(RegistroEstudianteRequest req, String jwtToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(jwtToken);

        try {
            ResponseEntity<Map<String, Object>> resp = restTemplate.exchange(
                    alumnosUrl + "/api/v1/estudiantes/dni/" + req.getDni().trim(),
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    new ParameterizedTypeReference<>() {}
            );
            if (resp.getBody() != null && resp.getBody().get("idEstudiante") != null) {
                return resp.getBody().get("idEstudiante").toString();
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "alumnos-service no devolvió el identificador del estudiante.");
        } catch (HttpClientErrorException.NotFound ignored) {
            // Un 404 indica que el estudiante todavía debe registrarse.
        } catch (RestClientException e) {
            log.error("[AUTH] No se pudo consultar alumnos-service para el registro", e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se pudo validar el estudiante. Intenta nuevamente más tarde.");
        }

        try {
            Map<String, Object> apod = Map.of(
                    "dni", req.getApoderado().getDni().trim(),
                    "nombres", req.getApoderado().getNombres().trim(),
                    "apellidos", req.getApoderado().getApellidos().trim(),
                    "celular", req.getApoderado().getCelular().trim(),
                    "correo", req.getApoderado().getCorreo().trim()
            );
            Map<String, Object> estBody = new HashMap<>();
            estBody.put("dni", req.getDni().trim());
            estBody.put("nombres", req.getNombres().trim());
            estBody.put("apellidos", req.getApellidos().trim());
            estBody.put("fechaNacimiento", (req.getFechaNacimiento() != null && !req.getFechaNacimiento().isBlank()) ? req.getFechaNacimiento() : "2012-01-01");
            estBody.put("sexo", (req.getSexo() != null && !req.getSexo().isBlank()) ? req.getSexo().toUpperCase() : "M");
            estBody.put("direccion", req.getDireccion());
            estBody.put("parentesco", req.getParentesco());
            estBody.put("apoderado", apod);

            ResponseEntity<Map<String, Object>> created = restTemplate.exchange(
                    alumnosUrl + "/api/v1/estudiantes",
                    HttpMethod.POST,
                    new HttpEntity<>(estBody, headers),
                    new ParameterizedTypeReference<>() {}
            );
            if (created.getBody() != null && created.getBody().get("idEstudiante") != null) {
                return created.getBody().get("idEstudiante").toString();
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "alumnos-service no devolvió el identificador del estudiante.");
        } catch (RestClientException e) {
            log.error("[AUTH] No se pudo registrar estudiante y apoderado en alumnos-service", e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se pudo registrar al estudiante y su apoderado. Verifica los datos e intenta nuevamente.");
        }
    }
}
