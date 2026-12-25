package com.pdms.offer.service;

import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.eligibility.domain.EligibilityEngine;
import com.pdms.offer.dto.OfferDtos.*;
import com.pdms.offer.repository.*;
import com.pdms.user.entity.Role;
import jakarta.persistence.EntityManager;
import org.apache.commons.csv.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

import java.io.*;
import java.time.Instant;

@Service
@Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
public class OfferQueries {
    private final OfferRepository offers;
    private final OfferAccess access;
    private final OfferReports reports;
    private final EntityManager entities;

    public OfferQueries(OfferRepository offers, OfferAccess access, OfferReports reports, EntityManager entities) {
        this.offers = offers;
        this.access = access;
        this.reports = reports;
        this.entities = entities;
    }

    public PageResponse<Details> all(Search search) {
        access.require(Role.TPO_ADMIN);
        return page(search,null,null);
    }

    public PageResponse<Details> mine(Search search) {
        return page(search,access.require(Role.STUDENT),null);
    }

    private PageResponse<Details> page(Search search, Long owner, Long drive) {
        Instant now = Instant.now();
        var page = PageRequest.of(search.page(),search.size(),OfferFilters.sort(search));
        return PageResponse.from(offers.findAll(OfferFilters.scoped(search,owner,drive,now),page)
                .map(offer -> offer.details(now)));
    }

    public PageResponse<?> forDrive(long drive, Search search) {
        boolean recruiter = access.isRecruiter(drive);
        var result = page(search,null,drive);
        if (!recruiter) return result;
        return new PageResponse<>(result.content().stream().map(RecruiterView::from).toList(),
                result.page(),result.size(),result.totalElements(),result.totalPages(),result.last());
    }

    public Details detail(long id, Role role) {
        var actor = access.require(role);
        return offers.findById(id).filter(o -> role==Role.TPO_ADMIN || o.recipient()==actor)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found")).details(Instant.now());
    }

    public Stats globalStats() {
        access.require(Role.TPO_ADMIN);
        return reports.totals(null,null).stats();
    }

    public Stats driveStats(long drive) {
        access.isRecruiter(drive);
        return reports.totals(null,drive).stats();
    }

    public Summary summary() {
        var totals = reports.totals(access.require(Role.STUDENT),null);
        var s = totals.stats();
        var highest = s.highestCtcLpa();
        return new Summary(s.totalOffers(),s.accepted(),s.declined(),s.pending(),s.expired(),
                totals.acceptedCtc()!=null,highest,totals.acceptedCtc(),
                highest==null ? null : EligibilityEngine.threshold(highest));
    }

    public void export(Search search, Writer writer) throws IOException {
        access.require(Role.TPO_ADMIN);
        Instant now = Instant.now();
        var spec = OfferFilters.scoped(search,null,null,now);
        var page = PageRequest.of(0,500,OfferFilters.sort(search));
        var csv = new CSVPrinter(writer,CSVFormat.RFC4180);
        csv.printRecord("OfferId","ApplicationId","RollNo","Name","Company","JobRole","OfferType",
                "CTC_LPA","MonthlyStipend","Status","OfferedAt","Deadline","RespondedAt","JoiningDate");
        while (true) {
            var rows = offers.findAll(spec,page);
            for (var offer : rows) {
                var d = offer.details(now);
                csv.printRecord(d.id(),d.applicationId(),safe(d.rollNo()),safe(d.fullName()),safe(d.companyName()),
                        safe(d.jobRole()),d.offerType(),d.ctcLpa(),d.monthlyStipend(),d.status(),d.offeredAt(),
                        d.responseDeadline(),d.respondedAt(),d.joiningDate());
            }
            entities.clear();
            if (rows.isLast()) break;
            page = page.next();
        }
        csv.flush();
    }

    private String safe(String value) {
        String text = value.stripLeading();
        return (!text.isEmpty() && "=+-@＝＋－＠".indexOf(text.charAt(0))>=0)
                || value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n") ? "'" + value : value;
    }
}
