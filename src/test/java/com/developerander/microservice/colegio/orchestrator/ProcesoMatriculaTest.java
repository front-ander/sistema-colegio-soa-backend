package com.developerander.microservice.colegio.orchestrator;

import com.developerander.microservice.colegio.client.EstudianteClient;
import com.developerander.microservice.colegio.client.TesoreriaClient;
import com.developerander.microservice.colegio.entity.EstadoMatricula;
import com.developerander.microservice.colegio.entity.MatriEntity;
import com.developerander.microservice.colegio.event.MatriculaEventPublisher;
import com.developerander.microservice.colegio.exception.ReglaNegocioException;
import com.developerander.microservice.colegio.repository.AulaRepository;
import com.developerander.microservice.colegio.repository.MatriRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcesoMatriculaTest {

    @Mock
    private EstudianteClient estudianteClient;

    @Mock
    private TesoreriaClient tesoreriaClient;

    @Mock
    private AulaRepository aulaRepository;

    @Mock
    private MatriRepository matriRepository;

    @Mock
    private MatriculaEventPublisher eventPublisher;

    @InjectMocks
    private ProcesoMatricula procesoMatricula;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(procesoMatricula, "anioLectivoActual", 2027);
    }

    @Test
    void bloqueaOtraMatriculaActivaEnElMismoAnioAunqueSeSoliciteEnElAnterior() {
        UUID idEstudiante = UUID.randomUUID();
        MatriEntity solicitud = new MatriEntity();
        solicitud.setIdEstudiante(idEstudiante);
        solicitud.setFechaMatricula(LocalDate.of(2026, 12, 2));
        solicitud.setIdAula(UUID.randomUUID());

        when(matriRepository.existsByIdEstudianteAndAnioLectivoAndEstadoIn(
                eq(idEstudiante), eq(2027), eq(List.of(
                        EstadoMatricula.REGISTRADA,
                        EstadoMatricula.PENDIENTE_PAGO,
                        EstadoMatricula.EN_ESPERA))))
                .thenReturn(true);

        ReglaNegocioException exception = assertThrows(
                ReglaNegocioException.class,
                () -> procesoMatricula.ejecutar(solicitud, "test-correlation-id"));

        assertEquals(2027, solicitud.getAnioLectivo());
        assertTrue(exception.getMessage().contains("2027"));
        verify(estudianteClient).validarExistencia(idEstudiante);
        verify(aulaRepository, never()).findByIdForUpdate(solicitud.getIdAula());
    }
}
