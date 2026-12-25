package com.pdms.application.service;

import com.pdms.application.dto.ApplicationSearchRequest;
import com.pdms.application.repository.ApplicationFilters;
import com.pdms.application.repository.ApplicationRepository;
import jakarta.persistence.EntityManager;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.Writer;
import java.util.function.Supplier;

@Service
public class ApplicationExportService {
    private final ApplicationRepository applications;
    private final ApplicationQueryService queries;
    private final EntityManager entities;

    public ApplicationExportService(ApplicationRepository applications, ApplicationQueryService queries,
                                    EntityManager entities) {
        this.applications = applications;
        this.queries = queries;
        this.entities = entities;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void export(Long driveId, ApplicationSearchRequest request, Supplier<Writer> output) throws IOException {
        queries.requireDrive(driveId);
        var spec = ApplicationFilters.drive(driveId, request, false, true);
        var page = PageRequest.of(0, 500, ApplicationFilters.sort(request, false));
        var csv = new CSVPrinter(output.get(), CSVFormat.RFC4180);
        csv.printRecord("RollNo", "FullName", "Email", "Branch", "Batch", "CGPA", "Backlogs", "Status");
        while (true) {
            var results = applications.findAll(spec, page);
            for (var application : results) {
                var student = application.getStudent();
                csv.printRecord(safe(student.getRollNo()), safe(student.getFullName()), safe(student.getUser().getEmail()),
                        safe(student.getBranch().getCode()), student.getBatchYear(), student.getCgpa(),
                        student.getBacklogs(), application.getStatus());
            }
            entities.clear();
            if (results.isLast()) {
                break;
            }
            page = page.next();
        }
        csv.flush();
    }

    // CSV quoting alone does not stop spreadsheet applications from evaluating formulas.
    private String safe(String value) {
        String text = value.stripLeading();
        if ((!text.isEmpty() && "=+-@＝＋－＠".indexOf(text.charAt(0)) >= 0)
                || value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")) {
            return "'" + value;
        }
        return value;
    }
}
