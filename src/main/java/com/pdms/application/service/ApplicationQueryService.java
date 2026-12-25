package com.pdms.application.service;

import com.pdms.application.dto.*;
import com.pdms.application.repository.ApplicationFilters;
import com.pdms.application.repository.ApplicationReportRepository;
import com.pdms.application.repository.ApplicationRepository;
import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.drive.repository.DriveRepository;
import com.pdms.user.entity.Role;
import com.pdms.user.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ApplicationQueryService {
    private final ApplicationRepository applications;
    private final ApplicationReportRepository reports;
    private final DriveRepository drives;
    private final CurrentUserService currentUser;
    private final UserRepository users;

    public ApplicationQueryService(ApplicationRepository applications, ApplicationReportRepository reports,
                                   DriveRepository drives, CurrentUserService currentUser, UserRepository users) {
        this.applications = applications;
        this.reports = reports;
        this.drives = drives;
        this.currentUser = currentUser;
        this.users = users;
    }

    public PageResponse<ApplicationResponse> mine(ApplicationSearchRequest request) {
        var spec = ApplicationFilters.student(currentUser.getCurrentUserId(), request);
        var page = PageRequest.of(request.page(), request.size(), ApplicationFilters.sort(request, false));
        return PageResponse.from(applications.findAll(spec, page).map(ApplicationResponse::from));
    }

    public ApplicationResponse ownDetail(Long id) {
        return applications.findByIdAndStudent_User_Id(id, currentUser.getCurrentUserId())
                .map(ApplicationResponse::from).orElseThrow(this::missing);
    }

    public ApplicantResponse adminDetail(Long id) {
        return applications.findById(id).map(ApplicantResponse::from).orElseThrow(this::missing);
    }

    public PageResponse<?> applicants(Long driveId, ApplicationSearchRequest request) {
        var caller = users.findByEmailIgnoreCase(currentUser.getCurrentUserEmail())
                .filter(user -> user.isActive() && (user.getRole() == Role.COMPANY_RECRUITER
                        || user.getRole() == Role.TPO_ADMIN))
                .orElseThrow(() -> new AccessDeniedException("Active recruiter or admin account required"));
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication.getAuthorities().stream()
                .noneMatch(a -> a.getAuthority().equals("ROLE_" + caller.getRole().name()))) {
            throw new AccessDeniedException("Account role has changed. Sign in again.");
        }
        boolean recruiter = caller.getRole() == Role.COMPANY_RECRUITER;
        if (recruiter) {
            if (!reports.assigned(caller.getId(), driveId)) {
                throw new AccessDeniedException("Recruiter is not assigned to this drive");
            }
        } else {
            requireDrive(driveId);
        }
        var spec = ApplicationFilters.drive(driveId, request, recruiter, false);
        var page = PageRequest.of(request.page(), request.size(), ApplicationFilters.sort(request, recruiter));
        var results = applications.findAll(spec, page);
        return recruiter ? PageResponse.from(results.map(RecruiterApplicantResponse::from))
                : PageResponse.from(results.map(ApplicantResponse::from));
    }

    public ApplicationStatsResponse statistics(Long driveId) {
        requireDrive(driveId);
        return reports.statistics(driveId);
    }

    void requireDrive(Long id) {
        if (!drives.existsById(id)) {
            throw new ResourceNotFoundException("Drive not found");
        }
    }

    private ResourceNotFoundException missing() {
        return new ResourceNotFoundException("Application not found");
    }
}
