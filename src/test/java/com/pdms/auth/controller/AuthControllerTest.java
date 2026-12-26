package com.pdms.auth.controller;

import com.pdms.auth.dto.LoginRequest;
import com.pdms.auth.dto.LoginResponse;
import com.pdms.auth.dto.SetupPasswordRequest;
import com.pdms.auth.repository.InvitationTokenRepository;
import com.pdms.auth.service.InvitationTokenGenerator;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.mail.host=smtp.example.invalid", "spring.mail.username=test",
        "app.invitation.from=placement@example.com", "app.invitation.setup-url="
})
@Transactional
class AuthControllerTest {
    @Autowired private org.springframework.jdbc.core.JdbcTemplate db;

    private static final String INVITE = "/api/v1/auth/invitations/{userId}";
    private static final String SETUP = "/api/v1/auth/setup-password";

    @Autowired private UserRepository users;
    @Autowired private InvitationTokenRepository tokens;
    @Autowired private PasswordEncoder encoder;
    @Autowired private ObjectMapper json;
    @Autowired private InvitationTokenGenerator generator;
    @MockitoBean private JavaMailSenderImpl mail;

    private MockMvc mvc;
    private User student;
    private final String password = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void isolateJwtSigningKey(DynamicPropertyRegistry properties) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        properties.add("app.jwt.secret", () -> Base64.getEncoder().encodeToString(key));
        String mailPassword = UUID.randomUUID().toString();
        properties.add("spring.mail.password", () -> mailPassword);
    }

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        student = users.save(User.createInvitedUser(UUID.randomUUID() + "@example.com", Role.STUDENT));
        com.pdms.ProfileFixture.student(db, student.getId());
    }

    private MockHttpServletRequestBuilder setupRequest(String token, String value) {
        return post(SETUP).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new SetupPasswordRequest(token, value)));
    }

    private String login(String email, String value) throws Exception {
        var response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new LoginRequest(email, value))))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        return json.readValue(response.getContentAsByteArray(), LoginResponse.class).accessToken();
    }

    @Test
    void adminInvitesStudentWhoSetsPasswordAndUsesLoginJwt() throws Exception {
        String adminPassword = UUID.randomUUID().toString();
        User admin = users.save(User.createBootstrapAdmin(
                UUID.randomUUID() + "@example.com", encoder.encode(adminPassword)));
        String adminJwt = login(admin.getEmail(), adminPassword);

        mvc.perform(post(INVITE, student.getId()).header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        String token = deliveredCodes(1).getFirst();
        mvc.perform(setupRequest(token, password))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        String studentJwt = login(student.getEmail(), password);
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(student.getEmail()))
                .andExpect(jsonPath("$.role").value("STUDENT"));

        mvc.perform(setupRequest(token, UUID.randomUUID().toString()))
                .andExpect(status().isBadRequest());
    }

    private java.util.List<String> deliveredCodes(int count) {
        var messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, times(count)).send(messages.capture());
        return messages.getAllValues().stream().map(message -> {
            assertArrayEquals(new String[]{student.getEmail()}, message.getTo());
            assertEquals("placement@example.com", message.getFrom());
            assertTrue(message.getText().contains("Expires at"));
            return message.getText().lines().findFirst().orElseThrow()
                    .substring("Your one-time password setup code: ".length());
        }).toList();
    }

    @Test
    void smtpFailureReturnsUnavailableAndRetryReplacesTheCode() throws Exception {
        doThrow(new MailSendException("simulated failure")).doNothing()
                .when(mail).send(any(SimpleMailMessage.class));
        mvc.perform(post(INVITE, student.getId()).with(user("admin").roles("TPO_ADMIN")))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post(INVITE, student.getId()).with(user("admin").roles("TPO_ADMIN")))
                .andExpect(status().isCreated());
        var codes = deliveredCodes(2);
        assertNotNull(tokens.findByTokenHash(generator.hash(codes.getFirst())).orElseThrow().getRevokedAt());
        mvc.perform(setupRequest(codes.getLast(), password)).andExpect(status().isNoContent());
    }

    @Test
    void anonymousRequestsCannotIssueInvitationsOrReadSetup() throws Exception {
        mvc.perform(post(INVITE, student.getId())).andExpect(status().isUnauthorized());
        mvc.perform(get(SETUP)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void onlyAdminCanInvite(Role role) throws Exception {
        mvc.perform(post(INVITE, student.getId()).with(user("caller").roles(role.name())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(mail);
    }

    @Test
    void missingAccountReturnsNotFound() throws Exception {
        mvc.perform(post(INVITE, -1L).with(user("admin").roles("TPO_ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsMalformedInputBeforeRedemption() throws Exception {
        mvc.perform(setupRequest("", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.token").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void unknownTokenGetsGenericError() throws Exception {
        mvc.perform(setupRequest(generator.generate(), password))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invitation is invalid or expired"));
    }

    @Test
    void resendInvalidatesOldLinkAndLeavesReplacementUnused() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(INVITE, student.getId()).with(user("admin").roles("TPO_ADMIN")))
                    .andExpect(status().isCreated());
        }

        var codes = deliveredCodes(2);
        String oldLink = codes.getFirst();
        String replacement = codes.getLast();
        mvc.perform(setupRequest(oldLink, password))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invitation is invalid or expired"));

        assertNotNull(tokens.findByTokenHash(generator.hash(oldLink)).orElseThrow().getRevokedAt());
        var current = tokens.findByTokenHash(generator.hash(replacement)).orElseThrow();
        assertNull(current.getRevokedAt());
        assertNull(current.getUsedAt());
    }
}
