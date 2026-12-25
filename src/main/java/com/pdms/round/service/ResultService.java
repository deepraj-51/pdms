package com.pdms.round.service;

import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.common.exception.BadRequestException;
import com.pdms.round.dto.RoundDtos.*;
import com.pdms.round.entity.*;
import com.pdms.round.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.util.*;

@Service
@Transactional
public class ResultService {
    private final RoundAccess access;
    private final Participants participants;
    private final ResultRepository results;
    private final AuditLogRepository audit;
    private final ObjectMapper json;

    public ResultService(RoundAccess access, Participants participants, ResultRepository results,
                         AuditLogRepository audit, ObjectMapper json) {
        this.access = access;
        this.participants = participants;
        this.results = results;
        this.audit = audit;
        this.json = json;
    }

    public Result record(long round, long application, Outcome result) {
        var edit = access.edit(round, false);
        edit.round().requireActive();
        if (!participants.contains(round, application))
            throw new BadRequestException("Application is not a participant");
        save(edit, Map.of(application, result));
        return new Result(application, result);
    }

    public Imported upload(long round, MultipartFile file) {
        var edit = access.edit(round, false);
        edit.round().requireActive();
        var ids = new HashSet<Long>();
        participants.list(round).forEach(e -> ids.add(e.id()));
        var validated = ResultCsv.parse(file, ids);
        return new Imported(validated.size(), save(edit, validated));
    }

    private record Change(long applicationId, Outcome previous, Outcome updated) {}

    private int save(RoundAccess.Edit edit, Map<Long, Outcome> changes) {
        var details = edit.round().details();
        var existing = new HashMap<Long, RoundResult>();
        results.findByRoundIdAndApplicationIdIn(details.id(), changes.keySet())
                .forEach(r -> existing.put(r.getApplicationId(), r));
        var log = new ArrayList<Change>();
        changes.forEach((id, outcome) -> {
            var result = existing.computeIfAbsent(id, key -> new RoundResult(details.id(), details.driveId(), key));
            if (result.getResult()==outcome) return;
            log.add(new Change(id, result.getResult(), outcome));
            result.record(outcome, edit.actor());
            results.save(result);
        });
        if (!log.isEmpty()) audit.roundChange(edit.actor(), details.id(), "ROUND_RESULTS_EDITED",
                json.writeValueAsString(Map.of("changes", log)));
        return log.size();
    }
}
