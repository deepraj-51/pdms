package com.pdms.student.service;

import com.pdms.common.exception.BadRequestException;
import com.pdms.student.dto.StudentImportError;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class StudentCsvParserTest {
    private static final String HEADER = "email,rollNo,fullName,branchCode,batchYear,cgpa,backlogs\n";
    private static final String VALID = "a@example.com,001,Alex,CSE,2027,8.50,0\n";
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private final StudentCsvParser parser = new StudentCsvParser(FACTORY.getValidator(), 2);

    @AfterAll
    static void closeValidatorFactory() {
        FACTORY.close();
    }

    private StudentCsvParser.Result parse(String csv) {
        return parser.parse(new MockMultipartFile("file", csv.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void mapsReorderedHeadersAndHandlesBomQuotedCommasAndLeadingZeros() {
        var result = parse("\uFEFFrollNo,email,fullName,branchCode,batchYear,cgpa,backlogs\r\n"
                + "001, a@example.com ,\"Sharma, Rahul\",CSE,2027,8.50,0\r\n");
        assertTrue(result.errors().isEmpty());
        var first = result.rows().getFirst();
        assertEquals(2, first.rowNumber());
        assertEquals("001", first.data().rollNo());
        assertEquals("a@example.com", first.data().email());
        assertEquals("Sharma, Rahul", first.data().fullName());
        assertEquals((short) 2027, first.data().batchYear());
        assertEquals(new BigDecimal("8.50"), first.data().cgpa());
        assertEquals(0, first.data().backlogs());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "email,rollNo,fullName,branchCode,batchYear,cgpa",
            "email,rollNo,fullName,branchCode,batchYear,cgpa,backlogs,role",
            "email,rollNo,fullName,branchCode,batchYear,cgpa,cgpa",
            "email,rollNo,fullName,,batchYear,cgpa,backlogs",
            "email,rollNo,name,branchCode,batchYear,cgpa,backlogs"
    })
    void rejectsInvalidHeaders(String header) {
        var error = assertThrows(BadRequestException.class, () -> parse(header + "\n" + VALID));
        assertTrue(error.getMessage().contains("header"));
    }

    @Test
    void reportsConversionAndValidationErrorsOnceAndKeepsNextRow() {
        var result = parse(HEADER + "invalid,002,Alex,CSE,99999,abc,1.5\n" + VALID);
        assertEquals(1, result.rows().size());
        assertEquals(3, result.rows().getFirst().rowNumber());
        assertEquals(4, result.errors().size());
        assertTrue(result.errors().stream().allMatch(error -> error.rowNumber() == 2));
        assertEquals(java.util.List.of("backlogs", "batchYear", "cgpa", "email"),
                result.errors().stream().map(StudentImportError::field).sorted().toList());
    }

    @Test
    void delegatesBlankAndOutOfRangeValuesToDtoValidation() {
        var result = parse(HEADER + "a@example.com,001,Alex,CSE,,10.01,-1\n");
        assertTrue(result.rows().isEmpty());
        assertEquals(3, result.errors().size());
        assertTrue(result.errors().contains(new StudentImportError(2, "batchYear", "Batch year is required")));
    }

    @Test
    void countsInvalidRecordsTowardLimitAndExcludesHeader() {
        var result = parse(HEADER + "too,few\n" + VALID);
        assertEquals("row", result.errors().getFirst().field());
        assertEquals(3, result.rows().getFirst().rowNumber());
        var error = assertThrows(BadRequestException.class, () -> parse(HEADER + "too,few\n" + VALID + VALID));
        assertTrue(error.getMessage().contains("limit of 2"));
    }

    @Test
    void rejectsEmptyHeaderOnlyAndUnclosedQuotedFiles() {
        assertThrows(BadRequestException.class, () -> parse(""));
        assertThrows(BadRequestException.class, () -> parse(HEADER));
        assertThrows(BadRequestException.class, () -> parse(HEADER + VALID + "\"unclosed"));
    }
}
