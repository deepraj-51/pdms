package com.pdms.application.service;

import com.pdms.application.dto.ApplicationResponse;
import com.pdms.application.entity.Application;
import com.pdms.application.entity.ApplicationStatus;
import com.pdms.application.exception.ApplicationEligibilityException;
import com.pdms.application.repository.ApplicationRepository;
import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.drive.entity.Drive;
import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.repository.DriveRepository;
import com.pdms.eligibility.domain.EligibilityContext;
import com.pdms.eligibility.domain.EligibilityEngine;
import com.pdms.eligibility.service.EligibilityService;
import com.pdms.notification.repository.NotificationOutbox;
import com.pdms.student.entity.Student;
import com.pdms.student.repository.StudentRepository;
import com.pdms.user.entity.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;

@Service
@Transactional
public class ApplicationService {
    private final CurrentUserService currentUser;
    private final StudentRepository students;
    private final DriveRepository drives;
    private final ApplicationRepository applications;
    private final EligibilityService eligibility;
    private final AuditLogRepository audit;
    private final NotificationOutbox outbox;
    private final ObjectMapper mapper;

    public ApplicationService(CurrentUserService currentUser, StudentRepository students, DriveRepository drives,
                              ApplicationRepository applications, EligibilityService eligibility,
                              AuditLogRepository audit, NotificationOutbox outbox, ObjectMapper mapper) {
        this.currentUser = currentUser;
        this.students = students;
        this.drives = drives;
        this.applications = applications;
        this.eligibility = eligibility;
        this.audit = audit;
        this.outbox = outbox;
        this.mapper = mapper;
    }

    public record Submission(boolean created, ApplicationResponse application) {}

    public Submission apply(Long driveId) {
        // Lock order for both commands: student, drive, then the existing application (if any).
        Student student = lockStudent();
        Drive drive = lockDrive(driveId);
        var existing = applications.findForUpdateByStudent_IdAndDrive_Id(student.getId(), driveId);
        var context = eligibility.forApplication(student, driveId);
        var decision = EligibilityEngine.evaluate(context);
        if (!decision.eligible()) {
            throw new ApplicationEligibilityException(decision.reasons());
        }

        Application application;
        ApplicationResponse previous = null;
        if (existing.isPresent()) {
            application = existing.get();
            previous = ApplicationResponse.from(application);
            application.reactivate(context.now());
        } else {
            application = Application.submit(student, drive, context.now());
        }
        String action = existing.isPresent() ? "APPLICATION_REACTIVATED" : "APPLICATION_CREATED";
        return new Submission(existing.isEmpty(), record(application, previous, action, context));
    }

    public ApplicationResponse withdraw(Long id) {
        Student student = lockStudent();
        Long driveId = applications.findOwnedDriveId(id, student.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));
        Drive drive = lockDrive(driveId);
        var application = applications.findForUpdateByStudent_IdAndDrive_Id(student.getId(), driveId)
                .filter(a -> a.getId().equals(id))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));
        var previous = ApplicationResponse.from(application);
        if (application.getStatus() == ApplicationStatus.WITHDRAWN) {
            return previous;
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (drive.getStatus() != DriveStatus.OPEN || !now.isBefore(drive.getDeadline())) {
            throw new ConflictException("The withdrawal window is closed");
        }
        application.withdraw(now);
        return record(application, previous, "APPLICATION_WITHDRAWN", null);
    }

    private Student lockStudent() {
        var student = students.findForUpdateByUser_Id(currentUser.getCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found"));
        if (!student.getUser().isActive() || student.getUser().getRole() != Role.STUDENT) {
            throw new AccessDeniedException("An active student account is required");
        }
        return student;
    }

    private Drive lockDrive(Long id) {
        return drives.findForApplicationById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Drive not found"));
    }

    private ApplicationResponse record(Application application, ApplicationResponse previous, String action,
                                       EligibilityContext context) {
        applications.saveAndFlush(application);
        var updated = ApplicationResponse.from(application);
        var details = new LinkedHashMap<String, Object>();
        if (previous != null) {
            details.put("previous", previous);
        }
        details.put("updated", updated);
        if (context != null) {
            details.put("eligibility", context);
        }
        Long userId = application.getStudent().getUser().getId();
        long eventId = audit.insertApplicationChange(userId, application.getId(), action,
                mapper.writeValueAsString(details));
        outbox.enqueueApplication(eventId, userId, updated.driveId(), action, updated.companyName(), updated.jobRole());
        return updated;
    }
}
