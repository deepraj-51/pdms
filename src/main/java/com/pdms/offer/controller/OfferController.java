package com.pdms.offer.controller;

import com.pdms.common.dto.PageResponse;
import com.pdms.offer.dto.OfferDtos.*;
import com.pdms.offer.service.OfferService;
import com.pdms.offer.service.OfferQueries;
import com.pdms.user.entity.Role;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1")
public class OfferController {
    private static final String ADMIN = "hasRole('TPO_ADMIN')";
    private static final String STAFF = "hasAnyRole('TPO_ADMIN','COMPANY_RECRUITER')";
    private static final String STUDENT = "hasRole('STUDENT')";
    private final OfferService commands;
    private final OfferQueries queries;

    public OfferController(OfferService commands, OfferQueries queries) {
        this.commands = commands;
        this.queries = queries;
    }

    @PostMapping("/applications/{id:\\d+}/offer")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public Details issue(@PathVariable long id, @Valid @RequestBody Issue request) {
        return commands.issue(id,request);
    }

    @GetMapping("/offers")
    @PreAuthorize(ADMIN)
    public PageResponse<Details> all(@Valid @ModelAttribute Search search) {
        return queries.all(search);
    }

    @GetMapping("/offers/{id:\\d+}")
    @PreAuthorize(ADMIN)
    public Details detail(@PathVariable long id) {
        return queries.detail(id,Role.TPO_ADMIN);
    }

    @PutMapping("/offers/{id:\\d+}/deadline")
    @PreAuthorize(ADMIN)
    public Details extend(@PathVariable long id, @Valid @RequestBody Extension request) {
        return commands.extend(id,request);
    }

    @GetMapping("/offers/stats")
    @PreAuthorize(ADMIN)
    public Stats stats() {
        return queries.globalStats();
    }

    @GetMapping("/drives/{id:\\d+}/offers")
    @PreAuthorize(STAFF)
    public PageResponse<?> drive(@PathVariable long id, @Valid @ModelAttribute Search search) {
        return queries.forDrive(id,search);
    }

    @GetMapping("/drives/{id:\\d+}/offers/stats")
    @PreAuthorize(STAFF)
    public Stats driveStats(@PathVariable long id) {
        return queries.driveStats(id);
    }

    @GetMapping("/students/me/offers")
    @PreAuthorize(STUDENT)
    public PageResponse<Details> mine(@Valid @ModelAttribute Search search) {
        return queries.mine(search);
    }

    @GetMapping("/students/me/offers/{id:\\d+}")
    @PreAuthorize(STUDENT)
    public Details ownDetail(@PathVariable long id) {
        return queries.detail(id,Role.STUDENT);
    }

    @PutMapping("/students/me/offers/{id:\\d+}/accept")
    @PreAuthorize(STUDENT)
    public Details accept(@PathVariable long id) {
        return commands.decide(id,true,null);
    }

    @PutMapping("/students/me/offers/{id:\\d+}/decline")
    @PreAuthorize(STUDENT)
    public Details decline(@PathVariable long id, @Valid @RequestBody(required=false) Decline request) {
        return commands.decide(id,false,request==null ? null : request.declineReason());
    }

    @GetMapping("/students/me/placement-summary")
    @PreAuthorize(STUDENT)
    public Summary summary() {
        return queries.summary();
    }

    @GetMapping("/offers/export")
    @PreAuthorize(ADMIN)
    public void export(@Valid @ModelAttribute Search search, HttpServletResponse response) throws IOException {
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition","attachment; filename=offers.csv");
        queries.export(search,new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8));
    }
}
