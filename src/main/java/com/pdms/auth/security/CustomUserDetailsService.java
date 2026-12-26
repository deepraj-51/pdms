
package com.pdms.auth.security;

import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email)
            throws UsernameNotFoundException {

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new UsernameNotFoundException("User not found")
                );

        if (user.getPasswordHash() == null) {
            throw new UsernameNotFoundException(
                    "User has not completed password setup"
            );
        }

        return new AccountPrincipal(user);
    }

    // Snapshot the version alongside the hash that the authentication provider verifies.
    public static final class AccountPrincipal extends org.springframework.security.core.userdetails.User {
        private final long version;

        AccountPrincipal(User user) {
            super(user.getEmail(), user.getPasswordHash(), user.isActive(), true, true, true,
                    org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_" + user.getRole()));
            version = user.getTokenVersion();
        }

        public long version() { return version; }
    }
}
