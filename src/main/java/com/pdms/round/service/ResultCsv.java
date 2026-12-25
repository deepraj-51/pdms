package com.pdms.round.service;

import com.pdms.round.dto.RoundDtos.Result;
import com.pdms.round.entity.Outcome;
import com.pdms.common.exception.BadRequestException;
import org.apache.commons.csv.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class ResultCsv {
    private ResultCsv() {}
    public record RowError(long row, String field, String message) {}

    public static class InvalidRows extends ErrorResponseException {
        InvalidRows(List<RowError> errors) {
            super(HttpStatus.BAD_REQUEST);
            setDetail("No results saved. Correct the invalid CSV rows.");
            getBody().setProperty("errors", errors);
        }
    }

    public static Map<Long, Outcome> parse(MultipartFile file, Set<Long> candidates) {
        if (file.isEmpty() || file.getSize()>1_048_576) throw new BadRequestException("Upload a CSV up to 1 MiB");
        var errors = new ArrayList<RowError>();
        var results = new LinkedHashMap<Long, Outcome>();
        var seen = new HashSet<Long>();
        try (var input = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8.newDecoder()));
             var parser = CSVFormat.RFC4180.parse(input)) {
            for (var row : parser) {
                long n = row.getRecordNumber();
                if (n==1) {
                    if (row.size()!=2 || !row.get(0).replaceFirst("^\uFEFF", "").strip().equals("applicationId")
                            || !row.get(1).strip().equals("result"))
                        throw new BadRequestException("Expected header applicationId,result");
                    continue;
                }
                if (n>1001) throw new BadRequestException("Maximum 1000 results per upload");
                if (row.size()!=2) {
                    errors.add(new RowError(n,"row","Expected two columns"));
                    continue;
                }
                long id;
                try {
                    id = Long.parseLong(row.get(0).strip());
                } catch (NumberFormatException ex) {
                    errors.add(new RowError(n,"applicationId","Invalid application ID"));
                    continue;
                }
                if (!seen.add(id)) errors.add(new RowError(n,"applicationId","Duplicate application"));
                if (!candidates.contains(id)) errors.add(new RowError(n,"applicationId","Not a participant"));
                try {
                    results.put(id, Outcome.valueOf(row.get(1).strip().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ex) {
                    errors.add(new RowError(n,"result","Expected PASSED, FAILED or ABSENT"));
                }
            }
        } catch (IOException | UncheckedIOException ex) {
            throw new BadRequestException("Malformed UTF-8 CSV");
        }
        if (!errors.isEmpty()) throw new InvalidRows(errors);
        if (results.isEmpty()) throw new BadRequestException("At least one result is required");
        return results;
    }

    public static String write(List<Result> rows, boolean template) {
        var output = new StringBuilder();
        try (var csv = new CSVPrinter(output, CSVFormat.RFC4180)) {
            csv.printRecord("applicationId","result");
            for (var row : rows) csv.printRecord(row.applicationId(), template ? null : row.result());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return output.toString();
    }
}
