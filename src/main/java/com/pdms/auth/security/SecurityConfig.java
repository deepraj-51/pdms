
package com.pdms.auth.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import com.pdms.common.web.ApiProblems;
import com.pdms.common.web.RequestTraceFilter;
import com.pdms.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

@Configuration
public class SecurityConfig {

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName("authorities");
        authoritiesConverter.setAuthorityPrefix("");

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter
        );

        return converter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, Environment environment,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            UrlBasedCorsConfigurationSource apiCors, UserRepository users, ApiProblems problems
    ) throws Exception {

        org.springframework.security.web.AuthenticationEntryPoint unauthorized = (req,res,ex) ->
                problems.write(req,res,HttpStatus.UNAUTHORIZED,"Authentication required or token invalid");
        org.springframework.security.web.access.AccessDeniedHandler forbidden = (req,res,ex) ->
                problems.write(req,res,HttpStatus.FORBIDDEN,"Access denied");
        http
                .cors(cors -> cors.configurationSource(apiCors))
                .addFilterBefore(new RequestTraceFilter(),CorsFilter.class)
                .addFilterBefore(new AccountStateFilter(users,problems),AuthorizationFilter.class)
                .headers(h -> h.frameOptions(f -> f.deny())
                        .referrerPolicy(p -> p.policy(ReferrerPolicy.NO_REFERRER)))
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .csrf(csrf -> csrf.disable())

                .formLogin(form -> form.disable())

                .httpBasic(basic -> basic.disable())

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(auth -> {
                    String[] docs = {"/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs",
                            "/v3/api-docs/**", "/v3/api-docs.yaml"};
                    if (environment.acceptsProfiles(Profiles.of("(local | test) & !prod"))) {
                        auth.requestMatchers(HttpMethod.GET, docs).permitAll();
                    } else {
                        auth.requestMatchers(docs).denyAll();
                    }
                    auth
                        .requestMatchers(HttpMethod.POST,"/api/v1/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET,"/actuator/health","/actuator/health/readiness",
                                "/actuator/health/liveness").permitAll()
                        .requestMatchers("/actuator/**").hasRole("TPO_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/setup-password",
                                "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password").permitAll()
                        .anyRequest().authenticated();
                })

                .oauth2ResourceServer(oauth2 ->
                        oauth2.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden).jwt(jwt ->
                                jwt.jwtAuthenticationConverter(
                                        jwtAuthenticationConverter
                                )
                        )
                );

        return http.build();
    }
}
