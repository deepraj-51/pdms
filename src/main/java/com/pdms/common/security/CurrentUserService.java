
package com.pdms.common.security;

import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.user.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    private final UserRepository userRepository;

    public CurrentUserService(UserRepository userRepository){
        this.userRepository = userRepository;
    }

    public String getCurrentUserEmail() {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            throw new IllegalStateException(
                    "No authenticated user found"
            );
        }

        return authentication.getName();
    }

    public Long getCurrentUserId() {

        String email = getCurrentUserEmail();
        var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attributes != null && attributes.getAttribute(UserRepository.AccountState.class.getName(),
                org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST)
                instanceof UserRepository.AccountState state && state.getEmail().equalsIgnoreCase(email)) {
            return state.getId();
        }

        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found")
                )
                .getId();
    }
}
