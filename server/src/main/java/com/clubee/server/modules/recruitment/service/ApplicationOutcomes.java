package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.dto.ApplicationOutcome;
import com.clubee.server.modules.recruitment.entity.FinalDecision;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;

final class ApplicationOutcomes {
    private ApplicationOutcomes() {
    }

    static ApplicationOutcome of(RecruitmentApplication application) {
        return groupOf(application) == null ? null : new ApplicationOutcome(application.getOutcomeDepartmentId(), application.getOutcomeDepartmentName(),
            application.getReserveOrder(), application.getRespondBy());
    }

    static FinalDecision groupOf(RecruitmentApplication application) {
        return switch (application.getStatus()) {
            case ADMITTED, ACCEPTED, DECLINED -> FinalDecision.ADMITTED;
            case RESERVE -> FinalDecision.RESERVE;
            case NOT_ADMITTED -> FinalDecision.NOT_ADMITTED;
            case SUBMITTED, WITHDRAWN, ELIMINATED -> null;
        };
    }

    static Comparator<RecruitmentApplication> byDepartmentThenOrder() {
        return Comparator.comparing((RecruitmentApplication row) -> row.getOutcomeDepartmentName() == null ? "" : row.getOutcomeDepartmentName(),
                Collator.getInstance(Locale.of("vi")))
            .thenComparing(row -> row.getReserveOrder() == null ? 0 : row.getReserveOrder());
    }
}
