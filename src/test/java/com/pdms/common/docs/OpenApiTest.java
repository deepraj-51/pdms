package com.pdms.common.docs;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OpenApiTest {
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper mapper;
    MockMvc mvc;
    JsonNode document;

    @BeforeAll
    void load() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        var response = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse();
        document = mapper.readTree(response.getContentAsByteArray());
    }

    @Test
    void documentsAccountLinkingAndStudentPrivacy() {
        var schemas = document.at("/components/schemas");
        assertFalse(schemas.at("/CreateUserRequest/properties/role/enum").toString().contains("TPO_VOLUNTEER"));
        assertEquals(3, schemas.at("/CreateUserRequest/properties/role/enum").size());
        assertTrue(document.at("/paths/~1api~1v1~1users/get/parameters").toString().contains("profileConfigured"));
        for (String key : List.of("userId", "email", "active", "passwordConfigured")) {
            assertTrue(schemas.at("/AdminStudentResponse/properties").has(key));
            assertFalse(schemas.at("/StudentResponse/properties").has(key));
        }
    }

    @Test
    void matchesEveryMvcOperationAndOnlyBusinessRoutes() {
        Set<String> routes = new TreeSet<>();
        context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class)
                .getHandlerMethods().keySet().forEach(mapping -> {
                    for (String path : mapping.getPatternValues()) {
                        if (!path.startsWith("/api/v1/")) continue;
                        for (var method : mapping.getMethodsCondition().getMethods()) {
                            routes.add(method.name().toLowerCase(Locale.ROOT) + " " + path.replaceAll(":[^}]+}", "}"));
                        }
                    }
                });
        var actual = new TreeSet<String>();
        var ids = new HashSet<String>();
        var tags = new HashSet<String>();
        var publicPaths = Set.of("login","forgot-password","setup-password","reset-password");
        for (var path : document.path("paths").properties()) {
            for (var method : path.getValue().properties()) {
                var operation = method.getValue();
                String route = method.getKey()+" "+path.getKey();
                actual.add(route);
                assertTrue(ids.add(operation.path("operationId").asString()),route);
                assertFalse(operation.path("summary").asString("").isBlank(), route);
                assertFalse(operation.path("description").asString("").isBlank(), route);
                assertEquals(1,operation.path("tags").size(),route);
                tags.add(operation.path("tags").get(0).asString());
                boolean open = publicPaths.stream().anyMatch(p -> path.getKey().equals("/api/v1/auth/"+p));
                assertEquals(!open, operation.path("security").path(0).has("bearerAuth"), route);
                assertTrue(operation.path("responses").has("500"),route);
                assertTrue(operation.path("responses").properties().stream()
                        .anyMatch(entry -> entry.getKey().startsWith("2")),route);
                if ("get".equals(method.getKey())) assertFalse(operation.has("requestBody"), route);
            }
        }
        assertEquals(routes,actual);
        assertEquals(100,actual.size());
        assertEquals(15,tags.size(),tags.toString());
        assertEquals("bearer",document.at("/components/securitySchemes/bearerAuth/scheme").asString());
    }

    @Test
    void schemaReferencesResolveAndSensitiveInputsAreWriteOnly() {
        var refs = Pattern.compile("#/components/schemas/([^\\\"]+)").matcher(document.toString());
        var schemas = document.at("/components/schemas");
        while (refs.find()) assertTrue(schemas.has(refs.group(1)),refs.group(1));
        int secrets = 0;
        for (var schema : schemas.properties()) {
            for (var key : List.of("password","currentPassword","newPassword","token")) {
                var field = schema.getValue().path("properties").path(key);
                if (field.isMissingNode()) continue;
                assertTrue(field.path("writeOnly").asBoolean(),schema.getKey()+"."+key);
                secrets++;
            }
        }
        assertEquals(7,secrets);
        assertFalse(schemas.at("/Rename/properties").has("code"));
        assertEquals(12,schemas.at("/SetupPasswordRequest/properties/password/minLength").asInt());
        assertTrue(schemas.at("/OfferDetails/properties/responseDeadline").isObject());
        assertTrue(schemas.at("/RoundDetails/properties/seqNo").isObject());
        assertEquals(150,schemas.at("/CreateStudentRequest/properties/fullName/maxLength").asInt());
        assertEquals(2,schemas.at("/DriveApplicants/anyOf").size());
        assertEquals(2,schemas.at("/DriveOffers/anyOf").size());
    }

    JsonNode operation(String route,String verb) {
        return document.path("paths").path("/api/v1/"+route).path(verb);
    }

    @Test
    void documentsQueriesAndResponseCodes() {
        var names = new HashSet<String>();
        for (var param : operation("students","get").path("parameters")) {
            names.add(param.path("name").asString());
            if ("size".equals(param.path("name").asString())) assertEquals(100,param.at("/schema/maximum").asInt());
        }
        assertTrue(names.containsAll(List.of("page","size","sortBy","direction","search","verified")),names.toString());
        assertTrue(operation("students","post").path("responses").has("201"));
        assertTrue(operation("auth/login","post").at("/responses/429/headers/Retry-After").isObject());
        assertFalse(operation("auth/reset-password","post").at("/responses/204").has("content"));
        assertTrue(operation("drives/{driveId}/applications","post").path("responses").has("201"));
        assertTrue(operation("drives/{driveId}/applications","post").path("responses").has("200"));
        assertTrue(operation("auth/forgot-password","post").path("responses").has("202"));
    }

    @Test
    void multipartAndDownloads() {
        for (String path : List.of("students/import","rounds/{id}/results/import")) {
            var upload = operation(path,"post");
            assertEquals("binary",upload.at("/requestBody/content/multipart~1form-data/schema/properties/file/format").asString());
            assertTrue(upload.path("responses").has("413"));
        }
        int downloads = 0;
        for (var entry : document.path("paths").properties()) {
            if (entry.getKey().endsWith("/export") || entry.getKey().endsWith("/template")) {
                assertTrue(entry.getValue().at("/get/responses/200/content").has("text/csv"),entry.getKey());
                downloads++;
            }
        }
        assertEquals(10,downloads);
    }

    @Test
    void uiAssetsAndYamlAreAvailable() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/swagger-initializer.js")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/v3/api-docs"));
        mvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/api/v1/auth/login")));
    }

    @Test
    void productionAndBaseProfilesDisableBothDocsEndpoints() {
        for (var resource : List.of("application.yaml","application-prod.yaml")) {
            var yaml = new YamlPropertiesFactoryBean();
            yaml.setResources(new ClassPathResource(resource));
            var properties = yaml.getObject();
            for (String key : List.of("springdoc.api-docs.enabled","springdoc.swagger-ui.enabled")) {
                assertEquals("false",properties.getProperty(key));
            }
        }
    }
}
