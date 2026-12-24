package com.pdms.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;

@Service
public class InvitationDeliveryService {

    private final InvitationService invitations;
    private final JavaMailSender mail;
    private final String from;
    private final String setupUrl;
    private final boolean configured;

    public InvitationDeliveryService(InvitationService invitations, JavaMailSender mail,
            @Value("${app.invitation.from}") String from,
            @Value("${app.invitation.setup-url}") String setupUrl,
            @Value("${spring.mail.host}") String host,
            @Value("${spring.mail.username}") String username,
            @Value("${spring.mail.password}") String password) {
        this.invitations = invitations;
        this.mail = mail;
        this.from = from;
        this.setupUrl = setupUrl;
        this.configured = !host.isBlank() && !username.isBlank() && !password.isBlank() && !from.isBlank();
        if (!setupUrl.isBlank()) {
            URI page = URI.create(setupUrl);
            if (!"https".equalsIgnoreCase(page.getScheme()) || page.getHost() == null
                    || page.getUserInfo() != null || page.getFragment() != null || page.getQuery() != null) {
                throw new IllegalArgumentException("Invitation setup URL must be a plain HTTPS page URL");
            }
        }
    }

    // Keep SMTP outside the issuance transaction so network delays never hold the account lock.
    public void sendInvitation(Long userId) {
        if (!configured) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Invitation mail is not configured");
        }
        var invitation = invitations.createInvitation(userId);
        String instructions = setupUrl.isBlank()
                ? "Your one-time password setup code: " + invitation.token()
                : "Set your password: " + setupUrl + "#token=" + invitation.token();

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(invitation.email());
        message.setSubject("Set up your PDMS account");
        message.setText(instructions + "\n\nExpires at " + invitation.expiresAt()
                + " (UTC). Only the latest invitation works. Do not share it."
                + "\nIf you were not expecting this invitation, please ignore this email.");
        try {
            mail.send(message);
        } catch (MailException ex) {
            // SMTP errors can contain addresses, credentials or message content.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Invitation delivery could not be confirmed. Request a fresh invitation.");
        }
    }
}
