package com.pdms.audit.repository;

import com.pdms.audit.dto.AuditResponse.*;
import com.pdms.audit.dto.AuditSearchRequest;
import com.pdms.common.dto.PageResponse;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.ZoneId;
import java.util.*;

@Repository
public class AuditLogQueryRepository {
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final String ACTOR = """
            CASE WHEN a.user_id IS NOT NULL THEN 'USER'
                 WHEN a.entity_type='USER' AND a.action='PASSWORD_RESET_REQUESTED' THEN 'ANONYMOUS'
                 WHEN a.entity_type='OFFER' AND a.action='OFFER_EXPIRED' THEN 'SYSTEM'
                 ELSE 'UNKNOWN' END
            """;
    private static final String COLUMNS = """
            SELECT a.id, a.user_id, u.email, a.action, a.entity_type, a.entity_id, a.created_at,
            """ + ACTOR + " AS actor_type";
    private static final String FROM = " FROM audit_logs a LEFT JOIN users u ON u.id=a.user_id";
    private final NamedParameterJdbcTemplate jdbc;

    public AuditLogQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Event(Summary summary, String json) {}

    public Optional<Event> find(long id) {
        return jdbc.query(COLUMNS + ", a.details" + FROM + " WHERE a.id=:id", Map.of("id", id),
                (rs, row) -> new Event(summary(rs), rs.getString("details"))).stream().findFirst();
    }

    public PageResponse<Summary> list(AuditSearchRequest request) {
        var clauses = new ArrayList<String>();
        var args = new HashMap<String,Object>();
        if (request.search() != null) {
            clauses.add("(strpos(lower(u.email),lower(:search))>0 OR strpos(lower(a.action),lower(:search))>0)");
            args.put("search", request.search());
        }
        if (request.actorId() != null) {
            clauses.add("a.user_id=:actor");
            args.put("actor", request.actorId());
        }
        if (request.actorType() != null) {
            clauses.add(ACTOR + "=:kind");
            args.put("kind", request.actorType());
        }
        if (request.entityType() != null) {
            clauses.add("a.entity_type=:entity");
            args.put("entity", request.entityType());
        }
        if (request.entityId() != null) {
            clauses.add("a.entity_id=:target");
            args.put("target", request.entityId());
        }
        if (request.action() != null) {
            clauses.add("a.action=:action");
            args.put("action", request.action());
        }
        if (request.fromDate() != null) {
            clauses.add("a.created_at>=:start");
            args.put("start", request.fromDate().atStartOfDay(ZONE).toOffsetDateTime());
        }
        if (request.toDate() != null) {
            clauses.add("a.created_at<:end");
            args.put("end", request.toDate().plusDays(1).atStartOfDay(ZONE).toOffsetDateTime());
        }
        String source = FROM + (clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses));
        long total = jdbc.queryForObject("SELECT count(*)" + source, args, Long.class);
        String order = "asc".equals(request.direction()) ? " ASC" : " DESC";
        var page = PageRequest.of(request.page(), request.size());
        args.put("limit", page.getPageSize());
        args.put("offset", page.getOffset());
        var rows = jdbc.query(COLUMNS + source + " ORDER BY a.created_at" + order + ", a.id" + order
                + " LIMIT :limit OFFSET :offset", args, (rs, row) -> summary(rs));
        return PageResponse.from(new PageImpl<>(rows, page, total));
    }

    public Options options() {
        return new Options(
                jdbc.queryForList("SELECT DISTINCT action FROM audit_logs ORDER BY action", Map.of(), String.class),
                jdbc.queryForList("SELECT DISTINCT entity_type FROM audit_logs ORDER BY entity_type", Map.of(), String.class),
                List.of("USER", "ANONYMOUS", "SYSTEM", "UNKNOWN"));
    }

    private static Summary summary(ResultSet rs) throws SQLException {
        return new Summary(rs.getLong("id"), rs.getObject("user_id", Long.class), rs.getString("email"),
                rs.getString("actor_type"), rs.getString("action"), rs.getString("entity_type"),
                rs.getLong("entity_id"), rs.getTimestamp("created_at").toInstant());
    }
}
