package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import java.time.LocalDate;

final class RecruitmentPositionPeriod {
    private RecruitmentPositionPeriod() {
    }

    static boolean listed(PositionAssignment position, LocalDate day) {
        return position.getRole() == PositionRole.JUDGE && position.getScopeType() == ScopeType.RECRUITMENT
            && position.getTermId() == null && position.getEventId() == null && position.getRevokedAt() == null
            && (position.getEndOn() == null || !position.getEndOn().isBefore(day)
                && !position.getEndOn().isBefore(position.getStartOn()))
            && (position.getRevokedOn() == null || !position.getRevokedOn().isBefore(day)
                && !position.getRevokedOn().isBefore(position.getStartOn()));
    }

    static boolean effective(PositionAssignment position, LocalDate day) {
        return listed(position, day) && !position.getStartOn().isAfter(day);
    }
}
