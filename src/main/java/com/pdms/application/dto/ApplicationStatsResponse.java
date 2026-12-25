package com.pdms.application.dto;

public record ApplicationStatsResponse(long driveId, long totalApplications, long applied, long withdrawn,
                                       long shortlisted, long selected, long rejected, long nonWithdrawnApplications) {}
