package com.developerander.tesoreria.controller;

import com.developerander.tesoreria.dto.CargoRequest;
import com.developerander.tesoreria.dto.DeudaResponse;
import com.developerander.tesoreria.dto.PagoDemoLinkRequest;
import com.developerander.tesoreria.dto.PlanCuotasPensionRequest;
import com.developerander.tesoreria.entity.CargoEntity;
import com.developerander.tesoreria.entity.DeudaEntity;
import com.developerander.tesoreria.entity.EstadoCargo;
import com.developerander.tesoreria.entity.TipoCargo;
import com.developerander.tesoreria.repository.CargoRepository;
import com.developerander.tesoreria.repository.DeudaRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Enumeration;
import javax.crypto.SecretKey;

@RestController
@CrossOrigin(origins = "*", exposedHeaders = {"X-Correlation-ID", "X-Demo-Payment-Url"})
@RequestMapping("/api/v1")
@Tag(name = "Tesorería", description = "Gestión de tarifas, deudas, cargos, pagos y compensación Saga")
public class TesoreriaController {

    private static final Logger log = LoggerFactory.getLogger(TesoreriaController.class);
    private record ResultadoNotificacionMatricula(boolean confirmada, int codigoHttp) {}

    @Autowired
    private DeudaRepository deudaRepository;

    @Autowired
    private CargoRepository cargoRepository;

    @Value("${servicios.matricula.url:http://localhost:8080}")
    private String matriculaUrl;

    @Value("${app.payments.demo.enabled:false}")
    private boolean demoPaymentEnabled;

    @Value("${app.security.jwt.secret:colegio-secret-key-apf3-2026-muy-larga-256bits}")
    private String jwtSecret;

    @Value("${app.academic.year:2027}")
    private int anioLectivoActual;

    @Value("${app.payments.demo.public-url:}")
    private String demoPaymentPublicUrl;

    private final SecretKey demoPaymentSecret = crearClaveDemo();
    private final RestTemplate restTemplate = new RestTemplate();

    // ── 0. CATÁLOGO DE TARIFAS / CONCEPTOS VARIABLES ──────────────────
    @Operation(summary = "Listar tarifario de conceptos de matrícula",
               description = "Retorna los conceptos disponibles con sus montos variables.")
    @GetMapping("/tarifas")
    public ResponseEntity<List<Map<String, Object>>> listarTarifas() {
        List<Map<String, Object>> tarifas = List.of(
                Map.of("codigo", "MATRICULA_REGULAR", "concepto", "Matrícula Regular " + anioLectivoActual, "monto", new BigDecimal("300.00"), "pagoInmediato", false),
                Map.of("codigo", "RATIFICACION", "concepto", "Ratificación de Matrícula " + anioLectivoActual, "monto", new BigDecimal("250.00"), "pagoInmediato", false),
                Map.of("codigo", "TRASLADO", "concepto", "Matrícula por Traslado " + anioLectivoActual, "monto", new BigDecimal("350.00"), "pagoInmediato", false),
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

    @Operation(summary = "Eliminar todos los cargos y deudas de un estudiante", description = "Elimina sus registros financieros al borrar al estudiante. Solo Secretaría o Dirección.")
    @DeleteMapping("/estudiantes/{idEstudiante}/registros")
    @Transactional
    public ResponseEntity<Void> eliminarRegistrosEstudiante(
            @PathVariable String idEstudiante,
            HttpServletRequest request) {
        if (!puedeEliminarRegistros(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        List<CargoEntity> cargos = cargoRepository.findByIdEstudiante(idEstudiante);
        List<DeudaEntity> deudas = deudaRepository.findByIdEstudiante(idEstudiante);
        cargoRepository.deleteAll(cargos);
        deudaRepository.deleteAll(deudas);
        log.info("[TESORERIA] Eliminados {} cargos y {} deudas del estudiante {}",
                cargos.size(), deudas.size(), idEstudiante);
        return ResponseEntity.noContent().build();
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

    @Operation(summary = "Generar cuotas mensuales de pensión de forma idempotente")
    @PostMapping("/cargos/cuotas/pension")
    @Transactional
    public ResponseEntity<?> generarCuotasPension(
            @Valid @RequestBody PlanCuotasPensionRequest request,
            HttpServletRequest servletRequest) {
        if (!"MATRICULA_SERVICE".equals(servletRequest.getAttribute("jwt-rol"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("mensaje", "Solo matricula-service puede generar planes de cuotas."));
        }
        if (request.getPrimeraFechaVencimiento().getYear() != request.getAnioLectivo()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "La primera fecha de vencimiento debe pertenecer al año lectivo."));
        }

        List<CargoEntity> existentes = cargoRepository
                .findByIdEstudianteAndTipoCargoAndAnioLectivoOrderByNumeroCuotaAsc(
                        request.getIdEstudiante(), TipoCargo.PENSION, request.getAnioLectivo());
        if (!existentes.isEmpty()) {
            if (coincidePlanCuotas(existentes, request)) {
                return ResponseEntity.ok(existentes);
            }
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("mensaje", "Ya existe un plan de pensiones distinto para este estudiante y año lectivo."));
        }

        List<CargoEntity> cuotas = new ArrayList<>();
        for (int numero = 1; numero <= request.getCantidadCuotas(); numero++) {
            CargoEntity cuota = new CargoEntity();
            cuota.setIdCargo(UUID.randomUUID().toString());
            cuota.setIdEstudiante(request.getIdEstudiante());
            cuota.setTipoCargo(TipoCargo.PENSION);
            cuota.setAnioLectivo(request.getAnioLectivo());
            cuota.setNumeroCuota(numero);
            cuota.setConcepto(String.format(
                    Locale.ROOT, "Pensión %d - Cuota %02d/%02d",
                    request.getAnioLectivo(), numero, request.getCantidadCuotas()));
            cuota.setMonto(request.getMontoPorCuota());
            cuota.setFechaVencimiento(request.getPrimeraFechaVencimiento().plusMonths(numero - 1L));
            cuota.setEstado(EstadoCargo.PENDIENTE);
            cuotas.add(cuota);
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(cargoRepository.saveAll(cuotas));
    }

    private boolean coincidePlanCuotas(List<CargoEntity> existentes, PlanCuotasPensionRequest request) {
        if (existentes.size() != request.getCantidadCuotas()) {
            return false;
        }
        for (int indice = 0; indice < existentes.size(); indice++) {
            CargoEntity cuota = existentes.get(indice);
            int numeroEsperado = indice + 1;
            LocalDate fechaEsperada = request.getPrimeraFechaVencimiento().plusMonths(indice);
            if (!Integer.valueOf(numeroEsperado).equals(cuota.getNumeroCuota())
                    || cuota.getMonto().compareTo(request.getMontoPorCuota()) != 0
                    || !fechaEsperada.equals(cuota.getFechaVencimiento())) {
                return false;
            }
        }
        return true;
    }

    // ── 4. PAGAR CARGO Y CONFIRMAR MATRÍCULA PENDIENTE ────────────────
    @Operation(summary = "Registrar pago de un cargo",
               description = "Cambia el estado del cargo a PAGADO y notifica a matricula-service para activar la matrícula PENDIENTE_PAGO.")
    @PatchMapping("/cargos/{idCargo}/pagar")
    public ResponseEntity<?> pagarCargo(@PathVariable String idCargo, HttpServletRequest request) {
        return registrarPagoCargo(idCargo, request, false, null);
    }

    @Operation(summary = "Simular pago local de un cargo de demostración",
               description = "Marca el cargo como pagado en la base local. No conecta con bancos, Yape ni Plin.")
    @PostMapping("/cargos/{idCargo}/pago-demo")
    public ResponseEntity<?> simularPagoLocal(@PathVariable String idCargo, HttpServletRequest request) {
        if (!demoPaymentEnabled) {
            return ResponseEntity.notFound().build();
        }
        return registrarPagoCargo(idCargo, request, true, null);
    }

    @Operation(summary = "Registrar el pago local desde un enlace QR temporal")
    @PostMapping("/cargos/pago-demo-link")
    public ResponseEntity<?> pagarDesdeEnlaceDemo(@Valid @RequestBody PagoDemoLinkRequest body) {
        if (!demoPaymentEnabled) {
            return ResponseEntity.notFound().build();
        }

        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(demoPaymentSecret)
                    .build()
                    .parseSignedClaims(body.token())
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "El enlace de pago venció o no es válido. Genera un QR nuevo."));
        }

        String idCargo = claims.get("idCargo", String.class);
        String idEstudiante = claims.get("idEstudiante", String.class);
        String monto = claims.get("monto", String.class);
        if (!"PAGO_DEMO".equals(claims.get("tipo", String.class))
                || idCargo == null || idEstudiante == null || monto == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "El enlace de pago no es válido."));
        }

        CargoEntity cargo = cargoRepository.findById(idCargo).orElse(null);
        if (cargo == null) {
            return ResponseEntity.notFound().build();
        }
        BigDecimal montoToken;
        try {
            montoToken = new BigDecimal(monto);
        } catch (NumberFormatException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "El enlace de pago no es válido."));
        }
        if (!idEstudiante.equals(cargo.getIdEstudiante())
                || cargo.getMonto().compareTo(montoToken) != 0) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje", "El enlace no corresponde a este cargo."));
        }
        if (cargo.getEstado() != EstadoCargo.PENDIENTE) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("mensaje", "Este cargo ya no está pendiente de pago."));
        }

        String tokenInterno = crearTokenInternoMatricula(cargo);
        return registrarPagoCargo(idCargo, null, true, "Bearer " + tokenInterno);
    }

    @Operation(summary = "Generar QR escaneable para el pago demo local")
    @GetMapping(value = "/cargos/{idCargo}/qr-demo", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> generarQrPagoDemo(@PathVariable String idCargo, HttpServletRequest request) {
        if (!demoPaymentEnabled) {
            return ResponseEntity.notFound().build();
        }

        CargoEntity cargo = cargoRepository.findById(idCargo).orElse(null);
        if (cargo == null) {
            return ResponseEntity.notFound().build();
        }
        if (esEstudianteSinCargoPropio(request, cargo)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (cargo.getEstado() != EstadoCargo.PENDIENTE) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        String token = crearTokenPagoDemo(cargo);
        String baseUrl = resolverUrlPublicaDemo();
        String contenidoQr = baseUrl + "/demo-pago.html?token=" + token;
        try {
            var matriz = new QRCodeWriter().encode(contenidoQr, BarcodeFormat.QR_CODE, 240, 240);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matriz, "PNG", salida);
            return ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_PNG)
                    .cacheControl(CacheControl.noStore())
                    .header("X-Demo-Payment-Url", contenidoQr)
                    .body(salida.toByteArray());
        } catch (WriterException | IOException e) {
            log.error("No se pudo generar el QR demo para el cargo {}.", idCargo, e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo generar el QR de demostración", e);
        }
    }

    private ResponseEntity<?> registrarPagoCargo(
            String idCargo, HttpServletRequest request, boolean modoDemo, String authorizationOverride) {
        return cargoRepository.findById(idCargo)
                .map(cargo -> {
                    if (request != null && esEstudianteSinCargoPropio(request, cargo)) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                                .body(Map.of("mensaje", "No puedes pagar cargos de otro estudiante"));
                    }
                    if (cargo.getEstado() == EstadoCargo.ANULADO_COMPENSACION) {
                        return ResponseEntity.status(HttpStatus.CONFLICT)
                                .body(Map.of("mensaje", "No se puede pagar un cargo anulado"));
                    }
                    boolean yaEstabaPagado = cargo.getEstado() == EstadoCargo.PAGADO;
                    cargo.setEstado(EstadoCargo.PAGADO);
                    CargoEntity actualizado = cargoRepository.save(cargo);
                    log.info("[TESORERIA] Cargo {} {} por S/. {}{}",
                            idCargo,
                            yaEstabaPagado ? "ya estaba pagado" : "marcado como pagado",
                            cargo.getMonto(),
                            modoDemo ? " (modo de demostración local)" : "");

                    if (!yaEstabaPagado && requiereConfirmacionMatricula(cargo)) {
                        ResultadoNotificacionMatricula resultado =
                                notificarPagoAMatricula(idCargo, request, authorizationOverride);
                        if (!resultado.confirmada() && modoDemo) {
                            actualizado.setEstado(EstadoCargo.PENDIENTE);
                            cargoRepository.save(actualizado);
                            String mensaje = resultado.codigoHttp() == 404
                                    ? "No se encontró una matrícula pendiente asociada a este cargo. El cargo sigue pendiente; realiza el pago desde la fila PENDIENTE_PAGO de tu matrícula."
                                    : "No se pudo confirmar la matrícula (HTTP "
                                            + resultado.codigoHttp()
                                            + "). El cargo sigue pendiente; verifica matricula-service y vuelve a intentar.";
                            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                                    .body(Map.of("mensaje", mensaje));
                        }
                    }
                    return ResponseEntity.ok(actualizado);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    private boolean requiereConfirmacionMatricula(CargoEntity cargo) {
        return cargo.getTipoCargo() == null || cargo.getTipoCargo() == TipoCargo.MATRICULA;
    }

    private String crearTokenPagoDemo(CargoEntity cargo) {
        Instant ahora = Instant.now();
        return Jwts.builder()
                .claim("tipo", "PAGO_DEMO")
                .claim("idCargo", cargo.getIdCargo())
                .claim("idEstudiante", cargo.getIdEstudiante())
                .claim("monto", cargo.getMonto().setScale(2).toPlainString())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plusSeconds(300)))
                .signWith(demoPaymentSecret)
                .compact();
    }

    private String crearTokenInternoMatricula(CargoEntity cargo) {
        Instant ahora = Instant.now();
        return Jwts.builder()
                .subject(cargo.getIdEstudiante())
                .claim("rol", "ESTUDIANTE")
                .claim("idEstudiante", cargo.getIdEstudiante())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plusSeconds(120)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private static SecretKey crearClaveDemo() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Keys.hmacShaKeyFor(key);
    }

    private String resolverUrlPublicaDemo() {
        String configurada = demoPaymentPublicUrl == null ? "" : demoPaymentPublicUrl.trim();
        if (!configurada.isBlank()) {
            return configurada.replaceAll("/+$", "");
        }

        try {
            Enumeration<NetworkInterface> interfacesDisponibles = NetworkInterface.getNetworkInterfaces();
            if (interfacesDisponibles != null) {
                List<NetworkInterface> interfaces = Collections.list(interfacesDisponibles);
                interfaces.sort(Comparator.comparingInt(this::prioridadInterfaz));
                for (NetworkInterface interfaz : interfaces) {
                    if (!esInterfazDeRedDisponible(interfaz)) {
                        continue;
                    }
                    Enumeration<InetAddress> direcciones = interfaz.getInetAddresses();
                    while (direcciones.hasMoreElements()) {
                        InetAddress direccion = direcciones.nextElement();
                        if (direccion instanceof Inet4Address
                                && !direccion.isLoopbackAddress()
                                && !direccion.isLinkLocalAddress()) {
                            String url = "http://" + direccion.getHostAddress() + ":8081";
                            log.info("[TESORERIA] Dirección detectada para enlaces QR demo: {}", url);
                            return url;
                        }
                    }
                }
            }
        } catch (SocketException e) {
            log.warn("[TESORERIA] No se pudo detectar la dirección de red para el QR: {}", e.getMessage());
        }

        log.warn("[TESORERIA] No se detectó una IPv4 de red; el QR solo funcionará en esta PC con localhost.");
        return "http://localhost:8081";
    }

    private boolean esInterfazDeRedDisponible(NetworkInterface interfaz) {
        try {
            if (!interfaz.isUp() || interfaz.isLoopback() || interfaz.isVirtual()) {
                return false;
            }
        } catch (SocketException e) {
            log.debug("[TESORERIA] No se pudo revisar la interfaz {}: {}", interfaz.getName(), e.getMessage());
            return false;
        }

        String nombre = (interfaz.getName() + " " + interfaz.getDisplayName()).toLowerCase(Locale.ROOT);
        return !nombre.contains("virtual")
                && !nombre.contains("vmware")
                && !nombre.contains("vbox")
                && !nombre.contains("hyper-v")
                && !nombre.contains("docker")
                && !nombre.contains("vpn")
                && !nombre.contains("bluetooth");
    }

    private int prioridadInterfaz(NetworkInterface interfaz) {
        String nombre = (interfaz.getName() + " " + interfaz.getDisplayName()).toLowerCase(Locale.ROOT);
        if (nombre.contains("wi-fi") || nombre.contains("wifi")
                || nombre.contains("wlan") || nombre.contains("wireless")) {
            return 0;
        }
        if (nombre.contains("ethernet") || nombre.startsWith("eth") || nombre.startsWith("en")) {
            return 1;
        }
        return 2;
    }

    private boolean esEstudianteSinCargoPropio(HttpServletRequest request, CargoEntity cargo) {
        String rol = (String) request.getAttribute("jwt-rol");
        String idEstudiante = (String) request.getAttribute("jwt-id-estudiante");
        return "ESTUDIANTE".equals(rol) && !cargo.getIdEstudiante().equals(idEstudiante);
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

    private ResultadoNotificacionMatricula notificarPagoAMatricula(
            String idCargo, HttpServletRequest request, String authorizationOverride) {
        String url = matriculaUrl + "/api/v1/matriculas/confirmar-pago/" + idCargo;
        try {
            HttpHeaders headers = new HttpHeaders();
            String corrId = MDC.get("correlationId");
            if (corrId != null && !corrId.isBlank()) headers.set("X-Correlation-ID", corrId);
            String auth = authorizationOverride != null
                    ? authorizationOverride
                    : request != null ? request.getHeader("Authorization") : null;
            if (auth != null && !auth.isBlank()) headers.set("Authorization", auth);

            restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(headers), Void.class);
            log.info("🔗 [TESORERIA -> MATRICULA] Matrícula confirmada tras pago del cargo {}", idCargo);
            return new ResultadoNotificacionMatricula(true, HttpStatus.OK.value());
        } catch (HttpStatusCodeException e) {
            log.warn("⚠️ [TESORERIA] matricula-service respondió HTTP {} al confirmar el cargo {}: {}",
                    e.getStatusCode().value(), idCargo, e.getResponseBodyAsString());
            return new ResultadoNotificacionMatricula(false, e.getStatusCode().value());
        } catch (RestClientException e) {
            log.warn("⚠️ [TESORERIA] No se pudo notificar confirmación a matricula-service: {}", e.getMessage());
            return new ResultadoNotificacionMatricula(false, 0);
        }
    }

    private boolean puedeEliminarRegistros(HttpServletRequest request) {
        String rol = (String) request.getAttribute("jwt-rol");
        return "SECRETARIA".equals(rol) || "DIRECCION".equals(rol);
    }
}
