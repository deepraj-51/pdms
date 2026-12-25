package com.pdms.eligibility.service;

import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.eligibility.domain.EligibilityContext;
import com.pdms.eligibility.domain.EligibilityContext.StudentFacts;
import com.pdms.eligibility.domain.EligibilityEngine;
import com.pdms.eligibility.dto.EligibilityResponse;
import com.pdms.eligibility.dto.StudentDriveSearchRequest;
import com.pdms.eligibility.repository.EligibilityRepository;
import com.pdms.student.entity.Student;
import com.pdms.student.repository.StudentRepository;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class EligibilityService {
    private final StudentRepository students;
    private final CurrentUserService currentUser;
    private final EligibilityRepository repository;

    public EligibilityService(StudentRepository students, CurrentUserService currentUser,
                              EligibilityRepository repository) {
        this.students = students;
        this.currentUser = currentUser;
        this.repository = repository;
    }

    public EligibilityResponse checkMine(long driveId) {
        return check(currentStudent(), driveId, true);
    }

    public EligibilityResponse checkStudent(long studentId, long driveId) {
        return check(facts(students.findById(studentId)), driveId, false);
    }

    private EligibilityResponse check(StudentFacts student, long driveId, boolean publishedOnly) {
        var context = context(student, driveId, publishedOnly);
        return EligibilityResponse.from(context.drive(), EligibilityEngine.evaluate(context));
    }

    public EligibilityContext forApplication(Student lockedStudent, long driveId) {
        return context(facts(Optional.of(lockedStudent)), driveId, true);
    }

    private EligibilityContext context(StudentFacts student, long driveId, boolean publishedOnly) {
        var drive = repository.findDrive(student, driveId)
                .filter(d -> !publishedOnly || d.published())
                .orElseThrow(() -> new ResourceNotFoundException("Drive not found"));
        return new EligibilityContext(student, drive, Instant.now().truncatedTo(ChronoUnit.MICROS));
    }

    public PageResponse<EligibilityResponse> availableDrives(StudentDriveSearchRequest request) {
        var student = currentStudent();
        var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var page = PageRequest.of(request.page(), request.size());
        if (request.eligible() == null) {
            long total = repository.countAvailable(now, request.search());
            try (var candidates = repository.available(student, now, request, page)) {
                var rows = candidates.map(drive -> EligibilityResponse.from(drive,
                        EligibilityEngine.evaluate(new EligibilityContext(student, drive, now)))).toList();
                return PageResponse.from(new PageImpl<>(rows, page, total));
            }
        }
        var content = new ArrayList<EligibilityResponse>();
        long matches = 0;
        // Apply the same rules as the detail endpoint before counting and slicing the page.
        try (var candidates = repository.available(student, now, request, Pageable.unpaged())) {
            var iterator = candidates.iterator();
            while (iterator.hasNext()) {
                var drive = iterator.next();
                var result = EligibilityEngine.evaluate(new EligibilityContext(student, drive, now));
                if (request.eligible() != result.eligible()) {
                    continue;
                }
                if (matches >= page.getOffset() && content.size() < page.getPageSize()) {
                    content.add(EligibilityResponse.from(drive, result));
                }
                matches++;
            }
        }
        return PageResponse.from(new PageImpl<>(content, page, matches));
    }

    private StudentFacts currentStudent() {
        return facts(students.findByUser_Id(currentUser.getCurrentUserId()));
    }

    private StudentFacts facts(Optional<Student> profile) {
        var student = profile.orElseThrow(() -> new ResourceNotFoundException("Student profile not found"));
        return new StudentFacts(student.getId(), student.getBranch().getId(), student.isVerified(),
                student.getBatchYear(), student.getCgpa(), student.getBacklogs(),
                repository.highestOffer(student.getId()));
    }
}
