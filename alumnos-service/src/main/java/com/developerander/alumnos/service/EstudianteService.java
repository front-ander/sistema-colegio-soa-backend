package com.developerander.alumnos.service;

import com.developerander.alumnos.dto.ApoderadoRequest;
import com.developerander.alumnos.dto.EstudianteRequest;
import com.developerander.alumnos.dto.EstudianteResponse;
import com.developerander.alumnos.entity.ApoderadoEntity;
import com.developerander.alumnos.entity.EstudianteEntity;
import com.developerander.alumnos.exception.RecursoNoEncontradoException;
import com.developerander.alumnos.exception.ReglaNegocioException;
import com.developerander.alumnos.repository.ApoderadoRepository;
import com.developerander.alumnos.repository.EstudianteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class EstudianteService {

    private static final Logger log = LoggerFactory.getLogger(EstudianteService.class);

    @Autowired
    private EstudianteRepository estudianteRepository;

    @Autowired
    private ApoderadoRepository apoderadoRepository;

    @Value("${servicios.auth.url:http://localhost:8085}")
    private String authUrl;

    @Value("${servicios.matricula.url:http://localhost:8080}")
    private String matriculaUrl;

    @Value("${servicios.tesoreria.url:http://localhost:8081}")
    private String tesoreriaUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    // ── ESTUDIANTES ───────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<EstudianteResponse> listarEstudiantes(String query) {
        List<EstudianteEntity> lista = estudianteRepository.findAllByOrderByApellidosAscNombresAsc();

        if (query != null && !query.isBlank()) {
            String q = query.trim().toLowerCase();
            lista = lista.stream()
                    .filter(e -> (e.getDni() != null && e.getDni().toLowerCase().contains(q))
                            || (e.getCodigoEstudiante() != null && e.getCodigoEstudiante().toLowerCase().contains(q))
                            || (e.getNombres() != null && e.getNombres().toLowerCase().contains(q))
                            || (e.getApellidos() != null && e.getApellidos().toLowerCase().contains(q)))
                    .toList();
        }

        Map<String, ApoderadoEntity> apoderadosMap = apoderadoRepository.findAll().stream()
                .collect(Collectors.toMap(ApoderadoEntity::getIdApoderado, Function.identity()));

        return lista.stream()
                .map(e -> toResponse(e, apoderadosMap.get(e.getIdApoderado())))
                .toList();
    }

    @Transactional(readOnly = true)
    public EstudianteResponse obtenerPorId(String id) {
        EstudianteEntity est = estudianteRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Estudiante", "id", id));
        ApoderadoEntity apod = apoderadoRepository.findById(est.getIdApoderado()).orElse(null);
        return toResponse(est, apod);
    }

    @Transactional(readOnly = true)
    public EstudianteResponse obtenerPorDni(String dni) {
        EstudianteEntity est = estudianteRepository.findByDni(dni)
                .orElseThrow(() -> new RecursoNoEncontradoException("Estudiante", "DNI", dni));
        ApoderadoEntity apod = apoderadoRepository.findById(est.getIdApoderado()).orElse(null);
        return toResponse(est, apod);
    }

    @Transactional
    public EstudianteResponse crearEstudiante(EstudianteRequest req) {
        String dniLimpio = req.getDni().trim();
        if (estudianteRepository.existsByDni(dniLimpio)) {
            throw new ReglaNegocioException("ERR-DUP-DNI",
                    "Ya existe un estudiante registrado con el DNI " + dniLimpio, 409);
        }

        String codigo = (req.getCodigoEstudiante() != null && !req.getCodigoEstudiante().isBlank())
                ? req.getCodigoEstudiante().trim()
                : generarSiguienteCodigo();

        if (estudianteRepository.existsByCodigoEstudiante(codigo)) {
            throw new ReglaNegocioException("ERR-DUP-COD",
                    "Ya existe un estudiante con el código " + codigo, 409);
        }

        ApoderadoEntity apoderado = resolverApoderado(req);

        EstudianteEntity est = new EstudianteEntity();
        est.setIdEstudiante(UUID.randomUUID().toString());
        est.setCodigoEstudiante(codigo);
        est.setDni(dniLimpio);
        est.setNombres(req.getNombres().trim());
        est.setApellidos(req.getApellidos().trim());
        est.setFechaNacimiento(req.getFechaNacimiento());
        est.setSexo(req.getSexo().trim().toUpperCase());
        est.setDireccion(req.getDireccion() != null ? req.getDireccion().trim() : null);
        est.setIdApoderado(apoderado.getIdApoderado());
        est.setParentesco(req.getParentesco().trim());

        EstudianteEntity guardado = estudianteRepository.save(est);
        log.info("🎓 [ALUMNOS] Estudiante registrado: {} {} (DNI: {}, Código: {})",
                guardado.getNombres(), guardado.getApellidos(), guardado.getDni(), guardado.getCodigoEstudiante());

        aprovisionarAccesoPortal(guardado);
        return toResponse(guardado, apoderado);
    }

    @Transactional
    public EstudianteResponse actualizarEstudiante(String id, EstudianteRequest req) {
        EstudianteEntity est = estudianteRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Estudiante", "id", id));

        String dniLimpio = req.getDni().trim();
        if (estudianteRepository.existsByDniAndIdEstudianteNot(dniLimpio, id)) {
            throw new ReglaNegocioException("ERR-DUP-DNI",
                    "Otro estudiante ya utiliza el DNI " + dniLimpio, 409);
        }

        String codigo = (req.getCodigoEstudiante() != null && !req.getCodigoEstudiante().isBlank())
                ? req.getCodigoEstudiante().trim()
                : est.getCodigoEstudiante();

        if (estudianteRepository.existsByCodigoEstudianteAndIdEstudianteNot(codigo, id)) {
            throw new ReglaNegocioException("ERR-DUP-COD",
                    "Otro estudiante ya utiliza el código " + codigo, 409);
        }

        ApoderadoEntity apoderado = resolverApoderado(req);

        est.setCodigoEstudiante(codigo);
        est.setDni(dniLimpio);
        est.setNombres(req.getNombres().trim());
        est.setApellidos(req.getApellidos().trim());
        est.setFechaNacimiento(req.getFechaNacimiento());
        est.setSexo(req.getSexo().trim().toUpperCase());
        est.setDireccion(req.getDireccion() != null ? req.getDireccion().trim() : null);
        est.setIdApoderado(apoderado.getIdApoderado());
        est.setParentesco(req.getParentesco().trim());

        EstudianteEntity actualizado = estudianteRepository.save(est);
        log.info("✏️ [ALUMNOS] Estudiante actualizado: {} (DNI: {})",
                actualizado.getIdEstudiante(), actualizado.getDni());

        aprovisionarAccesoPortal(actualizado);
        return toResponse(actualizado, apoderado);
    }

    @Transactional
    public void eliminarEstudiante(String id, String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Se requiere un token para eliminar registros.");
        }

        EstudianteEntity estudiante = estudianteRepository.findById(id).orElse(null);
        String idApoderado = estudiante != null ? estudiante.getIdApoderado() : null;

        eliminarRegistrosRelacionados(
                matriculaUrl + "/api/v1/matriculas/estudiante/" + id, authorization, "matriculas-service");
        eliminarRegistrosRelacionados(
                tesoreriaUrl + "/api/v1/estudiantes/" + id + "/registros", authorization, "tesoreria-service");
        eliminarRegistrosRelacionados(
                authUrl + "/api/v1/auth/estudiante/" + id, authorization, "auth-service");

        if (estudiante != null) {
            estudianteRepository.delete(estudiante);
            estudianteRepository.flush();
            if (idApoderado != null
                    && !estudianteRepository.existsByIdApoderado(idApoderado)
                    && apoderadoRepository.existsById(idApoderado)) {
                apoderadoRepository.deleteById(idApoderado);
            }
        }
        log.info("🗑️ [ALUMNOS] Eliminados registros relacionados al estudiante {}", id);
    }

    private void eliminarRegistrosRelacionados(String url, String authorization, String servicio) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, authorization);
        try {
            restTemplate.exchange(url, HttpMethod.DELETE, new HttpEntity<>(headers), Void.class);
        } catch (RestClientException e) {
            log.error("[ALUMNOS] No se pudieron eliminar registros en {}", servicio, e);
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No se pudo completar el borrado en " + servicio + ". El estudiante no se eliminó.",
                    e);
        }
    }

    // ── APODERADOS ────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ApoderadoEntity> listarApoderados() {
        return apoderadoRepository.findAllByOrderByApellidosAscNombresAsc();
    }

    @Transactional(readOnly = true)
    public ApoderadoEntity obtenerApoderado(String id) {
        return apoderadoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Apoderado", "id", id));
    }

    @Transactional
    public ApoderadoEntity crearApoderado(ApoderadoRequest req) {
        String dniLimpio = req.getDni().trim();
        if (apoderadoRepository.existsByDni(dniLimpio)) {
            throw new ReglaNegocioException("ERR-DUP-APOD-DNI",
                    "Ya existe un apoderado registrado con el DNI " + dniLimpio, 409);
        }

        ApoderadoEntity apod = new ApoderadoEntity();
        apod.setIdApoderado(UUID.randomUUID().toString());
        apod.setDni(dniLimpio);
        apod.setNombres(req.getNombres().trim());
        apod.setApellidos(req.getApellidos().trim());
        apod.setCelular(req.getCelular().trim());
        apod.setCorreo(req.getCorreo().trim());

        ApoderadoEntity guardado = apoderadoRepository.save(apod);
        log.info("👨‍👩‍👧 [ALUMNOS] Apoderado registrado: {} {} (DNI: {})",
                guardado.getNombres(), guardado.getApellidos(), guardado.getDni());
        return guardado;
    }

    @Transactional
    public ApoderadoEntity actualizarApoderado(String id, ApoderadoRequest req) {
        ApoderadoEntity apod = obtenerApoderado(id);
        String dniLimpio = req.getDni().trim();
        if (apoderadoRepository.existsByDniAndIdApoderadoNot(dniLimpio, id)) {
            throw new ReglaNegocioException("ERR-DUP-APOD-DNI",
                    "Otro apoderado ya utiliza el DNI " + dniLimpio, 409);
        }

        apod.setDni(dniLimpio);
        apod.setNombres(req.getNombres().trim());
        apod.setApellidos(req.getApellidos().trim());
        apod.setCelular(req.getCelular().trim());
        apod.setCorreo(req.getCorreo().trim());
        return apoderadoRepository.save(apod);
    }

    @Transactional
    public void eliminarApoderado(String id) {
        if (!apoderadoRepository.existsById(id)) {
            throw new RecursoNoEncontradoException("Apoderado", "id", id);
        }
        if (estudianteRepository.existsByIdApoderado(id)) {
            throw new ReglaNegocioException("ERR-APOD-EN-USO",
                    "No se puede eliminar el apoderado porque tiene estudiantes asociados", 409);
        }
        apoderadoRepository.deleteById(id);
    }

    // ── HELPERS ───────────────────────────────────────────────────────

    private ApoderadoEntity resolverApoderado(EstudianteRequest req) {
        if (req.getIdApoderado() != null && !req.getIdApoderado().isBlank()) {
            return apoderadoRepository.findById(req.getIdApoderado().trim())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Apoderado", "id", req.getIdApoderado()));
        }
        if (req.getApoderado() != null) {
            String dniApod = req.getApoderado().getDni().trim();
            // Si ya existe un apoderado con ese DNI, lo reutilizamos sin duplicar
            return apoderadoRepository.findByDni(dniApod)
                    .orElseGet(() -> crearApoderado(req.getApoderado()));
        }
        throw new ReglaNegocioException("ERR-APOD-REQ",
                "Debe seleccionar un apoderado existente o ingresar los datos de un apoderado nuevo", 400);
    }

    private String generarSiguienteCodigo() {
        int anio = Year.now().getValue();
        long seq = estudianteRepository.count() + 1;
        String candidato;
        do {
            candidato = String.format("%d-%04d", anio, seq++);
        } while (estudianteRepository.existsByCodigoEstudiante(candidato));
        return candidato;
    }

    private EstudianteResponse toResponse(EstudianteEntity e, ApoderadoEntity apod) {
        return EstudianteResponse.builder()
                .idEstudiante(e.getIdEstudiante())
                .codigoEstudiante(e.getCodigoEstudiante())
                .dni(e.getDni())
                .nombres(e.getNombres())
                .apellidos(e.getApellidos())
                .fechaNacimiento(e.getFechaNacimiento())
                .sexo(e.getSexo())
                .direccion(e.getDireccion())
                .idApoderado(e.getIdApoderado())
                .parentesco(e.getParentesco())
                .apoderado(apod)
                .build();
    }

    private void aprovisionarAccesoPortal(EstudianteEntity est) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, String> body = Map.of(
                    "idEstudiante", est.getIdEstudiante(),
                    "dni", est.getDni(),
                    "nombreCompleto", est.getNombres() + " " + est.getApellidos()
            );
            restTemplate.postForEntity(
                    authUrl + "/api/v1/auth/provisionar-estudiante",
                    new HttpEntity<>(body, headers),
                    Void.class
            );
            log.info("🔑 [ALUMNOS -> AUTH] Acceso al portal creado/sincronizado para DNI {}", est.getDni());
        } catch (Exception e) {
            log.warn("⚠️ [ALUMNOS -> AUTH] No se pudo aprovisionar usuario en auth-service (8085): {}", e.getMessage());
        }
    }
}
