package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import java.time.LocalDate;

final class RolePeriod {
    static void validate(LocalDate from, LocalDate until) {
        if (from != null && until != null && until.isBefore(from)) {
            throw new BusinessException(ErrorCode.VALIDATION).withFieldError("validUntil", "validation.role.period");
        }
    }

    private RolePeriod() {
    }
}
