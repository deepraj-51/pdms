package com.pdms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class TestIsolationTest {
    @Autowired JdbcTemplate db;
    @Autowired Environment env;
    @Autowired ApplicationContext context;
    @Autowired jakarta.validation.ValidatorFactory validation;

    @Test
    void calendarUsesCollegeTimeEvenOnUtcHost() {
        assertEquals(java.time.ZoneId.of("Asia/Kolkata"),validation.getClockProvider().getClock().getZone());
    }

    @Test
    void migratedTestDatabaseAndNoBackgroundJobs() {
        TestDatabaseGuard.verify(env);
        assertEquals("pdms_test",db.queryForObject("SELECT current_database()",String.class));
        assertEquals("pdms_test_user",db.queryForObject("SELECT current_user",String.class));
        assertFalse(context.containsBean("bootstrapAdminInitializer"));
        assertFalse(context.containsBean("applicationEmailSchedule"));
        assertFalse(context.containsBean("offerExpirationSchedule"));
        assertTrue(db.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE success",Integer.class)>=5);
    }

    @Test
    void rejectsNonTestUrl() {
        var other = new MockEnvironment().withProperty("spring.datasource.url","jdbc:postgresql://localhost:5433/pdms");
        other.setActiveProfiles("test");
        assertThrows(IllegalStateException.class, () -> TestDatabaseGuard.verify(other));
    }
}
