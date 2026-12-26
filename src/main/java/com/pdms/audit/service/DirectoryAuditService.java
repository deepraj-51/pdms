package com.pdms.audit.service;

import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.common.security.CurrentUserService;
import com.pdms.company.dto.CompanyResponse;
import com.pdms.recruiter.dto.RecruiterResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Objects;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class DirectoryAuditService {
    private final AuditLogRepository audit;
    private final CurrentUserService current;
    private final ObjectMapper mapper;

    public DirectoryAuditService(AuditLogRepository audit, CurrentUserService current, ObjectMapper mapper) {
        this.audit = audit;
        this.current = current;
        this.mapper = mapper;
    }

    private record CompanyInfo(long id, String name, String websiteHost) {
        static CompanyInfo from(CompanyResponse value) {
            String host = null;
            if (value.website() != null) {
                try {
                    host = URI.create(value.website()).getHost();
                } catch (IllegalArgumentException ignored) {
                    // Legacy invalid URLs have no safe host to display.
                }
            }
            return new CompanyInfo(value.id(), value.name(), host);
        }
    }

    private record RecruiterInfo(long id, long userId, long companyId, String designation) {
        static RecruiterInfo from(RecruiterResponse value) {
            return new RecruiterInfo(value.id(), value.userId(), value.companyId(), value.designation());
        }
    }

    public void company(CompanyResponse before, CompanyResponse after) {
        var details = new LinkedHashMap<String,Object>();
        if (before != null) {
            boolean changed = !Objects.equals(before.website(), after.website());
            if (!changed && before.name().equals(after.name())) return;
            details.put("previous", CompanyInfo.from(before));
            details.put("websiteChanged", changed);
        }
        details.put("updated", CompanyInfo.from(after));
        audit.directoryChange(current.getCurrentUserId(), "COMPANY", after.id(),
                before == null ? "COMPANY_CREATED" : "COMPANY_UPDATED", mapper.writeValueAsString(details));
    }

    public void recruiter(RecruiterResponse before, RecruiterResponse after) {
        var details = new LinkedHashMap<String,Object>();
        var updated = RecruiterInfo.from(after);
        if (before != null) {
            var previous = RecruiterInfo.from(before);
            if (previous.equals(updated)) return;
            details.put("previous", previous);
        }
        details.put("updated", updated);
        audit.directoryChange(current.getCurrentUserId(), "RECRUITER", after.id(),
                before == null ? "RECRUITER_CREATED" : "RECRUITER_UPDATED", mapper.writeValueAsString(details));
    }
}
