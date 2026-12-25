package com.pdms.student.service;

import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.exception.ConflictException;
import com.pdms.student.dto.StudentImportError;
import com.pdms.student.dto.StudentImportResponse;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Comparator;

@Service
public class StudentImportService {
    private final StudentCsvParser parser;
    private final StudentImportValidator validator;
    private final StudentImportRowService rowService;

    public StudentImportService(StudentCsvParser parser, StudentImportValidator validator,
                                StudentImportRowService rowService) {
        this.parser = parser;
        this.validator = validator;
        this.rowService = rowService;
    }

    public StudentImportResponse importStudents(MultipartFile file) {
        var validated = validator.validate(parser.parse(file));
        var errors = new ArrayList<>(validated.errors());
        int successfulRows = 0;

        for (var row : validated.rows()) {
            try {
                // The separate row transaction has committed when this call returns.
                rowService.importRow(row.data());
                successfulRows++;
            } catch (ConflictException ex) {
                errors.add(new StudentImportError(row.rowNumber(), "branchCode", ex.getMessage()));
            } catch (ResourceNotFoundException ex) {
                errors.add(new StudentImportError(row.rowNumber(), "branchCode", "Branch not found"));
            } catch (DataIntegrityViolationException ex) {
                errors.add(constraintError(row.rowNumber(), ex));
            }
        }

        errors.sort(Comparator.comparingInt(StudentImportError::rowNumber));
        return new StudentImportResponse(successfulRows, errors);
    }

    private StudentImportError constraintError(int rowNumber, DataIntegrityViolationException ex) {
        // A concurrent write can invalidate the earlier batch checks.
        if (ex.getCause() instanceof ConstraintViolationException violation) {
            String constraint = violation.getConstraintName();
            if ("uq_users_email_lower".equals(constraint)) {
                return new StudentImportError(rowNumber, "email", "Email already exists");
            }
            if ("students_roll_no_key".equals(constraint)) {
                return new StudentImportError(rowNumber, "rollNo", "Roll number already exists");
            }
            if ("fk_students_branch".equals(constraint)) {
                return new StudentImportError(rowNumber, "branchCode", "Branch not found");
            }
        }
        return new StudentImportError(rowNumber, "row", "Student data violates a database constraint");
    }
}
