package com.pdms.recruiter.service;

import com.pdms.audit.service.DirectoryAuditService;
import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.BadRequestException;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.company.entity.Company;
import com.pdms.company.repository.CompanyRepository;
import com.pdms.recruiter.dto.*;
import com.pdms.recruiter.entity.RecruiterProfile;
import com.pdms.recruiter.repository.RecruiterRepository;
import com.pdms.recruiter.specification.RecruiterSpecification;
import com.pdms.user.entity.Role;
import com.pdms.user.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RecruiterService {
    private final RecruiterRepository recruiters;
    private final UserRepository users;
    private final CompanyRepository companies;
    private final CurrentUserService currentUser;
    private final DirectoryAuditService audit;

    public RecruiterService(RecruiterRepository recruiters, UserRepository users,
                            CompanyRepository companies, CurrentUserService currentUser, DirectoryAuditService audit) {
        this.audit = audit;
        this.recruiters = recruiters;
        this.users = users;
        this.companies = companies;
        this.currentUser = currentUser;
    }

    @Transactional
    public RecruiterResponse createRecruiter(CreateRecruiterRequest request) {
        var user = users.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getRole() != Role.COMPANY_RECRUITER) {
            throw new BadRequestException("Selected user must have the COMPANY_RECRUITER role");
        }
        if (!user.isActive()) {
            throw new ConflictException("Cannot create a profile for an inactive user");
        }
        if (recruiters.existsByUser_Id(user.getId())) {
            throw new ConflictException("A recruiter profile already exists for this user");
        }
        var profile = RecruiterProfile.create(user, company(request.companyId()), request.designation());
        var created = RecruiterResponse.from(recruiters.saveAndFlush(profile));
        audit.recruiter(null, created);
        return created;
    }

    public RecruiterResponse getRecruiterById(Long id) {
        return RecruiterResponse.from(profile(id));
    }

    public RecruiterResponse getMyProfile() {
        return recruiters.findByUser_Id(currentUser.getCurrentUserId())
                .map(RecruiterResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found"));
    }

    public PageResponse<RecruiterResponse> getRecruiters(RecruiterSearchRequest request) {
        String property = switch (request.sortBy()) {
            case "email" -> "user.email";
            case "companyName" -> "company.name";
            default -> request.sortBy();
        };
        Sort sort = Sort.by(Sort.Direction.fromString(request.direction()), property);
        if (!"id".equals(property)) {
            sort = sort.and(Sort.by("id"));
        }
        var pageable = PageRequest.of(request.page(), request.size(), sort);
        return PageResponse.from(recruiters.findAll(RecruiterSpecification.from(request), pageable)
                .map(RecruiterResponse::from));
    }

    @Transactional
    public RecruiterResponse updateRecruiter(Long id, UpdateRecruiterRequest request) {
        var profile = recruiters.findForUpdateById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found"));
        var before = RecruiterResponse.from(profile);
        Company target = profile.getCompany();
        if (!target.getId().equals(request.companyId())) {
            if (recruiters.hasDriveAssignments(id)) {
                throw new ConflictException("Cannot change company while the recruiter is assigned to a drive");
            }
            target = company(request.companyId());
        }
        profile.update(target, request.designation());
        var updated = RecruiterResponse.from(profile);
        audit.recruiter(before, updated);
        return updated;
    }

    private RecruiterProfile profile(Long id) {
        return recruiters.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found"));
    }

    private Company company(Long id) {
        return companies.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
    }
}
