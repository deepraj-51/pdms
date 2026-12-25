package com.pdms.recruiter.entity;

import com.pdms.company.entity.Company;
import com.pdms.user.entity.User;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;

import java.time.Instant;

@Entity
@Table(name = "recruiter_profiles")
public class RecruiterProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(length = 120)
    private String designation;

    @Generated
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected RecruiterProfile() {}

    public static RecruiterProfile create(User user, Company company, String designation) {
        RecruiterProfile profile = new RecruiterProfile();
        profile.user = user;
        profile.update(company, designation);
        return profile;
    }

    public void update(Company company, String designation) {
        this.company = company;
        this.designation = designation == null || designation.isBlank() ? null : designation.strip();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public Company getCompany() { return company; }
    public String getDesignation() { return designation; }
    public Instant getCreatedAt() { return createdAt; }
}
