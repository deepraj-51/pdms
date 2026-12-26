package com.pdms.audit.service;

import com.pdms.audit.dto.AuditResponse.*;
import com.pdms.audit.dto.AuditSearchRequest;
import com.pdms.audit.repository.AuditLogQueryRepository;
import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.BadRequestException;
import com.pdms.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuditLogService {
    private final AuditLogQueryRepository queries;
    private final AuditDetails details;

    public AuditLogService(AuditLogQueryRepository queries, AuditDetails details) {
        this.queries = queries;
        this.details = details;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Summary> list(AuditSearchRequest request) {
        if (request.entityId() != null && request.entityType() == null) {
            throw new BadRequestException("Entity type is required when filtering by entity ID");
        }
        if (request.fromDate() != null && request.toDate() != null && request.fromDate().isAfter(request.toDate())) {
            throw new BadRequestException("Start date must not exceed end date");
        }
        for (var date : new java.time.LocalDate[]{request.fromDate(), request.toDate()}) {
            if (date != null && (date.getYear() < 1 || date.getYear() > 9999)) {
                throw new BadRequestException("Use a date between years 0001 and 9999");
            }
        }
        return queries.list(request);
    }

    public Detail detail(long id) {
        var event = queries.find(id).orElseThrow(() -> new ResourceNotFoundException("Audit event not found"));
        var s = event.summary();
        // Existing writers do not use reason. Never copy unreviewed free text into the response.
        return new Detail(s.id(), s.actorId(), s.actorEmail(), s.actorType(), s.action(), s.entityType(),
                s.entityId(), s.createdAt(), details.project(s.entityType(), event.json()), null);
    }

    public Options options() {
        return queries.options();
    }
}
