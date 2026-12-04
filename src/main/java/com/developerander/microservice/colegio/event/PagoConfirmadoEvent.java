package com.developerander.microservice.colegio.event;

import java.util.UUID;

public record PagoConfirmadoEvent(UUID idEstudiante, UUID idCargo) {
}
