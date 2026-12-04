package com.developerander.microservice.colegio.client;

import com.developerander.microservice.colegio.dto.DeudaResponse;
import com.developerander.microservice.colegio.exception.ReglaNegocioException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

@Component
public class TesoreriaClient {

    private static final Logger log = LoggerFactory.getLogger(TesoreriaClient.class);

    @Autowired
    private RestTemplate restTemplate;

    @Value("${servicios.tesoreria.url:http://localhost:8081}")
    private String tesoreriaUrl;

    @Value("${app.security.jwt.secret:colegio-secret-key-apf3-2026-muy-larga-256bits}")
    private String jwtSecret;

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

    public DeudaResponse consultarDeudas(UUID idEstudiante) {
        String url = tesoreriaUrl + "/api/v1/deudas/" + idEstudiante;
        try {
            log.info("🔗 [SOA] GET {}", url);
            HttpEntity<Void> entity = new HttpEntity<>(buildPropagatedHeaders());
            ResponseEntity<DeudaResponse> response = restTemplate.exchange(
                    url, HttpMethod.GET, entity, DeudaResponse.class);
            return response.getBody();
        } catch (HttpStatusCodeException e) {
            log.error("❌ [SOA] TesoreriaService respondió error HTTP {}: {}", e.getStatusCode(),
                    e.getResponseBodyAsString());

            throw new ReglaNegocioException("ERR-TES-HTTP",
                    "Error al consultar deudas en TesoreriaService: " + e.getStatusCode(), 503);
        } catch (RestClientException e) {
            log.error("🚫 [SOA] TesoreriaService (8081) no disponible: {}", e.getMessage());
            throw new ReglaNegocioException("ERR-TES-503",
                    "No se pudo verificar el estado financiero: TesoreriaService no está disponible", 503);
        }
    }

    public UUID generarCargo(UUID idEstudiante, UUID idCargoSugerido, String concepto, BigDecimal monto) {
        String url = tesoreriaUrl + "/api/v1/cargos";
        String conceptoFinal = (concepto != null && !concepto.isBlank()) ? concepto : "Matrícula Regular 2027";
        BigDecimal montoFinal = (monto != null) ? monto : new BigDecimal("300.00");

        try {
            log.info("🔗 [SOA] POST {} | Estudiante: {} | Concepto: {} | Monto: S/. {}",
                    url, idEstudiante, conceptoFinal, montoFinal);
            Map<String, Object> body = Map.of(
                    "idEstudiante", idEstudiante.toString(),
                    "concepto", conceptoFinal,
                    "monto", montoFinal,
                    "fechaVencimiento", LocalDate.now().plusDays(15).toString()
            );
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, buildPropagatedHeaders());
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    url, HttpMethod.POST, entity, new ParameterizedTypeReference<>() {});
            Map<String, Object> respBody = response.getBody();
            if (respBody != null && respBody.get("idCargo") != null) {
                return UUID.fromString(respBody.get("idCargo").toString());
            }
            return idCargoSugerido != null ? idCargoSugerido : UUID.randomUUID();
        } catch (RestClientException e) {
            log.error("🚫 [SOA] Error al generar cargo en TesoreriaService: {}", e.getMessage());
            throw new ReglaNegocioException("ERR-TES-503",
                    "No se pudo generar el cargo en TesoreriaService", 503);
        }
    }

    public void generarCuotasPension(
            UUID idEstudiante,
            int anioLectivo,
            int cantidadCuotas,
            BigDecimal montoPorCuota,
            LocalDate primeraFechaVencimiento) {
        String url = tesoreriaUrl + "/api/v1/cargos/cuotas/pension";
        Map<String, Object> body = Map.of(
                "idEstudiante", idEstudiante.toString(),
                "anioLectivo", anioLectivo,
                "cantidadCuotas", cantidadCuotas,
                "montoPorCuota", montoPorCuota,
                "primeraFechaVencimiento", primeraFechaVencimiento.toString()
        );
        HttpHeaders headers = buildPropagatedHeaders();
        headers.setBearerAuth(crearTokenServicioMatricula());

        try {
            log.info("🔗 [SOA] POST {} | Estudiante: {} | Año: {} | Cuotas: {} x S/. {}",
                    url, idEstudiante, anioLectivo, cantidadCuotas, montoPorCuota);
            restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
        } catch (HttpStatusCodeException e) {
            log.error("❌ [SOA] TesoreriaService no pudo generar cuotas (HTTP {}): {}",
                    e.getStatusCode(), e.getResponseBodyAsString());
            int status = e.getStatusCode().value() == 409 ? 409 : 503;
            throw new ReglaNegocioException("ERR-TES-PLAN",
                    "No se pudo generar el plan de cuotas en TesoreriaService (HTTP "
                            + e.getStatusCode().value() + ")", status);
        } catch (RestClientException e) {
            log.error("🚫 [SOA] Error al generar cuotas en TesoreriaService: {}", e.getMessage());
            throw new ReglaNegocioException("ERR-TES-503",
                    "No se pudo generar el plan de cuotas en TesoreriaService", 503);
        }
    }

    private String crearTokenServicioMatricula() {
        Instant ahora = Instant.now();
        return Jwts.builder()
                .subject("matricula-service")
                .claim("rol", "MATRICULA_SERVICE")
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    public void pagarCargo(UUID idCargo) {
        String url = tesoreriaUrl + "/api/v1/cargos/" + idCargo + "/pagar";
        try {
            log.info("💳 [SOA] PATCH {} (pago inmediato)", url);
            HttpEntity<Void> entity = new HttpEntity<>(buildPropagatedHeaders());
            restTemplate.exchange(url, HttpMethod.PATCH, entity, Void.class);
        } catch (RestClientException e) {
            log.warn("⚠️ [SOA] No se pudo marcar pago inmediato para cargo {}: {}", idCargo, e.getMessage());
        }
    }

    public void anularCargo(UUID idCargo, String motivo) {
        String url = tesoreriaUrl + "/api/v1/cargos/" + idCargo + "/anular";
        try {
            log.warn("🔄 [SAGA-COMPENSACIÓN] PATCH {} | Motivo: {}", url, motivo);
            Map<String, String> body = Map.of("motivo", motivo);
            HttpEntity<Map<String, String>> entity = new HttpEntity<>(body, buildPropagatedHeaders());
            restTemplate.exchange(url, HttpMethod.PATCH, entity, Void.class);
            log.info("✅ [SAGA-COMPENSACIÓN] Cargo {} anulado exitosamente.", idCargo);
        } catch (RestClientException e) {
            log.error("❌ [SAGA-COMPENSACIÓN] Falló al anular el cargo {}: {}", idCargo, e.getMessage());
        }
    }
}
