package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.recruitment.entity.InterviewSlot;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

enum BookingBlocker {
    DISSOLVED(ErrorCode.CLUB_DISSOLVED, "error.interview.dissolved"),
    FINALIZED(ErrorCode.RECRUITMENT_FINALIZED, "error.recruitment.finalized"),
    NOT_IN_ROUND(ErrorCode.NOT_IN_ROUND, "error.interview.noRound"),
    STARTED(ErrorCode.BOOKING_LOCKED, "error.BOOKING_LOCKED");

    private final ErrorCode code;
    private final String messageKey;

    BookingBlocker(ErrorCode code, String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
    }

    static Optional<BookingBlocker> of(boolean dissolved, RecruitmentStatus status, UUID currentRoundId, InterviewSlot mine, Instant now) {
        if (dissolved) return Optional.of(DISSOLVED);
        if (status.decided()) return Optional.of(FINALIZED);
        if (currentRoundId == null) return Optional.of(NOT_IN_ROUND);
        return mine != null && mine.startedAt(now) ? Optional.of(STARTED) : Optional.empty();
    }

    String messageKey() {
        return messageKey;
    }

    BusinessException toException() {
        return new BusinessException(code).withDetail(messageKey);
    }
}
