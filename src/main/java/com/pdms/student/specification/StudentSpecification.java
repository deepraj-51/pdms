package com.pdms.student.specification;

import com.pdms.student.dto.StudentSearchRequest;
import com.pdms.student.entity.Student;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class StudentSpecification {

    private StudentSpecification() {
    }

    public static Specification<Student> from(StudentSearchRequest request) {
        return (root, query, cb) -> {
            List<Predicate> filters = new ArrayList<>();

            if (request.search() != null) {
                // LOCATE treats '%' and '_' as literal characters, even in roll numbers.
                var term = cb.lower(cb.literal(request.search()));
                filters.add(cb.or(
                        cb.gt(cb.locate(cb.lower(root.get("fullName")), term), 0),
                        cb.gt(cb.locate(cb.lower(root.get("rollNo")), term), 0)
                ));
            }
            if (request.branchCode() != null) {
                filters.add(cb.equal(root.get("branch").get("code"), request.branchCode()));
            }
            if (request.batchYear() != null) {
                filters.add(cb.equal(root.get("batchYear"), request.batchYear()));
            }
            if (request.verified() != null) {
                filters.add(cb.equal(root.get("verified"), request.verified()));
            }

            return cb.and(filters.toArray(Predicate[]::new));
        };
    }
}
