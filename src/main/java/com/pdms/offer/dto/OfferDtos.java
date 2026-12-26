package com.pdms.offer.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.pdms.drive.entity.DriveType;
import com.pdms.offer.entity.OfferStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class OfferDtos {
    private OfferDtos() {}

    public record Issue(@Positive @Digits(integer=8, fraction=2) BigDecimal ctcLpa,
                        @Positive @Digits(integer=8, fraction=2) BigDecimal monthlyStipend,
                        @NotNull @Future Instant responseDeadline, @FutureOrPresent LocalDate joiningDate,
                        @Size(max=2000) String remarks) {}

    public record Extension(@NotNull @Future Instant responseDeadline) {}
    public record Decline(@Size(max=1000) String declineReason) {}

    public record Search(@Min(0) Integer page, @Min(1) @Max(100) Integer size, @Size(max=180) String search,
                         OfferStatus status, DriveType offerType, @Positive Long driveId, @Positive Long companyId,
                         @Pattern(regexp="id|offeredAt|responseDeadline|ctcLpa|companyName|fullName") String sortBy,
                         @Pattern(regexp="asc|desc") String direction) {
        public Search {
            page = page == null ? 0 : page;
            size = size == null ? 20 : size;
            search = search == null || search.isBlank() ? null : search.strip();
            sortBy = sortBy == null ? "offeredAt" : sortBy;
            direction = direction == null ? "desc" : direction.toLowerCase(java.util.Locale.ROOT);
        }
    }

    @Schema(name = "OfferDetails")
    public record Details(long id, long applicationId, long driveId, String companyName, String jobRole,
                          String rollNo, String fullName, DriveType offerType, BigDecimal ctcLpa,
                          BigDecimal monthlyStipend, OfferStatus status, Instant offeredAt, Instant responseDeadline,
                          Instant respondedAt, Instant expiredAt, LocalDate joiningDate, String remarks,
                          String declineReason) {}

    public record RecruiterView(long id, long applicationId, String rollNo, String fullName, DriveType offerType,
                                BigDecimal ctcLpa, BigDecimal monthlyStipend, OfferStatus status, Instant responseDeadline) {
        public static RecruiterView from(Details d) {
            return new RecruiterView(d.id(), d.applicationId(), d.rollNo(), d.fullName(), d.offerType(),
                    d.ctcLpa(), d.monthlyStipend(), d.status(), d.responseDeadline());
        }
    }

    public record Stats(long totalOffers, long accepted, long declined, long pending, long expired,
                        long uniqueStudentsWithOffers, long uniqueStudentsWithAcceptedOffers,
                        BigDecimal highestCtcLpa, BigDecimal averageCtcLpa) {}

    @Schema(name = "OfferSummary")
    public record Summary(long totalOffers, long acceptedOffers, long declinedOffers, long pendingOffers,
                          long expiredOffers, boolean hasAcceptedFullTimeOffer, BigDecimal highestOfferedCtcLpa,
                          BigDecimal highestAcceptedCtcLpa, BigDecimal placementPolicyThresholdLpa) {}
}
