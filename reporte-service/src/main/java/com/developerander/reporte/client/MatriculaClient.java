package com.developerander.reporte.client;

import com.developerander.reporte.dto.MatriculaDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;

// ══════════════════════════════════════════════════════════════════════
// CLIENTE HTTP SOA: MatriculaClient
//
// Encapsula todas las llamadas HTTP al microservice-colegio (puerto 8080).
// Propaga automáticamente:
//   - X-Correlation-ID para trazabilidad entre servicios
//   - Authorization: Bearer <token> para autenticación JWT
//
// Si el servicio no está disponible devuelve lista vacía (graceful degradation)
// en lugar de propagar la excepción al controller.
// ══════════════════════════════════════════════════════════════════════
@Component
public class MatriculaClient {

    private static final Logger log = LoggerFactory.getLogger(MatriculaClient.class);

    @Autowired
    private RestTemplate restTemplate;

    @Value("${servicios.matricula.url:http://localhost:8080}")
    private String matriculaUrl;

    // ── Cabeceras propagadas (Correlation-ID + JWT) ───────────────────
    private HttpHeaders buildHeaders(String authHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        // Propagar Correlation-ID del MDC
        String corrId = MDC.get("correlationId");
        if (corrId != null && !corrId.isBlank()) {
            headers.set("X-Correlation-ID", corrId);
        }

        // Propagar el token JWT del request original
        if (authHeader != null && !authHeader.isBlank()) {
            headers.set("Authorization", authHeader);
        }
        return headers;
    }

    // ── CONSULTAR TODAS LAS MATRÍCULAS ────────────────────────────────
    public List<MatriculaDto> obtenerTodasLasMatriculas(String authHeader) {
        String url = matriculaUrl + "/api/v1/matriculas";
        try {
            log.info("🔗 [SOA] GET {} — consultando matrículas", url);
            HttpEntity<Void> entity = new HttpEntity<>(buildHeaders(authHeader));
            ResponseEntity<List<MatriculaDto>> response = restTemplate.exchange(
                    url, HttpMethod.GET, entity,
                    new ParameterizedTypeReference<List<MatriculaDto>>() {}
            );
            List<MatriculaDto> lista = response.getBody();
            log.info("✅ [SOA] {} matrículas recibidas desde MatriculaService", lista != null ? lista.size() : 0);
            return lista != null ? lista : Collections.emptyList();
        } catch (RestClientException e) {
            log.error("🚫 [SOA] MatriculaService (8080) no disponible: {}", e.getMessage());
            return Collections.emptyList();   // Degradación elegante
        }
    }

    // ── CONSULTAR MATRÍCULAS POR ESTADO ──────────────────────────────
    public List<MatriculaDto> obtenerPorEstado(String estado, String authHeader) {
        String url = matriculaUrl + "/api/v1/matriculas/estado/" + estado;
        try {
            log.info("🔗 [SOA] GET {} — filtrando por estado: {}", url, estado);
            HttpEntity<Void> entity = new HttpEntity<>(buildHeaders(authHeader));
            ResponseEntity<List<MatriculaDto>> response = restTemplate.exchange(
                    url, HttpMethod.GET, entity,
                    new ParameterizedTypeReference<List<MatriculaDto>>() {}
            );
            List<MatriculaDto> lista = response.getBody();
            return lista != null ? lista : Collections.emptyList();
        } catch (RestClientException e) {
            log.error("🚫 [SOA] Error filtrando matrículas por estado {}: {}", estado, e.getMessage());
            return Collections.emptyList();
        }
    }
}
