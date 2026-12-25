package com.pdms.report.dto;

import com.pdms.eligibility.dto.EligibilityResponse;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

public final class ReportDtos {
    private ReportDtos() {}

    public record Scope(@Min(2000) @Max(2200) Integer batchYear, @Size(max=20) String branchCode) {
        public Scope {
            branchCode = branchCode == null || branchCode.isBlank() ? null : branchCode.strip().toUpperCase(Locale.ROOT);
        }
    }

    public record StudentSearch(@Min(0) Integer page, @Min(1) @Max(100) Integer size, @Size(max=180) String search,
                                @Pattern(regexp="rollNo|fullName|branchCode|cgpa|batchYear|ctcLpa|applications|offers") String sortBy,
                                @Pattern(regexp="asc|desc") String direction) {
        public StudentSearch {
            page = page == null ? 0 : page;
            size = size == null ? 20 : size;
            search = search == null || search.isBlank() ? null : search.strip();
            sortBy = sortBy == null ? "rollNo" : sortBy;
            direction = direction == null ? "asc" : direction.toLowerCase(Locale.ROOT);
        }
    }

    public record Students(long total, long verified, long unverified, long placed, long unplaced,
                           BigDecimal placementPercentage) {}
    public record Recruitment(long participatingCompanies, long totalDrives, long activeDrives, long completedDrives) {}
    public record Offers(long total, long accepted, long declined, long pending, long expired) {}
    public record Compensation(BigDecimal highestCtcLpa, BigDecimal averageCtcLpa, BigDecimal medianCtcLpa,
                               BigDecimal lowestCtcLpa, long acceptedStipends, BigDecimal averageMonthlyStipend,
                               BigDecimal highestMonthlyStipend) {}
    public record AdminDashboard(Integer batchYear, String branchCode, Students students, Recruitment recruitment,
                                 Offers offers, Compensation packages, List<Deadline> upcomingDeadlines) {}
    public record Deadline(long driveId, String companyName, String jobRole, Instant deadline) {}
    public record Branch(String branchCode, String branchName, long students, long placed, long unplaced,
                         BigDecimal placementPercentage, BigDecimal averageCtcLpa) {}
    public record Trend(int batchYear, long students, long placed, long unplaced, BigDecimal placementPercentage,
                        BigDecimal averageCtcLpa) {}
    public record Month(String month, long applications, long drivesPublished, long offersIssued,
                        long accepted, long declined) {}
    public record Company(long companyId, String companyName, long drives, long applications, long selected,
                          long offers, long accepted, long uniqueStudentsRecruited, BigDecimal highestOfferedCtcLpa,
                          BigDecimal selectionRate, BigDecimal acceptanceRate) {}
    public record Drive(long driveId, String companyName, String jobRole, String status, long applications,
                        long participated, long shortlisted, long selected, long offers, long accepted,
                        BigDecimal selectionRate, BigDecimal acceptanceRate) {}
    public record Funnel(long applications, long participated, long shortlisted, long selected, long offers, long accepted,
                         BigDecimal applicationToSelection, BigDecimal selectionToOffer,
                         BigDecimal offerToAcceptance, BigDecimal applicationToAcceptance) {}
    public record Bucket(String rangeLpa, long students) {}
    public record Packages(Compensation summary, List<Bucket> distribution) {}
    public record StudentRow(long studentId, String rollNo, String fullName, String branchCode, int batchYear,
                             BigDecimal cgpa, long applications, long offers, String companyName, BigDecimal ctcLpa) {}

    public record Profile(boolean verified, String branchCode, int batchYear) {}
    public record Opportunities(long openDrives, long eligibleDrives) {}
    public record Applications(long total, long applied, long shortlisted, long selected, long rejected, long withdrawn) {}
    public record Placement(boolean placed, BigDecimal highestAcceptedCtcLpa, BigDecimal highestOfferedCtcLpa,
                            BigDecimal placementPolicyThresholdLpa) {}
    public record ActiveRound(long roundId, long driveId, String name, String jobRole, Instant scheduledAt) {}
    public record Pending(long offerId, String companyName, Instant responseDeadline) {}
    public record Activity(long applicationId, String jobRole, String status, Instant updatedAt) {}
    public record StudentDashboard(Profile profile, Opportunities opportunities, Applications applications,
                                   Offers offers, Placement placement, List<EligibilityResponse> upcomingDeadlines,
                                   List<ActiveRound> participatingRounds, List<Pending> pendingOffers,
                                   List<Activity> recentApplications) {}
    public record Assigned(long driveId, String jobRole, String status, long applicants, long selected,
                           long offers, long accepted) {}
    public record RecruiterDashboard(String companyName, long assignedDrives, long activeDrives, long totalApplicants,
                                     long shortlisted, long selected, long offersIssued, long offersAccepted,
                                     BigDecimal acceptanceRate, long pendingRoundResults, List<Assigned> drives,
                                     List<ActiveRound> activeRounds) {}
}
