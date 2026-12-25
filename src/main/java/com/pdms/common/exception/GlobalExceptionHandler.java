package com.pdms.common.exception;

import com.pdms.application.exception.ApplicationEligibilityException;
import com.pdms.common.web.ApiProblems;
import com.pdms.round.service.ResultCsv;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.*;

import java.util.LinkedHashMap;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handle(Exception error, HttpServletRequest request) {
        var body = ApiProblems.decorate(problem(error),request);
        var response = ResponseEntity.status(body.getStatus());
        if (error instanceof ErrorResponse web) response.headers(web.getHeaders());
        if (body.getStatus()>=500) {
            log.error("Request failed status={} exceptionType={}",body.getStatus(),error.getClass().getSimpleName());
        }
        return response.contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }

    private ProblemDetail problem(Exception error) {
        return switch (error) {
            case ApplicationEligibilityException ex -> ex.getBody();
            case ResultCsv.InvalidRows ex -> ex.getBody();
            case MethodArgumentNotValidException ex -> validation(ex);
            case BadRequestException ex -> problem(HttpStatus.BAD_REQUEST,ex.getMessage());
            case ResourceNotFoundException ex -> problem(HttpStatus.NOT_FOUND,ex.getMessage());
            case ConflictException ex -> problem(HttpStatus.CONFLICT,ex.getMessage());
            case DataIntegrityViolationException ex -> problem(HttpStatus.CONFLICT,
                    "The operation conflicts with existing database data");
            case AccessDeniedException ex -> problem(HttpStatus.FORBIDDEN,"Access denied");
            case InternalAuthenticationServiceException ex -> unavailable();
            case AuthenticationException ex -> problem(HttpStatus.UNAUTHORIZED,"Invalid email or password");
            case MaxUploadSizeExceededException ex -> problem(HttpStatus.PAYLOAD_TOO_LARGE,"Upload exceeds the configured limit");
            case MultipartException ex -> problem(HttpStatus.BAD_REQUEST,"Invalid multipart upload");
            case HttpMessageNotReadableException ex -> problem(HttpStatus.BAD_REQUEST,"Malformed or invalid request body");
            case MethodArgumentTypeMismatchException ex -> problem(HttpStatus.BAD_REQUEST,"Invalid request parameter");
            case DataAccessResourceFailureException ex -> unavailable();
            case TransientDataAccessResourceException ex -> unavailable();
            case TransactionException ex -> unavailable();
            case ErrorResponse ex -> {
                HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
                yield status==null ? unexpected() : problem(status,status.getReasonPhrase());
            }
            default -> unexpected();
        };
    }

    private ProblemDetail validation(MethodArgumentNotValidException ex) {
        var errors = new LinkedHashMap<String,String>();
        for (var field : ex.getFieldErrors()) {
            String message = field.isBindingFailure() ? "Invalid value" : field.getDefaultMessage();
            errors.putIfAbsent(field.getField(),message==null ? "Invalid value" : message);
        }
        var body = problem(HttpStatus.BAD_REQUEST,"Request validation failed");
        body.setTitle("Validation Error");
        body.setProperty("errors",errors);
        return body;
    }

    private ProblemDetail unavailable() {
        return problem(HttpStatus.SERVICE_UNAVAILABLE,"Service temporarily unavailable");
    }

    private ProblemDetail unexpected() {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR,"Unexpected server error");
    }

    private ProblemDetail problem(HttpStatus status,String detail) {
        return ProblemDetail.forStatusAndDetail(status,detail);
    }
}
