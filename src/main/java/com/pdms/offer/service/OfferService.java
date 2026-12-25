package com.pdms.offer.service;

import com.pdms.application.entity.ApplicationStatus;
import com.pdms.application.repository.ApplicationRepository;
import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.common.exception.*;
import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.repository.DriveRepository;
import com.pdms.notification.repository.NotificationOutbox;
import com.pdms.offer.dto.OfferDtos.*;
import com.pdms.offer.entity.Offer;
import com.pdms.offer.repository.OfferRepository;
import com.pdms.student.repository.StudentRepository;
import com.pdms.user.entity.Role;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;

@Service
@Transactional
public class OfferService {
    private final OfferRepository offers;
    private final OfferAccess access;
    private final ApplicationRepository applications;
    private final StudentRepository students;
    private final DriveRepository drives;
    private final NotificationOutbox outbox;
    private final AuditLogRepository audit;
    private final ObjectMapper json;
    private final JdbcTemplate db;

    public OfferService(OfferRepository offers, OfferAccess access, ApplicationRepository applications,
                        StudentRepository students, DriveRepository drives, NotificationOutbox outbox,
                        AuditLogRepository audit, ObjectMapper json, JdbcTemplate db) {
        this.offers = offers;
        this.access = access;
        this.applications = applications;
        this.students = students;
        this.drives = drives;
        this.outbox = outbox;
        this.audit = audit;
        this.json = json;
        this.db = db;
    }

    // PostgreSQL now() is the transaction start time, potentially before waiting for a lock.
    private Instant now() {
        return db.queryForObject("SELECT clock_timestamp()", Timestamp.class).toInstant();
    }

    public Details issue(long application, Issue request) {
        long actor = access.require(Role.TPO_ADMIN);
        var target = applications.findTarget(application).orElseThrow(this::missingApplication);
        // Same lock order as ApplicationService. Eligibility checks read offers under this student lock.
        students.findForUpdateById(target.getStudentId()).orElseThrow(this::missingApplication);
        var drive = drives.findForApplicationById(target.getDriveId()).orElseThrow(this::missingApplication);
        if (drive.getStatus()!=DriveStatus.CLOSED && drive.getStatus()!=DriveStatus.COMPLETED)
            throw new ConflictException("Offers require a closed or completed drive");
        var app = applications.findForUpdateByStudent_IdAndDrive_Id(target.getStudentId(),target.getDriveId())
                .filter(a -> a.getId()==application).orElseThrow(this::missingApplication);
        if (app.getStatus()!=ApplicationStatus.SELECTED) throw new ConflictException("Selection required");
        if (offers.existsByApplication_Id(application)) throw new ConflictException("Offer already issued");
        Instant instant = now();
        var offer = Offer.issue(app,request,actor,instant);
        return record(offer,actor,"OFFER_CREATED",null,instant);
    }

    private ResourceNotFoundException missingApplication() {
        return new ResourceNotFoundException("Application not found");
    }

    private Offer lock(long id) {
        return offers.findForUpdateById(id).orElseThrow(() -> new ResourceNotFoundException("Offer not found"));
    }

    public Details extend(long id, Extension request) {
        long actor = access.require(Role.TPO_ADMIN);
        var offer = lock(id);
        Instant instant = now();
        var before = offer.details(instant);
        offer.extend(request.responseDeadline(),instant);
        return record(offer,actor,"OFFER_DEADLINE_EXTENDED",before,instant);
    }

    public Details decide(long id, boolean accept, String reason) {
        long actor = access.require(Role.STUDENT);
        var offer = lock(id);
        if (offer.recipient()!=actor) throw new ResourceNotFoundException("Offer not found");
        Instant instant = now();
        var before = offer.details(instant);
        if (!offer.decide(accept,reason,instant)) return before;
        return record(offer,actor,accept ? "OFFER_ACCEPTED" : "OFFER_DECLINED",before,instant);
    }

    public boolean expireNext() {
        var due = offers.nextDue();
        if (due.isEmpty()) return false;
        var offer = due.get();
        Instant instant = now();
        var before = offer.storedDetails();
        offer.expire(instant);
        record(offer,null,"OFFER_EXPIRED",before,instant);
        return true;
    }

    private Details record(Offer offer, Long actor, String action, Details before, Instant instant) {
        offers.saveAndFlush(offer);
        var after = offer.details(instant);
        var changes = new LinkedHashMap<String,Object>();
        if (before!=null) changes.put("previous",before);
        changes.put("updated",after);
        long event = audit.offerChange(actor,after.id(),action,json.writeValueAsString(changes));
        String message = "Offer #" + after.id() + " — " + after.jobRole() + " at " + after.companyName()
                + (after.ctcLpa()==null ? "" : "\nCTC (LPA): " + after.ctcLpa().toPlainString())
                + (after.monthlyStipend()==null ? "" : "\nMonthly stipend (INR): " + after.monthlyStipend().toPlainString())
                + "\nResponse deadline (UTC): " + after.responseDeadline() + "\nSign in to PDMS to view the offer.";
        outbox.enqueueOffer(event,offer.recipient(),after.driveId(),action,message);
        if (action.equals("OFFER_ACCEPTED") || action.equals("OFFER_DECLINED"))
            outbox.enqueueOffer(event,offer.issuer(),after.driveId(),action,after.rollNo() + "\n" + message);
        return after;
    }
}
