package com.pdms.auth.security;

import com.pdms.common.web.ApiProblems;
import com.pdms.user.repository.UserRepository;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

final class AccountStateFilter extends OncePerRequestFilter {
    private final UserRepository users;
    private final ApiProblems problems;

    AccountStateFilter(UserRepository users, ApiProblems problems) {
        this.users = users;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
            UserRepository.AccountState state;
            try {
                state = users.accountState(token.getName()).orElse(null);
            } catch (DataAccessException | TransactionException ex) {
                problems.write(request,response,HttpStatus.SERVICE_UNAVAILABLE,"Account verification unavailable");
                return;
            }
            // Authentication factor authorities are not PDMS roles.
            var roles = token.getAuthorities().stream().map(a -> a.getAuthority())
                    .filter(name -> name.startsWith("ROLE_")).toList();
            if (state==null || !state.getActive() || !roles.equals(java.util.List.of("ROLE_"+state.getRole()))) {
                problems.write(request,response,HttpStatus.FORBIDDEN,"Account access denied");
                return;
            }
            if (!Long.valueOf(state.getTokenVersion()).equals(token.getToken().getClaim("tokenVersion"))) {
                problems.write(request,response,HttpStatus.UNAUTHORIZED,"Session expired. Please sign in again.");
                return;
            }
            request.setAttribute(UserRepository.AccountState.class.getName(),state);
        }
        chain.doFilter(request,response);
    }
}
