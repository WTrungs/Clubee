package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentSnapshots {
    private final RecruitmentConfigurations configurations;
    private final RecruitmentDepartments departments;
    private final RecruitmentViews views;
    private final AccountDirectory accounts;

    Map<String, Object> of(Recruitment row) {
        var configuration = configurations.of(row);
        var fields = new LinkedHashMap<String, Object>();
        fields.put("name", row.getName());
        fields.put("description", row.getDescription().isBlank() ? null : row.getDescription());
        fields.put("opensAt", DateText.dateTime(row.getOpensAt()));
        fields.put("closesAt", DateText.dateTime(row.getClosesAt()));
        fields.put("quotas", departments.quotasOf(row.getClubId(), configuration).stream().map(quota -> quota.name() + " (" + quota.quota() + " người)").toList());
        fields.put("rounds", configuration.rounds().stream().map(RecruitmentRequest.Round::name).toList());
        fields.put("questions", configuration.questions().stream().map(question -> question.text() + (question.required() ? " (bắt buộc)" : "")).toList());
        fields.put("criteria", configuration.criteria().stream().map(criterion -> criterion.name() + " (" + criterion.maxScore() + " điểm)").toList());
        fields.put("judges", judgesOf(row));
        return fields;
    }

    private List<String> judgesOf(Recruitment row) {
        var people = views.activeJudges(row).stream().map(RecruitmentJudge::getAccountId).toList();
        var names = accounts.namesOf(people);
        return people.stream().map(id -> RecruitmentViews.personIn(names, id).fullName()).sorted().toList();
    }
}
