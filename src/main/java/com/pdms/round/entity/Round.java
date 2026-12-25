package com.pdms.round.entity;

import com.pdms.common.exception.ConflictException;
import com.pdms.round.dto.RoundDtos.*;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="rounds")
public class Round {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    private long driveId;
    private int seqNo;
    private String name;
    private Instant scheduledAt;
    private String venue;
    private String instructions;
    @Enumerated(EnumType.STRING)
    private RoundStatus status = RoundStatus.SCHEDULED;
    private Instant startedAt;
    private Instant completedAt;
    private Long publishedByUserId;

    protected Round() {}

    public Round(long driveId, Configuration request) {
        this.driveId = driveId;
        configure(request);
    }

    public void configure(Configuration request) {
        if (status != RoundStatus.SCHEDULED) throw new ConflictException("Round already started");
        name = request.name().strip();
        seqNo = request.seqNo();
        scheduledAt = request.scheduledAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        venue = request.venue().strip();
        instructions = request.instructions();
    }

    public void start() {
        if (status != RoundStatus.SCHEDULED) throw new ConflictException("Round already started");
        startedAt = Instant.now();
        status = RoundStatus.IN_PROGRESS;
    }

    public void requireActive() {
        if (status != RoundStatus.IN_PROGRESS) throw new ConflictException("Round is not in progress");
    }

    public void publish(long actor) {
        requireActive();
        completedAt = Instant.now();
        publishedByUserId = actor;
        status = RoundStatus.COMPLETED;
    }

    public Details details() {
        return new Details(id, driveId, name, seqNo, scheduledAt, venue, instructions, status, startedAt, completedAt);
    }
}
