package com.pdms.drive.entity;

import com.pdms.branch.entity.Branch;
import com.pdms.common.exception.ConflictException;
import com.pdms.company.entity.Company;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.BatchSize;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "drives")
public class Drive {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id")
    private Company company;

    @Column(name = "job_role", nullable = false, length = 180)
    private String jobRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "drive_type", nullable = false, length = 30)
    private DriveType driveType;

    @Column(name = "ctc_lpa", precision = 10, scale = 2)
    private BigDecimal ctcLpa;

    @Column(name = "batch_year", nullable = false)
    private Short batchYear;

    @Column(name = "min_cgpa", nullable = false, precision = 4, scale = 2)
    private BigDecimal minCgpa;

    @Column(name = "max_backlogs", nullable = false)
    private Integer maxBacklogs;

    @Column(name = "apply_2n_minus_1_rule", nullable = false)
    private boolean apply2nMinus1Rule;

    @Column(nullable = false)
    private Instant deadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DriveStatus status = DriveStatus.DRAFT;

    @Column(name = "created_by_user_id", updatable = false, nullable = false)
    private Long createdByUserId;

    @Column(name = "updated_by_user_id")
    private Long updatedByUserId;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Generated
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    @ManyToMany
    @BatchSize(size = 100)
    @JoinTable(name = "drive_branches", joinColumns = @JoinColumn(name = "drive_id"),
            inverseJoinColumns = @JoinColumn(name = "branch_id"))
    private Set<Branch> branches = new HashSet<>();

    protected Drive() {}

    public static Drive draft(Long creatorId) {
        Drive drive = new Drive();
        drive.createdByUserId = creatorId;
        return drive;
    }

    public void configure(Company company, String jobRole, DriveType driveType, BigDecimal ctcLpa,
                          Short batchYear, BigDecimal minCgpa, Integer maxBacklogs, boolean apply2nMinus1Rule,
                          Instant deadline, Set<Branch> branches) {
        if (status != DriveStatus.DRAFT) {
            throw new ConflictException("Only draft drives can be edited");
        }
        this.company = company;
        this.jobRole = jobRole;
        this.driveType = driveType;
        this.ctcLpa = ctcLpa;
        this.batchYear = batchYear;
        this.minCgpa = minCgpa;
        this.maxBacklogs = maxBacklogs;
        this.apply2nMinus1Rule = apply2nMinus1Rule;
        this.deadline = deadline;
        this.branches.clear();
        this.branches.addAll(branches);
    }

    public void transitionTo(DriveStatus next, Instant now) {
        if (!status.canTransitionTo(next)) {
            throw new ConflictException("Cannot change drive status from " + status + " to " + next);
        }
        if (next == DriveStatus.OPEN) {
            if (!deadline.isAfter(now) || branches.isEmpty()) {
                throw new ConflictException("Publishing requires a future deadline and at least one branch");
            }
            publishedAt = now;
        }
        status = next;
    }

    public Long getId() { return id; }
    public Company getCompany() { return company; }
    public String getJobRole() { return jobRole; }
    public DriveType getDriveType() { return driveType; }
    public BigDecimal getCtcLpa() { return ctcLpa; }
    public Short getBatchYear() { return batchYear; }
    public BigDecimal getMinCgpa() { return minCgpa; }
    public Integer getMaxBacklogs() { return maxBacklogs; }
    public boolean isApply2nMinus1Rule() { return apply2nMinus1Rule; }
    public Instant getDeadline() { return deadline; }
    public DriveStatus getStatus() { return status; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public Long getUpdatedByUserId() { return updatedByUserId; }
    public Instant getPublishedAt() { return publishedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Set<Branch> getBranches() { return Set.copyOf(branches); }
}
