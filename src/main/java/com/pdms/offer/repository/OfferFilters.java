package com.pdms.offer.repository;

import com.pdms.offer.dto.OfferDtos.Search;
import com.pdms.offer.entity.*;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;

public final class OfferFilters {
    private OfferFilters() {}

    public static Specification<Offer> scoped(Search search, Long user, Long driveId, Instant now) {
        return (root, query, cb) -> {
            var app = root.get("application");
            var student = app.get("student");
            var drive = app.get("drive");
            var filters = new ArrayList<Predicate>();
            if (user!=null) filters.add(cb.equal(student.get("user").get("id"),user));
            if (driveId!=null) filters.add(cb.equal(drive.get("id"),driveId));
            if (search.driveId()!=null) filters.add(cb.equal(drive.get("id"),search.driveId()));
            if (search.companyId()!=null) filters.add(cb.equal(drive.get("company").get("id"),search.companyId()));
            if (search.offerType()!=null) filters.add(cb.equal(root.get("offerType"),search.offerType()));
            if (search.status()!=null) {
                var matches = cb.equal(root.get("status"), search.status());
                var overdue = cb.lessThanOrEqualTo(root.<Instant>get("responseDeadline"),now);
                filters.add(switch (search.status()) {
                    case OFFERED -> cb.and(matches,cb.not(overdue));
                    case EXPIRED -> cb.or(matches,cb.and(cb.equal(root.get("status"),OfferStatus.OFFERED),overdue));
                    default -> matches;
                });
            }
            if (search.search()!=null) {
                var term = cb.lower(cb.literal(search.search()));
                filters.add(cb.or(
                        cb.gt(cb.locate(cb.lower(drive.get("company").get("name")),term),0),
                        cb.gt(cb.locate(cb.lower(drive.get("jobRole")),term),0),
                        cb.gt(cb.locate(cb.lower(student.get("rollNo")),term),0),
                        cb.gt(cb.locate(cb.lower(student.get("fullName")),term),0)));
            }
            return cb.and(filters.toArray(Predicate[]::new));
        };
    }

    public static Sort sort(Search search) {
        var field = switch (search.sortBy()) {
            case "companyName" -> "application.drive.company.name";
            case "fullName" -> "application.student.fullName";
            default -> search.sortBy();
        };
        var order = Sort.by(Sort.Direction.fromString(search.direction()),field);
        return field.equals("id") ? order : order.and(Sort.by("id"));
    }
}
