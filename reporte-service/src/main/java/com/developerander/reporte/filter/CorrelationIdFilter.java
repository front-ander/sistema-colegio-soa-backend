package com.developerander.reporte.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

// ══════════════════════════════════════════════════════════════════════
// FILTRO SOA TRANSVERSAL: CorrelationIdFilter
//
// Idéntico al del microservice-colegio — reutilizable en todos los servicios.
// 1. Lee X-Correlation-ID del request o genera un UUID nuevo.
// 2. Lo guarda en MDC para que aparezca en TODOS los logs.
// 3. Lo devuelve en el header de respuesta.
// ══════════════════════════════════════════════════════════════════════
@Component
@Order(1)
public class CorrelationIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(CorrelationIdFilter.class);
    public static final String CORRELATION_ID_HEADER = "X-Correlation-ID";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String correlationId = request.getHeader(CORRELATION_ID_HEADER);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
            log.info("🔑 [ESB-CORR] X-Correlation-ID generado: {} | {} {}",
                    correlationId, request.getMethod(), request.getRequestURI());
        } else {
            log.info("🔑 [ESB-CORR] X-Correlation-ID propagado: {} | {} {}",
                    correlationId, request.getMethod(), request.getRequestURI());
        }

        MDC.put("correlationId", correlationId);
        request.setAttribute(CORRELATION_ID_HEADER, correlationId);
        response.setHeader(CORRELATION_ID_HEADER, correlationId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove("correlationId");
        }
    }
}
