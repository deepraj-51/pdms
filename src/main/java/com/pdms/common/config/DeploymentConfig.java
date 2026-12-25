package com.pdms.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.net.URI;
import java.util.Arrays;
import java.util.List;

@Configuration(proxyBeanMethods=false)
public class DeploymentConfig {
    @Bean
    ValidationConfigurationCustomizer collegeCalendar() {
        // LocalDate validation (for example a joining date) follows the reporting calendar.
        return config -> config.clockProvider(() -> java.time.Clock.system(java.time.ZoneId.of("Asia/Kolkata")));
    }

    @Bean
    public UrlBasedCorsConfigurationSource apiCors(Environment env,@Value("${app.cors.origins}") String origins) {
        boolean production = env.matchesProfiles("prod");
        if (production) {
            if (env.matchesProfiles("local","test")) throw new IllegalStateException("Use prod by itself");
            for (String key : List.of("spring.datasource.url","spring.datasource.username","spring.datasource.password")) {
                if (env.getRequiredProperty(key).isBlank()) throw new IllegalStateException("Missing " + key);
            }
            if (env.getProperty("app.notifications.enabled",Boolean.class,true)) {
                for (String key : List.of("spring.mail.host","spring.mail.username","spring.mail.password","app.invitation.from")) {
                    if (env.getRequiredProperty(key).isBlank()) throw new IllegalStateException("Missing " + key);
                }
            }
        }
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(origins.split(",",-1)).map(String::strip)
                .map(origin -> validate(origin,production)).toList());
        cors.setAllowedMethods(List.of("GET","POST","PUT","DELETE","OPTIONS","HEAD"));
        cors.setAllowedHeaders(List.of("Authorization","Content-Type","Accept"));
        cors.setExposedHeaders(List.of("X-Request-ID","Content-Disposition","Location","Retry-After"));
        cors.setAllowCredentials(false);
        cors.setMaxAge(600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**",cors);
        return source;
    }

    static String validate(String origin, boolean production) {
        try {
            URI uri = URI.create(origin);
            if (uri.getHost()!=null && uri.getUserInfo()==null && uri.getPort()<=65535
                    && uri.getQuery()==null && uri.getFragment()==null && "".equals(uri.getPath())
                    && ("https".equals(uri.getScheme()) || (!production && "http".equals(uri.getScheme()))))
                return origin;
        } catch (IllegalArgumentException ignored) {
            // Do not echo malformed configuration.
        }
        throw new IllegalStateException("Configure explicit CORS origins without paths. Production requires HTTPS.");
    }
}
