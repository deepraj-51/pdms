package com.pdms.drive.specification;

import com.pdms.drive.dto.DriveSearchRequest;
import com.pdms.drive.entity.Drive;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;

public final class DriveSpecification {
    private DriveSpecification() {}

    public static Specification<Drive> from(DriveSearchRequest request) {
        return (root, query, cb) -> {
            var filters = new ArrayList<Predicate>();
            if (request.search() != null) {
                var term = cb.lower(cb.literal(request.search()));
                filters.add(cb.or(
                        cb.gt(cb.locate(cb.lower(root.get("jobRole")), term), 0),
                        cb.gt(cb.locate(cb.lower(root.get("company").get("name")), term), 0)));
            }
            if (request.companyId() != null) {
                filters.add(cb.equal(root.get("company").get("id"), request.companyId()));
            }
            if (request.status() != null) {
                filters.add(cb.equal(root.get("status"), request.status()));
            }
            if (request.driveType() != null) {
                filters.add(cb.equal(root.get("driveType"), request.driveType()));
            }
            if (request.batchYear() != null) {
                filters.add(cb.equal(root.get("batchYear"), request.batchYear()));
            }
            if (request.branchCode() != null) {
                filters.add(cb.equal(root.join("branches").get("code"), request.branchCode()));
            }
            return cb.and(filters.toArray(Predicate[]::new));
        };
    }
}
