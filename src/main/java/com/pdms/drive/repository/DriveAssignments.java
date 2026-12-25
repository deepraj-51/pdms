package com.pdms.drive.repository;

import com.pdms.common.exception.ConflictException;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.*;

@Repository
public class DriveAssignments {
    private final NamedParameterJdbcTemplate jdbc;

    public DriveAssignments(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<Long, List<Long>> forDrives(List<Long> driveIds) {
        Map<Long, List<Long>> result = new HashMap<>();
        if (!driveIds.isEmpty()) {
            jdbc.query("""
                    SELECT drive_id, recruiter_id FROM drive_recruiters
                    WHERE drive_id IN (:ids) ORDER BY recruiter_id
                    """, Map.of("ids", driveIds), (RowCallbackHandler) rs ->
                    result.computeIfAbsent(rs.getLong("drive_id"), key -> new ArrayList<>())
                            .add(rs.getLong("recruiter_id")));
        }
        return result;
    }

    public List<Long> forDrive(Long id) {
        return forDrives(List.of(id)).getOrDefault(id, List.of());
    }

    // Keep assigned_at intact for existing assignments.
    public void replace(Long driveId, Long companyId, List<Long> previous, Set<Long> requested) {
        var removed = new HashSet<>(previous);
        removed.removeAll(requested);
        if (!removed.isEmpty()) {
            jdbc.update("DELETE FROM drive_recruiters WHERE drive_id = :drive AND recruiter_id IN (:ids)",
                    Map.of("drive", driveId, "ids", removed));
        }
        var added = new HashSet<>(requested);
        added.removeAll(previous);
        if (!added.isEmpty()) {
            int inserted = jdbc.update("""
                    INSERT INTO drive_recruiters (drive_id, recruiter_id, company_id)
                    SELECT :drive, id, :company FROM recruiter_profiles WHERE id IN (:ids)
                    """, Map.of("drive", driveId, "company", companyId, "ids", added));
            if (inserted != added.size()) {
                throw new ConflictException("Recruiter list changed during assignment");
            }
        }
    }
}
