
package com.pdms.user.repository;

import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    interface AccountState {
        Long getId();
        Boolean getActive();
        Role getRole();
        String getEmail();
    }

    @Query("select u.id as id, u.active as active, u.role as role, u.email as email from User u where lower(u.email)=lower(?1)")
    Optional<AccountState> accountState(String email);

    @Query("select u from User u where lower(u.email)=lower(?1)")
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update User u set u.passwordHash = :hash, u.passwordSetAt = :setAt
            where u.id = :id and u.active = true and u.passwordHash is null
            """)
    int setInitialPassword(@Param("id") Long id, @Param("hash") String hash,
                           @Param("setAt") OffsetDateTime setAt);
}
