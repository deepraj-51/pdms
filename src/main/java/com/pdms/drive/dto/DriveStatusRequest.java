package com.pdms.drive.dto;

import com.pdms.drive.entity.DriveStatus;
import jakarta.validation.constraints.NotNull;

public record DriveStatusRequest(@NotNull DriveStatus status) {}
