package com.pdms.recruiter.specification;

import com.pdms.recruiter.dto.RecruiterSearchRequest;
import com.pdms.recruiter.entity.RecruiterProfile;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;

public final class RecruiterSpecification {
    private RecruiterSpecification() {}

    public static Specification<RecruiterProfile> from(RecruiterSearchRequest request) {
        return (root, query, cb) -> {
            var filters = new ArrayList<Predicate>();
            if (request.companyId() != null) {
                filters.add(cb.equal(root.get("company").get("id"), request.companyId()));
            }
            if (request.search() != null) {
                var term = cb.lower(cb.literal(request.search()));
                filters.add(cb.or(
                        cb.gt(cb.locate(cb.lower(root.get("user").get("email")), term), 0),
                        cb.gt(cb.locate(cb.lower(root.get("company").get("name")), term), 0),
                        cb.gt(cb.locate(cb.lower(root.get("designation")), term), 0)
                ));
            }
            return cb.and(filters.toArray(Predicate[]::new));
        };
    }
}
