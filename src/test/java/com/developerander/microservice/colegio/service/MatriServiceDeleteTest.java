package com.developerander.microservice.colegio.service;

import com.developerander.microservice.colegio.entity.Aula;
import com.developerander.microservice.colegio.entity.EstadoMatricula;
import com.developerander.microservice.colegio.entity.MatriEntity;
import com.developerander.microservice.colegio.repository.AulaRepository;
import com.developerander.microservice.colegio.repository.MatriRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatriServiceDeleteTest {

    @Mock
    private MatriRepository matriRepository;

    @Mock
    private AulaRepository aulaRepository;

    private MatriService service;

    @BeforeEach
    void setUp() {
        service = new MatriService();
        ReflectionTestUtils.setField(service, "matriRepository", matriRepository);
        ReflectionTestUtils.setField(service, "aulaRepository", aulaRepository);
    }

    @Test
    void deletingStudentReleasesOnlySeatsOccupiedByActiveEnrollments() {
        UUID idEstudiante = UUID.randomUUID();
        UUID idAula = UUID.randomUUID();
        MatriEntity pendiente = matricula(idEstudiante, idAula, EstadoMatricula.PENDIENTE_PAGO);
        MatriEntity enEspera = matricula(idEstudiante, idAula, EstadoMatricula.EN_ESPERA);
        MatriEntity anulada = matricula(idEstudiante, idAula, EstadoMatricula.ANULADA);
        List<MatriEntity> matriculas = List.of(pendiente, enEspera, anulada);

        Aula aula = new Aula();
        aula.setIdAula(idAula);
        aula.setCapacidadMaxima(35);
        aula.setVacantes(3);
        when(matriRepository.findByIdEstudiante(idEstudiante)).thenReturn(matriculas);
        when(aulaRepository.findByIdForUpdate(idAula)).thenReturn(Optional.of(aula));

        int eliminadas = service.eliminarMatriculasPorEstudiante(idEstudiante);

        assertEquals(3, eliminadas);
        assertEquals(4, aula.getVacantes());
        verify(aulaRepository).save(aula);
        verify(matriRepository).deleteAll(matriculas);
    }

    private MatriEntity matricula(UUID idEstudiante, UUID idAula, EstadoMatricula estado) {
        MatriEntity matricula = new MatriEntity();
        matricula.setIdEstudiante(idEstudiante);
        matricula.setIdAula(idAula);
        matricula.setEstado(estado);
        return matricula;
    }
}
