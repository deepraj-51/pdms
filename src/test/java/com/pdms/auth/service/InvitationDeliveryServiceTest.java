package com.pdms.auth.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InvitationDeliveryServiceTest {
    private final InvitationService invitations = mock(InvitationService.class);
    private final JavaMailSender sender = mock(JavaMailSender.class);

    private InvitationDeliveryService delivery(String page, String password) {
        return new InvitationDeliveryService(invitations, sender, "office@example.com",
                page, "smtp.example.invalid", "office", password);
    }

    @Test
    void missingCredentialsLeaveExistingInvitationAlone() {
        var service = delivery("", "");
        var error = assertThrows(ResponseStatusException.class, () -> service.sendInvitation(1L));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(invitations, sender);
    }

    @Test
    void rejectsInsecurePage() {
        assertThrows(IllegalArgumentException.class,
                () -> delivery("http://example.com/setup", UUID.randomUUID().toString()));
    }

    @Test
    void putsTokenInFragmentOfConfiguredPage() {
        String page = "https://example.com/setup";
        String token = new InvitationTokenGenerator().generate();
        when(invitations.createInvitation(1L)).thenReturn(
                new InvitationService.IssuedInvitation("student@example.com", token, Instant.now()));

        delivery(page, UUID.randomUUID().toString()).sendInvitation(1L);

        var sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(sent.capture());
        assertTrue(sent.getValue().getText().contains(page + "#token=" + token));
    }
}
