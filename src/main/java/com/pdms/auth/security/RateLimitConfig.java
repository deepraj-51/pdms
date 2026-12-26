package com.pdms.auth.security;

import com.pdms.common.web.ApiProblems;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.*;

import java.io.IOException;
import java.util.Map;

@Configuration(proxyBeanMethods=false)
public class RateLimitConfig implements WebMvcConfigurer {
    private final ApiProblems problems;
    private final int login;
    private final int setup;
    private final int invitations;

    public RateLimitConfig(ApiProblems problems, @Value("${app.limits.login}") int login,
                           @Value("${app.limits.setup}") int setup,
                           @Value("${app.limits.invitations}") int invitations) {
        if (Math.min(login,Math.min(setup,invitations))<1) throw new IllegalStateException("Limits must be positive");
        this.problems = problems;
        this.login = login;
        this.setup = setup;
        this.invitations = invitations;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new Attempts(5,false)).addPathPatterns("/api/v1/auth/forgot-password");
        registry.addInterceptor(new Attempts(5,false)).addPathPatterns("/api/v1/auth/reset-password");
        registry.addInterceptor(new Attempts(5,false)).addPathPatterns("/api/v1/auth/change-password");
        registry.addInterceptor(new Attempts(login,false)).addPathPatterns("/api/v1/auth/login");
        registry.addInterceptor(new Attempts(setup,false)).addPathPatterns("/api/v1/auth/setup-password");
        registry.addInterceptor(new Attempts(invitations,true)).addPathPatterns("/api/v1/auth/invitations/{userId}");
    }

    private final class Attempts implements HandlerInterceptor {
        private final MinuteLimiter limiter = new MinuteLimiter(10000,System::nanoTime);
        private final int limit;
        private final boolean invitation;

        Attempts(int limit,boolean invitation) {
            this.limit = limit;
            this.invitation = invitation;
        }

        @Override
        public boolean preHandle(HttpServletRequest req,HttpServletResponse res,Object handler) throws IOException {
            boolean change = "PUT".equals(req.getMethod());
            if (!change && !"POST".equals(req.getMethod())) return true;
            String key = change ? SecurityContextHolder.getContext().getAuthentication().getName() : req.getRemoteAddr();
            if (invitation) {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth.getAuthorities().stream().noneMatch(a -> "ROLE_TPO_ADMIN".equals(a.getAuthority()))) return true;
                var variables = (Map<?,?>)req.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
                try {
                    key = auth.getName() + ":" + Long.parseLong(variables.get("userId").toString().strip());
                } catch (NumberFormatException invalid) {
                    return true; // Let MVC report the invalid path parameter.
                }
            }
            long retry = limiter.retryAfter(key,limit);
            if (retry==0) return true;
            res.setHeader("Retry-After",Long.toString(retry));
            problems.write(req,res,HttpStatus.TOO_MANY_REQUESTS,"Too many attempts. Please retry later.");
            return false;
        }
    }
}
