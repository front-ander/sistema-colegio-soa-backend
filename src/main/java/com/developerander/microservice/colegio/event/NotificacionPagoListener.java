package com.developerander.microservice.colegio.event;

import com.developerander.microservice.colegio.client.EstudianteClient;
import com.developerander.microservice.colegio.dto.ApoderadoResponse;
import com.developerander.microservice.colegio.dto.EstudianteResponse;
import com.developerander.microservice.colegio.exception.RecursoNoEncontradoException;
import com.developerander.microservice.colegio.exception.ReglaNegocioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class NotificacionPagoListener {

    private static final Logger log = LoggerFactory.getLogger(NotificacionPagoListener.class);

    private final EstudianteClient estudianteClient;
    private final JavaMailSender mailSender;
    private final boolean emailEnabled;
    private final String senderAddress;

    public NotificacionPagoListener(
            EstudianteClient estudianteClient,
            JavaMailSender mailSender,
            @Value("${app.notification.email.enabled:false}") boolean emailEnabled,
            @Value("${app.notification.email.from:}") String senderAddress) {
        this.estudianteClient = estudianteClient;
        this.mailSender = mailSender;
        this.emailEnabled = emailEnabled;
        this.senderAddress = senderAddress;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void notificarPagoConfirmado(PagoConfirmadoEvent event) {
        if (!emailEnabled) {
            log.info("[EMAIL] Notificación no enviada: APP_NOTIFICATION_EMAIL_ENABLED está desactivado.");
            return;
        }
        if (senderAddress.isBlank()) {
            log.error("[EMAIL] Notificación no enviada: falta configurar APP_NOTIFICATION_EMAIL_FROM.");
            return;
        }

        try {
            EstudianteResponse estudiante = estudianteClient.validarExistencia(event.idEstudiante());
            ApoderadoResponse apoderado = estudiante.getApoderado();
            if (apoderado == null || apoderado.getCorreo() == null || apoderado.getCorreo().isBlank()) {
                log.warn("[EMAIL] No se envió confirmación: el estudiante {} no tiene correo de apoderado.",
                        event.idEstudiante());
                return;
            }

            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(senderAddress);
            mensaje.setTo(apoderado.getCorreo());
            mensaje.setSubject("Pago confirmado - I.E.P. Señor de los Milagros");
            mensaje.setText("Hola " + apoderado.getNombres() + " " + apoderado.getApellidos() + ",\n\n"
                    + "Confirmamos el pago del cargo " + event.idCargo() + " para el estudiante "
                    + estudiante.getNombres() + " " + estudiante.getApellidos() + ".\n"
                    + "La matrícula asociada quedó registrada.\n\n"
                    + "Este correo fue generado por el entorno de demostración del colegio.");
            mailSender.send(mensaje);
            log.info("[EMAIL] Confirmación de pago enviada al apoderado del estudiante {}.",
                    event.idEstudiante());
        } catch (RecursoNoEncontradoException | ReglaNegocioException e) {
            log.error("[EMAIL] No se pudo obtener el contacto del apoderado del estudiante {}: {}",
                    event.idEstudiante(), e.getMessage());
        } catch (MailException e) {
            log.error("[EMAIL] Falló el envío de confirmación para el cargo {}: {}",
                    event.idCargo(), e.getMessage());
        }
    }
}
