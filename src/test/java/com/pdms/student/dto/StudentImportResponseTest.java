package com.pdms.student.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StudentImportResponseTest {
    @Test
    void countsEachFailedRowOnceAndSerializesEveryFieldError() {
        var response = new StudentImportResponse(1, List.of(
                new StudentImportError(2, "email", "Invalid email"),
                new StudentImportError(2, "cgpa", "CGPA cannot exceed 10"),
                new StudentImportError(4, "rollNo", "Duplicate roll number")));

        var mapper = new ObjectMapper();
        assertEquals(mapper.readTree("""
                {"totalRows":3,"successfulRows":1,"failedRows":2,"errors":[
                  {"rowNumber":2,"field":"email","message":"Invalid email"},
                  {"rowNumber":2,"field":"cgpa","message":"CGPA cannot exceed 10"},
                  {"rowNumber":4,"field":"rollNo","message":"Duplicate roll number"}
                ]}
                """), mapper.readTree(mapper.writeValueAsString(response)));
    }

    @Test
    void successfulImportHasNoFailedRows() {
        var response = new StudentImportResponse(5, List.of());
        assertEquals(5, response.totalRows());
        assertEquals(0, response.failedRows());
    }

    @Test
    void rejectsInvalidCountsAndIncompleteErrors() {
        assertThrows(IllegalArgumentException.class, () -> new StudentImportResponse(-1, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new StudentImportError(1, "email", "Invalid"));
        assertThrows(IllegalArgumentException.class, () -> new StudentImportError(2, " ", "Invalid"));
        assertThrows(IllegalArgumentException.class, () -> new StudentImportError(2, "email", null));
    }
}
