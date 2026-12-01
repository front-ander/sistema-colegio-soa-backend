package com.developerander.microservice.colegio.client;

import com.developerander.microservice.colegio.dto.EstudianteResponse;
import com.developerander.microservice.colegio.exception.RecursoNoEncontradoException;
import com.developerander.microservice.colegio.exception.ReglaNegocioException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

/**
 * Cliente HTTP SOA para consultar alumnos-service (puerto 8082).
 * Propaga las cabeceras X-Correlation-ID y Authorization.
 */
@Component
public class EstudianteClient {

    private static final Logger log = LoggerFactory.getLogger(EstudianteClient.class);

    @Autowired
    private RestTemplate restTemplate;

    @Value("${servicios.estudiante.url:http://localhost:8082}")
    private String estudianteUrl;

    private HttpHeaders buildPropagatedHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        String corrId = MDC.get("correlationId");
        if (corrId != null && !corrId.isBlank()) {
            headers.set("X-Correlation-ID", corrId);
        }

        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest req = attrs.getRequest();
            String auth = req.getHeader("Authorization");
            if (auth != null && !auth.isBlank()) {
                headers.set("Authorization", auth);
            }
        }
        return headers;
    }

    /**
     * Valida que el estudiante exista en alumnos-service.
     * Lanza RecursoNoEncontradoException (404) si no existe.
     */
    public EstudianteResponse validarExistencia(UUID idEstudiante) {
        String url = estudianteUrl + "/api/v1/estudiantes/" + idEstudiante;
        try {
            log.info("🔗 [SOA] GET {}", url);
            HttpEntity<Void> entity = new HttpEntity<>(buildPropagatedHeaders());
            ResponseEntity<EstudianteResponse> response = restTemplate.exchange(
                    url, HttpMethod.GET, entity, EstudianteResponse.class);
            EstudianteResponse body = response.getBody();
            if (body == null) {
                throw new RecursoNoEncontradoException("Estudiante", "id", idEstudiante);
            }
            return body;
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                log.warn("❌ [SOA] Estudiante {} no encontrado en alumnos-service", idEstudiante);
                throw new RecursoNoEncontradoException("Estudiante", "id", idEstudiante);
            }
            log.error("❌ [SOA] alumnos-service respondió error HTTP {}: {}", e.getStatusCode(), e.getResponseBodyAsString());
            int status = e.getStatusCode().is5xxServerError() ? 503 : e.getStatusCode().value();
            throw new ReglaNegocioException("ERR-EST-HTTP",
                    "Error al consultar estudiante en alumnos-service: " + e.getStatusCode(), status);
        } catch (RestClientException e) {
            log.error("🚫 [SOA] alumnos-service (8082) no disponible: {}", e.getMessage());
            throw new ReglaNegocioException("ERR-EST-503",
                    "No se pudo verificar el estudiante: alumnos-service no está disponible", 503);
        }
    }
}
