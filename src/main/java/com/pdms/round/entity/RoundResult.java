package com.pdms.round.entity;

import jakarta.persistence.*;

@Entity
@Table(name="round_results")
public class RoundResult {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    private long roundId;
    private long driveId;
    private long applicationId;
    @Enumerated(EnumType.STRING)
    private Outcome result;
    private long updatedByUserId;

    protected RoundResult() {}

    public RoundResult(long roundId, long driveId, long applicationId) {
        this.roundId = roundId;
        this.driveId = driveId;
        this.applicationId = applicationId;
    }

    public void record(Outcome outcome, long actor) {
        result = outcome;
        updatedByUserId = actor;
    }

    public long getApplicationId() { return applicationId; }
    public Outcome getResult() { return result; }
}
