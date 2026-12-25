package com.pdms.drive.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record DriveRecruitersRequest(@NotNull List<@NotNull @Positive Long> recruiterIds) {}
