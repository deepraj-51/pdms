package com.pdms.common.docs;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.*;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.*;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.HandlerMethod;

import java.math.BigDecimal;
import java.util.*;

@Component
@Profile("(local | test) & !prod")
final class OperationDocumentation implements OperationCustomizer {
    private static final Set<String> PUBLIC = Set.of("Auth_login","Auth_setupPassword","Password_forgot","Password_reset");
    private static final Set<String> CREATED = Set.of("Student_createStudent","User_createUser","Company_createCompany",
            "Recruiter_createRecruiter","Auth_createInvitation","Offer_issue","Drive_create","Branch_create","Round_create");

    @Override
    public Operation customize(Operation op, HandlerMethod handler) {
        String group = handler.getBeanType().getSimpleName().replace("Controller", "");
        String method = handler.getMethod().getName();
        String id = group + "_" + method;
        op.setOperationId(id);
        boolean open = PUBLIC.contains(id);
        op.setSecurity(open ? List.of() : List.of(new SecurityRequirement().addList(OpenApiConfig.BEARER)));
        String access = open ? "Public." : access(handler);
        op.setDescription(access + (op.getDescription() == null ? "" : " " + op.getDescription()));
        boolean upload = id.equals("Student_importStudents") || id.equals("Round_upload");
        boolean csv = method.equals("export") || method.endsWith("Csv") || id.equals("Round_template");
        if (upload) {
            var form = new ObjectSchema().addProperty("file", new StringSchema().format("binary")).addRequiredItem("file");
            String instructions = id.equals("Student_importStudents")
                    ? "UTF-8 CSV with email,rollNo,fullName,branchCode,batchYear,cgpa,backlogs. Default limit 1000 students."
                    : "UTF-8 CSV with applicationId,result. Use PASSED, FAILED or ABSENT. Maximum 1000 rows.";
            op.setRequestBody(new RequestBody().required(true).description(instructions)
                    .content(content("multipart/form-data", form)));
            if (op.getParameters() != null) op.setParameters(op.getParameters().stream()
                    .filter(p -> !"file".equals(p.getName())).toList());
        }
        queryParameters(op, group);
        var responses = op.getResponses();
        String code = CREATED.contains(id) ? "201" : id.equals("Password_forgot") ? "202"
                : Set.of("Auth_setupPassword","Password_reset","Password_change","Round_delete").contains(id) ? "204" : "200";
        var success = responses.getOrDefault(code, responses.getOrDefault("200", new ApiResponse()));
        if (!code.equals("200")) responses.remove("200");
        success.setDescription(switch (code) {
            case "201" -> "Created";
            case "202" -> "Recovery request acknowledged without disclosing account status";
            case "204" -> "Completed without a response body";
            default -> "Success";
        });
        if (code.equals("204") || id.equals("Auth_createInvitation")) success.setContent(null);
        if (csv) {
            success.setContent(content("text/csv", new StringSchema().format("binary")));
            success.addHeaderObject("Content-Disposition", new Header().description("CSV attachment filename")
                    .schema(new StringSchema()));
        }
        if (id.equals("User_createUser")) {
            success.addHeaderObject("Location", new Header().description("URL of the new account").schema(new StringSchema()));
        }
        if (id.equals("Application_applicants") || id.equals("Offer_drive")) {
            success.setContent(content("application/json", ref(id.equals("Offer_drive") ? "DriveOffers" : "DriveApplicants")));
        }
        responses.put(code, success);
        if (id.equals("Application_apply")) {
            success.setDescription("Withdrawn application reactivated");
            responses.put("201", new ApiResponse().description("Application created").content(success.getContent()));
        }
        boolean write = !handler.hasMethodAnnotation(GetMapping.class);
        if (write || op.getParameters() != null) error(responses, "400", "Invalid input or parameter");
        if (!open || id.equals("Auth_login")) error(responses, "401", "Invalid credentials or missing, stale or expired JWT");
        if (!open) {
            error(responses, "403", "Insufficient permissions or inactive account");
            if ((op.getParameters() != null && op.getParameters().stream().anyMatch(p -> "path".equals(p.getIn())))
                    || access.startsWith("STUDENT") || access.startsWith("COMPANY_RECRUITER")
                    || Set.of("Student_createStudent","Recruiter_createRecruiter","Drive_create","User_getCurrentUser").contains(id)) {
                error(responses, "404", "Requested resource or profile not found");
            }
        }
        if (write && !open) error(responses, "409", id.equals("Application_apply")
                ? "Conflict or failed eligibility. Inspect reasons." : "Duplicate record or business rule conflict");
        if (upload) error(responses, "413", "Upload exceeds configured limits");
        if (op.getRequestBody() != null) error(responses, "415", "Unsupported request content type");
        if (group.equals("Auth") || group.equals("Password")) {
            error(responses, "429", "Attempt limit exceeded");
            responses.get("429").addHeaderObject("Retry-After", new Header().description("Seconds until retry")
                    .schema(new IntegerSchema()));
        }
        error(responses, "500", "Unexpected server error");
        error(responses, "503", "Required service unavailable");
        return op;
    }

    private static String access(HandlerMethod handler) {
        var rule = handler.getMethodAnnotation(PreAuthorize.class);
        if (rule == null) rule = handler.getBeanType().getAnnotation(PreAuthorize.class);
        if (rule == null || rule.value().equals("isAuthenticated()")) return "Authenticated account.";
        if (rule.value().contains("hasAnyRole")) return "TPO_ADMIN or COMPANY_RECRUITER assigned to this drive.";
        if (rule.value().contains("STUDENT")) return "STUDENT, own records only.";
        if (rule.value().contains("COMPANY_RECRUITER")) return "COMPANY_RECRUITER, own account and assigned drives.";
        return "TPO_ADMIN only.";
    }

    private static void queryParameters(Operation op, String group) {
        if (op.getParameters() == null) return;
        for (var p : op.getParameters()) {
            if (!"query".equals(p.getIn()) || p.getSchema() == null) continue;
            var schema = p.getSchema();
            switch (p.getName()) {
                case "page" -> {
                    schema.setDefault(0);
                    schema.setMinimum(BigDecimal.ZERO);
                    p.setDescription("Zero-based page number");
                }
                case "size" -> {
                    schema.setDefault(20);
                    schema.setMinimum(BigDecimal.ONE);
                    schema.setMaximum(BigDecimal.valueOf(100));
                    p.setDescription("Records per page");
                }
                case "search" -> p.setDescription("Optional search text");
                case "direction" -> {
                    schema.setDefault(Set.of("Offer","Application","AuditLog").contains(group) ? "desc" : "asc");
                    p.setDescription("Sort direction, asc or desc");
                }
                case "sortBy" -> schema.setDefault(switch (group) {
                    case "Application" -> "appliedAt";
                    case "Offer" -> "offeredAt";
                    case "Report" -> "rollNo";
                    case "Branch" -> "code";
                    default -> "id";
                });
            }
        }
    }

    private static Schema<?> ref(String name) {
        return new Schema<>().$ref("#/components/schemas/" + name);
    }

    private static Content content(String type, Schema<?> schema) {
        return new Content().addMediaType(type, new MediaType().schema(schema));
    }

    private static void error(ApiResponses responses, String code, String description) {
        responses.put(code, new ApiResponse().description(description)
                .content(content("application/problem+json", ref("ProblemDetail"))));
    }
}
