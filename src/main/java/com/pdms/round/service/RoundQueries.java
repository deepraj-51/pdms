package com.pdms.round.service;

import com.pdms.application.repository.ApplicationRepository;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.drive.repository.DriveRepository;
import com.pdms.round.dto.RoundDtos.*;
import com.pdms.round.entity.*;
import com.pdms.round.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.List;

@Service
@Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
public class RoundQueries {
    private final RoundAccess access;
    private final RoundRepository rounds;
    private final Participants participants;
    private final ApplicationRepository applications;
    private final DriveRepository drives;

    public RoundQueries(RoundAccess access, RoundRepository rounds, Participants participants,
                        ApplicationRepository applications, DriveRepository drives) {
        this.access = access;
        this.rounds = rounds;
        this.participants = participants;
        this.applications = applications;
        this.drives = drives;
    }

    public List<Details> list(long drive) {
        access.staff(drive, false);
        if (!drives.existsById(drive)) throw new ResourceNotFoundException("Drive not found");
        return rounds.findByDriveIdOrderBySeqNo(drive).stream().map(Round::details).toList();
    }

    public Details get(long id) {
        var details = rounds.findById(id).orElseThrow(() -> new ResourceNotFoundException("Round not found")).details();
        access.staff(details.driveId(), false);
        return details;
    }

    public List<Candidate> candidates(long id) {
        get(id);
        return participants.list(id).stream().map(Participants.Entry::candidate).toList();
    }

    public List<Result> results(long id) {
        get(id);
        return participants.list(id).stream().map(e -> new Result(e.id(), e.result())).toList();
    }

    public Summary stats(long id) {
        var round = get(id);
        var entries = participants.list(id);
        long passed = entries.stream().filter(e -> e.result()==Outcome.PASSED).count();
        long failed = entries.stream().filter(e -> e.result()==Outcome.FAILED).count();
        long absent = entries.stream().filter(e -> e.result()==Outcome.ABSENT).count();
        long pending = entries.size()-passed-failed-absent;
        return new Summary(id, round.name(), round.status(), entries.size(), passed, failed, absent, pending,
                round.status()==RoundStatus.IN_PROGRESS && pending==0);
    }

    public List<Progress> history(long application) {
        long user = access.student();
        applications.findByIdAndStudent_User_Id(application, user)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));
        return participants.mine(user, application, null);
    }

    public Progress published(long round) {
        return participants.mine(access.student(), null, round).stream().filter(p -> p.result()!=null)
                .findFirst().orElseThrow(() -> new ResourceNotFoundException("Published result not found"));
    }
}
