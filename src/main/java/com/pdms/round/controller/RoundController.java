package com.pdms.round.controller;

import com.pdms.round.dto.RoundDtos.*;
import com.pdms.round.service.*;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class RoundController {
    private static final String ADMIN = "hasRole('TPO_ADMIN')";
    private static final String STAFF = "hasAnyRole('TPO_ADMIN','COMPANY_RECRUITER')";
    private static final String STUDENT = "hasRole('STUDENT')";
    private final RoundService commands;
    private final RoundQueries queries;
    private final ResultService results;

    public RoundController(RoundService commands, RoundQueries queries, ResultService results) {
        this.commands = commands;
        this.queries = queries;
        this.results = results;
    }

    @PostMapping("/drives/{drive:\\d+}/rounds")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public Details create(@PathVariable long drive, @Valid @RequestBody Configuration request) {
        return commands.create(drive, request);
    }

    @GetMapping("/drives/{drive:\\d+}/rounds")
    @PreAuthorize(STAFF)
    public List<Details> list(@PathVariable long drive) {
        return queries.list(drive);
    }

    @GetMapping("/rounds/{id:\\d+}")
    @PreAuthorize(STAFF)
    public Details get(@PathVariable long id) {
        return queries.get(id);
    }

    @PutMapping("/rounds/{id:\\d+}")
    @PreAuthorize(ADMIN)
    public Details update(@PathVariable long id, @Valid @RequestBody Configuration request) {
        return commands.update(id, request);
    }

    @DeleteMapping("/rounds/{id:\\d+}")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        commands.delete(id);
    }

    @PutMapping("/rounds/{id:\\d+}/start")
    @PreAuthorize(ADMIN)
    public Details start(@PathVariable long id) {
        return commands.start(id);
    }

    @PutMapping("/rounds/{id:\\d+}/publish")
    @PreAuthorize(ADMIN)
    public Details publish(@PathVariable long id) {
        return commands.publish(id);
    }

    @GetMapping("/rounds/{id:\\d+}/candidates")
    @PreAuthorize(STAFF)
    public List<Candidate> candidates(@PathVariable long id) {
        return queries.candidates(id);
    }

    @GetMapping("/rounds/{id:\\d+}/stats")
    @PreAuthorize(STAFF)
    public Summary stats(@PathVariable long id) {
        return queries.stats(id);
    }

    @PutMapping("/rounds/{id:\\d+}/results/{application:\\d+}")
    @PreAuthorize(STAFF)
    public Result record(@PathVariable long id, @PathVariable long application, @Valid @RequestBody ResultRequest request) {
        return results.record(id, application, request.result());
    }

    @GetMapping("/rounds/{id:\\d+}/results")
    @PreAuthorize(STAFF)
    public List<Result> results(@PathVariable long id) {
        return queries.results(id);
    }

    @PostMapping(value="/rounds/{id:\\d+}/results/import", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(STAFF)
    public Imported upload(@PathVariable long id, @RequestParam("file") MultipartFile file) {
        return results.upload(id, file);
    }

    @GetMapping("/rounds/{id:\\d+}/results/template")
    @PreAuthorize(STAFF)
    public ResponseEntity<String> template(@PathVariable long id) {
        return csv(id, true);
    }

    @GetMapping("/rounds/{id:\\d+}/results/export")
    @PreAuthorize(STAFF)
    public ResponseEntity<String> export(@PathVariable long id) {
        return csv(id, false);
    }

    @GetMapping("/students/me/applications/{application:\\d+}/rounds")
    @PreAuthorize(STUDENT)
    public List<Progress> history(@PathVariable long application) {
        return queries.history(application);
    }

    @GetMapping("/students/me/rounds/{id:\\d+}/result")
    @PreAuthorize(STUDENT)
    public Progress published(@PathVariable long id) {
        return queries.published(id);
    }

    private ResponseEntity<String> csv(long id, boolean template) {
        var body = ResultCsv.write(queries.results(id), template);
        String suffix = template ? "template" : "results";
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=round-" + id + "-" + suffix + ".csv")
                .body(body);
    }
}
