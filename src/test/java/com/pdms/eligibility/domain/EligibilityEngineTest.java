package com.pdms.eligibility.domain;

import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.entity.DriveType;
import com.pdms.eligibility.domain.EligibilityContext.DriveFacts;
import com.pdms.eligibility.domain.EligibilityContext.StudentFacts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.pdms.eligibility.domain.EligibilityReason.Code.*;
import static org.junit.jupiter.api.Assertions.*;

class EligibilityEngineTest {
    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");
    private static final Instant FUTURE = NOW.plusSeconds(1);

    private StudentFacts student(BigDecimal offer) {
        return new StudentFacts(1, 2, true, (short) 2028, new BigDecimal("7.5"), 1, offer);
    }

    private DriveFacts drive(DriveStatus status, Instant deadline, String application) {
        return new DriveFacts(3, "Example", "Engineer", DriveType.FULL_TIME, new BigDecimal("7.00"),
                status, deadline, true, true, (short) 2028, new BigDecimal("7.50"), 1, true, application);
    }

    private EligibilityResult check(StudentFacts student, DriveFacts drive) {
        return EligibilityEngine.evaluate(new EligibilityContext(student, drive, NOW));
    }

    @Test
    void acceptsExactAcademicLimitsWithNoPreviousOffer() {
        assertTrue(check(student(null), drive(DriveStatus.OPEN, FUTURE, null)).eligible());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 1})
    void deadlineIsExclusive(int seconds) {
        var result = check(student(null), drive(DriveStatus.OPEN, NOW.plusSeconds(seconds), null));
        assertEquals(seconds > 0, result.eligible());
        if (!result.eligible()) {
            assertEquals(DEADLINE_PASSED, result.reasons().getFirst().code());
        }
    }

    @ParameterizedTest
    @EnumSource(value = DriveStatus.class, names = "OPEN", mode = EnumSource.Mode.EXCLUDE)
    void rejectsEveryOtherStatus(DriveStatus status) {
        var result = check(student(null), drive(status, FUTURE, null));
        assertEquals(DRIVE_NOT_OPEN, result.reasons().getFirst().code());
    }

    @ParameterizedTest
    @CsvSource({
            "FULL_TIME,7.00,true,false",
            "FULL_TIME,7.01,true,true",
            "FULL_TIME,6.99,true,false",
            "INTERN_PLUS_FTE,7.00,true,false",
            "INTERN_PLUS_FTE,7.01,true,true",
            "FULL_TIME,4.00,false,true",
            "INTERNSHIP,,true,true"
    })
    void appliesStrictThresholdOnlyWhenRelevant(DriveType type, BigDecimal ctc, boolean enabled, boolean eligible) {
        var target = new DriveFacts(3, "Example", "Engineer", type, ctc, DriveStatus.OPEN, FUTURE, true,
                true, (short) 2028, BigDecimal.ZERO, 1, enabled, null);
        var result = check(student(new BigDecimal("4.00")), target);
        assertEquals(eligible, result.eligible());
        if (!eligible) {
            assertEquals(PLACEMENT_POLICY_FAILED, result.reasons().getFirst().code());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPLIED", "SHORTLISTED", "SELECTED", "REJECTED", "WITHDRAWN"})
    void onlyWithdrawalPermitsReapplication(String status) {
        var result = check(student(null), drive(DriveStatus.OPEN, FUTURE, status));
        assertEquals(status.equals("WITHDRAWN"), result.eligible());
    }

    @Test
    void collectsAllNineIndependentFailures() {
        var profile = new StudentFacts(1, 2, false, (short) 2027, new BigDecimal("7.49"), 2, BigDecimal.TEN);
        var target = new DriveFacts(3, "Example", "Engineer", DriveType.FULL_TIME, BigDecimal.TEN,
                DriveStatus.CLOSED, NOW, true, false, (short) 2028, new BigDecimal("7.50"), 1, true, "APPLIED");
        var result = check(profile, target);
        assertFalse(result.eligible());
        assertEquals(List.of(STUDENT_NOT_VERIFIED, DRIVE_NOT_OPEN, DEADLINE_PASSED, BRANCH_NOT_ELIGIBLE,
                        BATCH_MISMATCH, CGPA_BELOW_MINIMUM, BACKLOG_LIMIT_EXCEEDED, PLACEMENT_POLICY_FAILED,
                        ALREADY_APPLIED),
                result.reasons().stream().map(EligibilityReason::code).toList());
    }
}
