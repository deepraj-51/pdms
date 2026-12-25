package com.pdms.report.service;

import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.eligibility.dto.StudentDriveSearchRequest;
import com.pdms.eligibility.service.EligibilityService;
import com.pdms.offer.service.OfferQueries;
import com.pdms.report.dto.ReportDtos.*;
import com.pdms.report.repository.*;
import com.pdms.student.repository.StudentRepository;
import com.pdms.user.entity.Role;
import com.pdms.user.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
public class DashboardService {
    private final PersonalDashboardRepository personal;
    private final ReportRepository reports;
    private final CurrentUserService current;
    private final UserRepository users;
    private final StudentRepository students;
    private final EligibilityService eligibility;
    private final OfferQueries offers;

    public DashboardService(PersonalDashboardRepository personal, ReportRepository reports,
                            CurrentUserService current, UserRepository users, StudentRepository students,
                            EligibilityService eligibility, OfferQueries offers) {
        this.personal = personal;
        this.reports = reports;
        this.current = current;
        this.users = users;
        this.students = students;
        this.eligibility = eligibility;
        this.offers = offers;
    }

    // In addition to the JWT check, reject inactive accounts and stale roles.
    long actor(Role role) {
        return users.findByEmailIgnoreCase(current.getCurrentUserEmail())
                .filter(u -> u.isActive() && u.getRole()==role)
                .orElseThrow(() -> new AccessDeniedException("Active account with matching role required")).getId();
    }

    public AdminDashboard admin(Scope scope) {
        actor(Role.TPO_ADMIN);
        return reports.dashboard(scope);
    }

    public RecruiterDashboard recruiter() {
        return personal.recruiter(actor(Role.COMPANY_RECRUITER));
    }

    public StudentDashboard student() {
        long user = actor(Role.STUDENT);
        var student = students.findByUser_Id(user).orElseThrow(() -> new ResourceNotFoundException("Student profile not found"));
        var profile = new Profile(student.isVerified(), student.getBranch().getCode(), student.getBatchYear());
        var open = eligibility.availableDrives(new StudentDriveSearchRequest(0,1,null,null,"deadline","asc"));
        var eligible = eligibility.availableDrives(new StudentDriveSearchRequest(0,5,null,true,"deadline","asc"));
        var summary = offers.summary();
        var totals = new Offers(summary.totalOffers(),summary.acceptedOffers(),summary.declinedOffers(),
                summary.pendingOffers(),summary.expiredOffers());
        var placement = new Placement(summary.hasAcceptedFullTimeOffer(),summary.highestAcceptedCtcLpa(),
                summary.highestOfferedCtcLpa(),summary.placementPolicyThresholdLpa());
        return new StudentDashboard(profile,new Opportunities(open.totalElements(),eligible.totalElements()),
                personal.applications(user),totals,placement,eligible.content(),personal.participating(user),
                personal.pending(user),personal.recent(user));
    }
}
