package com.clubee.server.modules.recruitment.entity;

public enum RecruitmentStatus {
    UPCOMING, OPEN, REVIEWING, RESULTS, CLOSED;

    public boolean decided() {
        return this == RESULTS || this == CLOSED;
    }

    public boolean reviewable() {
        return this == OPEN || this == REVIEWING;
    }
}
