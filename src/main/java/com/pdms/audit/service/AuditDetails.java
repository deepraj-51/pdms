package com.pdms.audit.service;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import java.util.*;

@Component
final class AuditDetails {
    private static final Map<String,String> FIELDS = Map.of(
            "STUDENT", "studentId branchCode batchYear cgpa backlogs verified verifiedByUserId verifiedAt",
            "BRANCH", "id code name active createdAt updatedAt",
            "COMPANY", "id name websiteHost websiteChanged",
            "RECRUITER", "id userId companyId designation",
            "DRIVE", "id companyId companyName jobRole driveType ctcLpa batchYear minCgpa maxBacklogs "
                    + "apply2nMinus1Rule deadline status acceptingApplications createdByUserId updatedByUserId createdAt updatedAt",
            "APPLICATION", "id driveId companyName jobRole ctcLpa status appliedAt withdrawnAt roundId result",
            "ROUND", "id driveId name seqNo scheduledAt status startedAt completedAt participants",
            "OFFER", "id applicationId driveId companyName jobRole offerType ctcLpa monthlyStipend status "
                    + "offeredAt responseDeadline respondedAt expiredAt joiningDate",
            "REPORT", "report searchApplied sortBy direction");
    private final ObjectMapper mapper;

    AuditDetails(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    Map<String,Object> project(String type, String json) {
        if (!FIELDS.containsKey(type) || !(mapper.readValue(json, Object.class) instanceof Map<?,?> source)) {
            return Map.of();
        }
        var result = snapshot(type, source);
        for (String key : List.of("previous", "updated")) {
            if (source.get(key) instanceof Map<?,?> value) {
                result.put(key, snapshot(type, value));
            }
        }
        switch (type) {
            case "ROUND" -> {
                if (source.get("round") instanceof Map<?,?> round) {
                    result.put("round", snapshot(type, round));
                }
                if (source.get("changes") instanceof List<?> changes) {
                    result.put("changes", changes.stream().filter(Map.class::isInstance)
                            .map(entry -> scalars((Map<?,?>) entry, "applicationId previous updated")).toList());
                }
            }
            case "REPORT" -> nested(result, source, "filters", "batchYear branchCode");
            case "APPLICATION" -> {
                if (source.get("eligibility") instanceof Map<?,?> context) {
                    var facts = scalars(context, "now");
                    nested(facts, context, "student", "studentId branchId verified batchYear cgpa backlogs highestOfferLpa");
                    nested(facts, context, "drive", "driveId companyName jobRole driveType ctcLpa status deadline "
                            + "published branchAllowed batchYear minCgpa maxBacklogs apply2nMinus1Rule applicationStatus");
                    result.put("eligibility", facts);
                }
            }
        }
        return result;
    }

    private static Map<String,Object> snapshot(String type, Map<?,?> source) {
        var result = scalars(source, FIELDS.get(type));
        if (type.equals("DRIVE")) {
            if (source.get("branchCodes") instanceof List<?> codes) {
                result.put("branchCodes", codes.stream().filter(String.class::isInstance).toList());
            }
            if (source.get("recruiterIds") instanceof List<?> ids) {
                result.put("recruiterIds", ids.stream().filter(Number.class::isInstance).toList());
            }
        }
        return result;
    }

    private static void nested(Map<String,Object> target, Map<?,?> source, String key, String fields) {
        if (source.get(key) instanceof Map<?,?> value) {
            target.put(key, scalars(value, fields));
        }
    }

    // Never pass arbitrary child objects through an approved scalar field.
    private static Map<String,Object> scalars(Map<?,?> source, String fields) {
        Map<String,Object> result = new LinkedHashMap<>();
        for (String field : fields.split(" ")) {
            Object value = source.get(field);
            if (value instanceof String || value instanceof Number || value instanceof Boolean) {
                result.put(field, value);
            }
        }
        return result;
    }
}
