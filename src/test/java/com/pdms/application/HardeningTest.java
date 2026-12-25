package com.pdms.application;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"app.limits.login=2","app.limits.setup=2","app.limits.invitations=2"})
@Transactional
class HardeningTest extends ApplicationFixture {
    static final String ME = "/api/v1/users/me";
    static final String ID = "X-Request-ID";
    @Autowired JwtEncoder encoder;

    @Test
    void validThenDisabledOrChangedRole() throws Exception {
        mvc.perform(get(ME).header(AUTH,studentToken)).andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options","nosniff"))
                .andExpect(header().string("Referrer-Policy","no-referrer"))
                .andExpect(header().string("X-Frame-Options","DENY"))
                .andExpect(header().exists("Cache-Control"));
        db.update("UPDATE users SET is_active=false WHERE id=?",account.getId());
        mvc.perform(get(ME).header(AUTH,studentToken)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.requestId").isNotEmpty());
        db.update("UPDATE users SET is_active=true,role='TPO_VOLUNTEER' WHERE id=?",account.getId());
        mvc.perform(get(ME).header(AUTH,studentToken)).andExpect(status().isForbidden());
    }

    @Test
    void deniedTokensGetCorrelatedErrors() throws Exception {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("pdms").subject(account.getEmail()).issuedAt(now.minusSeconds(90))
                .expiresAt(now.minusSeconds(2)).claim("authorities",List.of("ROLE_STUDENT")).build();
        var expired = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims));
        for (String jwt : List.of("Bearer invalid","Bearer "+expired.getTokenValue())) {
            var result = mvc.perform(get(ME).header(AUTH,jwt)).andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate","Bearer"))
                    .andExpect(jsonPath("$.timestamp").isNotEmpty()).andReturn().getResponse();
            String id = result.getHeader(ID);
            assertNotNull(id);
            assertTrue(result.getContentAsString().contains(id));
            assertFalse(result.getContentAsString().contains(jwt));
        }
    }

    @Test
    void corsAllowsOnlyConfiguredOrigin() throws Exception {
        for (String origin : List.of("http://localhost:5173","https://untrusted.invalid")) {
            var result = mvc.perform(options(ME).header("Origin",origin)
                    .header("Access-Control-Request-Method","GET")
                    .header("Access-Control-Request-Headers","Authorization"));
            if (origin.endsWith("5173")) result.andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin",origin));
            else result.andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        }
    }

    @Test
    void rateLimitsAreSeparateAndIgnoreSpoofedForwardedAddresses() throws Exception {
        for (String endpoint : List.of("login","setup-password")) {
            for (int i=0;i<3;i++) {
                var result = mvc.perform(post("/api/v1/auth/"+endpoint).contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For","192.0.2."+i).content("{}"));
                if (i<2) result.andExpect(status().isBadRequest());
                else result.andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"))
                        .andExpect(jsonPath("$.status").value(429));
            }
        }
        for (int i=0;i<3;i++) {
            var result = mvc.perform(post("/api/v1/auth/invitations/123").header(AUTH,adminToken));
            if (i==2) result.andExpect(status().isTooManyRequests());
            else result.andExpect(status().isServiceUnavailable());
        }
        mvc.perform(post("/api/v1/auth/invitations/124").header(AUTH,adminToken)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void malformedInputAndFrameworkProblemsStaySafe() throws Exception {
        var response = mvc.perform(post("/api/v1/students").header(AUTH,adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sensitive-marker\":"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/api/v1/students")).andReturn().getResponse();
        assertFalse(response.getContentAsString().contains("sensitive-marker"));
        assertTrue(response.getContentAsString().contains(response.getHeader(ID)));
        mvc.perform(post("/api/v1/students").header(AUTH,adminToken).contentType(MediaType.TEXT_PLAIN).content("hi"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(delete(ME).header(AUTH,studentToken)).andExpect(status().isMethodNotAllowed());
        mvc.perform(multipart("/api/v1/students/import").header(AUTH,adminToken)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/not-a-route").header(AUTH,adminToken)).andExpect(status().isNotFound());
    }

    @Test
    void probesAreMinimalAndMetricsAreRestricted() throws Exception {
        for (String url : List.of("/actuator/health","/actuator/health/liveness","/actuator/health/readiness"))
            mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.components").doesNotHaveJsonPath());
        mvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/info").header(AUTH,studentToken)).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/info").header(AUTH,adminToken)).andExpect(status().isOk());
        for (String name : List.of("pdms.notifications","pdms.offers.overdue"))
            mvc.perform(get("/actuator/metrics/"+name).header(AUTH,adminToken)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value(name));
        mvc.perform(get("/actuator/env").header(AUTH,adminToken)).andExpect(status().isNotFound());
    }
}
