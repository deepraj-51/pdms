package com.pdms.student.dto;

/** CSV record numbers include the header at row 1. */
public record StudentImportError(int rowNumber, String field, String message) {
    public StudentImportError {
        if (rowNumber < 2) {
            throw new IllegalArgumentException("Student data starts at row 2");
        }
        if (field == null || field.isBlank() || message == null || message.isBlank()) {
            throw new IllegalArgumentException("An import error requires a field and message");
        }
    }
}
