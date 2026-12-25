package com.pdms.offer.entity;

import com.pdms.application.entity.Application;
import com.pdms.common.exception.*;
import com.pdms.drive.entity.DriveType;
import com.pdms.offer.dto.OfferDtos.*;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;

import static com.pdms.offer.entity.OfferStatus.*;

@Entity
@Table(name="offers")
public class Offer {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="application_id", updatable=false)
    private Application application;
    @Enumerated(EnumType.STRING)
    private DriveType offerType;
    @Enumerated(EnumType.STRING)
    private OfferStatus status = OFFERED;
    private BigDecimal ctcLpa;
    private BigDecimal monthlyStipend;
    private Instant offeredAt;
    private Instant responseDeadline;
    private Instant respondedAt;
    private Instant expiredAt;
    private LocalDate joiningDate;
    private String remarks;
    private String declineReason;
    private long createdByUserId;

    protected Offer() {}

    public static Offer issue(Application app, Issue input, long actor, Instant now) {
        var type = app.getDrive().getDriveType();
        if ((type == DriveType.INTERNSHIP) != (input.ctcLpa() == null))
            throw new BadRequestException("CTC is required for full-time packages and excluded for internships");
        if (type == DriveType.FULL_TIME && input.monthlyStipend() != null)
            throw new BadRequestException("Stipend requires an internship component");
        var offer = new Offer();
        offer.application = app;
        offer.offerType = type;
        offer.createdByUserId = actor;
        offer.offeredAt = now;
        offer.responseDeadline = input.responseDeadline().truncatedTo(ChronoUnit.MICROS);
        if (!offer.responseDeadline.isAfter(now)) throw new BadRequestException("Deadline must be in the future");
        offer.ctcLpa = input.ctcLpa();
        offer.monthlyStipend = input.monthlyStipend();
        offer.remarks = input.remarks();
        offer.joiningDate = input.joiningDate();
        return offer;
    }

    private void requirePending(Instant now) {
        if (status != OFFERED || !now.isBefore(responseDeadline))
            throw new ConflictException("Offer has expired or already been decided");
    }

    public boolean decide(boolean accept, String reason, Instant now) {
        var next = accept ? ACCEPTED : DECLINED;
        if (status == next) return false;
        requirePending(now);
        status = next;
        respondedAt = now;
        if (!accept) declineReason = reason;
        return true;
    }

    public void extend(Instant deadline, Instant now) {
        requirePending(now);
        var next = deadline.truncatedTo(ChronoUnit.MICROS);
        if (!next.isAfter(responseDeadline)) throw new ConflictException("New deadline must be later");
        responseDeadline = next;
    }

    public void expire(Instant now) {
        if (status != OFFERED || now.isBefore(responseDeadline)) throw new ConflictException("Offer is not due");
        status = EXPIRED;
        expiredAt = now;
    }

    public long issuer() { return createdByUserId; }
    public long recipient() { return application.getStudent().getUser().getId(); }

    public Details details(Instant asOf) {
        // A slow scheduler must not show an overdue offer as actionable.
        var visible = status == OFFERED && !asOf.isBefore(responseDeadline) ? EXPIRED : status;
        return snapshot(visible);
    }

    private Details snapshot(OfferStatus visible) {
        var drive = application.getDrive();
        var student = application.getStudent();
        return new Details(id, application.getId(), drive.getId(), drive.getCompany().getName(), drive.getJobRole(),
                student.getRollNo(), student.getFullName(), offerType, ctcLpa, monthlyStipend, visible, offeredAt,
                responseDeadline, respondedAt, expiredAt, joiningDate, remarks, declineReason);
    }

    public Details storedDetails() { return snapshot(status); }
}
