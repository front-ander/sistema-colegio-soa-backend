package com.developerander.tesoreria.controller;

import com.developerander.tesoreria.dto.CargoRequest;
import com.developerander.tesoreria.dto.DeudaResponse;
import com.developerander.tesoreria.entity.CargoEntity;
import com.developerander.tesoreria.entity.DeudaEntity;
import com.developerander.tesoreria.entity.EstadoCargo;
import com.developerander.tesoreria.repository.CargoRepository;
import com.developerander.tesoreria.repository.DeudaRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@CrossOrigin(origins = "*", exposedHeaders = {"X-Correlation-ID"})
@RequestMapping("/api/v1")
@Tag(name = "Tesorería", description = "Gestión de tarifas, deudas, cargos, pagos y compensación Saga")
public class TesoreriaController {

    private static final Logger log = LoggerFactory.getLogger(TesoreriaController.class);

    @Autowired
    private DeudaRepository deudaRepository;

    @Autowired
    private CargoRepository cargoRepository;

    @Value("${servicios.matricula.url:http://localhost:8080}")
    private String matriculaUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    // ── 0. CATÁLOGO DE TARIFAS / CONCEPTOS VARIABLES ──────────────────
    @Operation(summary = "Listar tarifario de conceptos de matrícula",
               description = "Retorna los conceptos disponibles con sus montos variables.")
    @GetMapping("/tarifas")
    public ResponseEntity<List<Map<String, Object>>> listarTarifas() {
        List<Map<String, Object>> tarifas = List.of(
                Map.of("codigo", "MATRICULA_REGULAR", "concepto", "Matrícula Regular 2026", "monto", new BigDecimal("300.00"), "pagoInmediato", false),
                Map.of("codigo", "RATIFICACION", "concepto", "Ratificación de Matrícula 2026", "monto", new BigDecimal("250.00"), "pagoInmediato", false),
                Map.of("codigo", "TRASLADO", "concepto", "Matrícula por Traslado 2026", "monto", new BigDecimal("350.00"), "pagoInmediato", false),
                Map.of("codigo", "BECA_EXONERADO", "concepto", "Matrícula Exonerada / Beca", "monto", new BigDecimal("0.00"), "pagoInmediato", true)
        );
        return ResponseEntity.ok(tarifas);
    }

    // ── 1. CONSULTAR DEUDAS VENCIDAS (RN-01) ──────────────────────────
    @Operation(summary = "Consultar deudas por estudiante",
               description = "Retorna tieneDeuda=true si el estudiante tiene cuotas vencidas sin pagar.")
    @GetMapping("/deudas/{idEstudiante}")
    public ResponseEntity<DeudaResponse> consultarDeudas(@PathVariable String idEstudiante) {
        log.info("💰 [TESORERIA] Consultando deudas vencidas para estudiante: {}", idEstudiante);

        List<DeudaEntity> vencidas = deudaRepository
                .findByIdEstudianteAndDeudaVencidaTrueAndPagadaFalse(idEstudiante);

        if (vencidas.isEmpty()) {
            log.info("✅ [TESORERIA] Estudiante {} sin deudas vencidas.", idEstudiante);
            return ResponseEntity.ok(new DeudaResponse(
                    false, 0, 0.0, "Estudiante al día en sus pagos"
            ));
        }

        double total = vencidas.stream()
                .mapToDouble(d -> d.getMonto().doubleValue())
                .sum();

        log.warn("⚠️ [TESORERIA - RN-01] Estudiante {} tiene {} deuda(s) vencida(s) por S/. {}",
                idEstudiante, vencidas.size(), total);

        return ResponseEntity.ok(new DeudaResponse(
                true,
                vencidas.size(),
                total,
                "Registra deuda(s) vencida(s) pendiente(s) de regularización"
        ));
    }

    @Operation(summary = "Listar todas las deudas o filtrar por estudiante")
    @GetMapping("/deudas")
    public ResponseEntity<List<DeudaEntity>> listarTodasDeudas(
            @RequestParam(required = false) String idEstudiante) {
        if (idEstudiante != null && !idEstudiante.isBlank()) {
            return ResponseEntity.ok(deudaRepository.findByIdEstudiante(idEstudiante));
        }
        return ResponseEntity.ok(deudaRepository.findAllByOrderByFechaVencimientoDesc());
    }

    @Operation(summary = "Regularizar / pagar una deuda vencida")
    @PatchMapping("/deudas/{idDeuda}/pagar")
    public ResponseEntity<?> pagarDeuda(@PathVariable String idDeuda) {
        return deudaRepository.findById(idDeuda)
                .map(deuda -> {
                    deuda.setPagada(true);
                    deuda.setDeudaVencida(false);
                    DeudaEntity actualizada = deudaRepository.save(deuda);
                    log.info("✅ [TESORERIA] Deuda {} regularizada/pagada para estudiante {}", idDeuda, deuda.getIdEstudiante());
                    return ResponseEntity.ok(actualizada);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // ── 2. LISTAR CARGOS ──────────────────────────────────────────────
    @Operation(summary = "Listar cargos", description = "Lista cargos filtrando opcionalmente por ?estado= o ?idEstudiante=")
    @GetMapping("/cargos")
    public ResponseEntity<List<CargoEntity>> listarCargos(
            @RequestParam(required = false) EstadoCargo estado,
            @RequestParam(required = false) String idEstudiante) {
        if (idEstudiante != null && !idEstudiante.isBlank()) {
            return ResponseEntity.ok(cargoRepository.findByIdEstudiante(idEstudiante));
        }
        if (estado != null) {
            return ResponseEntity.ok(cargoRepository.findByEstado(estado));
        }
        return ResponseEntity.ok(cargoRepository.findAllByOrderByFechaVencimientoDesc());
    }

    // ── 3. GENERAR CARGO DE MATRÍCULA ─────────────────────────────────
    @Operation(summary = "Generar cargo de matrícula",
               description = "Registra un nuevo cargo (PENDIENTE, o PAGADO si monto == 0) y retorna su UUID.")
    @PostMapping("/cargos")
    public ResponseEntity<CargoEntity> generarCargo(@Valid @RequestBody CargoRequest request) {
        CargoEntity cargo = new CargoEntity();
        cargo.setIdCargo(UUID.randomUUID().toString());
        cargo.setIdEstudiante(request.getIdEstudiante());
        cargo.setConcepto(request.getConcepto());
        cargo.setMonto(request.getMonto());
        cargo.setFechaVencimiento(request.getFechaVencimiento());
        // Si el monto es 0 (ej: Beca/Exonerado), nace PAGADO automáticamente
        boolean exonerado = request.getMonto() != null && request.getMonto().compareTo(BigDecimal.ZERO) == 0;
        cargo.setEstado(exonerado ? EstadoCargo.PAGADO : EstadoCargo.PENDIENTE);

        CargoEntity guardado = cargoRepository.save(cargo);
        log.info("🧾 [TESORERIA] Cargo generado {} ({}) para estudiante {} por S/. {}",
                guardado.getIdCargo(), guardado.getEstado(), guardado.getIdEstudiante(), guardado.getMonto());

        return ResponseEntity.status(HttpStatus.CREATED).body(guardado);
    }

    // ── 4. PAGAR CARGO Y CONFIRMAR MATRÍCULA PENDIENTE ────────────────
    @Operation(summary = "Registrar pago de un cargo",
               description = "Cambia el estado del cargo a PAGADO y notifica a matricula-service para activar la matrícula PENDIENTE_PAGO.")
    @PatchMapping("/cargos/{idCargo}/pagar")
    public ResponseEntity<?> pagarCargo(@PathVariable String idCargo, HttpServletRequest request) {
        return cargoRepository.findById(idCargo)
                .map(cargo -> {
                    if (cargo.getEstado() == EstadoCargo.ANULADO_COMPENSACION) {
                        return ResponseEntity.status(HttpStatus.CONFLICT)
                                .body(Map.of("mensaje", "No se puede pagar un cargo anulado"));
                    }
                    cargo.setEstado(EstadoCargo.PAGADO);
                    CargoEntity actualizado = cargoRepository.save(cargo);
                    log.info("💳 [TESORERIA] Cargo {} pagado por S/. {}", idCargo, cargo.getMonto());

                    notificarPagoAMatricula(idCargo, request);
                    return ResponseEntity.ok(actualizado);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // ── 5. ANULAR CARGO (COMPENSACIÓN SAGA) ───────────────────────────
    @Operation(summary = "Anular cargo por compensación Saga",
               description = "Cambia el estado del cargo a ANULADO_COMPENSACION si falla el registro de matrícula.")
    @PatchMapping("/cargos/{idCargo}/anular")
    public ResponseEntity<?> anularCargo(
            @PathVariable String idCargo,
            @RequestBody(required = false) Map<String, String> body) {

        String motivo = (body != null && body.get("motivo") != null)
                ? body.get("motivo")
                : "Anulado por compensación Saga";

        return cargoRepository.findById(idCargo)
                .map(cargo -> {
                    cargo.setEstado(EstadoCargo.ANULADO_COMPENSACION);
                    cargo.setMotivoAnulacion(motivo);
                    CargoEntity actualizado = cargoRepository.save(cargo);
                    log.warn("🔄 [TESORERIA - SAGA] Cargo {} anulado. Motivo: {}", idCargo, motivo);
                    return ResponseEntity.ok(actualizado);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    private void notificarPagoAMatricula(String idCargo, HttpServletRequest request) {
        String url = matriculaUrl + "/api/v1/matriculas/confirmar-pago/" + idCargo;
        try {
            HttpHeaders headers = new HttpHeaders();
            String corrId = MDC.get("correlationId");
            if (corrId != null && !corrId.isBlank()) headers.set("X-Correlation-ID", corrId);
            String auth = request.getHeader("Authorization");
            if (auth != null && !auth.isBlank()) headers.set("Authorization", auth);

            restTemplate.exchange(url, HttpMethod.PATCH, new HttpEntity<>(headers), Void.class);
            log.info("🔗 [TESORERIA -> MATRICULA] Matrícula confirmada tras pago del cargo {}", idCargo);
        } catch (Exception e) {
            log.warn("⚠️ [TESORERIA] No se pudo notificar confirmación a matricula-service: {}", e.getMessage());
        }
    }
}
