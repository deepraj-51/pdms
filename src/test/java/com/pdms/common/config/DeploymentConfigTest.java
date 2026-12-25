package com.pdms.common.config;

import com.pdms.common.csv.CsvCells;
import org.junit.jupiter.api.Test;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class DeploymentConfigTest {
    @Test
    void productionRejectsPartialMailAndMixedProfiles() {
        var env = new org.springframework.mock.env.MockEnvironment();
        env.setActiveProfiles("prod");
        var config = new DeploymentConfig();
        String origin = "https://portal.example.org";
        assertThrows(IllegalStateException.class, () -> config.apiCors(env,origin));
        env.setProperty("spring.datasource.url","jdbc:postgresql://localhost/test");
        env.setProperty("spring.datasource.username","test");
        env.setProperty("spring.datasource.password",java.util.UUID.randomUUID().toString());
        assertThrows(IllegalStateException.class, () -> config.apiCors(env,origin));
        env.setProperty("app.notifications.enabled","false");
        assertNotNull(config.apiCors(env,origin));
        env.setActiveProfiles("local","prod");
        assertThrows(IllegalStateException.class, () -> config.apiCors(env,origin));
    }

    @Test
    void unavailableDatabaseHasSanitizedResponse() {
        var handler = new com.pdms.common.exception.GlobalExceptionHandler();
        var request = new org.springframework.mock.web.MockHttpServletRequest("GET","/api/v1/students");
        var result = handler.handle(new org.springframework.dao.DataAccessResourceFailureException("sensitive-marker"),request);
        assertEquals(503,result.getStatusCode().value());
        assertFalse(result.getBody().getDetail().contains("sensitive-marker"));
    }

    @Test
    void exactOriginsAndHttpsRequiredInProduction() {
        for (String origin : new String[]{"*","", "http://localhost:5173","https://example.org/path","https://u@example.org"})
            assertThrows(IllegalStateException.class, () -> DeploymentConfig.validate(origin,true));
        assertEquals("https://example.org",DeploymentConfig.validate("https://example.org",true));
    }

    @Test
    void spreadsheetPrefixesAreNeutralized() {
        for (String text : new String[]{"=1","\tvalue","\rvalue","\nvalue"," +1","\uFEFF-1","@x","＝1"})
            assertEquals("'"+text,CsvCells.safe(text));
        assertEquals("Alice",CsvCells.safe("Alice"));
        assertNull(CsvCells.safe(null));
    }

    @Test
    void secondWorkerRunsWhileFirstIsWaiting() throws Exception {
        var scheduler = new OperationsConfig().taskScheduler();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var second = new CountDownLatch(1);
        scheduler.initialize();
        try {
            scheduler.execute(() -> {
                started.countDown();
                try { release.await(10,TimeUnit.SECONDS); }
                catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            });
            assertTrue(started.await(5,TimeUnit.SECONDS));
            scheduler.execute(second::countDown);
            assertTrue(second.await(5,TimeUnit.SECONDS));
        } finally {
            release.countDown();
            scheduler.shutdown();
        }
    }
}
