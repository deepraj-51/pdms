package com.pdms.student.repository;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Repository
public class StudentImportLookup {
    private final NamedParameterJdbcTemplate jdbc;

    public StudentImportLookup(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Set<String> existingEmails(Set<String> emails) {
        return matches("SELECT lower(email) FROM users WHERE lower(email) IN (:keys)", emails);
    }

    public Set<String> existingRollNumbers(Set<String> rollNumbers) {
        return matches("SELECT roll_no FROM students WHERE roll_no IN (:keys)", rollNumbers);
    }

    public Set<String> existingBranchCodes(Set<String> codes) {
        return matches("SELECT code FROM branches WHERE code IN (:keys)", codes);
    }

    private Set<String> matches(String sql, Set<String> keys) {
        if (keys.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.queryForList(sql, Map.of("keys", keys), String.class));
    }
}
