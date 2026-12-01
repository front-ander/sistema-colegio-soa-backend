package com.developerander.microservice.colegio.service;

import com.developerander.microservice.colegio.entity.EstadoMatricula;
import com.developerander.microservice.colegio.entity.MatriEntity;
import com.developerander.microservice.colegio.filter.CorrelationIdFilter;
import com.developerander.microservice.colegio.orchestrator.ProcesoMatricula;
import com.developerander.microservice.colegio.repository.AulaRepository;
import com.developerander.microservice.colegio.repository.MatriRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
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
        return procesoMatricula.ejecutar(matriEntity, correlationId);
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
                return matriRepository.save(m);
            }
            return m;
        });
    }

    @Transactional
    public MatriEntity promoverDeEspera(UUID idMatricula, String concepto, BigDecimal monto, boolean pagoInmediato) {
        return procesoMatricula.promoverDeEspera(idMatricula, concepto, monto, pagoInmediato, extraerCorrelationId());
    }

    @Transactional
    public boolean deleteMatricula(UUID id) {
        if (matriRepository.existsById(id)) {
            matriRepository.deleteById(id);
            return true;
        }
        return false;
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
