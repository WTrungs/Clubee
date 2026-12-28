package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.dto.ApplicantHistory;
import com.clubee.server.modules.recruitment.dto.ApplicationDetail;
import com.clubee.server.modules.recruitment.dto.ApplicationSummary;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ApplicationViews {
    private final RecruitmentConfigurations configurations;
    private final RecruitmentClubs clubs;
    private final RecruitmentPeople people;
    private final RecruitmentGate gate;
    private final Clock clock;

    List<ApplicationSummary> summaries(Recruitment recruitment, List<RecruitmentApplication> applications, UUID viewerId) {
        var configuration = configurations.of(recruitment);
        boolean reviews = recruitment.statusAt(Instant.now(clock)).reviewable()
            && gate.grantsOf(recruitment.getClubId(), viewerId).contains(Permission.REC_04);
        return applications.stream().map(application -> summary(application, configuration, reviews)).toList();
    }

    ApplicationDetail detail(Recruitment recruitment, RecruitmentApplication application, UUID viewerId) {
        var student = people.studentOf(clubs.of(recruitment.getClubId()), application.getAccountId());
        return new ApplicationDetail(summaries(recruitment, List.of(application), viewerId).getFirst(),
            new ApplicantHistory(List.of(), List.of()), MyApplicationViews.answersOf(application, configurations.of(recruitment)),
            student.map(info -> info.studentId()).orElse(null), student.map(info -> info.facultyName()).orElse(null),
            student.map(info -> info.className()).orElse(null), application.getWithdrawnAt());
    }

    private static ApplicationSummary summary(RecruitmentApplication application, RecruitmentConfiguration configuration, boolean reviews) {
        boolean submitted = application.getStatus() == ApplicationStatus.SUBMITTED;
        return new ApplicationSummary(application.getId(), new PersonName(application.getAccountId(), application.getApplicantName()),
            application.getStatus(), application.getChoices(), application.getSubmittedAt(),
            submitted ? configuration.rounds().getFirst().id() : null, List.of(), 0, null, null, List.of(), application.getVersion(),
            reviews && submitted);
    }
}
