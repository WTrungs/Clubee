package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.dto.ApplicationDetail;
import com.clubee.server.modules.recruitment.dto.ApplicationSummary;
import com.clubee.server.modules.recruitment.dto.InterviewBookingRef;
import com.clubee.server.modules.recruitment.dto.RoundResultView;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import com.clubee.server.modules.recruitment.entity.RoundResult;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ApplicationViews {
    private final RecruitmentConfigurations configurations;
    private final ApplicationProgressReader progress;
    private final ApplicantRecords records;
    private final InterviewDesk desk;
    private final RecruitmentClubs clubs;
    private final RecruitmentPeople people;
    private final RecruitmentGate gate;
    private final Clock clock;

    List<ApplicationSummary> summaries(Recruitment recruitment, List<RecruitmentApplication> applications, UUID viewerId) {
        return summaries(recruitment, applications, viewerId, records.of(recruitment.getClubId(), applications));
    }

    private List<ApplicationSummary> summaries(Recruitment recruitment, List<RecruitmentApplication> applications, UUID viewerId,
            Map<UUID, ApplicantRecord> prior) {
        var status = recruitment.statusAt(Instant.now(clock));
        boolean reviews = status.reviewable() && gate.grantsOf(recruitment.getClubId(), viewerId).contains(Permission.REC_04);
        var interviews = desk.refsOf(recruitment, applications.stream().map(RecruitmentApplication::getId).toList());
        return progress.of(applications, configurations.of(recruitment)).stream().map(rounds -> summary(rounds, status, reviews,
            prior.get(rounds.application().getId()), interviews.getOrDefault(rounds.application().getId(), List.of()))).toList();
    }

    ApplicationDetail detail(Recruitment recruitment, RecruitmentApplication application, UUID viewerId) {
        var student = people.studentOf(clubs.of(recruitment.getClubId()), application.getAccountId());
        var prior = records.of(recruitment.getClubId(), List.of(application));
        return new ApplicationDetail(summaries(recruitment, List.of(application), viewerId, prior).getFirst(),
            records.historyOf(prior.get(application.getId())),
            MyApplicationViews.answersOf(application, configurations.of(recruitment)), student.map(StudentInfo::studentId).orElse(null),
            student.map(StudentInfo::facultyName).orElse(null), student.map(StudentInfo::className).orElse(null), application.getWithdrawnAt());
    }

    private static ApplicationSummary summary(ApplicationProgress rounds, RecruitmentStatus status, boolean reviews, ApplicantRecord prior,
            List<InterviewBookingRef> interviews) {
        var application = rounds.application();
        return new ApplicationSummary(application.getId(), new PersonName(application.getAccountId(), application.getApplicantName()),
            application.getStatus(), application.getChoices(), application.getSubmittedAt(), rounds.currentRoundId(),
            rounds.orderedResults().stream().map(result -> resultOf(rounds, result, status)).toList(), rounds.totalScore(),
            ApplicationOutcomes.of(application), prior.flags(),
            interviews, application.getVersion(), reviews && application.getStatus() == ApplicationStatus.SUBMITTED);
    }

    private static RoundResultView resultOf(ApplicationProgress rounds, RoundResult result, RecruitmentStatus status) {
        return new RoundResultView(result.getRoundId(), result.getRoundName(), result.getOutcome(), result.getScore(), result.getNote(),
            new PersonName(result.getReviewedBy(), result.getReviewerName()), result.getReviewedAt(), rounds.editable(result.getRoundId(), status));
    }
}
