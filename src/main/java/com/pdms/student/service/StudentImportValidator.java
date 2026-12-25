package com.pdms.student.service;

import com.pdms.student.dto.StudentImportError;
import com.pdms.student.repository.StudentImportLookup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

@Service
public class StudentImportValidator {
    private final StudentImportLookup lookup;

    public StudentImportValidator(StudentImportLookup lookup) {
        this.lookup = lookup;
    }

    @Transactional(readOnly = true)
    public StudentCsvParser.Result validate(StudentCsvParser.Result parsed) {
        if (parsed.rows().isEmpty()) {
            return parsed;
        }

        // Count first so even the first conflicting record is flagged.
        var emailCounts = new HashMap<String, Integer>();
        var rollCounts = new HashMap<String, Integer>();
        var codes = new HashSet<String>();
        for (var row : parsed.rows()) {
            var data = row.data();
            emailCounts.merge(data.email().toLowerCase(Locale.ROOT), 1, Integer::sum);
            rollCounts.merge(data.rollNo(), 1, Integer::sum);
            codes.add(data.branchCode().toUpperCase(Locale.ROOT));
        }

        var emails = lookup.existingEmails(emailCounts.keySet());
        var rolls = lookup.existingRollNumbers(rollCounts.keySet());
        var branches = lookup.existingBranchCodes(codes);
        var valid = new ArrayList<StudentCsvParser.ParsedRow>();
        var errors = new ArrayList<>(parsed.errors());
        for (var row : parsed.rows()) {
            int number = row.rowNumber();
            var data = row.data();
            String email = data.email().toLowerCase(Locale.ROOT);
            int before = errors.size();
            if (emails.contains(email)) {
                errors.add(new StudentImportError(number, "email", "Email already exists"));
            } else if (emailCounts.get(email) > 1) {
                errors.add(new StudentImportError(number, "email", "Duplicate email in CSV"));
            }
            if (rolls.contains(data.rollNo())) {
                errors.add(new StudentImportError(number, "rollNo", "Roll number already exists"));
            } else if (rollCounts.get(data.rollNo()) > 1) {
                errors.add(new StudentImportError(number, "rollNo", "Duplicate roll number in CSV"));
            }
            if (!branches.contains(data.branchCode().toUpperCase(Locale.ROOT))) {
                errors.add(new StudentImportError(number, "branchCode", "Branch not found"));
            }
            if (errors.size() == before) {
                valid.add(row);
            }
        }
        errors.sort(Comparator.comparingInt(StudentImportError::rowNumber));
        return new StudentCsvParser.Result(valid, errors);
    }
}
