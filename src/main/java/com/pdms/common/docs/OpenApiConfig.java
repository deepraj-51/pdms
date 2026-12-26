package com.pdms.common.docs;

import com.pdms.application.dto.ApplicantResponse;
import com.pdms.application.dto.RecruiterApplicantResponse;
import com.pdms.common.dto.PageResponse;
import com.pdms.eligibility.domain.EligibilityReason;
import com.pdms.offer.dto.OfferDtos;
import com.pdms.round.service.ResultCsv;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.*;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.*;
import org.springframework.core.ResolvableType;

import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
@Profile("(local | test) & !prod")
public class OpenApiConfig {
    static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI placementApi() {
        var components = new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                .description("Paste only accessToken from login. Sign in again after password or status changes."));
        var problems = new ObjectSchema().description("Problem details with request correlation and optional validation errors.")
                .addProperty("type", new StringSchema()).addProperty("title", new StringSchema())
                .addProperty("status", new IntegerSchema()).addProperty("detail", new StringSchema())
                .addProperty("instance", new StringSchema()).addProperty("requestId", new StringSchema())
                .addProperty("timestamp", new DateTimeSchema())
                .addProperty("errors", new ComposedSchema()
                        .addOneOfItem(new ObjectSchema().additionalProperties(new StringSchema()))
                        .addOneOfItem(new ArraySchema().items(model(components, ResultCsv.RowError.class))))
                .addProperty("reasons", new ArraySchema().items(model(components, EligibilityReason.class)));
        components.addSchemas("ProblemDetail", problems);
        pages(components, "DriveApplicants", ApplicantResponse.class, RecruiterApplicantResponse.class);
        pages(components, "DriveOffers", OfferDtos.Details.class, OfferDtos.RecruiterView.class);
        return new OpenAPI().components(components).info(new Info().title("Placement Drive Management System")
                .version("1.0.0").description("Interactive PDMS API reference. Try it out sends real requests. "
                        + "Use test accounts. Pages start at zero. Date filters use Asia/Kolkata. "
                        + "Monetary CTC values are in lakhs per annum."));
    }

    private static Schema<?> model(Components components, java.lang.reflect.Type type) {
        var resolved = ModelConverters.getInstance(true).readAllAsResolvedSchema(type);
        resolved.referencedSchemas.forEach(components::addSchemas);
        return resolved.schema;
    }

    private static void pages(Components components, String name, Class<?> admin, Class<?> recruiter) {
        var variants = new ComposedSchema();
        // Empty pages match both schemas, so oneOf would incorrectly reject them.
        for (var item : List.of(admin, recruiter)) {
            var type = ResolvableType.forClassWithGenerics(PageResponse.class, item).getType();
            variants.addAnyOfItem(model(components, type));
        }
        components.addSchemas(name, variants);
    }

    @Bean
    OpenApiCustomizer schemaDocumentation() {
        return api -> api.getComponents().getSchemas().forEach((name, schema) -> {
            Map<String, Schema> fields = schema.getProperties();
            if (fields == null) return;
            if (name.equals("Rename")) fields.remove("code");
            if (name.equals("Configuration")) schema.addRequiredItem("seqNo");
            fields.forEach((key, field) -> {
                if ("string".equals(field.getType()) && schema.getRequired() != null
                        && schema.getRequired().contains(key) && Integer.valueOf(0).equals(field.getMinLength())) {
                    field.setMinLength(1);
                }
                if (List.of("password", "currentPassword", "newPassword", "token").contains(key)) {
                    field.setWriteOnly(true);
                    field.setFormat("password");
                    if (key.equals("token")) {
                        field.setDescription("Single-use code from the corresponding invitation or recovery email.");
                    } else if (key.equals("newPassword") || name.equals("SetupPasswordRequest")) {
                        field.setDescription("At least 12 characters and at most 72 UTF-8 bytes.");
                        field.setMinLength(12);
                        field.setMaxLength(72);
                    }
                }
                switch (key) {
                    case "role" -> {
                        if (name.equals("CreateUserRequest")) {
                            field.setEnum(List.of("STUDENT", "TPO_ADMIN", "COMPANY_RECRUITER"));
                        }
                    }
                    case "email" -> field.setExample("user@example.invalid");
                    case "userId", "companyId", "seqNo" -> field.setExample(1);
                    case "website" -> field.setExample("https://example.org");
                    case "branchCodes" -> field.setExample(List.of("CSE"));
                    case "code" -> {
                        if (name.equals("BranchRequest")) field.setExample("CSE");
                    }
                    case "responseDeadline", "deadline" -> field.setDescription("ISO 8601 timestamp with a time zone. New deadlines must be in the future.");
                    case "fullName" -> field.setExample("Sample Student");
                    case "rollNo" -> field.setExample("CSE-2028-014");
                    case "branchCode" -> field.setExample("CSE");
                    case "cgpa" -> field.setExample(8.75);
                    case "batchYear" -> field.setExample(2028);
                    case "ctcLpa" -> field.setDescription("Annual compensation in lakhs of INR.");
                    case "accessToken" -> field.setDescription("Short-lived bearer JWT. Keep it private.");
                    case "expiresIn" -> field.setDescription("Lifetime in seconds.");
                }
            });
        });
    }
}
