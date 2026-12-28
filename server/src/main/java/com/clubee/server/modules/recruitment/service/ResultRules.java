package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.entity.DepartmentChoice;
import com.clubee.server.modules.recruitment.entity.FinalDecision;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

final class ResultRules {
    static final int DEFAULT_RESPONSE_DAYS = 7;

    private static final Comparator<ApplicationProgress> BY_RANK = Comparator.comparingInt(ApplicationProgress::totalScore).reversed()
        .thenComparing(progress -> progress.application().getSubmittedAt()).thenComparing(progress -> progress.application().getId());

    private ResultRules() {
    }

    record Proposed(ApplicationProgress progress, Integer rank, FinalDecision decision, UUID departmentId, Integer reserveOrder) {
    }

    static List<String> blockersOf(List<ApplicationProgress> applications) {
        long pending = applications.stream().filter(progress -> progress.currentRoundId() != null).count();
        return pending == 0 ? List.of() : List.of("Còn " + pending + " đơn chưa xét xong các vòng.");
    }

    static List<Proposed> propose(List<RecruitmentRequest.Quota> quotas, List<ApplicationProgress> applications) {
        var quotaOf = quotas.stream().collect(Collectors.toMap(RecruitmentRequest.Quota::departmentId, RecruitmentRequest.Quota::quota));
        var remaining = new HashMap<>(quotaOf);
        var reserves = new HashMap<UUID, Integer>();
        var rows = new ArrayList<Proposed>();
        for (var progress : applications.stream().filter(ApplicationProgress::passedAll).sorted(BY_RANK).toList()) {
            int rank = rows.size() + 1;
            var choices = progress.application().getChoices().stream().map(DepartmentChoice::departmentId).toList();
            var admitted = choices.stream().filter(choice -> remaining.getOrDefault(choice, 0) > 0).findFirst();
            if (admitted.isPresent()) {
                remaining.merge(admitted.get(), -1, Integer::sum);
                rows.add(new Proposed(progress, rank, FinalDecision.ADMITTED, admitted.get(), null));
                continue;
            }
            var first = choices.getFirst();
            int order = reserves.getOrDefault(first, 0) + 1;
            if (order <= quotaOf.getOrDefault(first, 0)) {
                reserves.put(first, order);
                rows.add(new Proposed(progress, rank, FinalDecision.RESERVE, first, order));
            } else {
                rows.add(new Proposed(progress, rank, FinalDecision.NOT_ADMITTED, null, null));
            }
        }
        applications.stream().filter(progress -> !progress.passedAll()).sorted(BY_RANK)
            .forEach(progress -> rows.add(new Proposed(progress, null, FinalDecision.NOT_ADMITTED, null, null)));
        return List.copyOf(rows);
    }
}
