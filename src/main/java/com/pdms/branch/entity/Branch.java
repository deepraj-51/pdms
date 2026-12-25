
package com.pdms.branch.entity;

import jakarta.persistence.*;
import com.pdms.common.exception.ConflictException;
import java.time.Instant;

@Entity
@Table(name = "branches")
public class Branch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, unique = true, length = 20, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    public static Branch create(String code, String name) {
        Branch branch = new Branch();
        branch.code = code;
        branch.name = name;
        return branch;
    }

    public void rename(String name) { this.name = name; }
    public void changeStatus(boolean active) { this.active = active; }
    public boolean isActive() { return active; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void requireActive() {
        if (!active) {
            throw new ConflictException("Branch " + code + " is inactive");
        }
    }

    protected Branch() {
        // Required by JPA
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
