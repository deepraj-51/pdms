package com.pdms.auth.service;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import java.net.URI;
import java.util.concurrent.*;

@Service
public class RecoveryMail {
    private static final Logger log = LoggerFactory.getLogger(RecoveryMail.class);
    private final PasswordService passwords;
    private final JavaMailSender sender;
    private final String from;
    private final String url;
    private final boolean configured;
    // Queue only addresses. Generate the secret once a worker is ready to send.
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(100), Thread.ofPlatform().name("security-mail-", 1).factory());

    public RecoveryMail(PasswordService passwords, JavaMailSender sender,
                        @Value("${app.invitation.from}") String from, @Value("${app.recovery.url:}") String url,
                        @Value("${spring.mail.host}") String host, @Value("${spring.mail.username}") String username,
                        @Value("${spring.mail.password}") String password) {
        this.passwords = passwords;
        this.sender = sender;
        this.from = from;
        this.url = url;
        this.configured = !from.isBlank() && !host.isBlank() && !username.isBlank() && !password.isBlank();
        if (!url.isBlank()) {
            URI page = URI.create(url);
            if (!"https".equalsIgnoreCase(page.getScheme()) || page.getHost() == null ||
                    page.getUserInfo() != null || page.getQuery() != null || page.getFragment() != null) {
                throw new IllegalArgumentException("Password reset URL must be a plain HTTPS page URL");
            }
        }
    }

    public void request(String email) {
        enqueue(() -> passwords.issue(email).ifPresent(reset -> {
            String instruction = url.isBlank() ? "Password reset code: " + reset.token()
                    : "Reset your password: " + url + "#token=" + reset.token();
            send(reset.email(), "Reset your PDMS password", instruction + "\nExpires at " + reset.expiresAt()
                    + " (UTC). Only the latest code works. Never share it. Ignore this if you did not request it.");
        }));
    }

    @TransactionalEventListener
    public void notifyChanged(PasswordService.Changed event) {
        enqueue(() -> send(event.email(), "Your PDMS password changed",
                "Your password has changed and previous sessions have expired. "
                        + "If this was unexpected, contact your placement office immediately."));
    }

    private void enqueue(Runnable task) {
        if (!configured) {
            log.warn("Security email unavailable: SMTP is not configured");
            return;
        }
        try {
            workers.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException failure) {
                    // Mail exceptions can include credentials and message content.
                    log.error("Security email processing failed: {}", failure.getClass().getSimpleName());
                }
            });
        } catch (RejectedExecutionException full) {
            log.warn("Security email queue unavailable");
        }
    }

    private void send(String email, String subject, String body) {
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject(subject);
        message.setText(body);
        sender.send(message);
    }

    @PreDestroy
    void stop() {
        workers.shutdown();
    }
}
