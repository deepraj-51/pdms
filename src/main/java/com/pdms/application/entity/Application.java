package com.pdms.application.entity;

import com.pdms.common.exception.ConflictException;
import com.pdms.drive.entity.Drive;
import com.pdms.student.entity.Student;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "applications")
public class Application {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "drive_id", updatable = false)
    private Drive drive;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;

    @Column(name = "applied_at", nullable = false)
    private Instant appliedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    protected Application() {}

    public static Application submit(Student student, Drive drive, Instant now) {
        Application application = new Application();
        application.student = student;
        application.drive = drive;
        application.status = ApplicationStatus.APPLIED;
        application.appliedAt = now;
        return application;
    }

    public void reactivate(Instant now) {
        if (status != ApplicationStatus.WITHDRAWN) {
            throw new ConflictException("Only withdrawn applications can be reactivated");
        }
        status = ApplicationStatus.APPLIED;
        appliedAt = now;
        withdrawnAt = null;
    }

    public void withdraw(Instant now) {
        if (status != ApplicationStatus.APPLIED) {
            throw new ConflictException("Only an applied student can withdraw");
        }
        status = ApplicationStatus.WITHDRAWN;
        withdrawnAt = now;
    }

    public Long getId() { return id; }
    public Student getStudent() { return student; }
    public Drive getDrive() { return drive; }
    public ApplicationStatus getStatus() { return status; }
    public Instant getAppliedAt() { return appliedAt; }
    public Instant getWithdrawnAt() { return withdrawnAt; }
}
