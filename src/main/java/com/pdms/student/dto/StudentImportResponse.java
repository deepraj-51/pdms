package com.pdms.student.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record StudentImportResponse(int successfulRows, List<StudentImportError> errors) {
    public StudentImportResponse {
        if (successfulRows < 0) {
            throw new IllegalArgumentException("Successful row count cannot be negative");
        }
        errors = List.copyOf(errors);
    }

    @JsonProperty
    public int failedRows() {
        return (int) errors.stream().mapToInt(StudentImportError::rowNumber).distinct().count();
    }

    @JsonProperty
    public int totalRows() {
        return successfulRows + failedRows();
    }
}
