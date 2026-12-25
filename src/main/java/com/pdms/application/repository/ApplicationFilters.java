package com.pdms.application.repository;

import com.pdms.application.dto.ApplicationSearchRequest;
import com.pdms.application.entity.Application;
import com.pdms.application.entity.ApplicationStatus;
import com.pdms.common.exception.BadRequestException;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;

public final class ApplicationFilters {
    private ApplicationFilters() {}

    public static Specification<Application> student(long userId, ApplicationSearchRequest request) {
        return common(request).and((root, query, cb) -> {
            var owner = cb.equal(root.get("student").get("user").get("id"), userId);
            if (request.search() == null) {
                return owner;
            }
            var term = cb.lower(cb.literal(request.search()));
            var drive = root.get("drive");
            return cb.and(owner, cb.or(
                    cb.gt(cb.locate(cb.lower(drive.get("jobRole")), term), 0),
                    cb.gt(cb.locate(cb.lower(drive.get("company").get("name")), term), 0)));
        });
    }

    public static Specification<Application> drive(long driveId, ApplicationSearchRequest request,
                                                    boolean recruiter, boolean export) {
        return common(request).and((root, query, cb) -> {
            var filters = new ArrayList<Predicate>();
            filters.add(cb.equal(root.get("drive").get("id"), driveId));
            if (recruiter || (export && request.status() == null)) {
                filters.add(cb.notEqual(root.get("status"), ApplicationStatus.WITHDRAWN));
            }
            if (request.search() != null) {
                var term = cb.lower(cb.literal(request.search()));
                var student = root.get("student");
                var matches = new ArrayList<Predicate>();
                matches.add(cb.gt(cb.locate(cb.lower(student.get("fullName")), term), 0));
                matches.add(cb.gt(cb.locate(cb.lower(student.get("rollNo")), term), 0));
                if (!recruiter) {
                    matches.add(cb.gt(cb.locate(cb.lower(student.get("user").get("email")), term), 0));
                }
                filters.add(cb.or(matches.toArray(Predicate[]::new)));
            }
            return cb.and(filters.toArray(Predicate[]::new));
        });
    }

    private static Specification<Application> common(ApplicationSearchRequest request) {
        return (root, query, cb) -> {
            var filters = new ArrayList<Predicate>();
            if (request.status() != null) {
                filters.add(cb.equal(root.get("status"), request.status()));
            }
            if (request.branchCode() != null) {
                filters.add(cb.equal(root.get("student").get("branch").get("code"), request.branchCode()));
            }
            return cb.and(filters.toArray(Predicate[]::new));
        };
    }

    public static Sort sort(ApplicationSearchRequest request, boolean recruiter) {
        String field = switch (request.sortBy()) {
            case "companyName" -> "drive.company.name";
            case "jobRole" -> "drive.jobRole";
            case "fullName" -> "student.fullName";
            case "rollNo" -> "student.rollNo";
            case "cgpa" -> {
                if (recruiter) {
                    throw new BadRequestException("Recruiters cannot sort by academic grades");
                }
                yield "student.cgpa";
            }
            default -> request.sortBy();
        };
        var sort = Sort.by(Sort.Direction.fromString(request.direction()), field);
        return field.equals("id") ? sort : sort.and(Sort.by("id"));
    }
}
