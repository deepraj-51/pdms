package com.pdms.student.service;

import com.pdms.common.exception.BadRequestException;
import com.pdms.student.dto.StudentCsvRow;
import com.pdms.student.dto.StudentImportError;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Component
public class StudentCsvParser {
    private static final List<String> HEADERS = List.of(
            "email", "rollNo", "fullName", "branchCode", "batchYear", "cgpa", "backlogs");
    private static final CSVFormat FORMAT = CSVFormat.RFC4180.builder()
            .setHeader().setSkipHeaderRecord(true).setTrim(true)
            // Validate all header mistakes together before accessing any columns by name.
            .setAllowMissingColumnNames(true).setDuplicateHeaderMode(DuplicateHeaderMode.ALLOW_ALL).get();

    private final Validator validator;
    private final int maxRows;

    public StudentCsvParser(Validator validator, @Value("${app.student-import.max-rows}") int maxRows) {
        if (maxRows < 1) {
            throw new IllegalArgumentException("Student import row limit must be positive");
        }
        this.validator = validator;
        this.maxRows = maxRows;
    }

    public record ParsedRow(int rowNumber, StudentCsvRow data) {}

    public record Result(List<ParsedRow> rows, List<StudentImportError> errors) {
        public Result {
            rows = List.copyOf(rows);
            errors = List.copyOf(errors);
        }
    }

    public Result parse(MultipartFile file) {
        if (file.isEmpty()) {
            throw new BadRequestException("CSV file is empty");
        }
        try (var reader = new BufferedReader(new InputStreamReader(
                file.getInputStream(), StandardCharsets.UTF_8.newDecoder()))) {
            // Some spreadsheet exports prefix the first header with a UTF-8 BOM.
            reader.mark(1);
            if (reader.read() != '\uFEFF') {
                reader.reset();
            }
            try (CSVParser parser = FORMAT.parse(reader)) {
                List<String> headers = parser.getHeaderNames();
                if (headers.size() != HEADERS.size() || !headers.containsAll(HEADERS)) {
                    throw invalidHeader();
                }
                return readRows(parser);
            }
        } catch (IOException | UncheckedIOException ex) {
            throw new BadRequestException("Cannot read CSV. Check UTF-8 encoding and quoted fields.");
        }
    }

    private BadRequestException invalidHeader() {
        return new BadRequestException("CSV must contain each header exactly once: " + String.join(", ", HEADERS));
    }

    private Result readRows(CSVParser parser) {
        List<ParsedRow> rows = new ArrayList<>();
        List<StudentImportError> errors = new ArrayList<>();
        int count = 0;
        for (CSVRecord record : parser) {
            if (++count > maxRows) {
                throw new BadRequestException("CSV exceeds the limit of " + maxRows + " student rows");
            }
            int rowNumber = count + 1;
            if (!record.isConsistent()) {
                errors.add(new StudentImportError(rowNumber, "row", "Expected " + HEADERS.size() + " columns"));
                continue;
            }

            Map<String, String> problems = new LinkedHashMap<>();
            var row = new StudentCsvRow(record.get("email"), record.get("rollNo"), record.get("fullName"),
                    record.get("branchCode"),
                    number(record, "batchYear", Short::valueOf, "Expected a whole year", problems),
                    number(record, "cgpa", StudentCsvParser::decimal, "Expected a decimal number", problems),
                    number(record, "backlogs", Integer::valueOf, "Expected a whole number", problems));
            // Keep the conversion error instead of reporting that the same value is missing.
            for (var violation : validator.validate(row)) {
                problems.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage());
            }
            if (problems.isEmpty()) {
                rows.add(new ParsedRow(rowNumber, row));
            } else {
                problems.forEach((field, message) -> errors.add(new StudentImportError(rowNumber, field, message)));
            }
        }
        if (count == 0) {
            throw new BadRequestException("CSV must contain at least one student row");
        }
        return new Result(rows, errors);
    }

    private static BigDecimal decimal(String value) {
        if (value.indexOf('e') >= 0 || value.indexOf('E') >= 0) {
            throw new NumberFormatException("Use plain decimal notation");
        }
        return new BigDecimal(value);
    }

    private static <T> T number(CSVRecord record, String field, Function<String, T> convert,
                                String message, Map<String, String> problems) {
        String value = record.get(field);
        if (value.isBlank()) {
            return null;
        }
        try {
            return convert.apply(value);
        } catch (NumberFormatException ex) {
            problems.put(field, message);
            return null;
        }
    }
}
