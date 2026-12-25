package com.pdms.student.service;

import com.pdms.common.exception.BadRequestException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.student.dto.StudentImportError;
import com.pdms.student.repository.StudentImportLookup;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StudentImportServiceTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private final StudentImportLookup lookup = mock(StudentImportLookup.class);
    private final StudentImportRowService rows = mock(StudentImportRowService.class);
    private final StudentImportService service = new StudentImportService(
            new StudentCsvParser(FACTORY.getValidator(), 10), new StudentImportValidator(lookup), rows);

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    private MockMultipartFile csv(String data) {
        String header = "email,rollNo,fullName,branchCode,batchYear,cgpa,backlogs\n";
        return new MockMultipartFile("file", (header + data).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void combinesFailuresInCsvOrderAndCountsOnlyCommittedRows() {
        when(lookup.existingBranchCodes(anySet())).thenReturn(Set.of("IT"));
        when(lookup.existingRollNumbers(anySet())).thenReturn(Set.of("R3"));
        doThrow(new ResourceNotFoundException("Branch not found"))
                .when(rows).importRow(argThat(row -> row.rollNo().equals("R2")));

        var result = service.importStudents(csv("""
                a@example.com,R1,A,IT,2027,8,0
                b@example.com,R2,B,IT,2027,8,0
                c@example.com,R3,C,XYZ,2027,8,0
                too,few
                d@example.com,R4,D,IT,2027,8,0
                """));

        assertEquals(5, result.totalRows());
        assertEquals(2, result.successfulRows());
        assertEquals(3, result.failedRows());
        assertEquals(List.of(
                new StudentImportError(3, "branchCode", "Branch not found"),
                new StudentImportError(4, "rollNo", "Roll number already exists"),
                new StudentImportError(4, "branchCode", "Branch not found"),
                new StudentImportError(5, "row", "Expected 7 columns")), result.errors());
        verify(rows, times(3)).importRow(any());
    }

    @ParameterizedTest
    @CsvSource({"uq_users_email_lower,email", "students_roll_no_key,rollNo",
            "fk_students_branch,branchCode", "unknown,row"})
    void mapsLateConflictsWithoutExposingDatabaseDetails(String constraint, String field) {
        when(lookup.existingBranchCodes(anySet())).thenReturn(Set.of("IT"));
        var cause = mock(ConstraintViolationException.class);
        when(cause.getConstraintName()).thenReturn(constraint);
        doThrow(new DataIntegrityViolationException("internal SQL", cause)).doNothing()
                .when(rows).importRow(any());

        var result = service.importStudents(csv("""
                a@example.com,R1,A,IT,2027,8,0
                b@example.com,R2,B,IT,2027,8,0
                """));
        assertEquals(1, result.successfulRows());
        assertEquals(1, result.errors().size());
        assertEquals(2, result.errors().getFirst().rowNumber());
        assertEquals(field, result.errors().getFirst().field());
        assertFalse(result.errors().getFirst().message().contains("internal SQL"));
    }

    @Test
    void invalidFileFailsBeforeAnyWrite() {
        assertThrows(BadRequestException.class, () -> service.importStudents(csv("")));
        verifyNoInteractions(rows);
    }

    @Test
    void databaseOutageIsNotReportedAsBadStudentData() {
        when(lookup.existingBranchCodes(anySet())).thenReturn(Set.of("IT"));
        doThrow(new DataAccessResourceFailureException("offline")).when(rows).importRow(any());
        assertThrows(DataAccessResourceFailureException.class,
                () -> service.importStudents(csv("a@example.com,R1,A,IT,2027,8,0\n")));
    }
}
