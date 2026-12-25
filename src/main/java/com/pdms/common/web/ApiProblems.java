package com.pdms.common.web;

import jakarta.servlet.http.*;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;

@Component
public class ApiProblems {
    private final ObjectMapper mapper;

    public ApiProblems(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public static ProblemDetail decorate(ProblemDetail body, HttpServletRequest request) {
        body.setProperty("timestamp",Instant.now());
        body.setProperty("requestId",request.getAttribute(RequestTraceFilter.HEADER));
        try {
            body.setInstance(URI.create(request.getRequestURI()));
        } catch (IllegalArgumentException ignored) {
            body.setInstance(URI.create("/"));
        }
        return body;
    }

    public void write(HttpServletRequest request,HttpServletResponse response,HttpStatus status,String message)
            throws IOException {
        if (response.isCommitted()) return;
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        if (status==HttpStatus.UNAUTHORIZED) response.setHeader(HttpHeaders.WWW_AUTHENTICATE,"Bearer");
        response.getOutputStream().write(mapper.writeValueAsBytes(
                decorate(ProblemDetail.forStatusAndDetail(status,message),request)));
    }
}
