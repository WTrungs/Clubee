package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RoundResult;
import com.clubee.server.modules.recruitment.repository.RoundResultRepository;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ApplicationProgressReader {
    private final RoundResultRepository results;

    ApplicationProgress of(RecruitmentApplication application, RecruitmentConfiguration configuration) {
        return of(List.of(application), configuration).getFirst();
    }

    List<ApplicationProgress> of(List<RecruitmentApplication> applications, RecruitmentConfiguration configuration) {
        if (applications.isEmpty()) return List.of();
        var byApplication = results.findByApplicationIdIn(applications.stream().map(RecruitmentApplication::getId).toList()).stream()
            .collect(Collectors.groupingBy(RoundResult::getApplicationId));
        return applications.stream().map(application -> ApplicationProgress.of(application, configuration.rounds(),
            byApplication.getOrDefault(application.getId(), List.of()))).toList();
    }
}
