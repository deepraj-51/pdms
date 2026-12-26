
package com.pdms.user.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String email;

    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Role role;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(nullable = false, name = "token_version")
    private long tokenVersion;

    public long getTokenVersion() { return tokenVersion; }

    public void replacePassword(String encoded) {
        passwordHash = encoded;
        passwordSetAt = OffsetDateTime.now(java.time.ZoneOffset.UTC);
        tokenVersion++;
    }

    public void changeStatus(boolean enabled) {
        if (active != enabled) {
            active = enabled;
            tokenVersion++;
        }
    }

    @Column(name = "password_set_at")
    private OffsetDateTime passwordSetAt;

    @Column(
            name = "created_at",
            insertable = false,
            updatable = false
    )
    private OffsetDateTime createdAt;

    @Column(
            name = "updated_at",
            insertable = false,
            updatable = false
    )
    private OffsetDateTime updatedAt;

    // Derived on read so linking a profile never requires updating a second flag.
    @org.hibernate.annotations.Formula("""
            case role
                when 'STUDENT' then exists (select 1 from students s where s.user_id = {alias}.id)
                when 'COMPANY_RECRUITER' then exists (select 1 from recruiter_profiles r where r.user_id = {alias}.id)
                else role = 'TPO_ADMIN'
            end
            """)
    private boolean profileConfigured;

    public boolean isProfileConfigured() {
        return profileConfigured;
    }

    protected User() {
        // Required by JPA
    }

    // Getters

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public OffsetDateTime getPasswordSetAt() {
        return passwordSetAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public static User createInvitedUser(String email, Role role) {

        User user = new User();

        user.email = email.trim().toLowerCase(java.util.Locale.ROOT);
        user.role = role;
        user.profileConfigured = role == Role.TPO_ADMIN;
        user.active = true;

        return user;
    }

    public static User createBootstrapAdmin(
            String email,
            String encodedPassword
    ) {
        User user = new User();

        user.email = email.trim().toLowerCase(
                java.util.Locale.ROOT
        );

        user.passwordHash = encodedPassword;
        user.role = Role.TPO_ADMIN;
        user.profileConfigured = true;
        user.active = true;
        user.passwordSetAt = OffsetDateTime.now(
                java.time.ZoneOffset.UTC
        );

        return user;
    }
}
