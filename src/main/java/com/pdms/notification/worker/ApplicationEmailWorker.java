package com.pdms.notification.worker;

import com.pdms.notification.repository.NotificationOutbox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class ApplicationEmailWorker {
    private static final Logger log = LoggerFactory.getLogger(ApplicationEmailWorker.class);
    private static final int MAX_ATTEMPTS = 5;
    private final NotificationOutbox outbox;
    private final JavaMailSender mail;
    private final String from;

    public ApplicationEmailWorker(NotificationOutbox outbox, JavaMailSender mail,
                                  @Value("${app.invitation.from}") String from) {
        this.outbox = outbox;
        this.mail = mail;
        this.from = from;
    }

    public boolean processNext() {
        var claim = outbox.claim(MAX_ATTEMPTS);
        if (claim.isEmpty()) {
            return false;
        }
        var delivery = claim.get();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(delivery.email());
        message.setSubject(delivery.subject());
        message.setText(delivery.body());
        try {
            mail.send(message);
        } catch (RuntimeException ex) {
            // SMTP exceptions may expose recipients, credentials or message contents.
            log.warn("Application notification {} delivery failed on attempt {}", delivery.id(), delivery.attempt());
            outbox.failed(delivery, MAX_ATTEMPTS);
            return true;
        }
        outbox.sent(delivery);
        return true;
    }
}
