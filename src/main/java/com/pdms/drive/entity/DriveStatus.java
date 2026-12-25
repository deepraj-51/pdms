package com.pdms.drive.entity;

public enum DriveStatus {
    DRAFT, OPEN, CLOSED, COMPLETED, CANCELLED;

    public boolean canTransitionTo(DriveStatus next) {
        return switch (this) {
            case DRAFT -> next == OPEN || next == CANCELLED;
            case OPEN -> next == CLOSED || next == CANCELLED;
            case CLOSED -> next == COMPLETED || next == CANCELLED;
            case COMPLETED, CANCELLED -> false;
        };
    }
}
