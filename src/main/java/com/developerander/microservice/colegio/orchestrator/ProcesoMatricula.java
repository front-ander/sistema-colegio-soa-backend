package com.developerander.microservice.colegio.orchestrator;

import com.developerander.microservice.colegio.client.EstudianteClient;
import com.developerander.microservice.colegio.client.TesoreriaClient;
import com.developerander.microservice.colegio.dto.DeudaResponse;
import com.developerander.microservice.colegio.entity.Aula;
import com.developerander.microservice.colegio.entity.EstadoMatricula;
import com.developerander.microservice.colegio.entity.MatriEntity;
import com.developerander.microservice.colegio.event.MatriculaEventPublisher;
import com.developerander.microservice.colegio.event.MatriculaRegistradaEvent;
import com.developerander.microservice.colegio.exception.RecursoNoEncontradoException;
import com.developerander.microservice.colegio.exception.ReglaNegocioException;
import com.developerander.microservice.colegio.repository.AulaRepository;
import com.developerander.microservice.colegio.repository.MatriRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Component
public class ProcesoMatricula {

        private static final Logger log = LoggerFactory.getLogger(ProcesoMatricula.class);
        private static final UUID CARGO_VACIO = UUID.fromString("00000000-0000-0000-0000-000000000000");

        @Value("${app.academic.year:2027}")
        private int anioLectivoActual;

    @Autowired
    private EstudianteClient estudianteClient;

    @Autowired
    private TesoreriaClient tesoreriaClient;

    @Autowired
    private AulaRepository aulaRepository;

    @Autowired
    private MatriRepository matriRepository;

    @Autowired
    private MatriculaEventPublisher eventPublisher;

    @Transactional
    public MatriEntity ejecutar(MatriEntity matricula, String correlationId) {

        log.info("🚀 [BPM] Iniciando ProcesoMatricula | CorrelationId: {}", correlationId);

        // 1. Validar existencia del estudiante en alumnos-service (http://localhost:8082)
        estudianteClient.validarExistencia(matricula.getIdEstudiante());

        // El año lectivo es independiente de la fecha en que se solicita la matrícula.
        int anioLectivo = anioLectivoActual;
        matricula.setAnioLectivo(anioLectivo);
        if (matriRepository.existsByIdEstudianteAndAnioLectivoAndEstadoIn(
                matricula.getIdEstudiante(),
                anioLectivo,
                List.of(EstadoMatricula.REGISTRADA, EstadoMatricula.PENDIENTE_PAGO, EstadoMatricula.EN_ESPERA))) {
            log.warn("❌ [ERR-DUP] El estudiante {} ya tiene una matrícula activa para el año lectivo {}",
                    matricula.getIdEstudiante(), anioLectivo);
            throw new ReglaNegocioException("ERR-DUP",
                    "El estudiante ya tiene una matrícula o solicitud activa para el año lectivo " + anioLectivo, 409);
        }

        // 3. Validar vacantes con bloqueo pesimista (SELECT ... FOR UPDATE)
        Aula aula = aulaRepository.findByIdForUpdate(matricula.getIdAula())
                .orElseThrow(() -> new RecursoNoEncontradoException("Aula", "id", matricula.getIdAula()));

        // 4. Validar deudas reales en TesoreriaService (RN-01)
        DeudaResponse deuda = tesoreriaClient.consultarDeudas(matricula.getIdEstudiante());
        if (deuda != null && deuda.isTieneDeuda()) {
            log.warn("❌ [ERR-RN01] Estudiante {} registra deuda pendiente en Tesorería",
                    matricula.getIdEstudiante());
            throw new ReglaNegocioException("ERR-RN01",
                    "El estudiante registra deuda vencida pendiente en Tesorería (S/. " + deuda.getMontoTotal() + ")", 422);
        }

        // 5. Si no hay vacantes: rechazar (RN-02) o enviar a Lobby / Cola de Espera (sin generar cargo)
        if (aula.getVacantes() <= 0) {
            if (matricula.isEnColaEspera()) {
                matricula.setIdCargo(CARGO_VACIO);
                matricula.setEstado(EstadoMatricula.EN_ESPERA);
                MatriEntity enEspera = matriRepository.save(matricula);
                log.info("⏳ [LOBBY-ESPERA] Aula {} sin vacantes. Estudiante {} agregado a EN_ESPERA | ID: {}",
                        aula.getIdAula(), matricula.getIdEstudiante(), enEspera.getIdMatricula());
                return enEspera;
            }
            log.warn("❌ [ERR-RN02] Aula {} ({} {}) sin vacantes disponibles",
                    aula.getIdAula(), aula.getGrado(), aula.getSeccion());
            throw new ReglaNegocioException("ERR-RN02",
                    "No hay vacantes disponibles en esta aula. Puede registrarlo en Cola de Espera.", 409);
        }

        // 6. Generar cargo real en TesoreriaService con concepto y monto variable
        BigDecimal monto = matricula.getMonto() != null ? matricula.getMonto() : new BigDecimal("300.00");
        UUID idCargoGenerado = tesoreriaClient.generarCargo(
                matricula.getIdEstudiante(),
                matricula.getIdCargo(),
                matricula.getConcepto(),
                monto
        );
        matricula.setIdCargo(idCargoGenerado);

        boolean exonerado = monto.compareTo(BigDecimal.ZERO) == 0;
        if (exonerado || matricula.isPagoInmediato()) {
            matricula.setEstado(EstadoMatricula.REGISTRADA);
        } else {
            matricula.setEstado(EstadoMatricula.PENDIENTE_PAGO);
        }

        // 7. Persistir matrícula (con compensación Saga si falla o si simularFallo == true)
        MatriEntity matriculaGuardada;
        try {
            if (matricula.isSimularFallo()) {
                throw new RuntimeException("Fallo simulado en el registro de matrícula para probar compensación Saga");
            }
            matriculaGuardada = matriRepository.save(matricula);
        } catch (Exception ex) {
            log.error("💥 [SAGA] Error guardando matrícula. Ejecutando compensación en TesoreriaService para cargo {}",
                    idCargoGenerado);
            tesoreriaClient.anularCargo(idCargoGenerado, "Compensación automática por fallo en registro de matrícula");
            throw new ReglaNegocioException("ERR-SAGA",
                    "No se pudo completar el registro de matrícula; el cargo generado fue anulado por compensación", 422);
        }

        // Si fue pago inmediato con monto > 0, marcar el cargo como PAGADO en Tesorería
        if (!exonerado && matricula.isPagoInmediato()) {
            tesoreriaClient.pagarCargo(idCargoGenerado);
        }

        // 8. Descontar 1 vacante del aula y guardar en MySQL
        aula.setVacantes(aula.getVacantes() - 1);
        aulaRepository.save(aula);
        log.info("🏫 [BD-AULAS] Vacante descontada. Aula {} ahora tiene {} vacante(s).",
                aula.getIdAula(), aula.getVacantes());

        // 9. Publicar evento asíncrono a RabbitMQ
        MatriculaRegistradaEvent evento = new MatriculaRegistradaEvent(
                matriculaGuardada.getIdMatricula(),
                matriculaGuardada.getIdEstudiante(),
                matriculaGuardada.getFechaMatricula(),
                matriculaGuardada.getEstado().name(),
                correlationId,
                null
        );
        eventPublisher.publicarMatriculaRegistrada(evento);

        log.info("🏁 [BPM] ProcesoMatricula completado | ID: {} | Estado: {}",
                matriculaGuardada.getIdMatricula(), matriculaGuardada.getEstado());
        return matriculaGuardada;
    }

        @Transactional
        public MatriEntity promoverDeEspera(UUID idMatricula, String concepto, BigDecimal monto, boolean pagoInmediato,
                        String correlationId) {
                MatriEntity matricula = matriRepository.findById(idMatricula)
                                .orElseThrow(() -> new RecursoNoEncontradoException("Matrícula", "id", idMatricula));

                if (matricula.getEstado() != EstadoMatricula.EN_ESPERA) {
                        throw new ReglaNegocioException("ERR-ESTADO",
                                        "Solo se pueden promover matrículas en estado EN_ESPERA", 409);
                }

                if (matricula.getAnioLectivo() == null) {
                        matricula.setAnioLectivo(anioLectivoActual);
                }

                Aula aula = aulaRepository.findByIdForUpdate(matricula.getIdAula())
                                .orElseThrow(() -> new RecursoNoEncontradoException("Aula", "id",
                                                matricula.getIdAula()));

                if (aula.getVacantes() <= 0) {
                        throw new ReglaNegocioException("ERR-RN02", "Aún no hay vacantes disponibles en el aula", 409);
                }

                DeudaResponse deuda = tesoreriaClient.consultarDeudas(matricula.getIdEstudiante());
                if (deuda != null && deuda.isTieneDeuda()) {
                        throw new ReglaNegocioException("ERR-RN01",
                                        "El estudiante registra deuda vencida pendiente en Tesorería (S/. "
                                                        + deuda.getMontoTotal() + ")",
                                        422);
                }

                BigDecimal montoFinal = monto != null ? monto : new BigDecimal("300.00");
                UUID idCargoGenerado = tesoreriaClient.generarCargo(
                                matricula.getIdEstudiante(), null, concepto, montoFinal);
                matricula.setIdCargo(idCargoGenerado);

                boolean exonerado = montoFinal.compareTo(BigDecimal.ZERO) == 0;
                matricula.setEstado((exonerado || pagoInmediato) ? EstadoMatricula.REGISTRADA
                                : EstadoMatricula.PENDIENTE_PAGO);

                MatriEntity guardada = matriRepository.save(matricula);
                if (!exonerado && pagoInmediato) {
                        tesoreriaClient.pagarCargo(idCargoGenerado);
                }

                aula.setVacantes(aula.getVacantes() - 1);
                aulaRepository.save(aula);

                log.info("🎉 [LOBBY -> MATRICULA] Estudiante {} promovido de EN_ESPERA a {} | Aula vacantes: {}",
                                guardada.getIdEstudiante(), guardada.getEstado(), aula.getVacantes());
                return guardada;
        }
}
