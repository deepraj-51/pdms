package com.pdms;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import java.util.Arrays;

// Runs before the application context creates Hikari or Flyway, including in IDE test runs.
public final class TestDatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
        verify(context.getEnvironment());
    }

    static void verify(Environment env) {
        if (!Arrays.equals(env.getActiveProfiles(), new String[]{"test"})
                || !"jdbc:postgresql://localhost:5433/pdms_test".equals(env.getProperty("spring.datasource.url"))
                || !"pdms_test_user".equals(env.getProperty("spring.datasource.username"))
                || !env.getProperty("spring.datasource.password", "").equals(env.getRequiredProperty("TEST_DB_PASSWORD"))
                || env.getProperty("TEST_DB_PASSWORD","").isBlank()
                || env.containsProperty("spring.datasource.hikari.jdbc-url")
                || env.containsProperty("spring.datasource.hikari.username")
                || env.containsProperty("spring.datasource.hikari.data-source-jndi")
                || env.containsProperty("spring.datasource.hikari.data-source-class-name")
                || env.containsProperty("spring.datasource.jndi-name")
                || env.containsProperty("spring.flyway.url")
                || env.containsProperty("spring.flyway.user")
                || env.containsProperty("spring.flyway.password")
                || !env.getProperty("spring.flyway.enabled",Boolean.class,true)
                || env.getProperty("app.notifications.enabled",Boolean.class,true)
                || env.getProperty("app.offer-expiration.enabled",Boolean.class,true)) {
            throw new IllegalStateException("Unsafe test configuration. Use the isolated pdms_test database and test profile.");
        }
    }
}
