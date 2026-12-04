package com.developerander.microservice.colegio.service;

import com.developerander.microservice.colegio.entity.EstadoMatricula;
import com.developerander.microservice.colegio.entity.MatriEntity;
import com.developerander.microservice.colegio.event.PagoConfirmadoEvent;
import com.developerander.microservice.colegio.filter.CorrelationIdFilter;
import com.developerander.microservice.colegio.orchestrator.ProcesoMatricula;
import com.developerander.microservice.colegio.client.TesoreriaClient;
import com.developerander.microservice.colegio.repository.AulaRepository;
import com.developerander.microservice.colegio.repository.MatriRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MatriService {

    @Autowired
    private MatriRepository matriRepository;

    @Autowired
    private AulaRepository aulaRepository;

    @Autowired
    private ProcesoMatricula procesoMatricula;

    @Autowired
    private TesoreriaClient tesoreriaClient;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Value("${app.pension.installments:10}")
    private int cantidadCuotasPension;

    @Value("${app.pension.monthly-amount:400.00}")
    private BigDecimal montoCuotaPension;

    @Value("${app.pension.first-due-date:2027-03-22}")
    private LocalDate primeraFechaVencimientoPension;

    @Value("${app.academic.year:2027}")
    private int anioLectivoActual;

    public int getAnioLectivoActual() {
        return anioLectivoActual;
    }

    @Transactional(readOnly = true)
    public List<MatriEntity> getAllMatriculas() {
        return matriRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<MatriEntity> getMatriculaById(UUID id) {
        return matriRepository.findById(id);
    }

    @Transactional
    public MatriEntity createMatricula(MatriEntity matriEntity) {
        String correlationId = extraerCorrelationId();
        MatriEntity creada = procesoMatricula.ejecutar(matriEntity, correlationId);
        generarCuotasPensionSiRegistrada(creada);
        return creada;
    }

    @Transactional
    public Optional<MatriEntity> updateMatricula(UUID id, MatriEntity datosNuevos) {
        return matriRepository.findById(id).map(existente -> {
            EstadoMatricula estadoAnterior = existente.getEstado();
            EstadoMatricula estadoNuevo = datosNuevos.getEstado();

            // Si pasa de un estado que ocupaba vacante (REGISTRADA / PENDIENTE_PAGO) a ANULADA, liberamos 1 vacante
            boolean ocupabaVacante = estadoAnterior == EstadoMatricula.REGISTRADA
                    || estadoAnterior == EstadoMatricula.PENDIENTE_PAGO;
            if (ocupabaVacante && estadoNuevo == EstadoMatricula.ANULADA) {
                aulaRepository.findByIdForUpdate(existente.getIdAula()).ifPresent(aula -> {
                    aula.setVacantes(Math.min(aula.getCapacidadMaxima(), aula.getVacantes() + 1));
                    aulaRepository.save(aula);
                });
            }

            existente.setIdEstudiante(datosNuevos.getIdEstudiante());
            existente.setIdCargo(datosNuevos.getIdCargo());
            existente.setIdAula(datosNuevos.getIdAula());
            existente.setFechaMatricula(datosNuevos.getFechaMatricula());
            existente.setEstado(estadoNuevo);
            return matriRepository.save(existente);
        });
    }

    @Transactional
    public Optional<MatriEntity> confirmarPagoPorCargo(UUID idCargo) {
        return matriRepository.findByIdCargo(idCargo).map(m -> {
            if (m.getEstado() == EstadoMatricula.PENDIENTE_PAGO) {
                m.setEstado(EstadoMatricula.REGISTRADA);
                MatriEntity actualizada = matriRepository.save(m);
                generarCuotasPensionSiRegistrada(actualizada);
                eventPublisher.publishEvent(new PagoConfirmadoEvent(actualizada.getIdEstudiante(), idCargo));
                return actualizada;
            }
            return m;
        });
    }

    @Transactional
    public MatriEntity promoverDeEspera(UUID idMatricula, String concepto, BigDecimal monto, boolean pagoInmediato) {
        MatriEntity promovida = procesoMatricula.promoverDeEspera(
                idMatricula, concepto, monto, pagoInmediato, extraerCorrelationId());
        generarCuotasPensionSiRegistrada(promovida);
        return promovida;
    }

    private void generarCuotasPensionSiRegistrada(MatriEntity matricula) {
        if (matricula.getEstado() != EstadoMatricula.REGISTRADA) {
            return;
        }
        if (matricula.getAnioLectivo() == null) {
            throw new IllegalStateException("La matrícula registrada no tiene año lectivo.");
        }

        tesoreriaClient.generarCuotasPension(
                matricula.getIdEstudiante(),
                matricula.getAnioLectivo(),
                cantidadCuotasPension,
                montoCuotaPension,
                primeraFechaVencimientoPension.withYear(matricula.getAnioLectivo()));
    }

    @Transactional
    public boolean deleteMatricula(UUID id) {
        if (matriRepository.existsById(id)) {
            matriRepository.deleteById(id);
            return true;
        }
        return false;
    }

    @Transactional
    public int eliminarMatriculasPorEstudiante(UUID idEstudiante) {
        List<MatriEntity> matriculas = matriRepository.findByIdEstudiante(idEstudiante);
        for (MatriEntity matricula : matriculas) {
            EstadoMatricula estado = matricula.getEstado();
            if (estado == EstadoMatricula.REGISTRADA || estado == EstadoMatricula.PENDIENTE_PAGO) {
                aulaRepository.findByIdForUpdate(matricula.getIdAula()).ifPresent(aula -> {
                    aula.setVacantes(Math.min(aula.getCapacidadMaxima(), aula.getVacantes() + 1));
                    aulaRepository.save(aula);
                });
            }
        }
        matriRepository.deleteAll(matriculas);
        return matriculas.size();
    }

    @Transactional(readOnly = true)
    public List<MatriEntity> getMatriculasByEstado(EstadoMatricula estado) {
        return matriRepository.findByEstado(estado);
    }

    @Transactional(readOnly = true)
    public List<MatriEntity> getMatriculasByEstudiante(UUID idEstudiante) {
        return matriRepository.findByIdEstudiante(idEstudiante);
    }

    private String extraerCorrelationId() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest request = attrs.getRequest();
                Object corrId = request.getAttribute(CorrelationIdFilter.CORRELATION_ID_HEADER);
                if (corrId != null) return corrId.toString();
            }
        } catch (Exception e) {
            // Fallback
        }
        return UUID.randomUUID().toString();
    }
}
