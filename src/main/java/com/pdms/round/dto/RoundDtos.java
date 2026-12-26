package com.pdms.round.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.pdms.round.entity.*;
import jakarta.validation.constraints.*;

import java.time.Instant;

public final class RoundDtos {
    private RoundDtos() {}

    public record Configuration(@NotBlank @Size(max=120) String name, @Positive int seqNo,
                                @NotNull Instant scheduledAt, @NotBlank @Size(max=500) String venue,
                                @Size(max=2000) String instructions) {}

    @Schema(name = "RoundDetails")
    public record Details(long id, long driveId, String name, int seqNo, Instant scheduledAt,
                          String venue, String instructions, RoundStatus status, Instant startedAt,
                          Instant completedAt) {}

    public record ResultRequest(@NotNull Outcome result) {}
    public record Result(long applicationId, Outcome result) {}
    public record Candidate(long applicationId, String rollNo, String fullName) {}
    public record Progress(Details round, Outcome result) {}
    @Schema(name = "RoundSummary")
    public record Summary(long roundId, String roundName, RoundStatus status, long totalCandidates,
                          long passed, long failed, long absent, long pending, boolean readyForPublication) {}
    public record Imported(int processed, int changed) {}
}
