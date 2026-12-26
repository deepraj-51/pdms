package com.pdms.auth.controller;

import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.auth.dto.PasswordRequests;
import com.pdms.auth.service.InvitationService;
import com.pdms.auth.service.InvitationTokenGenerator;
import com.pdms.auth.service.PasswordService;
import com.pdms.common.exception.BadRequestException;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.mail.host=localhost", "spring.mail.username=stub", "spring.mail.password=stub",
        "app.invitation.from=sender@example.invalid", "app.recovery.url=", "app.limits.login=100"})
class AccountManagementTest {
    static final String AUTH = "/api/v1/auth/";
    static final String USERS = "/api/v1/users";
    static final String HEADER = "Authorization";
    final String key = UUID.randomUUID().toString();
    final String email = key + "@example.invalid";
    final String oldPassword = UUID.randomUUID().toString();
    final String next = UUID.randomUUID().toString();
    final BlockingQueue<SimpleMailMessage> messages = new LinkedBlockingQueue<>();
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper mapper;
    @Autowired PasswordEncoder encoder;
    @Autowired PasswordService passwords;
    @Autowired InvitationService invitations;
    @Autowired InvitationTokenGenerator generator;
    @MockitoBean JavaMailSender sender;
    @MockitoSpyBean AuditLogRepository audit;
    MockMvc mvc;
    long student;
    long admin;
    String hash;
    Long branch;

    @Test
    void profileFilterTracksLinkingAndVolunteersCannotBeCreated() throws Exception {
        String manager = login("admin"+email,oldPassword);
        mvc.perform(get(USERS).header(HEADER,manager).param("role","STUDENT")
                        .param("search",key).param("profileConfigured","false"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].profileConfigured").value(false));
        branch = com.pdms.ProfileFixture.student(db, student);
        mvc.perform(get(USERS).header(HEADER,manager).param("role","STUDENT")
                        .param("search",key).param("profileConfigured","false"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(body(post(USERS),Map.of("email","new"+email,"role","TPO_VOLUNTEER")).header(HEADER,manager))
                .andExpect(status().isBadRequest());
    }

    @BeforeEach
    void setup(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        hash = encoder.encode(oldPassword);
        student = account(email, "STUDENT");
        admin = account("admin" + email, "TPO_ADMIN");
        doAnswer(call -> messages.offer(call.getArgument(0))).when(sender).send(any(SimpleMailMessage.class));
    }

    long account(String address, String role) {
        return db.queryForObject("""
                insert into users(email,role,password_hash,password_set_at) values (?,?,?,now()) returning id
                """, Long.class, address, role, hash);
    }

    @AfterEach
    void cleanup() {
        com.pdms.ProfileFixture.remove(db, student, branch);
        for (long id : List.of(student, admin)) {
            db.update("delete from audit_logs where entity_type='USER' and entity_id=?", id);
            db.update("delete from invitation_tokens where user_id=?", id);
            db.update("delete from password_reset_tokens where user_id=?", id);
            db.update("delete from users where id=?", id);
        }
    }

    MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Object value) {
        return request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(value))
                .with(req -> { req.setRemoteAddr(key); return req; });
    }

    MockHttpServletRequestBuilder credentials(String address, String password) {
        return body(post(AUTH+"login"), Map.of("email",address,"password",password));
    }

    String login(String address, String password) throws Exception {
        var response = mvc.perform(credentials(address,password)).andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asString();
    }

    String forgot(String address) throws Exception {
        return mvc.perform(body(post(AUTH+"forgot-password"), Map.of("email",address)))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
    }

    MockHttpServletRequestBuilder reset(String token) {
        return body(post(AUTH+"reset-password"), new PasswordRequests.Reset(token,next));
    }

    MockHttpServletRequestBuilder change(String jwt, String current, String replacement) {
        return body(put(AUTH+"change-password").header(HEADER,jwt),new PasswordRequests.Change(current,replacement));
    }

    MockHttpServletRequestBuilder update(String jwt, long id, boolean active) {
        return body(put(USERS+"/"+id+"/status").header(HEADER,jwt),Map.of("active",active));
    }

    SimpleMailMessage received() throws Exception {
        var message = messages.poll(10,TimeUnit.SECONDS);
        assertNotNull(message);
        assertArrayEquals(new String[]{email},message.getTo());
        return message;
    }

    @Test
    void recoverWithEmailAndRejectOldCredentialsAndReplay() throws Exception {
        String jwt = login(email,oldPassword);
        assertEquals(forgot("missing"+email),forgot(email));
        var text = received().getText();
        String token = text.lines().findFirst().orElseThrow().split(": ")[1];
        assertArrayEquals(generator.hash(token),db.queryForObject(
                "select token_hash from password_reset_tokens where user_id=?",byte[].class,student));
        mvc.perform(reset(token)).andExpect(status().isNoContent());
        assertFalse(received().getText().contains(token));
        mvc.perform(reset(token)).andExpect(status().isBadRequest());
        mvc.perform(credentials(email,oldPassword)).andExpect(status().isUnauthorized());
        assertExpired(jwt);
        assertValid(login(email,next));
        assertEquals(List.of("PASSWORD_RESET_REQUESTED","PASSWORD_RESET_COMPLETED"), actions());
    }

    List<String> actions() {
        return db.queryForList("select action from audit_logs where entity_type='USER' and entity_id=? order by id",
                String.class,student);
    }

    void assertExpired(String jwt) throws Exception {
        mvc.perform(get(USERS+"/me").header(HEADER,jwt)).andExpect(status().isUnauthorized());
    }

    void assertValid(String jwt) throws Exception {
        mvc.perform(get(USERS+"/me").header(HEADER,jwt)).andExpect(status().isOk());
    }

    @Test
    void changeRequiresCurrentPasswordAndRevokesExistingReset() throws Exception {
        var jwt = login(email,oldPassword);
        var issued = passwords.issue(email).orElseThrow();
        mvc.perform(change(jwt,next,oldPassword)).andExpect(status().isUnauthorized());
        mvc.perform(change(jwt,oldPassword,oldPassword)).andExpect(status().isBadRequest());
        mvc.perform(change(jwt,oldPassword,"short")).andExpect(status().isBadRequest());
        mvc.perform(change(jwt,oldPassword,next)).andExpect(status().isNoContent());
        assertFalse(received().getText().contains(next));
        mvc.perform(reset(issued.token())).andExpect(status().isBadRequest());
        assertExpired(jwt);
        assertValid(login(email,next));
        assertEquals(List.of("PASSWORD_RESET_REQUESTED","PASSWORD_CHANGED"), actions());
    }

    @Test
    void statusChangesRevokeSessionsEvenAfterReactivation() throws Exception {
        var manager = login("admin"+email,oldPassword);
        var jwt = login(email,oldPassword);
        var issued = passwords.issue(email).orElseThrow();
        for (boolean active : List.of(false,false)) {
            mvc.perform(update(manager,student,active)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(false));
        }
        mvc.perform(credentials(email,oldPassword)).andExpect(status().isUnauthorized());
        mvc.perform(get(USERS+"/me").header(HEADER,jwt)).andExpect(status().isForbidden());
        assertTrue(passwords.issue(email).isEmpty());
        mvc.perform(update(manager,student,true)).andExpect(status().isOk());
        assertExpired(jwt);
        mvc.perform(reset(issued.token())).andExpect(status().isBadRequest());
        assertValid(login(email,oldPassword));
        assertEquals(List.of("PASSWORD_RESET_REQUESTED","ACCOUNT_DEACTIVATED","ACCOUNT_ACTIVATED"), actions());
    }

    @Test
    void pendingAccountCannotRecoverAndItsInvitationIsRevoked() throws Exception {
        db.update("update users set password_hash=null,password_set_at=null where id=?",student);
        branch = com.pdms.ProfileFixture.student(db, student);
        var invitation = invitations.createInvitation(student);
        assertTrue(passwords.issue(email).isEmpty());
        mvc.perform(reset(invitation.token())).andExpect(status().isBadRequest());
        String manager = login("admin"+email,oldPassword);
        mvc.perform(update(manager,student,false)).andExpect(status().isOk());
        mvc.perform(update(manager,student,true)).andExpect(status().isOk());
        mvc.perform(body(post(AUTH+"setup-password"),Map.of("token",invitation.token(),"password",next)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminFiltersAndAccessBoundaries() throws Exception {
        String manager = login("admin"+email,oldPassword);
        String jwt = login(email,oldPassword);
        mvc.perform(get(USERS).header(HEADER,manager).param("role","STUDENT").param("active","true")
                        .param("passwordConfigured","true").param("search",key).param("size","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].email").value(email))
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.content[0].tokenVersion").doesNotExist());
        mvc.perform(get(USERS).header(HEADER,manager).param("sortBy","passwordHash")).andExpect(status().isBadRequest());
        mvc.perform(update(manager,admin,false)).andExpect(status().isConflict());
        mvc.perform(update(manager,0,false)).andExpect(status().isNotFound());
        mvc.perform(update(jwt,admin,false)).andExpect(status().isForbidden());
        mvc.perform(get(USERS).header(HEADER,jwt)).andExpect(status().isForbidden());
        mvc.perform(get(USERS)).andExpect(status().isUnauthorized());
        mvc.perform(put(AUTH+"change-password")).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyNewestWorksAndIssuanceQuotaDoesNotRevokeIt() throws Exception {
        var first = passwords.issue(email).orElseThrow();
        passwords.issue(email).orElseThrow();
        var third = passwords.issue(email).orElseThrow();
        assertTrue(passwords.issue(email).isEmpty());
        mvc.perform(reset(first.token())).andExpect(status().isBadRequest());
        mvc.perform(reset(third.token())).andExpect(status().isNoContent());
        received();
    }

    @Test
    void expiredResetCannotBeRedeemed() throws Exception {
        var issued = passwords.issue(email).orElseThrow();
        db.update("""
                update password_reset_tokens set created_at=now()-interval '2 hours',
                expires_at=now()-interval '1 hour' where user_id=?
                """,student);
        mvc.perform(reset(issued.token())).andExpect(status().isBadRequest());
        assertValid(login(email,oldPassword));
    }

    @Test
    void concurrentRedemptionHasOneWinner() throws Exception {
        var issued = passwords.issue(email).orElseThrow();
        var start = new CyclicBarrier(2);
        Callable<Boolean> attempt = () -> {
            start.await(10,TimeUnit.SECONDS);
            try {
                passwords.reset(new PasswordRequests.Reset(issued.token(),next));
                return true;
            } catch (BadRequestException invalid) {
                return false;
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var one = pool.submit(attempt);
            var two = pool.submit(attempt);
            assertNotEquals(one.get(20,TimeUnit.SECONDS),two.get(20,TimeUnit.SECONDS));
        }
        received();
        assertEquals(List.of("PASSWORD_RESET_REQUESTED","PASSWORD_RESET_COMPLETED"), actions());
    }

    @Test
    void auditFailureRollsBackTokenAndPassword() throws Exception {
        var issued = passwords.issue(email).orElseThrow();
        doThrow(new DataAccessResourceFailureException("Audit unavailable"))
                .when(audit).accountEvent(student,student,"PASSWORD_RESET_COMPLETED");
        assertThrows(DataAccessResourceFailureException.class,
                () -> passwords.reset(new PasswordRequests.Reset(issued.token(),next)));
        assertTrue(db.queryForObject("select used_at is null from password_reset_tokens where user_id=?",
                Boolean.class,student));
        assertValid(login(email,oldPassword));
        assertTrue(messages.isEmpty());
    }

    @Test
    void losingLastConfiguredAdminIsBlockedEvenForAnotherAdminIdentity() throws Exception {
        db.update("update users set role='TPO_ADMIN', password_hash=null, password_set_at=null where id=?",student);
        mvc.perform(body(put(USERS+"/"+admin+"/status")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user(email).roles("TPO_ADMIN")),Map.of("active",false)))
                .andExpect(status().isConflict());
        assertValid(login("admin"+email,oldPassword));
    }

    @Test
    void smtpFailureDoesNotExposeAccountOrModifyPassword() throws Exception {
        CountDownLatch attempted = new CountDownLatch(1);
        doAnswer(call -> {
            attempted.countDown();
            throw new MailSendException("delivery failed");
        }).when(sender).send(any(SimpleMailMessage.class));
        assertEquals(forgot("absent"+email),forgot(email));
        assertTrue(attempted.await(10,TimeUnit.SECONDS));
        assertValid(login(email,oldPassword));
    }

    @Test
    void rateLimitsAreIndependentAndChangeUsesAccount() throws Exception {
        String jwt = login(email,oldPassword);
        for (String endpoint : List.of("forgot-password","reset-password","change-password")) {
            for (int i=0; i<6; i++) {
                var request = endpoint.equals("change-password") ? put(AUTH+endpoint).header(HEADER,jwt) : post(AUTH+endpoint);
                var result = mvc.perform(body(request,Map.of()));
                if (i<5) result.andExpect(status().isBadRequest());
                else result.andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
            }
        }
    }
}
