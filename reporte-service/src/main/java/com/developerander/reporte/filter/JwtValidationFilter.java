package com.developerander.reporte.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

// ══════════════════════════════════════════════════════════════════════
// FILTRO SOA TRANSVERSAL: JwtValidationFilter
//
// Idéntico al del microservice-colegio.
// Valida el token JWT emitido por auth-service (8085).
// Si jwt.enabled=false → modo desarrollo, pasa sin validar.
// ══════════════════════════════════════════════════════════════════════
@Component
@Order(2)
public class JwtValidationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtValidationFilter.class);

    @Value("${app.security.jwt.enabled:false}")
    private boolean jwtEnabled;

    @Value("${app.security.jwt.secret:colegio-secret-key-apf3-2026-muy-larga-256bits}")
    private String jwtSecret;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        // Permitir preflight CORS
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        // Rutas públicas
        String path = request.getRequestURI();
        if (path.equals("/") || path.contains("/swagger-ui")
                || path.contains("/v3/api-docs") || path.contains("/actuator")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Modo desarrollo
        if (!jwtEnabled) {
            log.debug("🔓 [JWT] Validación deshabilitada (modo desarrollo). Acceso a {}", path);
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            enviarError401(response, "Token JWT requerido. Formato: Bearer <token>");
            return;
        }

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                    .build()
                    .parseSignedClaims(authHeader.substring(7))
                    .getPayload();

            log.info("✅ [JWT] Acceso autorizado | Usuario: {} | Rol: {} | Ruta: {}",
                    claims.getSubject(), claims.get("rol", String.class), path);
            filterChain.doFilter(request, response);

        } catch (JwtException e) {
            log.warn("🚫 [JWT] Token inválido: {}", e.getMessage());
            enviarError401(response, "El token JWT es inválido o ha expirado");
        }
    }

    private void enviarError401(HttpServletResponse response, String mensaje) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(String.format(
                "{\"status\":401,\"error\":\"Unauthorized\",\"mensaje\":\"%s\"}",
                mensaje.replace("\"", "\\\"")));
    }
}
