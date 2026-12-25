package com.pdms.drive.service;

import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.branch.repository.BranchRepository;
import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.BadRequestException;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.company.repository.CompanyRepository;
import com.pdms.drive.dto.*;
import com.pdms.drive.entity.Drive;
import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.entity.DriveType;
import com.pdms.drive.repository.DriveAssignments;
import com.pdms.drive.repository.DriveRepository;
import com.pdms.drive.specification.DriveSpecification;
import com.pdms.recruiter.repository.RecruiterRepository;
import com.pdms.user.entity.Role;
import com.pdms.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class DriveService {
    private final DriveRepository drives;
    private final CompanyRepository companies;
    private final BranchRepository branches;
    private final RecruiterRepository recruiters;
    private final DriveAssignments assignments;
    private final CurrentUserService currentUser;
    private final UserRepository users;
    private final AuditLogRepository audit;
    private final ObjectMapper mapper;
    private final EntityManager entities;

    public DriveService(DriveRepository drives, CompanyRepository companies, BranchRepository branches,
                        RecruiterRepository recruiters, DriveAssignments assignments, CurrentUserService currentUser,
                        UserRepository users, AuditLogRepository audit, ObjectMapper mapper, EntityManager entities) {
        this.drives = drives;
        this.companies = companies;
        this.branches = branches;
        this.recruiters = recruiters;
        this.assignments = assignments;
        this.currentUser = currentUser;
        this.users = users;
        this.audit = audit;
        this.mapper = mapper;
        this.entities = entities;
    }

    @Transactional
    public DriveResponse create(DriveRequest request) {
        Long actor = adminId();
        Drive drive = Drive.draft(actor);
        configure(drive, request);
        drives.saveAndFlush(drive);
        var response = DriveResponse.from(drive, List.of(), Instant.now());
        audit.insertDriveChange(actor, drive.getId(), "DRIVE_CREATED",
                mapper.writeValueAsString(Map.of("updated", response)));
        return response;
    }

    public DriveResponse get(Long id) {
        Drive drive = drives.findById(id).orElseThrow(() -> new ResourceNotFoundException("Drive not found"));
        return snapshot(drive);
    }

    public PageResponse<DriveResponse> list(DriveSearchRequest request) {
        String property = "companyName".equals(request.sortBy()) ? "company.name" : request.sortBy();
        Sort sort = Sort.by(Sort.Direction.fromString(request.direction()), property);
        if (!"id".equals(property)) {
            sort = sort.and(Sort.by("id"));
        }
        var page = drives.findAll(DriveSpecification.from(request), PageRequest.of(request.page(), request.size(), sort));
        var ids = assignments.forDrives(page.getContent().stream().map(Drive::getId).toList());
        Instant now = Instant.now();
        return PageResponse.from(page.map(d -> DriveResponse.from(d, ids.getOrDefault(d.getId(), List.of()), now)));
    }

    @Transactional
    public DriveResponse update(Long id, DriveRequest request) {
        Long actor = adminId();
        Drive drive = lock(id);
        var previous = snapshot(drive);
        if (!previous.companyId().equals(request.companyId()) && !previous.recruiterIds().isEmpty()) {
            throw new ConflictException("Remove assigned recruiters before changing company");
        }
        configure(drive, request);
        if (previous.equals(DriveResponse.from(drive, previous.recruiterIds(), Instant.now()))) {
            return previous;
        }
        return finish(drive, actor, "DRIVE_UPDATED", previous);
    }

    @Transactional
    public DriveResponse changeStatus(Long id, DriveStatus next) {
        Long actor = adminId();
        Drive drive = lock(id);
        var previous = snapshot(drive);
        if (drive.getStatus() == next) {
            return previous;
        }
        if (next == DriveStatus.COMPLETED && drives.hasUnfinishedRounds(id)) {
            throw new ConflictException("Publish all selection rounds before completing the drive");
        }
        drive.transitionTo(next, Instant.now().truncatedTo(ChronoUnit.MICROS));
        return finish(drive, actor, "DRIVE_STATUS_CHANGED", previous);
    }

    @Transactional
    public DriveResponse assignRecruiters(Long id, DriveRecruitersRequest request) {
        Long actor = adminId();
        Drive drive = lock(id);
        var previous = snapshot(drive);
        var requested = new TreeSet<>(request.recruiterIds());
        if (requested.size() != request.recruiterIds().size()) {
            throw new BadRequestException("Duplicate recruiter IDs");
        }
        if (previous.recruiterIds().equals(List.copyOf(requested))) {
            return previous;
        }
        if (drive.getStatus() == DriveStatus.CANCELLED || drive.getStatus() == DriveStatus.COMPLETED) {
            throw new ConflictException("Cannot change recruiters on a completed or cancelled drive");
        }
        var profiles = recruiters.findAllById(requested);
        if (profiles.size() != requested.size()) {
            throw new ResourceNotFoundException("Recruiter profile not found");
        }
        for (var profile : profiles) {
            if (!profile.getCompany().getId().equals(previous.companyId())) {
                throw new BadRequestException("Recruiters must belong to the drive company");
            }
            if (!profile.getUser().isActive() || profile.getUser().getRole() != Role.COMPANY_RECRUITER) {
                throw new ConflictException("Only active recruiter accounts can be assigned");
            }
        }
        assignments.replace(id, previous.companyId(), previous.recruiterIds(), requested);
        return finish(drive, actor, "DRIVE_RECRUITERS_UPDATED", previous);
    }

    private void configure(Drive drive, DriveRequest request) {
        if ((request.driveType() == DriveType.INTERNSHIP) != (request.ctcLpa() == null)) {
            throw new BadRequestException("Omit CTC for internships and supply a positive CTC for other drive types");
        }
        var company = companies.findById(request.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
        var codes = request.branchCodes().stream().map(s -> s.strip().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        if (codes.size() != request.branchCodes().size()) {
            throw new BadRequestException("Duplicate branch codes");
        }
        var eligible = branches.findByCodeIn(codes);
        if (eligible.size() != codes.size()) {
            throw new ResourceNotFoundException("Branch not found");
        }
        var retained = drive.getBranches();
        eligible.stream().filter(branch -> !retained.contains(branch))
                .forEach(branch -> branch.requireActive());
        drive.configure(company, request.jobRole(), request.driveType(),
                request.ctcLpa() == null ? null : request.ctcLpa().setScale(2),
                request.batchYear(), request.minCgpa().setScale(2), request.maxBacklogs(),
                request.apply2nMinus1Rule(), request.deadline().truncatedTo(ChronoUnit.MICROS), eligible);
    }

    private Long adminId() {
        return users.findByEmailIgnoreCase(currentUser.getCurrentUserEmail())
                .filter(user -> user.isActive() && user.getRole() == Role.TPO_ADMIN)
                .orElseThrow(() -> new AccessDeniedException("An active TPO administrator is required"))
                .getId();
    }

    private Drive lock(Long id) {
        return drives.findForUpdateById(id).orElseThrow(() -> new ResourceNotFoundException("Drive not found"));
    }

    private DriveResponse snapshot(Drive drive) {
        return DriveResponse.from(drive, assignments.forDrive(drive.getId()), Instant.now());
    }

    private DriveResponse finish(Drive drive, Long actor, String action, DriveResponse previous) {
        drives.recordEditor(drive.getId(), actor);
        entities.refresh(drive);
        var updated = snapshot(drive);
        audit.insertDriveChange(actor, drive.getId(), action,
                mapper.writeValueAsString(Map.of("previous", previous, "updated", updated)));
        return updated;
    }
}
