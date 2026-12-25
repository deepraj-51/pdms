package com.pdms.audit.service;

import com.pdms.audit.dto.AcademicSnapshot;
import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.common.security.CurrentUserService;
import com.pdms.student.entity.Student;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Service
public class AcademicAuditService {
    private final AuditLogRepository auditLogs;
    private final CurrentUserService currentUser;
    private final ObjectMapper mapper;

    public AcademicAuditService(AuditLogRepository auditLogs, CurrentUserService currentUser,
                                ObjectMapper mapper) {
        this.auditLogs = auditLogs;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordUpdate(AcademicSnapshot previous, Student student) {
        requireSameStudent(previous, student);
        AcademicSnapshot updated = AcademicSnapshot.capture(student);
        if (previous.equals(updated)) {
            return;
        }

        String details = mapper.writeValueAsString(Map.of("previous", previous, "updated", updated));
        auditLogs.insertAcademicChange(currentUser.getCurrentUserId(), student.getId(), details);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordVerification(AcademicSnapshot previous, Student student) {
        requireSameStudent(previous, student);
        if (previous.verified() || !student.isVerified()) {
            return;
        }

        Long verifierId = student.getVerifiedBy().getId();
        String details = mapper.writeValueAsString(Map.of(
                "verifiedByUserId", verifierId,
                "verifiedAt", student.getVerifiedAt()));
        auditLogs.insertVerification(verifierId, student.getId(), details);
    }

    private void requireSameStudent(AcademicSnapshot previous, Student student) {
        if (student.getId() == null || !student.getId().equals(previous.studentId())) {
            throw new IllegalArgumentException("Academic history must belong to the same saved student");
        }
    }
}
