package com.developerander.microservice.colegio.entity;

public enum EstadoMatricula {

    REGISTRADA,     // La matrícula fue confirmada y pagada (o exonerada)
    PENDIENTE_PAGO, // Vacante reservada, cargo generado pendiente de pago en Tesorería
    EN_ESPERA,      // En lobby / cola de espera por falta de vacantes (sin cargo aún)
    ANULADA         // La matrícula fue cancelada/anulada

}
