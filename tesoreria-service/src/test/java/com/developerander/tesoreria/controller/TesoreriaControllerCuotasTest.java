package com.developerander.tesoreria.controller;

import com.developerander.tesoreria.dto.PlanCuotasPensionRequest;
import com.developerander.tesoreria.entity.CargoEntity;
import com.developerander.tesoreria.entity.EstadoCargo;
import com.developerander.tesoreria.entity.TipoCargo;
import com.developerander.tesoreria.repository.CargoRepository;
import com.developerander.tesoreria.repository.DeudaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

@ExtendWith(MockitoExtension.class)
class TesoreriaControllerCuotasTest {

    private static final String ID_ESTUDIANTE = "550e8400-e29b-41d4-a716-446655440001";

    @Mock
    private CargoRepository cargoRepository;

    @Mock
    private DeudaRepository deudaRepository;

    @InjectMocks
    private TesoreriaController controller;

    private MockHttpServletRequest servletRequest;

    @BeforeEach
    void setUp() {
        servletRequest = new MockHttpServletRequest();
        servletRequest.setAttribute("jwt-rol", "MATRICULA_SERVICE");
    }

    @Test
    void creaDiezCuotasConVencimientosMensuales() {
        when(cargoRepository.findByIdEstudianteAndTipoCargoAndAnioLectivoOrderByNumeroCuotaAsc(
                ID_ESTUDIANTE, TipoCargo.PENSION, 2027)).thenReturn(List.of());
        when(cargoRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        ResponseEntity<?> response = controller.generarCuotasPension(plan(), servletRequest);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        List<?> cuotas = assertInstanceOf(List.class, response.getBody());
        assertEquals(10, cuotas.size());

        CargoEntity primera = assertInstanceOf(CargoEntity.class, cuotas.get(0));
        CargoEntity ultima = assertInstanceOf(CargoEntity.class, cuotas.get(9));
        assertEquals(TipoCargo.PENSION, primera.getTipoCargo());
        assertEquals(EstadoCargo.PENDIENTE, primera.getEstado());
        assertEquals(1, primera.getNumeroCuota());
        assertEquals(new BigDecimal("400.00"), primera.getMonto());
        assertEquals(LocalDate.of(2027, 3, 22), primera.getFechaVencimiento());
        assertEquals(10, ultima.getNumeroCuota());
        assertEquals(LocalDate.of(2027, 12, 22), ultima.getFechaVencimiento());
    }

    @Test
    void devuelveElPlanExistenteSinDuplicarlo() {
        List<CargoEntity> planExistente = crearPlanExistente();
        when(cargoRepository.findByIdEstudianteAndTipoCargoAndAnioLectivoOrderByNumeroCuotaAsc(
                ID_ESTUDIANTE, TipoCargo.PENSION, 2027)).thenReturn(planExistente);

        ResponseEntity<?> response = controller.generarCuotasPension(plan(), servletRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(planExistente, response.getBody());
        verify(cargoRepository, never()).saveAll(anyList());
    }

    @Test
    void rechazaUnPlanParcialEnLugarDeCrearCuotasDuplicadas() {
        when(cargoRepository.findByIdEstudianteAndTipoCargoAndAnioLectivoOrderByNumeroCuotaAsc(
                ID_ESTUDIANTE, TipoCargo.PENSION, 2027)).thenReturn(List.of(crearCuota(1)));

        ResponseEntity<?> response = controller.generarCuotasPension(plan(), servletRequest);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        verify(cargoRepository, never()).saveAll(anyList());
    }

    @Test
    void revierteElCargoYExplicaCuandoNoHayMatriculaVinculada() {
        String idCargo = UUID.randomUUID().toString();
        CargoEntity cargo = new CargoEntity();
        cargo.setIdCargo(idCargo);
        cargo.setIdEstudiante(ID_ESTUDIANTE);
        cargo.setConcepto("Matrícula Regular 2027");
        cargo.setMonto(new BigDecimal("300.00"));
        cargo.setFechaVencimiento(LocalDate.of(2027, 3, 1));
        cargo.setEstado(EstadoCargo.PENDIENTE);

        when(cargoRepository.findById(idCargo)).thenReturn(java.util.Optional.of(cargo));
        when(cargoRepository.save(any(CargoEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ReflectionTestUtils.setField(controller, "demoPaymentEnabled", true);
        ReflectionTestUtils.setField(controller, "matriculaUrl", "http://localhost:8080");

        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(controller, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        server.expect(requestTo("http://localhost:8080/api/v1/matriculas/confirmar-pago/" + idCargo))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        servletRequest.setAttribute("jwt-id-estudiante", ID_ESTUDIANTE);
        servletRequest.addHeader("Authorization", "Bearer demo-test-token");
        ResponseEntity<?> response = controller.simularPagoLocal(idCargo, servletRequest);

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
        assertEquals(EstadoCargo.PENDIENTE, cargo.getEstado());
        assertTrue(response.getBody().toString().contains("No se encontró una matrícula pendiente"));
        verify(cargoRepository, times(2)).save(cargo);
        server.verify();
    }

    private PlanCuotasPensionRequest plan() {
        PlanCuotasPensionRequest request = new PlanCuotasPensionRequest();
        request.setIdEstudiante(ID_ESTUDIANTE);
        request.setAnioLectivo(2027);
        request.setCantidadCuotas(10);
        request.setMontoPorCuota(new BigDecimal("400.00"));
        request.setPrimeraFechaVencimiento(LocalDate.of(2027, 3, 22));
        return request;
    }

    private List<CargoEntity> crearPlanExistente() {
        List<CargoEntity> cuotas = new ArrayList<>();
        for (int numero = 1; numero <= 10; numero++) {
            cuotas.add(crearCuota(numero));
        }
        return cuotas;
    }

    private CargoEntity crearCuota(int numero) {
        CargoEntity cuota = new CargoEntity();
        cuota.setIdCargo(UUID.randomUUID().toString());
        cuota.setIdEstudiante(ID_ESTUDIANTE);
        cuota.setTipoCargo(TipoCargo.PENSION);
        cuota.setAnioLectivo(2027);
        cuota.setNumeroCuota(numero);
        cuota.setMonto(new BigDecimal("400.00"));
        cuota.setFechaVencimiento(LocalDate.of(2027, 3, 22).plusMonths(numero - 1L));
        cuota.setEstado(EstadoCargo.PENDIENTE);
        return cuota;
    }
}
