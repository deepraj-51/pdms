
package com.pdms.student.entity;

import com.pdms.branch.entity.Branch;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "students")
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Student's login account
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            unique = true
    )
    private User user;

    @Column(name = "roll_no", nullable = false, length = 40)
    private String rollNo;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    // Academic branch
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @Column(name = "batch_year", nullable = false)
    private Short batchYear;

    @Column(name = "cgpa", nullable = false, precision = 4, scale = 2)
    private BigDecimal cgpa;

    @Column(name = "backlogs", nullable = false)
    private Integer backlogs = 0;

    @Column(name = "is_verified", nullable = false)
    private boolean verified = false;

    // TPO user who verified this student
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by_user_id")
    private User verifiedBy;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(
            name = "created_at",
            insertable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(
            name = "updated_at",
            insertable = false,
            updatable = false
    )
    private Instant updatedAt;

    protected Student() {
        // Required by JPA
    }

    public static Student createUnverified(
            User user,
            String rollNo,
            String fullName,
            Branch branch,
            Short batchYear,
            BigDecimal cgpa,
            Integer backlogs
    ) {
        Student student = new Student();
        student.user = Objects.requireNonNull(user, "user");
        student.rollNo = Objects.requireNonNull(rollNo, "rollNo").trim();
        student.fullName = Objects.requireNonNull(fullName, "fullName").trim();
        student.branch = Objects.requireNonNull(branch, "branch");
        student.batchYear = Objects.requireNonNull(batchYear, "batchYear");
        student.cgpa = Objects.requireNonNull(cgpa, "cgpa");
        student.backlogs = Objects.requireNonNull(backlogs, "backlogs");
        return student;
    }

    /** Returns false for repeat verification, preserving the original verifier and time. */
    public boolean verify(User verifier, Instant verifiedAt) {
        Objects.requireNonNull(verifier, "verifier");
        Objects.requireNonNull(verifiedAt, "verifiedAt");
        if (verifier.getRole() != Role.TPO_ADMIN) {
            throw new IllegalArgumentException("Only a TPO administrator can verify a student");
        }
        if (verified) {
            return false;
        }

        this.verified = true;
        this.verifiedBy = verifier;
        this.verifiedAt = verifiedAt;
        return true;
    }

    /** Returns true only when academic data changed and verification was reset. */
    public boolean updateAcademics(Branch branch, Short batchYear, BigDecimal cgpa, Integer backlogs) {
        Objects.requireNonNull(branch, "branch");
        Objects.requireNonNull(batchYear, "batchYear");
        Objects.requireNonNull(cgpa, "cgpa");
        Objects.requireNonNull(backlogs, "backlogs");

        boolean sameBranch = this.branch == branch
                || (branch.getId() != null && branch.getId().equals(this.branch.getId()));
        if (sameBranch && this.batchYear.equals(batchYear)
                && this.cgpa.compareTo(cgpa) == 0 && this.backlogs.equals(backlogs)) {
            return false;
        }

        this.branch = branch;
        this.batchYear = batchYear;
        this.cgpa = cgpa;
        this.backlogs = backlogs;
        this.verified = false;
        this.verifiedBy = null;
        this.verifiedAt = null;
        return true;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getRollNo() {
        return rollNo;
    }

    public String getFullName() {
        return fullName;
    }

    public Branch getBranch() {
        return branch;
    }

    public Short getBatchYear() {
        return batchYear;
    }

    public BigDecimal getCgpa() {
        return cgpa;
    }

    public Integer getBacklogs() {
        return backlogs;
    }

    public boolean isVerified() {
        return verified;
    }

    public User getVerifiedBy() {
        return verifiedBy;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
