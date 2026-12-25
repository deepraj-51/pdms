package com.pdms.round.service;

import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.common.exception.ConflictException;
import com.pdms.drive.entity.DriveStatus;
import com.pdms.notification.repository.NotificationOutbox;
import com.pdms.round.dto.RoundDtos.*;
import com.pdms.round.entity.*;
import com.pdms.round.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.*;

@Service
@Transactional
public class RoundService {
    private final RoundAccess access;
    private final RoundRepository rounds;
    private final Participants participants;
    private final AuditLogRepository audit;
    private final NotificationOutbox outbox;
    private final ObjectMapper json;

    public RoundService(RoundAccess access, RoundRepository rounds, Participants participants,
                        AuditLogRepository audit, NotificationOutbox outbox, ObjectMapper json) {
        this.access = access;
        this.rounds = rounds;
        this.participants = participants;
        this.audit = audit;
        this.outbox = outbox;
        this.json = json;
    }

    private List<Details> plan(long drive) {
        return rounds.findByDriveIdOrderBySeqNo(drive).stream().map(Round::details).toList();
    }

    private void configurable(long drive) {
        if (plan(drive).stream().anyMatch(r -> r.status()!=RoundStatus.SCHEDULED))
            throw new ConflictException("Round plan is locked after selection begins");
    }

    public Details create(long drive, Configuration request) {
        access.lock(drive);
        long actor = access.staff(drive, true);
        configurable(drive);
        var result = rounds.saveAndFlush(new Round(drive, request)).details();
        audit.roundChange(actor, result.id(), "ROUND_CREATED", json.writeValueAsString(result));
        return result;
    }

    public Details update(long id, Configuration request) {
        var edit = access.edit(id, true);
        var before = edit.round().details();
        configurable(before.driveId());
        edit.round().configure(request);
        var after = edit.round().details();
        if (!before.equals(after)) {
            rounds.flush();
            audit.roundChange(edit.actor(), id, "ROUND_UPDATED",
                    json.writeValueAsString(Map.of("previous", before, "updated", after)));
        }
        return after;
    }

    public void delete(long id) {
        var edit = access.edit(id, true);
        var details = edit.round().details();
        configurable(details.driveId());
        rounds.delete(edit.round());
        audit.roundChange(edit.actor(), id, "ROUND_DELETED", json.writeValueAsString(details));
    }

    public Details start(long id) {
        var edit = access.edit(id, true);
        if (edit.drive().getStatus()!=DriveStatus.CLOSED)
            throw new ConflictException("Close applications before selection");
        var details = edit.round().details();
        Long previous = null;
        for (var item : plan(details.driveId())) {
            if (item.id()==id) break;
            if (item.status()!=RoundStatus.COMPLETED) throw new ConflictException("Publish earlier rounds first");
            previous = item.id();
        }
        edit.round().start();
        rounds.flush();
        participants.freeze(details, previous);
        var entries = participants.list(id);
        for (var entry : entries) {
            outbox.enqueueRound(id, entry.userId(), details.driveId(), "ROUND_STARTED",
                    description(edit) + "\nScheduled (UTC): " + details.scheduledAt() + "\nVenue: " + details.venue()
                            + "\n" + Objects.toString(details.instructions(), ""));
        }
        var started = edit.round().details();
        audit.roundChange(edit.actor(), id, "ROUND_STARTED",
                json.writeValueAsString(Map.of("round", started, "participants", entries.size())));
        return started;
    }

    private String description(RoundAccess.Edit edit) {
        return edit.round().details().name() + " — " + edit.drive().getJobRole()
                + " at " + edit.drive().getCompany().getName();
    }

    public Details publish(long id) {
        var edit = access.edit(id, true);
        edit.round().requireActive();
        var details = edit.round().details();
        var entries = participants.list(id);
        if (entries.stream().anyMatch(e -> e.result()==null))
            throw new ConflictException("Record a result for every candidate before publication");
        boolean last = plan(details.driveId()).getLast().id()==id;
        for (var entry : entries) {
            boolean selected = last && entry.result()==Outcome.PASSED;
            String next = switch (entry.result()) {
                case PASSED -> selected ? "SELECTED" : "SHORTLISTED";
                case ABSENT, FAILED -> "REJECTED";
            };
            participants.advance(entry.id(), entry.status(), next);
            audit.insertApplicationChange(edit.actor(), entry.id(), "ROUND_RESULT_PUBLISHED",
                    json.writeValueAsString(Map.of("roundId", id, "result", entry.result(),
                            "previous", Map.of("status", entry.status()), "updated", Map.of("status", next))));
            outbox.enqueueRound(id, entry.userId(), details.driveId(),
                    selected ? "ROUND_SELECTED" : "ROUND_" + entry.result(),
                    description(edit) + "\nResult: " + entry.result() + "\nApplication status: " + next);
        }
        edit.round().publish(edit.actor());
        var completed = edit.round().details();
        audit.roundChange(edit.actor(), id, "ROUND_PUBLISHED", json.writeValueAsString(completed));
        return completed;
    }
}
