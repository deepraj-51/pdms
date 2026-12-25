package com.pdms.student.dto;

import com.pdms.user.dto.CreateUserRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class StudentCsvRowTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private final Validator validator = FACTORY.getValidator();

    @AfterAll
    static void closeValidatorFactory() {
        FACTORY.close();
    }

    @Test
    void matchesSingleAccountAndProfileValidationRules() {
        for (var field : StudentCsvRow.class.getRecordComponents()) {
            String name = field.getName();
            Class<?> source = name.equals("email") ? CreateUserRequest.class : CreateStudentRequest.class;
            assertEquals(constraints(source, name), constraints(StudentCsvRow.class, name), name);
        }
    }

    private Set<?> constraints(Class<?> type, String field) {
        return validator.getConstraintsForClass(type).getConstraintsForProperty(field)
                .getConstraintDescriptors().stream()
                .map(descriptor -> descriptor.getAnnotation())
                .collect(Collectors.toSet());
    }

    @Test
    void acceptsInclusiveAcademicLimits() {
        for (var row : new StudentCsvRow[]{
                new StudentCsvRow("a@example.com", "001", "A", "CSE", (short) 2000, BigDecimal.ZERO, 0),
                new StudentCsvRow("b@example.com", "002", "B", "IT", (short) 2200, new BigDecimal("10.00"), 1)
        }) {
            assertTrue(validator.validate(row).isEmpty());
        }
    }

    @Test
    void reportsAllInvalidFieldsTogether() {
        var row = new StudentCsvRow("invalid", " ", "A".repeat(151), "", (short) 1999,
                new BigDecimal("8.555"), -1);
        var fields = validator.validate(row).stream()
                .map(error -> error.getPropertyPath().toString()).collect(Collectors.toSet());
        assertEquals(Set.of("email", "rollNo", "fullName", "branchCode", "batchYear", "cgpa", "backlogs"),
                fields);
    }
}
