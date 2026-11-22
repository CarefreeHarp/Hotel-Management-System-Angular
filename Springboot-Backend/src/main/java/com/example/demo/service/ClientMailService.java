package com.example.demo.service;

import com.example.demo.entities.OutgoingMail;
import com.example.demo.repository.OutgoingMailRepository;
import java.time.Instant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Encola en la transacción de negocio y envía después, con reintentos limitados. */
@Service
public class ClientMailService {
    private static final Logger LOG = LoggerFactory.getLogger(ClientMailService.class);
    private final OutgoingMailRepository queue;
    private final ObjectProvider<JavaMailSender> sender;
    private final TransactionTemplate transactions;
    private final boolean enabled;
    private final String from;

    public ClientMailService(OutgoingMailRepository queue, ObjectProvider<JavaMailSender> sender,
            PlatformTransactionManager manager, @Value("${app.mail.enabled:false}") boolean enabled,
            @Value("${app.mail.from:}") String from) {
        this.queue = queue;
        this.sender = sender;
        this.transactions = new TransactionTemplate(manager);
        this.enabled = enabled;
        this.from = from;
    }

    public boolean enabled() {
        return enabled && !from.isBlank() && sender.getIfAvailable() != null;
    }

    public void enqueue(String recipient, String subject, String body, byte[] pdf, String filename, Instant expiresAt) {
        OutgoingMail mail = new OutgoingMail();
        mail.setRecipient(recipient);
        mail.setSubject(subject);
        mail.setBody(body);
        mail.setAttachment(pdf);
        mail.setAttachmentName(filename);
        mail.setExpiresAt(expiresAt);
        queue.save(mail);
    }

    @Scheduled(fixedDelay = 15000)
    public void deliverPending() {
        if (!enabled()) return;
        for (OutgoingMail candidate : queue.findTop10BySentAtIsNullAndAttemptsLessThanAndNextAttemptAtBeforeOrderByIdAsc(5, Instant.now())) {
            transactions.executeWithoutResult(status -> queue
                .lockById(candidate.getId())
                .ifPresent(mail -> {
                if (mail.getSentAt() != null || mail.getAttempts() >= 5) return;
                if (mail.getExpiresAt() != null && !Instant
                    .now()
                    .isBefore(mail.getExpiresAt())) {
                    // No se envían enlaces que ya hayan caducado mientras SMTP estaba desactivado.
                    queue.delete(mail);
                    return;
                }
                try {
                    JavaMailSender transport = sender.getObject();
                    var message = transport.createMimeMessage();
                    MimeMessageHelper helper = new MimeMessageHelper(message, mail.getAttachment() != null, "UTF-8");
                    helper.setFrom(from);
                    helper.setTo(mail.getRecipient());
                    helper.setSubject(mail.getSubject());
                    helper.setText(mail.getBody(), false);
                    if (mail.getAttachment() != null) {
                        helper.addAttachment(mail.getAttachmentName(), new ByteArrayResource(mail.getAttachment()), "application/pdf");
                    }
                    transport.send(message);
                    mail.setSentAt(Instant.now());
                    // Tras el envío se retiran enlaces y adjuntos sensibles de la cola.
                    mail.setBody("");
                    mail.setAttachment(null);
                } catch (Exception exception) {
                    mail.setAttempts(mail.getAttempts() + 1);
                    mail.setNextAttemptAt(Instant
                        .now()
                        .plusSeconds(60L * mail.getAttempts()));
                    // No se registran destinatarios, enlaces, credenciales SMTP ni contenido del mensaje.
                    LOG.warn("Mail {} failed on attempt {} ({})", mail.getId(), mail.getAttempts(), exception
                        .getClass()
                        .getSimpleName());
                }
            }));
        }
    }
}
