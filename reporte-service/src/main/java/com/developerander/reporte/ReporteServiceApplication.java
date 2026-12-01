package com.developerander.reporte;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// ══════════════════════════════════════════════════════════════════════
// PUNTO DE ENTRADA: ReporteServiceApplication
//
// Microservicio de Reportes SOA — Puerto 8084
// Genera reportes de matrículas consumiendo el microservice-colegio (8080)
// y el tesoreria-service (8081) vía HTTP REST.
//
// No tiene BD propia: es un servicio de CONSULTA y AGREGACIÓN.
// ══════════════════════════════════════════════════════════════════════
@SpringBootApplication
public class ReporteServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(ReporteServiceApplication.class, args);
    }
}
